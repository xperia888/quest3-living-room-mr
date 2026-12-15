// 文件位置：app/src/main/java/io/github/xperia888/livingroom/Explosion.kt
// 作用：抓起星球时的"恒星爆炸"特效（颜色和星球一致）：
//   1. 中心一道白热闪光，迅速膨胀后熄灭；
//   2. 一圈球壳状的冲击波向四周扩散（像超新星遗迹的亮边）；
//   3. 星球中部一道水平的冲击波环横向散开；
//   4. 几十颗碎片火花向四面八方飞出，边飞边变暗变小。
// 透明度用可更新的贴图来做（每帧把像素的不透明度按比例缩小再上传）。

package io.github.xperia888.livingroom

import android.graphics.Color
import android.net.Uri
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Pose
import com.meta.spatial.core.Quaternion
import com.meta.spatial.core.Vector3
import com.meta.spatial.runtime.AlphaMode
import com.meta.spatial.runtime.MaterialSidedness
import com.meta.spatial.runtime.SamplerConfig
import com.meta.spatial.runtime.SceneMaterial
import com.meta.spatial.runtime.SceneMesh
import com.meta.spatial.runtime.SceneTexture
import com.meta.spatial.toolkit.AppSystemActivity
import com.meta.spatial.toolkit.Mesh
import com.meta.spatial.toolkit.MeshCollision
import com.meta.spatial.toolkit.Scale
import com.meta.spatial.toolkit.Transform
import com.meta.spatial.toolkit.Visible
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

/** 一张可以整体调节透明度的贴图（透明度通过重新上传像素实现）。 */
class FadeTexture private constructor(private val w: Int, private val h: Int, argb: IntArray, private val initialFade: Float) {
  /** 用函数生成正方形贴图：pixel(x, y)，x/y 范围 -1..1，返回 ARGB 颜色 */
  constructor(
      size: Int,
      initialFade: Float = 0f,
      pixel: (Float, Float) -> Int,
  ) : this(
      size,
      size,
      IntArray(size * size) { i ->
        val x = (i % size + 0.5f) / size * 2f - 1f
        val y = (i / size + 0.5f) / size * 2f - 1f
        // 边缘 10% 内强制淡出到完全透明，保证看不到方形边框
        val edge = (minOf(1f - kotlin.math.abs(x), 1f - kotlin.math.abs(y)) / 0.1f).coerceIn(0f, 1f)
        val c = pixel(x, y)
        val a = ((c ushr 24) * edge * edge).toInt()
        (c and 0x00FFFFFF) or (a shl 24)
      },
      initialFade,
  )

  companion object {
    /** 用现成的 Bitmap 做一张固定（不透明度 100%）的贴图 */
    fun fromBitmap(bmp: android.graphics.Bitmap): FadeTexture {
      val px = IntArray(bmp.width * bmp.height)
      bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
      return FadeTexture(bmp.width, bmp.height, px, 1f)
    }
  }

  /** 预先算好的像素，按 GPU 的字节顺序（小端 int = ABGR） */
  private val base = IntArray(w * h) { i ->
    val c = argb[i]
    (c and 0xFF00FF00.toInt()) or ((c shr 16) and 0xFF) or ((c and 0xFF) shl 16)
  }
  private val buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.LITTLE_ENDIAN)
  private var current = -1
  var texture: SceneTexture? = null
    private set

  fun create(): SceneTexture {
    texture?.let { return it }
    val t = SceneTexture(w, h, 1, SamplerConfig(), null)
    texture = t
    setFade(initialFade)
    return t
  }

  /** f = 0..1，0 = 完全透明。 */
  fun setFade(f: Float) {
    val tex = texture ?: return
    val k = (f.coerceIn(0f, 1f) * 255f).toInt()
    if (k == current) return
    current = k
    val ints = buf.asIntBuffer()
    val row = IntArray(w)
    for (y in 0 until h) {
      val o = y * w
      for (x in 0 until w) {
        val c = base[o + x]
        // 四个通道一起乘以 k/255（兼容预乘和非预乘两种混合方式）
        val rb = (((c and 0xFF00FF) * k) ushr 8) and 0xFF00FF
        val ag = (((c ushr 8) and 0xFF00FF) * k) and 0xFF00FF00.toInt()
        row[x] = rb or ag
      }
      ints.position(o)
      ints.put(row)
    }
    buf.rewind()
    tex.update(buf, w, h, w * 4)
  }
}

class Explosion(private val activity: AppSystemActivity, private val id: String, color: Int) {
  companion object {
    /** 整个特效 0.9 秒内结束：一闪而过，不在抓取之后停留 */
    private const val DURATION = 0.9f
    private const val SPARKS = 28
    private val UP = Vector3(0f, 1f, 0f)
  }

  private val cr = Color.red(color)
  private val cg = Color.green(color)
  private val cb = Color.blue(color)

  /** 白色和星球颜色按 w（0..1，1 = 全白）混合 */
  private fun tint(a: Float, w: Float): Int {
    val al = (a.coerceIn(0f, 1f) * 255).toInt()
    return Color.argb(al, (cr + (255 - cr) * w).toInt(), (cg + (255 - cg) * w).toInt(), (cb + (255 - cb) * w).toInt())
  }

  private val flashTex =
      FadeTexture(128) { x, y ->
        val r = sqrt(x * x + y * y)
        if (r >= 1f) 0 else tint((1f - r).pow(1.6f), (1f - r * 1.6f).coerceIn(0f, 1f))
      }
  private val shellTex =
      FadeTexture(256) { x, y ->
        val r = sqrt(x * x + y * y)
        if (r >= 1f) 0
        else {
          val rim = exp(-((r - 0.88f) / 0.06f).let { it * it })
          val fill = ((r - 0.3f) / 0.6f).coerceIn(0f, 1f).pow(2f) * 0.35f
          tint(rim + fill, rim * 0.6f)
        }
      }
  private val ringTex =
      FadeTexture(256) { x, y ->
        val r = sqrt(x * x + y * y)
        if (r >= 1f) 0
        else {
          val band = exp(-((r - 0.9f) / 0.045f).let { it * it })
          val trail = if (r < 0.9f) ((r - 0.45f) / 0.45f).coerceIn(0f, 1f).pow(2f) * 0.45f else 0f
          tint(band + trail, band * 0.55f)
        }
      }
  private val sparkTex =
      FadeTexture(64) { x, y ->
        val r = sqrt(x * x + y * y)
        if (r >= 1f) 0 else tint((1f - r).pow(2.2f), (1f - r * 2f).coerceIn(0f, 1f))
      }

  private var flash: Entity? = null
  private var shell: Entity? = null
  private var ring: Entity? = null
  private val sparks = mutableListOf<Entity>()
  private val sparkDir = Array(SPARKS) { Vector3(0f) }
  private val sparkSpeed = FloatArray(SPARKS)
  private var t = -1f
  private var origin = Vector3(0f)
  private var size = 0.1f
  private var created = false

  private fun quad(name: String, tex: FadeTexture): Entity {
    val uri = "mesh://fx/$id/$name"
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

  private fun ensureCreated() {
    if (created) return
    created = true
    flash = quad("flash", flashTex)
    shell = quad("shell", shellTex)
    ring = quad("ring", ringTex)
    // 所有火花共用一张贴图（同一个网格地址只注册一次）
    val uri = "mesh://fx/$id/spark"
    activity.registerMeshCreator(uri) { _: Entity ->
      val mat =
          SceneMaterial(sparkTex.create(), AlphaMode.TRANSLUCENT, SceneMaterial.UNLIT_SHADER).apply {
            setSidedness(MaterialSidedness.DOUBLE_SIDED)
          }
      SceneMesh.quad(Vector3(-0.5f, -0.5f, 0f), Vector3(0.5f, 0.5f, 0f), mat)
    }
    repeat(SPARKS) {
      sparks +=
          Entity.create(
              listOf(Mesh(Uri.parse(uri), MeshCollision.NoCollision), Transform(Pose(Vector3(0f, -10f, 0f))), Scale(Vector3(0.001f)), Visible(false))
          )
    }
  }

  /** 在 pos 处引爆，diameter = 放大后星球的直径。 */
  fun trigger(pos: Vector3, diameter: Float) {
    ensureCreated()
    t = 0f
    origin = pos
    size = diameter
    val rnd = Random(System.nanoTime())
    for (i in 0 until SPARKS) {
      // 球面上均匀分布的随机方向，略偏向水平面
      var d: Vector3
      do {
        d = Vector3(rnd.nextFloat() * 2 - 1, (rnd.nextFloat() * 2 - 1) * 0.7f, rnd.nextFloat() * 2 - 1)
      } while (d.length() < 0.1f || d.length() > 1f)
      sparkDir[i] = d.normalize()
      sparkSpeed[i] = 0.25f + rnd.nextFloat() * 0.45f
    }
    setAllVisible(true)
  }

  val active: Boolean
    get() = t >= 0f

  /** 每帧调用。follow = 星球当前位置（爆炸中心跟着星球走一点点）。 */
  fun tick(dt: Float, follow: Vector3, head: Pose) {
    if (t < 0f) return
    t += dt
    if (t > DURATION) {
      t = -1f
      setAllVisible(false)
      flashTex.setFade(0f)
      shellTex.setFade(0f)
      ringTex.setFade(0f)
      sparkTex.setFade(0f)
      return
    }
    origin = origin.lerp(follow, min(1f, dt * 6f))
    val face = Quaternion.lookRotation(origin - head.t, UP)

    // 1. 闪光：0.1 秒内膨胀到 3 倍，0.35 秒熄灭
    val tf = t / 0.35f
    flash?.let {
      it.setComponent(Transform(Pose(origin, face)))
      it.setComponent(Scale(Vector3(size * (1.2f + 2.4f * easeOut(min(1f, t / 0.1f))))))
    }
    flashTex.setFade(if (tf < 1f) (1f - tf).pow(1.5f) else 0f)

    // 2. 球壳：0.8 秒扩散到 7 倍，逐渐变淡
    val ts = min(1f, t / 0.8f)
    shell?.let {
      it.setComponent(Transform(Pose(origin, face)))
      it.setComponent(Scale(Vector3(size * (1f + 6f * easeOut(ts)))))
    }
    shellTex.setFade((1f - ts).pow(1.8f))

    // 3. 水平冲击波环：从星球中部横向散开
    val tr = min(1f, t / 0.7f)
    ring?.let {
      it.setComponent(Transform(Pose(origin, Quaternion(-90f, 0f, 0f))))
      it.setComponent(Scale(Vector3(size * (0.9f + 5f * easeOut(tr)))))
    }
    ringTex.setFade((1f - tr).pow(1.6f))

    // 4. 火花：向外飞，越飞越慢、越来越小
    val tp = min(1f, t / DURATION)
    val dist = easeOut(tp)
    for (i in sparks.indices) {
      val p = origin + sparkDir[i] * (size * 0.5f + sparkSpeed[i] * dist)
      sparks[i].setComponent(Transform(Pose(p, Quaternion.lookRotation(p - head.t, UP))))
      sparks[i].setComponent(Scale(Vector3(max(0.004f, size * 0.22f * (1f - tp * 0.7f)))))
    }
    sparkTex.setFade((1f - tp).pow(1.2f))
  }

  private fun setAllVisible(v: Boolean) {
    flash?.setComponent(Visible(v))
    shell?.setComponent(Visible(v))
    ring?.setComponent(Visible(v))
    for (s in sparks) s.setComponent(Visible(v))
  }

  private fun easeOut(x: Float) = 1f - (1f - x).pow(3)

}
