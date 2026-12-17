// 文件位置：app/src/main/java/io/github/xperia888/livingroom/WarpEffect.kt
// 作用：切换星系时的"星际穿越"效果（约 3 秒）：
//   1. 当前星系缩小消失，四周的星光开始向你飞来；
//   2. 星光越来越快，被拉成一条条蓝白色的光线，从身边呼啸而过（像穿过时空隧道）；
//   3. 眼前一道闪光，光线散去，新的星系从中心长出来。
// 光线是真正的 3D 位置：一圈圈分布在你视线周围的"隧道"里，朝你飞过来再从身后消失。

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

class WarpEffect(private val activity: AppSystemActivity) {
  companion object {
    const val DURATION = 3.0f
    /** 在这个时刻换星系（旧星系刚好缩没了） */
    const val SWITCH_AT = 0.6f
    /** 从这个时刻开始新星系长出来 */
    const val APPEAR_AT = 2.4f
    private const val STREAKS = 90
    private const val TUNNEL_LEN = 10f
    private val UP = Vector3(0f, 1f, 0f)
  }

  private val rnd = Random(7)
  private val streaks = mutableListOf<Entity>()
  private val ang = FloatArray(STREAKS)
  private val rad = FloatArray(STREAKS)
  private val phase = FloatArray(STREAKS)
  private val bright = FloatArray(STREAKS)
  private lateinit var flash: Entity

  /** 光线：中间亮、两头尖，蓝白色 */
  private val streakTex =
      FadeTexture(64, 1f) { x, y ->
        val across = exp(-(x * x) / 0.05f)
        val along = (1f - abs(y)).coerceIn(0f, 1f).pow(0.7f)
        val a = across * along
        Color.argb((a * 255).toInt(), (200 + 55 * a).toInt(), (225 + 30 * a).toInt(), 255)
      }

  private val flashTex =
      FadeTexture(128, 0f) { x, y ->
        val r = sqrt(x * x + y * y)
        if (r >= 0.9f) 0 else Color.argb(((1f - r / 0.9f).pow(2f) * 255).toInt(), 225, 240, 255)
      }

  private var origin = Vector3(0f)
  private var fwd = Vector3(0f, 0f, -1f)
  private var right = Vector3(1f, 0f, 0f)
  private var up = UP
  private var travel = 0f
  var t = -1f
    private set

  val active: Boolean
    get() = t >= 0f

  fun create() {
    activity.registerMeshCreator("mesh://warp/streak") { _: Entity ->
      val mat =
          SceneMaterial(streakTex.create(), AlphaMode.TRANSLUCENT, SceneMaterial.UNLIT_SHADER).apply {
            setSidedness(MaterialSidedness.DOUBLE_SIDED)
          }
      SceneMesh.quad(Vector3(-0.5f, -0.5f, 0f), Vector3(0.5f, 0.5f, 0f), mat)
    }
    activity.registerMeshCreator("mesh://warp/flash") { _: Entity ->
      val mat =
          SceneMaterial(flashTex.create(), AlphaMode.TRANSLUCENT, SceneMaterial.UNLIT_SHADER).apply {
            setSidedness(MaterialSidedness.DOUBLE_SIDED)
          }
      SceneMesh.quad(Vector3(-0.5f, -0.5f, 0f), Vector3(0.5f, 0.5f, 0f), mat)
    }
    for (i in 0 until STREAKS) {
      streaks +=
          Entity.create(
              listOf(
                  Mesh(Uri.parse("mesh://warp/streak"), MeshCollision.NoCollision),
                  Transform(Pose(Vector3(0f, -10f, 0f))),
                  Scale(Vector3(0.001f)),
                  Visible(false),
              )
          )
      ang[i] = rnd.nextFloat() * 2f * PI.toFloat()
      rad[i] = 0.35f + rnd.nextFloat().pow(0.7f) * 1.6f
      phase[i] = rnd.nextFloat() * TUNNEL_LEN
      bright[i] = 0.5f + 0.5f * rnd.nextFloat()
    }
    flash =
        Entity.create(
            listOf(
                Mesh(Uri.parse("mesh://warp/flash"), MeshCollision.NoCollision),
                Transform(Pose(Vector3(0f, -10f, 0f))),
                Scale(Vector3(0.001f)),
                Visible(false),
            )
        )
  }

  /** 从当前视线方向开始穿越 */
  fun start(head: Pose, forward: Vector3) {
    origin = head.t
    fwd = forward.normalize()
    right = UP.cross(fwd).let { if (it.length() < 1e-3f) Vector3(1f, 0f, 0f) else it.normalize() }
    up = fwd.cross(right).normalize()
    travel = 0f
    t = 0f
  }

  /** 新星系的大小比例（0 = 看不见，1 = 正常），给控制器用 */
  fun appear(): Float {
    if (t < 0f) return 1f
    return when {
      t < SWITCH_AT -> 1f - smooth(t / SWITCH_AT)
      t < APPEAR_AT -> 0f
      else -> backOut(((t - APPEAR_AT) / (DURATION - APPEAR_AT)).coerceIn(0f, 1f))
    }
  }

  fun tick(dt: Float, head: Pose) {
    if (t < 0f) return
    t += dt
    if (t >= DURATION) {
      t = -1f
      streaks.forEach { it.setComponent(Visible(false)) }
      flash.setComponent(Visible(false))
      flashTex.setFade(0f)
      return
    }
    // 跟着头的位置走（转头时隧道方向不变，像真的在往前冲）
    origin = origin.lerp(head.t, 1f - exp(-6f * dt))
    // 速度：慢慢加速到每秒 30 米，最后减速
    val speed =
        when {
          t < SWITCH_AT -> 2f + 18f * smooth(t / SWITCH_AT)
          t < APPEAR_AT - 0.3f -> 20f + 15f * smooth(((t - SWITCH_AT) / 0.6f).coerceAtMost(1f))
          else -> 35f * (1f - smooth(((t - (APPEAR_AT - 0.3f)) / (DURATION - APPEAR_AT + 0.3f)).coerceIn(0f, 1f)))
        }
    travel += speed * dt
    val fadeIn = (t / 0.4f).coerceIn(0f, 1f)
    val fadeOut = ((DURATION - t) / 0.5f).coerceIn(0f, 1f)
    streakTex.setFade(fadeIn * fadeOut)
    val len = (0.05f + speed * 0.045f).coerceAtMost(1.6f)
    for (i in 0 until STREAKS) {
      // 隧道里的位置：前方 9 米 → 身后 1 米，循环
      var d = (phase[i] - travel) % TUNNEL_LEN
      if (d < 0f) d += TUNNEL_LEN
      d -= 1f
      val e = streaks[i]
      if (d < 0.2f) {
        e.setComponent(Visible(false))
        continue
      }
      val radial = right * cos(ang[i]) + up * sin(ang[i])
      val pos = origin + fwd * d + radial * rad[i]
      e.setComponent(Visible(true))
      // 光线长轴沿着隧道方向，面朝隧道中心（也就是朝着你）
      e.setComponent(Transform(Pose(pos, Quaternion.lookRotation(radial * -1f, fwd))))
      e.setComponent(Scale(Vector3(0.018f * bright[i] + 0.006f, len * bright[i], 1f)))
    }
    // 闪光：新星系出现前一瞬间
    val ft = (t - (APPEAR_AT - 0.25f)) / 0.5f
    if (ft in 0f..1f) {
      flash.setComponent(Visible(true))
      val p = head.t + fwd * 1.2f
      flash.setComponent(Transform(Pose(p, Quaternion.lookRotation(fwd, UP))))
      flash.setComponent(Scale(Vector3(3.5f)))
      flashTex.setFade(sin(PI.toFloat() * ft))
    } else {
      flash.setComponent(Visible(false))
      flashTex.setFade(0f)
    }
  }

  private fun smooth(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return c * c * (3 - 2 * c)
  }

  private fun backOut(x: Float): Float {
    val s = 1.70158f
    val u = x - 1f
    return 1f + (s + 1f) * u * u * u + s * u * u
  }
}
