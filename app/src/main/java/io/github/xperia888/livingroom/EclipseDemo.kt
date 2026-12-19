// 文件位置：app/src/main/java/io/github/xperia888/livingroom/EclipseDemo.kt
// 作用：日食和月食演示。
//   - 太阳在左边，地球在中间，月球绕着地球转；场景灯光改成从这个太阳照过来，地球和月球一半白天一半黑夜；
//   - 地球和月球背后各拖着一条影子（本影，越远越细）；
//   - 月球转到太阳和地球中间：日食——月球的影子落在地球上，地球上出现一个小黑点；
//   - 月球转到地球背后：月食——月球钻进地球的影子，变成红铜色（"血月"）；
//   - 可以伸手抓住月球，自己把它放到想要的位置；松手后它继续绕地球转。

package io.github.xperia888.livingroom

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Pose
import com.meta.spatial.core.Quaternion
import com.meta.spatial.core.Vector3
import com.meta.spatial.isdk.IsdkSphereCollider
import com.meta.spatial.runtime.AlphaMode
import com.meta.spatial.runtime.SceneMaterial
import com.meta.spatial.runtime.SceneMesh
import com.meta.spatial.runtime.SceneTexture
import com.meta.spatial.toolkit.Grabbable
import com.meta.spatial.toolkit.GrabbableType
import com.meta.spatial.toolkit.Mesh
import com.meta.spatial.toolkit.MeshCollision
import com.meta.spatial.toolkit.Scale
import com.meta.spatial.toolkit.Sphere
import com.meta.spatial.toolkit.Transform
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class EclipseDemo(
    private val kit: SceneKit,
    private val sunBmp: () -> Bitmap,
    private val earthBmp: () -> Bitmap,
    private val moonBmp: () -> Bitmap,
    /** 改场景灯光方向（光线前进的方向） */
    private val setLight: (Vector3) -> Unit,
    private val speak: (String, String) -> Unit,
    private val busy: () -> Boolean,
) {
  companion object {
    private const val SUN_D = 0.20f
    private const val EARTH_D = 0.12f
    private const val MOON_D = 0.034f
    private const val MOON_R = 0.16f
    private const val MOON_SECONDS = 16f
    private const val SUN_GAP = 0.50f
  }

  private enum class Phase { NONE, SOLAR, LUNAR }

  var active = false
    private set
  private var created = false
  private lateinit var sun: Entity
  private lateinit var earth: Entity
  lateinit var moon: Entity
    private set
  private lateinit var bloodMoon: Entity
  private lateinit var bloodTex: FadeTexture
  private lateinit var earthShadow: Entity
  private lateinit var moonShadow: Entity
  private lateinit var spot: Entity
  private lateinit var spotTex: FadeTexture
  private lateinit var sunGlow: Entity
  private lateinit var board: SceneKit.TextBoard
  private lateinit var tags: List<Entity>
  private var angle = 1.2f
  private var earthSpin = 0f
  private var phase = Phase.NONE
  private var phaseTimer = 0f
  private var open = 0f
  private var wasHeld = false
  private var grabOn = false
  private var pending: Pair<String, String>? = null

  private fun create() {
    created = true
    sun = kit.sphere("ecl/sun", sunBmp(), lit = false)
    earth = kit.sphere("ecl/earth", earthBmp())
    // 月球可以抓
    val muri = "mesh://ecl/moon"
    val mbmp = moonBmp()
    kit.activity.registerMeshCreator(muri) { _: Entity ->
      SceneMesh.sphere(0.5f, SceneMaterial(SceneTexture(mbmp), AlphaMode.OPAQUE).apply { setRoughness(0.95f) })
    }
    moon =
        Entity.create(
            listOf(
                Mesh(Uri.parse(muri), MeshCollision.LineTest),
                Transform(Pose(SceneKit.HIDDEN)),
                Scale(Vector3(MOON_D)),
                Sphere(1.2f),
                IsdkSphereCollider(1.2f),
                Grabbable(false, GrabbableType.PIVOT_Y),
            )
        )
    // 用 fromBitmap：球面贴图不能有强制淡出的边（否则接缝和两极会出现透明条）
    bloodTex = FadeTexture.fromBitmap(Bitmap.createBitmap(16, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.argb(225, 150, 52, 28)) })
    val buri = "mesh://ecl/blood"
    kit.activity.registerMeshCreator(buri) { _: Entity ->
      SceneMesh.sphere(0.5f, kit.unlitMaterial(bloodTex.create()))
    }
    bloodMoon = kit.plainEntity(buri)
    earthShadow = kit.fadeQuad("ecl/eshadow", shadowTexture(0.55f), bottomAnchored = true)
    moonShadow = kit.fadeQuad("ecl/mshadow", shadowTexture(0.0f), bottomAnchored = true)
    spotTex =
        FadeTexture(64, 0f) { x, y ->
          val r = sqrt(x * x + y * y)
          val a = (1f - r).coerceIn(0f, 1f).pow(0.6f) * 0.9f
          Color.argb((a * 255).toInt(), 0, 0, 0)
        }
    spot = kit.fadeQuad("ecl/spot", spotTex)
    sunGlow =
        kit.fadeQuad(
            "ecl/glow",
            FadeTexture.fromBitmap(PlanetTextures.corona(1f / 3f, 5, 0.8f)),
        )
    board = kit.TextBoard("ecl/board", 0.62f, 0.62f * 400f / 1024f)
    tags =
        listOf(
            kit.quad("ecl/tsun", 0.12f, 0.0375f) { Textures.nameTag("太阳", "Sun") },
            kit.quad("ecl/tearth", 0.12f, 0.0375f) { Textures.nameTag("地球", "Earth") },
            kit.quad("ecl/tmoon", 0.10f, 0.031f) { Textures.nameTag("月球", "Moon") },
        )
  }

  private fun all(): List<Entity> = listOf(sun, earth, moon, bloodMoon, earthShadow, moonShadow, spot, sunGlow, board.entity) + tags

  fun start() {
    if (!created) create()
    active = true
    open = 0f
    phase = Phase.NONE
    phaseTimer = 0f
    pending = null
    showIntro()
  }

  fun stop() {
    active = false
    if (!created) return
    for (e in all()) kit.setVisible(e, false)
    moon.setComponent(Grabbable(false, GrabbableType.PIVOT_Y))
    grabOn = false
  }

  private fun showIntro() {
    val zh = "月球绕着地球转。抓住月球，把它放到太阳和地球中间，就会发生日食；放到地球背后，就会发生月食。"
    val en = "The Moon goes around Earth. Grab the Moon and put it between the Sun and Earth for a solar eclipse, or behind Earth for a lunar eclipse."
    board.message(zh, en)
    speak(zh, en)
  }

  /**
   * center：演示的中心（太阳系原来的位置）；moonHeld：月球正被手抓着；speed：时间快慢倍数。
   */
  fun tick(dt: Float, center: Vector3, head: Pose, moonHeld: Boolean, speed: Float, visible: Boolean) {
    if (!active) return
    // 讲解一句一句来：上一句讲完再讲新的（不打断），只留最新的一句
    pending?.let { if (!busy()) { speak(it.first, it.second); pending = null } }
    open = (open + dt * 1.5f).coerceIn(0f, 1f)
    val ease = 1f - (1f - open).pow(3)
    // 从人的角度看：太阳在左，地球在右
    val view = Vector3(center.x - head.t.x, 0f, center.z - head.t.z).let { if (it.length() < 1e-3f) Vector3(0f, 0f, -1f) else it.normalize() }
    val right = view.cross(SceneKit.UP).normalize() * -1f
    val earthPos = center + right * 0.10f
    val sunPos = earthPos - right * (SUN_GAP * ease)
    val toSun = (sunPos - earthPos).normalize()
    setLight(toSun * -1f)

    // 月球：被抓着时跟着手；松手后从当前位置继续绕地球转
    if (grabOn != visible) {
      grabOn = visible
      moon.setComponent(Grabbable(visible, GrabbableType.PIVOT_Y))
    }
    val moonPos: Vector3
    if (moonHeld) {
      val p = moon.getComponent<Transform>().transform.t
      val d = Vector3(p.x - earthPos.x, 0f, p.z - earthPos.z)
      if (d.length() > 1e-3f) angle = atan2(d.dot(toSun.cross(SceneKit.UP) * -1f), d.dot(toSun))
      moonPos = p
    } else {
      angle += speed * dt * 2f * PI.toFloat() / MOON_SECONDS
      moonPos = earthPos + moonOffset(toSun) * ease
      moon.setComponent(Transform(Pose(moonPos, Quaternion(0f, -angle * 180f / PI.toFloat(), 0f))))
    }
    wasHeld = moonHeld
    moon.setComponent(Scale(Vector3(MOON_D * ease)))

    earthSpin = (earthSpin + dt * speed * 360f / 20f) % 360f
    kit.place(earth, earthPos, Quaternion(0f, 0f, 23.4f) * Quaternion(0f, earthSpin, 0f), EARTH_D * ease)
    kit.place(sun, sunPos, Quaternion(0f, earthSpin * 0.1f, 0f), SUN_D * ease)
    kit.place(sunGlow, sunPos, kit.billboard(sunPos, head), SUN_D * 3f * ease)

    // 对齐程度：月球方向和太阳方向的夹角
    val md = (moonPos - earthPos).let { Vector3(it.x, 0f, it.z) }
    val mdir = if (md.length() < 1e-4f) toSun else md.normalize()
    val cosA = mdir.dot(toSun)
    val solar = smoothBand(cosA, 0.985f, 0.998f)
    val lunar = smoothBand(-cosA, 0.975f, 0.994f)

    // 地球的影子（本影）：从地球背着太阳伸出去，越来越细
    val anti = toSun * -1f
    val eLen = 0.42f * ease
    earthShadow.setComponent(Transform(Pose(earthPos, kit.alongAxis(earthPos, anti, head))))
    earthShadow.setComponent(Scale(Vector3(EARTH_D * ease, eLen, 1f)))
    // 月球的影子：长度刚好够到地球附近（真实的月球本影也刚好够到地球）
    val mLen = (MOON_R + 0.02f) * ease
    moonShadow.setComponent(Transform(Pose(moonPos, kit.alongAxis(moonPos, anti, head))))
    moonShadow.setComponent(Scale(Vector3(MOON_D * ease, mLen, 1f)))

    // 日食：地球朝太阳那一面出现月影小黑点
    spotTex.setFade(solar)
    val spotPos = earthPos + toSun * (EARTH_D / 2f * 1.01f) + (mdir - toSun) * (EARTH_D * 0.5f)
    spot.setComponent(Transform(Pose(spotPos, Quaternion.lookRotation(anti, SceneKit.UP))))
    spot.setComponent(Scale(Vector3(0.022f * ease)))
    // 月食：月球变成红铜色
    bloodTex.setFade(lunar)
    kit.place(bloodMoon, moonPos, Quaternion(), MOON_D * 1.04f * ease)

    for (e in listOf(sun, earth, moon, earthShadow, moonShadow, sunGlow, board.entity) + tags) kit.setVisible(e, visible)
    kit.setVisible(spot, visible && solar > 0.01f)
    kit.setVisible(bloodMoon, visible && lunar > 0.01f)

    val bp = center + SceneKit.UP * 0.30f
    kit.place(board.entity, bp, kit.facing(bp, head))
    placeTag(tags[0], sunPos + SceneKit.UP * (SUN_D / 2f + 0.03f), head)
    placeTag(tags[1], earthPos + SceneKit.UP * (EARTH_D / 2f + 0.03f), head)
    placeTag(tags[2], moonPos + SceneKit.UP * (MOON_D / 2f + 0.025f), head)

    // 换阶段时讲解（停留一会儿才算，免得月球一扫而过时乱讲）
    val now = if (solar > 0.5f) Phase.SOLAR else if (lunar > 0.5f) Phase.LUNAR else Phase.NONE
    if (now != phase) {
      phaseTimer += dt
      if (phaseTimer > (if (now == Phase.NONE) 2.5f else 0.25f)) {
        phase = now
        phaseTimer = 0f
        when (now) {
          Phase.SOLAR -> {
            val zh = "日食！月球正好挡在太阳和地球中间，它的影子落在地球上，影子里的人白天突然变黑。看日食一定要戴专门的眼镜，千万不要直接看太阳！"
            val en = "Solar eclipse! The Moon blocks the Sun and its shadow falls on Earth. People in the shadow see day turn dark. Never look at the Sun without eclipse glasses!"
            board.message(zh, en)
            pending = zh to en
          }
          Phase.LUNAR -> {
            val zh = "月食！地球挡在太阳和月球中间，月球钻进地球的影子，变成红铜色——那是地球大气透过来的日落红光。"
            val en = "Lunar eclipse! Earth is between the Sun and the Moon. The Moon enters Earth's shadow and turns coppery red from sunset light bent by Earth's air."
            board.message(zh, en)
            pending = zh to en
          }
          Phase.NONE -> {
            val zh = "真实的月球轨道有大约 5° 的倾斜，所以不是每个月都有日食和月食。再抓住月球试试吧！"
            val en = "The real Moon's orbit is tilted about 5°, so eclipses don't happen every month. Grab the Moon and try again!"
            board.message(zh, en)
            pending = zh to en
          }
        }
      }
    } else {
      phaseTimer = 0f
    }
  }

  private fun placeTag(e: Entity, p: Vector3, head: Pose) = kit.place(e, p, kit.facing(p, head))

  /** 月球相对地球的位置；angle = 0 时在太阳方向 */
  private fun moonOffset(toSun: Vector3): Vector3 {
    val side = toSun.cross(SceneKit.UP) * -1f
    return (toSun * cos(angle) + side * sin(angle)) * MOON_R
  }

  private fun smoothBand(v: Float, lo: Float, hi: Float): Float {
    val t = ((v - lo) / (hi - lo)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
  }

  /** 影子贴图：底边（贴着星球）最宽最黑，往外逐渐变细；tip = 末端剩下的宽度比例 */
  private fun shadowTexture(tip: Float): FadeTexture =
      FadeTexture(128, 1f) { x, y ->
        val t = ((1f - y) / 2f).coerceIn(0f, 1f)
        val halfW = (1f - (1f - tip) * t) * 0.9f
        val inside = abs(x) < halfW
        val edge = ((halfW - abs(x)) / 0.08f).coerceIn(0f, 1f)
        val a = if (inside) 0.55f * edge * (1f - 0.5f * t) * exp(-t * 0.5f) else 0f
        Color.argb((a * 255).toInt(), 0, 0, 8)
      }
}
