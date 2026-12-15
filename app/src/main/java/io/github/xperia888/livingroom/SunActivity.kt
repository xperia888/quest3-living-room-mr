// 文件位置：app/src/main/java/io/github/xperia888/livingroom/SunActivity.kt
// 作用：太阳的"活动"：
//   - 日珥：太阳边缘升起的发光等离子体拱环，慢慢长高、扭动，再慢慢消失（同时有 3～4 个）；
//   - 耀斑 + 日冕物质抛射：每隔十几秒，边缘某处突然一亮，一团炽热物质向外喷出、逐渐散开。
// 日珥和喷发都放在太阳的"轮廓边缘"上（正对眼睛的那一圈），所以从哪个角度看都能看到。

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
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class SunActivity(private val activity: AppSystemActivity) {
  companion object {
    private const val PROMS = 4
    private const val EJECTA = 16
    private val UP = Vector3(0f, 1f, 0f)
  }

  private val rnd = Random(42)

  /** 日珥贴图：底边中间是"脚"，向上拱起的一道发光拱环，带一点丝状纹理。 */
  private fun promTexture(seed: Int): FadeTexture {
    val r = Random(seed)
    val lean = (r.nextFloat() - 0.5f) * 0.5f
    val width = 0.5f + r.nextFloat() * 0.35f
    val wob = r.nextFloat() * 6f
    return FadeTexture(128) { x, y ->
      // x：-1..1，y：-1（顶部）..1（底部）；拱环底部在 y = 1
      val h = (1f - y) / 2f // 0 = 底，1 = 顶
      val archX = lean * h + 0.05f * sin(h * 9f + wob)
      // 半椭圆拱：到拱线的距离
      val ex = (x - archX) / width
      val ey = h / 0.85f
      val d = abs(sqrt(ex * ex + ey * ey) - 1f)
      val strand = 0.75f + 0.25f * sin((x * 23f + h * 17f + wob))
      val core = exp(-(d * d) / 0.012f) * strand
      val glow = exp(-(d * d) / 0.08f) * 0.35f
      val fadeBottom = (h / 0.08f).coerceIn(0f, 1f)
      val a = ((core + glow) * fadeBottom * (if (ey <= 1.05f) 1f else 0f)).coerceIn(0f, 1f)
      Color.argb((a * 255).toInt(), 255, (110 + 100 * core).toInt().coerceAtMost(255), (40 + 60 * core).toInt().coerceAtMost(255))
    }
  }

  private val flareTex =
      FadeTexture(128) { x, y ->
        val r = sqrt(x * x + y * y)
        if (r >= 1f) 0 else Color.argb(((1f - r).pow(2f) * 255).toInt(), 255, (230 - 80 * r).toInt(), (180 - 150 * r).toInt().coerceAtLeast(0))
      }
  private val blobTex =
      FadeTexture(64) { x, y ->
        val r = sqrt(x * x + y * y)
        if (r >= 1f) 0 else Color.argb(((1f - r).pow(1.8f) * 230).toInt(), 255, (170 - 60 * r).toInt(), 60)
      }

  private class Prom(val entity: Entity, val tex: FadeTexture) {
    var angle = 0f
    var age = 0f
    var life = 1f
    var height = 0.3f
    var delay = 0f
  }

  private val proms = mutableListOf<Prom>()
  private lateinit var flare: Entity
  private val ejecta = mutableListOf<Entity>()
  private val ejDir = FloatArray(EJECTA)
  private val ejSpeed = FloatArray(EJECTA)
  private var flareT = -1f
  private var flareAngle = 0f
  private var nextFlare = 6f

  private fun entity(uri: String, tex: FadeTexture): Entity {
    activity.registerMeshCreator(uri) { _: Entity ->
      val mat =
          SceneMaterial(tex.create(), AlphaMode.TRANSLUCENT, SceneMaterial.UNLIT_SHADER).apply {
            setSidedness(MaterialSidedness.DOUBLE_SIDED)
          }
      SceneMesh.quad(Vector3(-0.5f, -0.5f, 0f), Vector3(0.5f, 0.5f, 0f), mat)
    }
    return Entity.create(listOf(Mesh(Uri.parse(uri), MeshCollision.NoCollision), Transform(Pose(Vector3(0f, -10f, 0f))), Scale(Vector3(0.001f))))
  }

  fun create() {
    for (k in 0 until PROMS) {
      val tex = promTexture(100 + k)
      val e = entity("mesh://sun/prom/$k", tex)
      proms += Prom(e, tex).also { restart(it, first = true) }
    }
    flare = entity("mesh://sun/flare", flareTex)
    val uri = "mesh://sun/blob"
    activity.registerMeshCreator(uri) { _: Entity ->
      val mat =
          SceneMaterial(blobTex.create(), AlphaMode.TRANSLUCENT, SceneMaterial.UNLIT_SHADER).apply {
            setSidedness(MaterialSidedness.DOUBLE_SIDED)
          }
      SceneMesh.quad(Vector3(-0.5f, -0.5f, 0f), Vector3(0.5f, 0.5f, 0f), mat)
    }
    repeat(EJECTA) {
      ejecta += Entity.create(listOf(Mesh(Uri.parse(uri), MeshCollision.NoCollision), Transform(Pose(Vector3(0f, -10f, 0f))), Scale(Vector3(0.001f)), Visible(false)))
    }
  }

  private fun restart(p: Prom, first: Boolean = false) {
    p.angle = rnd.nextFloat() * 2f * PI.toFloat()
    p.age = 0f
    p.life = 5f + rnd.nextFloat() * 5f
    p.height = 0.25f + rnd.nextFloat() * 0.25f
    p.delay = if (first) rnd.nextFloat() * 4f else rnd.nextFloat() * 2f
  }

  /**
   * @param center 太阳中心
   * @param diameter 太阳当前直径
   * @param visible 太阳是否显示
   */
  fun tick(dt: Float, center: Vector3, diameter: Float, head: Pose, visible: Boolean) {
    val toSun = (center - head.t).let { if (it.length() < 1e-3f) Vector3(0f, 0f, 1f) else it.normalize() }
    var right = UP.cross(toSun)
    right = if (right.length() < 1e-3f) Vector3(1f, 0f, 0f) else right.normalize()
    val up = toSun.cross(right).normalize()
    val radius = diameter / 2f

    // 日珥
    for (p in proms) {
      if (!visible) {
        p.entity.setComponent(Visible(false))
        p.tex.setFade(0f)
        continue
      }
      if (p.delay > 0f) {
        p.delay -= dt
        p.tex.setFade(0f)
        continue
      }
      p.age += dt
      if (p.age > p.life) {
        restart(p)
        continue
      }
      val u = p.age / p.life
      // 慢慢长高，中间最亮，最后消散
      val grow = 0.4f + 0.6f * (1f - (1f - u).pow(2f))
      val fade = sin(PI.toFloat() * u).pow(0.7f)
      val ang = p.angle + 0.03f * sin(p.age * 0.8f)
      val dir = right * cos(ang) + up * sin(ang)
      val h = diameter * p.height * grow
      val w = h * 1.1f
      // 拱环底边贴着太阳边缘（稍微往里一点，看起来是从表面长出来的）
      val pos = center + dir * (radius * 0.96f + h / 2f) - toSun * (radius * 0.05f)
      p.entity.setComponent(Visible(true))
      p.entity.setComponent(Transform(Pose(pos, Quaternion.lookRotation(toSun, dir))))
      p.entity.setComponent(Scale(Vector3(w, h, 1f)))
      p.tex.setFade(fade)
    }

    // 耀斑 + 日冕物质抛射
    if (visible) nextFlare -= dt
    if (flareT < 0f && nextFlare <= 0f && visible) {
      flareT = 0f
      nextFlare = 10f + rnd.nextFloat() * 10f
      flareAngle = rnd.nextFloat() * 2f * PI.toFloat()
      for (i in 0 until EJECTA) {
        ejDir[i] = (rnd.nextFloat() - 0.5f) * 0.9f
        ejSpeed[i] = 0.5f + rnd.nextFloat() * 0.8f
        ejecta[i].setComponent(Visible(true))
      }
      flare.setComponent(Visible(true))
    }
    if (flareT >= 0f) {
      flareT += dt
      val dirBase = right * cos(flareAngle) + up * sin(flareAngle)
      val limb = center + dirBase * radius * 0.95f - toSun * (radius * 0.1f)
      val tf = flareT / 0.8f
      flare.setComponent(Transform(Pose(limb, Quaternion.lookRotation(toSun, UP))))
      flare.setComponent(Scale(Vector3(diameter * (0.25f + 0.5f * (1f - exp(-flareT * 6f))))))
      flareTex.setFade(if (tf < 1f) (1f - tf).pow(1.5f) else 0f)

      val te = flareT / 3f
      for (i in 0 until EJECTA) {
        val a = flareAngle + ejDir[i] * (0.6f + te)
        val d = right * cos(a) + up * sin(a)
        val dist = radius + diameter * ejSpeed[i] * (1f - (1f - te.coerceAtMost(1f)).pow(2f)) * 1.2f
        val p = center + d * dist - toSun * (radius * 0.1f)
        ejecta[i].setComponent(Transform(Pose(p, Quaternion.lookRotation(toSun, UP))))
        ejecta[i].setComponent(Scale(Vector3(diameter * (0.08f + 0.18f * te))))
      }
      blobTex.setFade(if (te < 1f) (1f - te).pow(1.3f) else 0f)
      if (flareT > 3f) {
        flareT = -1f
        flare.setComponent(Visible(false))
        for (e in ejecta) e.setComponent(Visible(false))
      }
    }
  }
}
