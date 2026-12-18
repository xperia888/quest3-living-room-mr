// 文件位置：app/src/main/java/io/github/xperia888/livingroom/SmallBodies.kt
// 作用：
//   1. AsteroidBelt：火星和木星之间的小行星带——一圈细碎的"碎石尘"（贴图）+ 几十块形状不规则、慢慢翻滚的岩石；
//      里圈转得快、外圈转得慢（开普勒定律）。
//   2. CometTail：彗星的彗发（一团光雾）、蓝色离子尾（又直又长，永远背着太阳）、
//      白黄色尘埃尾（宽一点、向后弯）。离太阳越近，尾巴越长越亮。彗核本身是 SolarSystemController 里一颗能抓的天体。

package io.github.xperia888.livingroom

import android.graphics.Bitmap
import android.graphics.Color
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Pose
import com.meta.spatial.core.Quaternion
import com.meta.spatial.core.Vector3
import com.meta.spatial.toolkit.Scale
import com.meta.spatial.toolkit.Transform
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class AsteroidBelt(private val kit: SceneKit) {
  private class Rock(
      val e: Entity,
      val rFrac: Float,
      var angle: Float,
      val y: Float,
      val size: Vector3,
      val tumbleAxis: Vector3,
      val tumbleSpeed: Float,
  ) {
    var tumble = 0f
  }

  private var created = false
  private lateinit var dust: Entity
  private val rocks = mutableListOf<Rock>()
  private var dustAngle = 0f

  private fun create() {
    created = true
    dust = kit.fadeQuad("belt/dust", dustTexture())
    val rnd = Random(4179)
    val rockBmp = rockTexture()
    repeat(26) { i ->
      val e = kit.sphere("belt/rock$i", rockBmp)
      val s = 0.006f + rnd.nextFloat().pow(2f) * 0.012f
      rocks +=
          Rock(
              e,
              rnd.nextFloat(),
              rnd.nextFloat() * 2f * PI.toFloat(),
              (rnd.nextFloat() - 0.5f) * 0.03f,
              Vector3(s * (0.8f + 0.6f * rnd.nextFloat()), s * (0.5f + 0.4f * rnd.nextFloat()), s * (0.6f + 0.5f * rnd.nextFloat())),
              Vector3(rnd.nextFloat() - 0.5f, rnd.nextFloat() - 0.5f, rnd.nextFloat() - 0.5f).normalize(),
              20f + rnd.nextFloat() * 60f,
          )
    }
  }

  /**
   * inner / outer：小行星带的内外半径（米）；scale：整体缩放（星际穿越时 0→1）；
   * speed：公转速度倍数（拿着星球时会慢慢停下）。
   */
  fun tick(dt: Float, center: Vector3, inner: Float, outer: Float, scale: Float, visible: Boolean, speed: Float) {
    if (!visible && !created) return
    if (!created) create()
    kit.setVisible(dust, visible)
    for (r in rocks) kit.setVisible(r.e, visible)
    if (!visible) return
    val mid = (inner + outer) / 2f
    // 小行星带中间绕太阳一圈约 4.6 年 → 按太阳系的时间比例约 64 秒
    dustAngle += speed * dt * 360f / 64f
    val half = outer / 0.86f
    dust.setComponent(Transform(Pose(center + SceneKit.UP * -0.001f, Quaternion(-90f, 0f, 0f) * Quaternion(0f, 0f, dustAngle))))
    dust.setComponent(Scale(Vector3(half * 2f * scale)))
    for (r in rocks) {
      val rad = inner + (outer - inner) * r.rFrac
      // 开普勒第三定律：角速度 ∝ r^-1.5
      r.angle += speed * dt * 2f * PI.toFloat() / 64f * (mid / rad).pow(1.5f)
      r.tumble = (r.tumble + dt * r.tumbleSpeed) % 360f
      val p = center + Vector3(cos(r.angle) * rad, r.y, -sin(r.angle) * rad) * scale
      r.e.setComponent(Transform(Pose(p, Quaternion.fromAxisAngle(r.tumbleAxis, r.tumble))))
      r.e.setComponent(Scale(r.size * scale))
    }
  }

  /** 透明底上的一圈细小碎石光点（内外半径按太阳系布局在 dustTexture 里用比例表示） */
  private fun dustTexture(): FadeTexture {
    val rnd = Random(77)
    val size = 512
    val pts = Array(3200) {
      val r = 0.62f + (rnd.nextFloat() + rnd.nextFloat() + rnd.nextFloat()) / 3f * 0.24f
      val a = rnd.nextFloat() * 2f * PI.toFloat()
      floatArrayOf(cos(a) * r, sin(a) * r, 0.3f + rnd.nextFloat() * 0.7f)
    }
    val img = FloatArray(size * size)
    for (p in pts) {
      val x = ((p[0] + 1f) / 2f * size).toInt()
      val y = ((p[1] + 1f) / 2f * size).toInt()
      if (x in 1 until size - 1 && y in 1 until size - 1) {
        img[y * size + x] += p[2]
        img[y * size + x + 1] += p[2] * 0.3f
        img[(y + 1) * size + x] += p[2] * 0.3f
      }
    }
    return FadeTexture(size, 1f) { x, y ->
      val ix = ((x + 1f) / 2f * size).toInt().coerceIn(0, size - 1)
      val iy = ((y + 1f) / 2f * size).toInt().coerceIn(0, size - 1)
      val r = sqrt(x * x + y * y)
      // 很淡的一层尘埃光
      val haze = exp(-((r - 0.74f) / 0.07f).let { it * it }) * 0.12f
      val a = min(1f, img[iy * size + ix] * 0.9f + haze)
      Color.argb((a * 255).toInt(), 200, 186, 165)
    }
  }

  private fun rockTexture(): Bitmap {
    val w = 128
    val h = 64
    val n = MoonSurface.ValueNoise(5)
    val px = IntArray(w * h)
    for (y in 0 until h) for (x in 0 until w) {
      val v = 0.32f + 0.3f * n.fbm(x / 9f, y / 9f, 0.5f, 4)
      val c = (v * 255).toInt().coerceIn(0, 255)
      px[y * w + x] = Color.rgb(c, (c * 0.93f).toInt(), (c * 0.85f).toInt())
    }
    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
  }
}

class CometTail(private val kit: SceneKit) {
  private var created = false
  private lateinit var ion: Entity
  private lateinit var dustTail: Entity
  private lateinit var coma: Entity
  private lateinit var ionTex: FadeTexture
  private lateinit var dustTex: FadeTexture
  private lateinit var comaTex: FadeTexture

  private fun create() {
    created = true
    ionTex = tailTexture(Color.rgb(140, 190, 255), 0.10f, 1.3f)
    dustTex = tailTexture(Color.rgb(255, 240, 205), 0.30f, 2.0f)
    comaTex =
        FadeTexture(128, 1f) { x, y ->
          val r = sqrt(x * x + y * y)
          val a = (exp(-r * r * 9f) * 0.9f + exp(-r * r * 2.5f) * 0.25f).coerceIn(0f, 1f)
          Color.argb((a * 255).toInt(), 225, 240, 255)
        }
    ion = kit.fadeQuad("comet/ion", ionTex, bottomAnchored = true)
    dustTail = kit.fadeQuad("comet/dust", dustTex, bottomAnchored = true)
    coma = kit.fadeQuad("comet/coma", comaTex)
  }

  /**
   * nucleus：彗核位置；sun：太阳位置；vel：彗核的运动方向；d：彗核直径；
   * activity：0..1，离太阳越近越大；scale：整体缩放。
   */
  fun tick(nucleus: Vector3, sun: Vector3, vel: Vector3, d: Float, activity: Float, scale: Float, head: Pose, visible: Boolean) {
    if (!visible && !created) return
    if (!created) create()
    kit.setVisible(ion, visible && activity > 0.02f)
    kit.setVisible(dustTail, visible && activity > 0.02f)
    kit.setVisible(coma, visible)
    if (!visible) return
    val anti = (nucleus - sun).let { if (it.length() < 1e-4f) SceneKit.UP else it.normalize() }
    val back = if (vel.length() < 1e-5f) anti else vel.normalize() * -1f
    // 离子尾：正背着太阳
    val ionLen = (0.06f + 0.42f * activity) * scale
    ion.setComponent(Transform(Pose(nucleus, kit.alongAxis(nucleus, anti, head))))
    ion.setComponent(Scale(Vector3(ionLen * 0.16f, ionLen, 1f)))
    // 尘埃尾：在背太阳和"身后"之间，向后弯
    val dustDir = (anti * 0.65f + back * 0.35f).normalize()
    val dustLen = (0.04f + 0.26f * activity) * scale
    dustTail.setComponent(Transform(Pose(nucleus, kit.alongAxis(nucleus, dustDir, head))))
    dustTail.setComponent(Scale(Vector3(dustLen * 0.45f, dustLen, 1f)))
    val comaD = (d * 3f + 0.05f * activity) * scale
    coma.setComponent(Transform(Pose(nucleus, kit.billboard(nucleus, head))))
    coma.setComponent(Scale(Vector3(comaD)))
    ionTex.setFade(0.35f + 0.65f * activity)
    dustTex.setFade(0.3f + 0.7f * activity)
  }

  /** 尾巴贴图：底边是彗核（亮），往上逐渐变淡、变宽 */
  private fun tailTexture(color: Int, width: Float, falloff: Float): FadeTexture =
      FadeTexture(128, 1f) { x, y ->
        // 贴图第 0 行在平面顶端：y = -1 是尾巴末端，y = +1 是彗核
        val t = ((1f - y) / 2f).coerceIn(0f, 1f)
        val w = width * (0.35f + 0.65f * t) * 2.2f
        val across = exp(-(x / w).let { it * it } * 2f)
        val along = (1f - t).pow(falloff) * min(1f, (1f - t) * 1f + 0.2f)
        val streak = 0.85f + 0.15f * sin(x * 40f + t * 6f)
        val a = (across * along * streak).coerceIn(0f, 1f)
        Color.argb((a * 255).toInt(), Color.red(color), Color.green(color), Color.blue(color))
      }
}
