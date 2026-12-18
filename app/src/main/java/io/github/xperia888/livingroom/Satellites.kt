// 文件位置：app/src/main/java/io/github/xperia888/livingroom/Satellites.kt
// 作用：拿起木星时展开它的四颗伽利略卫星（木卫一～木卫四），拿起土星时展开土卫六。
//      卫星绕着拿在手里的行星的赤道面转（行星被转动时一起转），一面永远朝着行星（潮汐锁定）。
//      公转周期保持真实比例：木卫一 : 木卫二 : 木卫三 = 1 : 2 : 4（著名的轨道共振）。
//      卫星大小放大了 2.5 倍、距离压缩了，不然小得看不见、远得拿不住。
// 数据来源：NASA Planetary Satellite Physical/Orbital Parameters（https://ssd.jpl.nasa.gov/sats/）

package io.github.xperia888.livingroom

import android.graphics.Bitmap
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Pose
import com.meta.spatial.core.Quaternion
import com.meta.spatial.core.Vector3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class Satellites(private val kit: SceneKit) {

  private class Moon(
      val id: String,
      val host: String,
      val zh: String,
      val en: String,
      val radiusKm: Float,
      /** 轨道半径（行星半径的倍数，真实值） */
      val orbitRp: Float,
      val periodDays: Float,
      /** 显示时绕一圈的秒数（保持真实比例） */
      val seconds: Float,
      val start: Float,
  ) {
    lateinit var entity: Entity
    lateinit var tag: Entity
    var angle = start
  }

  private val moons =
      listOf(
          Moon("io", "jupiter", "木卫一", "Io", 1821.6f, 5.9f, 1.769f, 6f, 0.3f),
          Moon("europa", "jupiter", "木卫二", "Europa", 1560.8f, 9.4f, 3.551f, 12f, 2.1f),
          Moon("ganymede", "jupiter", "木卫三", "Ganymede", 2634.1f, 15.0f, 7.155f, 24f, 4.0f),
          Moon("callisto", "jupiter", "木卫四", "Callisto", 2410.3f, 26.4f, 16.689f, 56f, 5.3f),
          Moon("titan", "saturn", "土卫六", "Titan", 2574.7f, 20.3f, 15.945f, 22f, 1.0f),
      )
  private val hostRadius = mapOf("jupiter" to 69911f, "saturn" to 58232f)

  /** 卫星贴图在后台线程先画好，拿起木星时不卡顿 */
  @Volatile private var textures: Map<String, Bitmap>? = null

  init {
    Thread({ textures = moons.associate { it.id to texture(it.id) } }, "satellite-tex").apply { isDaemon = true }.start()
  }

  private var created = false
  private var open = 0f
  private var currentHost: String? = null
  private lateinit var note: Entity

  fun hasMoons(hostId: String): Boolean = moons.any { it.host == hostId }

  private fun ensureCreated(): Boolean {
    if (created) return true
    val tex = textures ?: return false
    created = true
    for (m in moons) {
      m.entity = kit.sphere("sat/${m.id}", tex.getValue(m.id))
      m.tag = kit.quad("sattag/${m.id}", 0.085f, 0.0266f) { Textures.nameTag(m.zh, m.en) }
      kit.setVisible(m.entity, false)
      kit.setVisible(m.tag, false)
    }
    note = kit.quad("satnote", 0.30f, 0.30f * 140f / 768f) { Textures.noteTag("卫星放大了 2.5 倍，距离缩短了", "Moons enlarged 2.5×, distances shortened") }
    kit.setVisible(note, false)
    return true
  }

  /**
   * 每帧调用。hostId = 正拿在手里的行星（没有就是 null）；pos / diameter / rot = 手里那颗放大版行星。
   * speed = 时间快慢倍数（暂停时为 0）。
   */
  fun tick(dt: Float, hostId: String?, pos: Vector3, diameter: Float, rot: Quaternion, head: Pose, speed: Float) {
    val active = hostId != null && hasMoons(hostId)
    if (!active && !created) return
    if (!ensureCreated()) return
    if (active) {
      if (currentHost != hostId) open = 0f
      currentHost = hostId
    }
    open = (open + dt * (if (active) 1.6f else -3f)).coerceIn(0f, 1f)
    val host = currentHost
    val show = open > 0.01f && host != null
    val ease = 1f - (1f - open).pow(3)
    val pr = diameter / 2f
    for (m in moons) {
      val visible = show && m.host == host
      kit.setVisible(m.entity, visible)
      kit.setVisible(m.tag, visible && open > 0.9f)
      if (!visible) continue
      m.angle += speed * dt * 2f * PI.toFloat() / m.seconds
      val r = pr * (if (m.id == "titan") 2.75f else 1.25f + 0.22f * sqrt(m.orbitRp - 1f)) * ease
      val local = Vector3(cos(m.angle) * r, 0f, -sin(m.angle) * r)
      val p = pos + rot * local
      val d = max(0.012f, diameter * m.radiusKm / hostRadius.getValue(m.host) * 2.5f) * ease
      // 潮汐锁定：一面永远朝着行星
      val spin = rot * Quaternion(0f, m.angle * 180f / PI.toFloat() + 180f, 0f)
      kit.place(m.entity, p, spin, d)
      val tp = p + SceneKit.UP * (d / 2f + 0.018f)
      kit.place(m.tag, tp, kit.facing(tp, head))
    }
    kit.setVisible(note, show && open > 0.9f)
    if (show) {
      val np = pos + SceneKit.UP * -(pr + 0.05f)
      kit.place(note, np, kit.facing(np, head))
    }
    if (!show) currentHost = if (active) currentHost else null
  }

  // ---------------------------------------------------------------- 程序化表面

  private fun texture(id: String): Bitmap {
    val w = 256
    val h = 128
    val noise = MoonSurface.ValueNoise(id.hashCode())
    val detail = MoonSurface.ValueNoise(id.hashCode() + 11)
    val px = IntArray(w * h)
    val d2r = (PI / 180.0).toFloat()
    // 撞击坑 / 火山 / 亮斑的位置
    val rnd = kotlin.random.Random(id.hashCode())
    val spots = Array(if (id == "callisto") 160 else 40) { floatArrayOf(rnd.nextFloat() * 2f - 1f, rnd.nextFloat() * 360f, rnd.nextFloat()) }
    for (y in 0 until h) {
      val lat = (0.5f - (y + 0.5f) / h) * 180f
      val cl = cos(lat * d2r)
      for (x in 0 until w) {
        val lon = (x + 0.5f) / w * 360f
        val vx = cl * cos(lon * d2r)
        val vy = sin(lat * d2r)
        val vz = cl * sin(lon * d2r)
        val n = noise.fbm(vx * 3f, vy * 3f, vz * 3f, 5)
        val f = detail.fbm(vx * 12f, vy * 12f, vz * 12f, 3)
        var spot = 0f
        for (s in spots) {
          val sLat = kotlin.math.asin(s[0]) / d2r
          var dl = abs(lon - s[1])
          if (dl > 180f) dl = 360f - dl
          val dd = sqrt((lat - sLat) * (lat - sLat) + (dl * cl) * (dl * cl))
          val rad = 2f + s[2] * (if (id == "callisto") 4f else 6f)
          if (dd < rad) spot = max(spot, 1f - dd / rad)
        }
        val (r, g, b) =
            when (id) {
              // 木卫一：硫磺黄、橙、白，黑色火山口和红色喷发物
              "io" -> {
                val base = Triple(0.86f + 0.1f * n, 0.78f + 0.12f * n - 0.2f * f, 0.38f + 0.2f * f)
                if (spot > 0.75f) Triple(0.12f, 0.08f, 0.05f)
                else if (spot > 0.3f) Triple(0.82f, 0.4f + 0.2f * f, 0.18f)
                else base
              }
              // 木卫二：冰白色，交错的红棕色裂纹
              "europa" -> {
                val crack1 = abs(sin(vx * 23f + vy * 7f + n * 6f))
                val crack2 = abs(sin(vz * 19f - vy * 11f + f * 5f))
                val line = max(0f, 1f - min(crack1, crack2) * 9f)
                val base = 0.84f + 0.08f * n
                Triple(base - 0.25f * line, base - 0.38f * line - 0.05f, base - 0.5f * line - 0.08f)
              }
              // 木卫三：暗色古老地块 + 浅色沟槽地形
              "ganymede" -> {
                val bright = if (n > 0.5f) 1f else 0f
                val groove = abs(sin((vx + vz) * 40f + n * 10f)) * 0.08f * bright
                val v = 0.36f + 0.3f * bright + 0.1f * f + groove + 0.25f * (if (spot > 0.8f) 1f else 0f)
                Triple(v * 1.02f, v * 0.96f, v * 0.88f)
              }
              // 木卫四：很暗，布满亮白色的撞击坑
              "callisto" -> {
                val v = 0.22f + 0.1f * n + 0.06f * f + 0.55f * (if (spot > 0.55f) spot else 0f)
                Triple(v * 1.05f, v * 0.95f, v * 0.85f)
              }
              // 土卫六：厚厚的橙色大气，几乎看不到地面
              else -> {
                val v = 0.75f + 0.08f * n + 0.04f * sin(lat * d2r * 3f)
                Triple(0.95f * v, 0.62f * v, 0.25f * v)
              }
            }
        px[y * w + x] =
            (0xFF shl 24) or
                ((r.coerceIn(0f, 1f) * 255).toInt() shl 16) or
                ((g.coerceIn(0f, 1f) * 255).toInt() shl 8) or
                (b.coerceIn(0f, 1f) * 255).toInt()
      }
    }
    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
  }
}
