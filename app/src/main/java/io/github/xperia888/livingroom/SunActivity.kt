// 文件位置：app/src/main/java/io/github/xperia888/livingroom/SunActivity.kt
// 作用：太阳表面附近的"活动"，做成立体的、会动的，而不是一张张平面贴片：
//   - 临边昏暗：太阳圆面越靠边缘越暗、越偏红（真实太阳照片最明显的特征），
//     用一张正对眼睛、按透视精确贴合太阳轮廓的半透明面片实现；
//   - 日珥拱环：两个"脚"扎在太阳表面、在空中拱起的发光等离子体弧，由十几团小光团组成，
//     光团沿着磁力线不停地从一只脚流向另一只脚（真实的日珥物质就是这样流动的），
//     拱环会慢慢长高、扭动、消失；偶尔有一个拱环加速升高、脱离太阳（爆发日珥）；
//   - 针状喷流（跳跃）：表面上一小股等离子体被抛起、减速、再落回表面，一股接一股；
//   - 耀斑：表面一个小亮点短暂闪亮。
// 所有东西都"钉"在太阳表面的某个点上，跟着太阳自转、也跟着手里转动的太阳一起转。
// 光团是真正的 3D 位置，从任何角度看都是立体的拱，转到太阳背面会被太阳挡住。

package io.github.xperia888.livingroom

import android.graphics.Color
import android.net.Uri
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Pose
import com.meta.spatial.core.Quaternion
import com.meta.spatial.core.Vector3
import com.meta.spatial.runtime.AlphaMode
import com.meta.spatial.runtime.MaterialSidedness
import com.meta.spatial.runtime.SceneMaterial
import com.meta.spatial.runtime.SceneMesh
import com.meta.spatial.toolkit.AppSystemActivity
import com.meta.spatial.toolkit.Mesh
import com.meta.spatial.toolkit.MeshCollision
import com.meta.spatial.toolkit.Scale
import com.meta.spatial.toolkit.Transform
import com.meta.spatial.toolkit.Visible
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class SunActivity(private val activity: AppSystemActivity) {
  companion object {
    private const val LOOPS = 5
    private const val BLOBS = 16
    private const val SURGES = 3
    private const val DROPS = 7
    private val UP = Vector3(0f, 1f, 0f)
    private const val TWO_PI = (2 * PI).toFloat()
  }

  private val rnd = Random(42)

  /** 一团发光等离子体：中间亮黄白、外圈氢α橙红，边缘柔和透明。 */
  private fun blobTexture() =
      FadeTexture(32) { x, y ->
        val r = sqrt(x * x + y * y)
        if (r >= 0.9f) 0
        else {
          val a = exp(-(r * r) / 0.12f)
          Color.argb((a * 255).toInt(), 255, (110 + 120 * a).toInt(), (60 + 110 * a * a).toInt())
        }
      }

  private val flareTex =
      FadeTexture(64) { x, y ->
        val r = sqrt(x * x + y * y)
        if (r >= 0.9f) 0 else Color.argb(((1f - r / 0.9f).pow(3f) * 255).toInt(), 255, 245, 220)
      }

  /** 临边昏暗：圆面中心完全透明，越靠边缘越暗红（I(μ) ≈ 1 − 0.6·(1 − μ)）。 */
  private val limbTex =
      FadeTexture(256, 1f) { x, y ->
        val r = sqrt(x * x + y * y) / 0.9f // 0.9 以外留给 FadeTexture 的透明边框
        if (r >= 1f) 0
        else {
          val mu = sqrt(1f - r * r)
          val dark = 0.62f * (1f - mu.pow(0.8f))
          val edge = ((1f - r) / 0.012f).coerceIn(0f, 1f) // 轮廓处稍微柔一点
          Color.argb((dark * edge * 255).toInt(), 70, 14, 0)
        }
      }

  private class Loop(val tex: FadeTexture, val blobs: List<Entity>) {
    var local = Vector3(0f, 1f, 0f)
    var tangent = Vector3(1f, 0f, 0f)
    var span = 0.1f
    var height = 0.1f
    var flow = 0.15f
    var age = 0f
    var life = 1f
    var delay = 0f
    var eruptive = false
    var limb = 0f
    val seed = FloatArray(BLOBS)
  }

  private class Surge(val tex: FadeTexture, val drops: List<Entity>) {
    var local = Vector3(0f, 1f, 0f)
    var tangent = Vector3(1f, 0f, 0f)
    var age = 0f
    var life = 1f
    var delay = 0f
    var height = 0.08f
    val offset = FloatArray(DROPS)
    val spread = FloatArray(DROPS)
  }

  private val loops = mutableListOf<Loop>()
  private val surges = mutableListOf<Surge>()
  private lateinit var flare: Entity
  private lateinit var limb: Entity
  private var flareT = -1f
  private var flareLocal = Vector3(1f, 0f, 0f)
  private var nextFlare = 8f
  private var nextEruption = 14f
  private var lastRot = Quaternion()
  private var lastToViewer = Vector3(0f, 0f, -1f)
  private var time = 0f

  private fun register(uri: String, tex: FadeTexture) {
    activity.registerMeshCreator(uri) { _: Entity ->
      val mat =
          SceneMaterial(tex.create(), AlphaMode.TRANSLUCENT, SceneMaterial.UNLIT_SHADER).apply {
            setSidedness(MaterialSidedness.DOUBLE_SIDED)
          }
      SceneMesh.quad(Vector3(-0.5f, -0.5f, 0f), Vector3(0.5f, 0.5f, 0f), mat)
    }
  }

  private fun entity(uri: String): Entity =
      Entity.create(
          listOf(Mesh(Uri.parse(uri), MeshCollision.NoCollision), Transform(Pose(Vector3(0f, -10f, 0f))), Scale(Vector3(0.001f)), Visible(false))
      )

  fun create() {
    for (k in 0 until LOOPS) {
      val uri = "mesh://sun/loop/$k"
      val tex = blobTexture()
      register(uri, tex)
      loops += Loop(tex, List(BLOBS) { entity(uri) }).also { l ->
        for (i in 0 until BLOBS) l.seed[i] = rnd.nextFloat()
        restart(l, first = true)
      }
    }
    for (k in 0 until SURGES) {
      val uri = "mesh://sun/surge/$k"
      val tex = blobTexture()
      register(uri, tex)
      surges += Surge(tex, List(DROPS) { entity(uri) }).also { restart(it, first = true) }
    }
    register("mesh://sun/flare", flareTex)
    flare = entity("mesh://sun/flare")
    register("mesh://sun/limb", limbTex)
    limb = entity("mesh://sun/limb")
  }

  /** 随机取一个表面点（世界方向），换算成太阳自身坐标；nearLimb = 现在离边缘不远的地方。 */
  private fun randomSurfacePoint(nearLimb: Boolean): Vector3 {
    val v = lastToViewer
    var a = UP.cross(v)
    a = if (a.length() < 1e-3f) Vector3(1f, 0f, 0f) else a.normalize()
    val b = v.cross(a).normalize()
    val ang = rnd.nextFloat() * TWO_PI
    val tilt = if (nearLimb) (rnd.nextFloat() - 0.5f) * 0.9f else (rnd.nextFloat() - 0.5f) * 2.4f
    val world = (a * cos(ang) + b * sin(ang)) * cos(tilt) + v * sin(tilt)
    return (lastRot.inverse() * world.normalize()).normalize()
  }

  /** 与 local 垂直的随机切线方向 */
  private fun randomTangent(local: Vector3): Vector3 {
    var t = Vector3(rnd.nextFloat() - 0.5f, rnd.nextFloat() - 0.5f, rnd.nextFloat() - 0.5f)
    t = t - local * t.dot(local)
    return if (t.length() < 1e-3f) local.cross(UP).normalize() else t.normalize()
  }

  private fun restart(l: Loop, first: Boolean = false) {
    l.local = randomSurfacePoint(nearLimb = true)
    l.tangent = randomTangent(l.local)
    l.span = 0.07f + rnd.nextFloat() * 0.1f // 两只脚之间的半角（弧度）
    l.height = 0.05f + rnd.nextFloat() * 0.07f // 拱高（太阳直径的比例）
    l.flow = (0.12f + rnd.nextFloat() * 0.15f) * (if (rnd.nextBoolean()) 1f else -1f)
    l.age = 0f
    l.eruptive = false
    l.life = 12f + rnd.nextFloat() * 12f
    l.delay = if (first) rnd.nextFloat() * 4f else 0.5f + rnd.nextFloat() * 2.5f
  }

  private fun restart(s: Surge, first: Boolean = false) {
    s.local = randomSurfacePoint(nearLimb = true)
    s.tangent = randomTangent(s.local)
    s.age = 0f
    s.life = 2.2f + rnd.nextFloat() * 1.6f
    s.height = 0.035f + rnd.nextFloat() * 0.05f
    s.delay = if (first) rnd.nextFloat() * 3f else 0.3f + rnd.nextFloat() * 2f
    for (i in 0 until DROPS) {
      s.offset[i] = i * 0.07f + rnd.nextFloat() * 0.03f
      s.spread[i] = (rnd.nextFloat() - 0.5f) * 0.25f
    }
  }

  private fun hide(e: Entity) = e.setComponent(Visible(false))

  private fun place(e: Entity, pos: Vector3, toViewer: Vector3, size: Float) {
    e.setComponent(Visible(true))
    e.setComponent(Transform(Pose(pos, Quaternion.lookRotation(toViewer * -1f, UP))))
    e.setComponent(Scale(Vector3(size)))
  }

  /** 表面方向 dir 现在在不在边缘附近：1 = 正在边缘（最亮最显眼），在圆面上较淡。 */
  private fun limbness(dir: Vector3, toViewer: Vector3): Float {
    val f = dir.dot(toViewer)
    return 0.45f + 0.55f * (1f - (abs(f) / 0.5f).coerceIn(0f, 1f))
  }

  /**
   * @param rot 太阳现在的姿态（自转中，或抓在手里被转动时的姿态）
   */
  fun tick(dt: Float, center: Vector3, diameter: Float, rot: Quaternion, head: Pose, visible: Boolean) {
    val toCam = head.t - center
    val dist = toCam.length()
    val toViewer = if (dist < 1e-3f) Vector3(0f, 0f, -1f) else toCam * (1f / dist)
    lastRot = rot
    lastToViewer = toViewer
    val radius = diameter / 2f
    time += dt

    if (!visible) {
      loops.forEach { l -> l.blobs.forEach { hide(it) } }
      surges.forEach { s -> s.drops.forEach { hide(it) } }
      hide(flare)
      hide(limb)
      return
    }

    // 临边昏暗面片：放在太阳正前方的切平面上，按透视算出轮廓在这个平面上的半径
    if (dist > radius * 1.05f) {
      val planeDist = dist - radius * 1.002f
      val silhouette = radius * planeDist / sqrt(dist * dist - radius * radius)
      limb.setComponent(Visible(true))
      limb.setComponent(Transform(Pose(center + toViewer * (radius * 1.002f), Quaternion.lookRotation(toViewer * -1f, UP))))
      // 贴图里圆面占 0.9（外圈留透明边），所以面片要放大 1/0.9
      limb.setComponent(Scale(Vector3(silhouette * 2f / 0.9f)))
    } else {
      hide(limb)
    }

    // 隔一段时间让一个拱环变成爆发日珥
    nextEruption -= dt
    if (nextEruption <= 0f) {
      nextEruption = 20f + rnd.nextFloat() * 15f
      loops.filter { it.delay <= 0f && !it.eruptive && it.limb > 0.7f && it.age < it.life * 0.6f }.randomOrNull(rnd)?.let {
        it.eruptive = true
        it.age = 0f
        it.life = 7f
      }
    }

    // 日珥拱环
    for (l in loops) {
      if (l.delay > 0f) {
        l.delay -= dt
        l.blobs.forEach { hide(it) }
        continue
      }
      l.age += dt
      if (l.age > l.life) {
        restart(l)
        l.blobs.forEach { hide(it) }
        continue
      }
      val u = l.age / l.life
      val grow: Float
      var lift = 0f
      val fade: Float
      if (l.eruptive) {
        grow = 1f + 3.5f * u * u
        lift = diameter * 0.4f * u * u * u
        fade = (1f - u).pow(1.3f)
      } else {
        grow = 0.35f + 0.65f * (1f - (1f - (u / 0.3f).coerceAtMost(1f)).pow(2f))
        fade = (u / 0.12f).coerceAtMost(1f) * ((1f - u) / 0.2f).coerceIn(0f, 1f)
      }
      val dir = (rot * l.local).normalize()
      val tan = (rot * l.tangent).normalize()
      l.limb = limbness(dir, toViewer)
      l.tex.setFade(fade * l.limb)
      val h = diameter * l.height * grow
      for (i in 0 until BLOBS) {
        // 光团沿拱环流动（0 = 一只脚，1 = 另一只脚），一圈一圈循环
        var s = (i.toFloat() / BLOBS + l.age * l.flow + l.seed[i] * 0.03f) % 1f
        if (s < 0f) s += 1f
        val phi = (s * 2f - 1f) * l.span * (0.8f + 0.2f * grow)
        val base = dir * cos(phi) + tan * sin(phi)
        // 拱形高度，带一点扭动
        val arch = sin(PI.toFloat() * s)
        val wob = 0.08f * sin(time * 1.7f + i * 0.9f + l.seed[i] * 6f)
        val up = h * arch * (1f + wob) + lift
        val pos = center + base * (radius * 0.995f + up)
        // 脚附近光团小而暗、顶部大而亮，再加一点闪烁
        val flick = 0.75f + 0.25f * sin(time * 6f + l.seed[i] * 20f)
        val size = diameter * (0.018f + 0.022f * arch) * flick * (if (l.eruptive) grow.pow(0.5f) else 1f)
        place(l.blobs[i], pos, toViewer, size)
      }
    }

    // 针状喷流：一股股等离子体被抛起再落回
    for (sg in surges) {
      if (sg.delay > 0f) {
        sg.delay -= dt
        sg.drops.forEach { hide(it) }
        continue
      }
      sg.age += dt
      if (sg.age > sg.life + 0.6f) {
        restart(sg)
        sg.drops.forEach { hide(it) }
        continue
      }
      val dir = (rot * sg.local).normalize()
      val tan = (rot * sg.tangent).normalize()
      val lim = limbness(dir, toViewer)
      sg.tex.setFade(lim)
      for (i in 0 until DROPS) {
        val tau = (sg.age - sg.offset[i]) / sg.life // 0..1 一次抛起落下
        if (tau <= 0f || tau >= 1f) {
          hide(sg.drops[i])
          continue
        }
        val hgt = diameter * sg.height * 4f * tau * (1f - tau) // 抛物线
        val side = sg.spread[i] * hgt
        val pos = center + dir * (radius * 0.995f + hgt) + tan * side
        val size = diameter * (0.012f + 0.01f * (1f - tau))
        place(sg.drops[i], pos, toViewer, size)
      }
    }

    // 耀斑：太阳表面一个小亮点，1 秒内亮起又暗下（钉在表面上，跟着转）
    nextFlare -= dt
    if (flareT < 0f && nextFlare <= 0f) {
      flareT = 0f
      nextFlare = 12f + rnd.nextFloat() * 12f
      flareLocal = randomSurfacePoint(nearLimb = false)
      if ((rot * flareLocal).dot(toViewer) < 0.1f) flareLocal = (rot.inverse() * ((rot * flareLocal) * -1f)).normalize()
    }
    if (flareT >= 0f) {
      flareT += dt
      val d = (rot * flareLocal).normalize()
      place(flare, center + d * (radius * 1.01f), toViewer, diameter * 0.07f)
      val tf = flareT / 1.2f
      val vis = (d.dot(toViewer) / 0.15f).coerceIn(0f, 1f)
      flareTex.setFade(vis * (if (tf < 0.15f) tf / 0.15f else max(0f, 1f - (tf - 0.15f) / 0.85f)))
      if (flareT > 1.2f) {
        flareT = -1f
        flareTex.setFade(0f)
        hide(flare)
      }
    }
  }
}
