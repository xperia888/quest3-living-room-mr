// 文件位置：app/src/main/java/io/github/xperia888/livingroom/SunActivity.kt
// 作用：太阳的"活动"，按真实比例做得小而细：
//   - 日珥：太阳边缘升起的细丝状发光拱环（高度约为太阳直径的 5%～12%），慢慢长高、
//     轻微扭动，再慢慢消失；同时有 3～5 个；
//   - 爆发日珥：每隔一段时间，有一个日珥加速升高、脱离太阳并散开（日冕物质抛射的开始）；
//   - 耀斑：边缘附近一个小亮点短暂变亮。
// 日珥和耀斑都"钉"在太阳表面的某个点上，跟着太阳自转、也跟着手里转动的太阳一起转；
// 转到边缘时才看得到发亮的日珥（真实情况也是这样）。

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
    private const val PROMS = 5
    private val UP = Vector3(0f, 1f, 0f)
  }

  private val rnd = Random(42)

  /** 日珥贴图：几条细丝组成的拱，颜色是氢α的橙红色。 */
  private fun promTexture(seed: Int): FadeTexture {
    val r = Random(seed)
    val lean = (r.nextFloat() - 0.5f) * 0.6f
    val strands = 3 + r.nextInt(3)
    val offsets = FloatArray(strands) { (r.nextFloat() - 0.5f) * 0.18f }
    val wob = r.nextFloat() * 6f
    return FadeTexture(128) { x, y ->
      // x：-1..1；y：-1（顶）..1（底）
      val h = (1f - y) / 2f // 0 = 底，1 = 顶
      var a = 0f
      for (k in 0 until strands) {
        val w = 0.62f + offsets[k]
        val archX = lean * h * h + 0.04f * sin(h * 11f + wob + k)
        val ex = (x - archX) / w
        val ey = h / (0.78f + offsets[k])
        val d = abs(sqrt(ex * ex + ey * ey) - 1f)
        a += exp(-(d * d) / 0.0025f) * (0.55f + 0.45f * sin(h * 25f + k * 2f + wob).let { it * it })
      }
      val fadeBottom = (h / 0.06f).coerceIn(0f, 1f)
      val alpha = (a * 0.7f * fadeBottom).coerceIn(0f, 1f)
      Color.argb((alpha * 255).toInt(), 255, (95 + 110 * alpha).toInt(), (70 + 60 * alpha).toInt())
    }
  }

  private val flareTex =
      FadeTexture(64) { x, y ->
        val r = sqrt(x * x + y * y)
        if (r >= 1f) 0 else Color.argb(((1f - r).pow(3f) * 255).toInt(), 255, 245, 220)
      }

  private class Prom(val entity: Entity, val tex: FadeTexture) {
    /** 日珥在太阳表面的位置（太阳自身坐标系里的单位向量），会跟着太阳一起转 */
    var local = Vector3(0f, 1f, 0f)
    var age = 0f
    var life = 1f
    var height = 0.08f
    var delay = 0f
    var eruptive = false
    var limbFade = 0f
  }

  private val proms = mutableListOf<Prom>()
  private lateinit var flare: Entity
  private var flareT = -1f
  private var flareLocal = Vector3(1f, 0f, 0f)
  private var nextFlare = 8f
  private var nextEruption = 12f
  private var lastRot = Quaternion()
  private var lastToViewer = Vector3(0f, 0f, -1f)

  private fun entity(uri: String, tex: FadeTexture): Entity {
    activity.registerMeshCreator(uri) { _: Entity ->
      val mat =
          SceneMaterial(tex.create(), AlphaMode.TRANSLUCENT, SceneMaterial.UNLIT_SHADER).apply {
            setSidedness(MaterialSidedness.DOUBLE_SIDED)
          }
      SceneMesh.quad(Vector3(-0.5f, -0.5f, 0f), Vector3(0.5f, 0.5f, 0f), mat)
    }
    return Entity.create(
        listOf(Mesh(Uri.parse(uri), MeshCollision.NoCollision), Transform(Pose(Vector3(0f, -10f, 0f))), Scale(Vector3(0.001f)), Visible(false))
    )
  }

  fun create() {
    for (k in 0 until PROMS) {
      val tex = promTexture(100 + k)
      proms += Prom(entity("mesh://sun/prom/$k", tex), tex).also { restart(it, first = true) }
    }
    flare = entity("mesh://sun/flare", flareTex)
  }

  /** 随机取一个"现在差不多在边缘附近"的表面点（世界方向），换算成太阳自身坐标。 */
  private fun randomSurfacePoint(nearLimb: Boolean): Vector3 {
    val v = lastToViewer
    var a = UP.cross(v)
    a = if (a.length() < 1e-3f) Vector3(1f, 0f, 0f) else a.normalize()
    val b = v.cross(a).normalize()
    val ang = rnd.nextFloat() * 2f * PI.toFloat()
    // 与视线夹角：边缘附近（略偏向背面一点，这样随自转会慢慢转到边缘、升起来）
    val tilt = if (nearLimb) (rnd.nextFloat() - 0.6f) * 0.5f else (rnd.nextFloat() - 0.5f) * 1.6f
    val world = (a * cos(ang) + b * sin(ang)) * cos(tilt) + v * sin(tilt)
    return (lastRot.inverse() * world.normalize()).normalize()
  }

  private fun restart(p: Prom, first: Boolean = false) {
    p.local = randomSurfacePoint(nearLimb = true)
    p.age = 0f
    p.eruptive = false
    p.life = 10f + rnd.nextFloat() * 10f
    p.height = 0.04f + rnd.nextFloat() * 0.06f
    p.delay = if (first) rnd.nextFloat() * 5f else 1f + rnd.nextFloat() * 3f
  }

  /**
   * @param rot 太阳现在的姿态（自转中，或抓在手里被转动时的姿态）；日珥钉在表面上，跟着一起转。
   */
  fun tick(dt: Float, center: Vector3, diameter: Float, rot: Quaternion, head: Pose, visible: Boolean) {
    val toViewer = (head.t - center).let { if (it.length() < 1e-3f) Vector3(0f, 0f, -1f) else it.normalize() }
    lastRot = rot
    lastToViewer = toViewer
    val radius = diameter / 2f

    // 隔一段时间让一个正在显示的日珥变成"爆发日珥"
    if (visible) nextEruption -= dt
    if (nextEruption <= 0f) {
      nextEruption = 18f + rnd.nextFloat() * 14f
      proms.filter { it.delay <= 0f && !it.eruptive && it.limbFade > 0.5f && it.age < it.life * 0.6f }.randomOrNull(rnd)?.let {
        it.eruptive = true
        it.age = 0f
        it.life = 6f
      }
    }

    for (p in proms) {
      if (!visible) {
        p.entity.setComponent(Visible(false))
        p.tex.setFade(0f)
        continue
      }
      if (p.delay > 0f) {
        p.delay -= dt
        p.entity.setComponent(Visible(false))
        p.tex.setFade(0f)
        continue
      }
      p.age += dt
      if (p.age > p.life) {
        restart(p)
        continue
      }
      val u = p.age / p.life
      val h: Float
      val fade: Float
      var lift = 0f
      if (p.eruptive) {
        // 爆发：越升越快，越来越大、越来越淡
        h = diameter * p.height * (1f + 3f * u * u)
        lift = diameter * 0.35f * u * u * u
        fade = (1f - u).pow(1.5f) * (u / 0.1f).coerceAtMost(1f)
      } else {
        h = diameter * p.height * (0.5f + 0.5f * (1f - (1f - u).pow(2f)))
        fade = sin(PI.toFloat() * u).pow(0.8f) * 0.9f
      }
      // 表面上的点跟着太阳转（自转 / 手里转动）
      val dir = (rot * p.local).normalize()
      // 只有转到边缘附近时才看得到亮的日珥（正对着我们时它是暗色细丝，几乎看不见；背面被太阳挡住）
      val facing = dir.dot(toViewer)
      p.limbFade = (1f - ((abs(facing + 0.08f) - 0.22f) / 0.25f).coerceIn(0f, 1f))
      val f = fade * p.limbFade
      if (f < 0.01f) {
        p.entity.setComponent(Visible(false))
        p.tex.setFade(0f)
        continue
      }
      // 面片竖在表面上（向上 = 表面法线），尽量正对眼睛
      var fwd = toViewer * -1f - dir * (-facing)
      fwd = if (fwd.length() < 1e-3f) Vector3(0f, 0f, 1f) else fwd.normalize()
      val w = h * 1.3f
      val pos = center + dir * (radius * 0.975f + h / 2f + lift)
      p.entity.setComponent(Visible(true))
      p.entity.setComponent(Transform(Pose(pos, Quaternion.lookRotation(fwd, dir))))
      p.entity.setComponent(Scale(Vector3(w, h, 1f)))
      p.tex.setFade(f)
    }

    // 耀斑：太阳表面一个小亮点，1 秒内亮起又暗下（钉在表面上，跟着转）
    if (visible) nextFlare -= dt
    if (flareT < 0f && nextFlare <= 0f && visible) {
      flareT = 0f
      nextFlare = 12f + rnd.nextFloat() * 12f
      flareLocal = randomSurfacePoint(nearLimb = false)
      // 保证在朝向我们的半球
      if ((rot * flareLocal).dot(toViewer) < 0.1f) flareLocal = (rot.inverse() * ((rot * flareLocal) * -1f)).normalize()
      flare.setComponent(Visible(true))
    }
    if (flareT >= 0f) {
      flareT += dt
      val d = (rot * flareLocal).normalize()
      val pos = center + d * (radius * 1.01f)
      flare.setComponent(Transform(Pose(pos, Quaternion.lookRotation(toViewer * -1f, UP))))
      flare.setComponent(Scale(Vector3(diameter * 0.07f)))
      val tf = flareT / 1.2f
      val vis = (d.dot(toViewer) / 0.15f).coerceIn(0f, 1f)
      flareTex.setFade(vis * (if (tf < 0.15f) tf / 0.15f else (1f - (tf - 0.15f) / 0.85f).coerceAtLeast(0f)))
      if (flareT > 1.2f || !visible) {
        flareT = -1f
        flareTex.setFade(0f)
        flare.setComponent(Visible(false))
      }
    }
  }
}
