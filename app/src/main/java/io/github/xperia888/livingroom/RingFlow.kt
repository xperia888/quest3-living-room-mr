// 文件位置：app/src/main/java/io/github/xperia888/livingroom/RingFlow.kt
// 作用：让土星环看起来像真的——不是"一片"贴图，而是由成千上万条细环组成、半透明、
// 被土星挡住阳光、绕土星转动的冰块带：
//   - 细环纹：直接用真实照片的径向剖面（2048 个采样）按每个像素的半径精确取色，
//     贴图 1024×1024，所以 A 环、B 环、C 环、卡西尼缝和里面的细环都清楚；
//   - 半透明：保留照片里的透明度，C 环和卡西尼缝能透过去看到后面；
//   - 土星的影子：环在土星背着太阳的那一侧，有一块被土星挡住阳光的暗影（随光照方向变化）；
//   - 背光面：从环没被太阳照到的那一面看时，环整体变暗，厚的 B 环最暗，薄的 C 环和卡西尼缝透光、相对更亮；
//   - 公转：每一圈按开普勒定律连续转动（角速度 ∝ 半径^-1.5，内圈快外圈慢），
//     很细的径向明暗纹理随之流过；
//   - B 环"辐条"：随土星磁场转动的淡淡径向暗纹，慢慢出现、消失。
// 做法同 FlowTexture：后台线程算像素，主线程上传；拿在手里时刷新更快。

package io.github.xperia888.livingroom

import android.graphics.Bitmap
import android.util.Log
import com.meta.spatial.core.Vector3
import com.meta.spatial.runtime.SamplerConfig
import com.meta.spatial.runtime.SceneTexture
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

class RingFlow(base: Bitmap, profile: IntArray?) {
  companion object {
    private const val TAG = "LivingRoomSolar"
    private const val SIZE = 1024
    private const val FPS_IDLE = 4f
    private const val FPS_FOCUS = 12f
    private const val NT = 1024 // 团块纹理：圆周方向格数
    private const val NR = 320 // 团块纹理：半径方向格数（越多，细环越细）
    private const val SPOKE_BINS = 1024

    /** 内边缘每秒转过的角度（弧度）：约 30 秒一圈 */
    private const val OMEGA_INNER = (2 * PI / 30.0).toFloat()

    private val executor =
        Executors.newSingleThreadExecutor { r ->
          Thread(r, "ring-flow").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
          }
        }
  }

  private val n = SIZE * SIZE
  /** 基础颜色（ABGR），环外为 0 */
  private val src = IntArray(n)
  private val theta = FloatArray(n)
  private val omega = FloatArray(n)
  private val rIdx = IntArray(n)
  /** 像素在环平面上的位置（以土星半径为单位） */
  private val px = FloatArray(n)
  private val py = FloatArray(n)
  private val inRing = BooleanArray(n)
  private val inB = BooleanArray(n)
  private val clumps = IntArray(NT * NR)
  private val spoke = IntArray(SPOKE_BINS)

  // 光照（环自身坐标系，z = 环平面法线），主线程写、后台线程读
  @Volatile private var sunX = 0.3f
  @Volatile private var sunY = 0.3f
  @Volatile private var sunZ = 0.9f
  @Volatile private var viewZ = 1f

  private val buffers = arrayOf(newBuffer(), newBuffer())
  private var next = 0
  private val ready = AtomicReference<ByteBuffer?>(null)
  private val busy = AtomicBoolean(false)
  private var time = 0f
  private var sinceLast = 0f
  var texture: SceneTexture? = null
    private set

  init {
    val half = SIZE / 2f
    val basePx: IntArray? =
        if (profile == null) {
          val scaled = Bitmap.createScaledBitmap(base, SIZE, SIZE, true)
          IntArray(n).also { scaled.getPixels(it, 0, SIZE, 0, 0, SIZE, SIZE) }
        } else null
    val pw = profile?.size ?: 0
    val span = Textures.RING_OUTER - Textures.RING_INNER
    // 一个像素在半径方向覆盖多少个剖面采样（用来求平均，避免细环闪烁）
    val foot = if (pw > 0) (Textures.RING_OUTER / half / span * pw).toInt().coerceAtLeast(1) else 1
    for (y in 0 until SIZE) for (x in 0 until SIZE) {
      val i = y * SIZE + x
      val dx = (x + 0.5f - half) / half
      val dy = (y + 0.5f - half) / half
      val r = sqrt(dx * dx + dy * dy) * Textures.RING_OUTER // 以土星半径为单位
      // 贴图第 0 行在面片上方（+y），所以 y 轴取反
      px[i] = dx * Textures.RING_OUTER
      py[i] = -dy * Textures.RING_OUTER
      theta[i] = atan2(dy, dx)
      val ring = r >= Textures.RING_INNER && r <= Textures.RING_OUTER
      val c: Int =
          if (!ring) 0
          else if (profile != null) {
            val u = (r - Textures.RING_INNER) / span
            val c0 = (u * pw).toInt() - foot / 2
            var a = 0
            var rr = 0
            var gg = 0
            var bb = 0
            var cnt = 0
            for (k in c0 until c0 + foot) {
              val p = profile[k.coerceIn(0, pw - 1)]
              val pa = p ushr 24
              a += pa
              rr += ((p shr 16) and 255) * pa
              gg += ((p shr 8) and 255) * pa
              bb += (p and 255) * pa
              cnt++
            }
            if (a == 0) 0
            else {
              // 内外边缘柔和过渡
              val edge = min(1f, min((r - Textures.RING_INNER) * 60f, (Textures.RING_OUTER - r) * 60f))
              val al = (a / cnt * edge).toInt()
              (al shl 24) or ((rr / a) shl 16) or ((gg / a) shl 8) or (bb / a)
            }
          } else basePx!![i]
      src[i] = (c and 0xFF00FF00.toInt()) or ((c shr 16) and 0xFF) or ((c and 0xFF) shl 16)
      inRing[i] = ring && (c ushr 24) > 0
      inB[i] = r in 1.53f..Textures.RING_CASSINI_IN
      omega[i] = if (ring) OMEGA_INNER * (r / Textures.RING_INNER).pow(-1.5f) else 0f
      rIdx[i] = if (ring) (((r - Textures.RING_INNER) / span) * (NR - 1)).toInt() else 0
    }
    // 团块纹理：圆周方向很长、半径方向很窄（像一条条被拉长的细小环）
    val rnd = Random(7)
    val coarse = FloatArray((NT / 32) * NR) { rnd.nextFloat() }
    val fine = FloatArray((NT / 8) * NR) { rnd.nextFloat() }
    for (ri in 0 until NR) for (ti in 0 until NT) {
      fun sampleWrap(arr: FloatArray, cells: Int): Float {
        val f = ti.toFloat() / NT * cells
        val i0 = f.toInt() % cells
        val i1 = (i0 + 1) % cells
        val t = f - f.toInt()
        val s = t * t * (3 - 2 * t)
        return arr[ri * cells + i0] * (1 - s) + arr[ri * cells + i1] * s
      }
      val v = sampleWrap(coarse, NT / 32) * 0.6f + sampleWrap(fine, NT / 8) * 0.4f
      clumps[ri * NT + ti] = (v * 255).toInt()
    }
  }

  private fun newBuffer(): ByteBuffer = ByteBuffer.allocateDirect(SIZE * SIZE * 4).order(ByteOrder.LITTLE_ENDIAN)

  /**
   * 光照方向和视线方向（都已换算到环自身坐标系：x、y 在环平面上，z 是环平面法线）。
   */
  fun setLighting(sunLocal: Vector3, viewLocal: Vector3) {
    sunX = sunLocal.x
    sunY = sunLocal.y
    sunZ = sunLocal.z
    viewZ = viewLocal.z
  }

  @Volatile private var firstFrameReady = false

  /** 在后台线程先把第一帧算好，主线程创建贴图时就不用再算（加快启动） */
  fun prepareFirstFrame() {
    render(0f, buffers[0])
    firstFrameReady = true
  }

  fun createTexture(): SceneTexture {
    texture?.let { return it }
    val buf = buffers[0]
    if (!firstFrameReady) render(0f, buf)
    val tex = SceneTexture(SIZE, SIZE, 1, SamplerConfig(), null)
    tex.update(buf, SIZE, SIZE, SIZE * 4)
    texture = tex
    return tex
  }

  fun tick(dt: Float, running: Boolean, focused: Boolean = false) {
    val tex = texture ?: return
    ready.getAndSet(null)?.let { buf ->
      try {
        tex.update(buf, SIZE, SIZE, SIZE * 4)
      } catch (t: Throwable) {
        Log.e(TAG, "ring update failed", t)
      }
    }
    if (!running) return
    time += dt
    sinceLast += dt
    if (sinceLast < 1f / (if (focused) FPS_FOCUS else FPS_IDLE) || busy.get()) return
    sinceLast = 0f
    busy.set(true)
    next = 1 - next
    val buf = buffers[next]
    val t = time
    executor.execute {
      try {
        render(t, buf)
        ready.set(buf)
      } catch (e: Throwable) {
        Log.e(TAG, "ring render failed", e)
      } finally {
        busy.set(false)
      }
    }
  }

  private fun render(t: Float, out: ByteBuffer) {
    val ints = out.asIntBuffer()
    val twoPi = 2f * PI.toFloat()
    val toBin = NT / twoPi

    // 辐条：随磁场整体转动（约 40 秒一圈），强度慢慢起伏；先算成按角度查表
    val spokeRot = t * (twoPi / 40f)
    val spokeStrength = 0.5f + 0.5f * kotlin.math.sin(t * 0.35f)
    val spokeAngles = floatArrayOf(0.3f, 1.1f, 1.35f, 2.6f, 4.0f, 5.2f)
    for (k in 0 until SPOKE_BINS) {
      val th = k.toFloat() / SPOKE_BINS * twoPi - PI.toFloat()
      var sp = 0f
      for (sa in spokeAngles) {
        var d = th - (sa + spokeRot)
        d -= twoPi * Math.round(d / twoPi)
        sp += exp(-(d * d) / 0.006f)
      }
      spoke[k] = 256 - (min(0.18f, sp * 0.18f * spokeStrength) * 256f).toInt()
    }
    val spokeScale = SPOKE_BINS / twoPi

    // 光照
    val sx = sunX
    val sy = sunY
    val sz = sunZ
    // 太阳越接近环平面，环被照得越暗（掠射）
    val grazing = 0.55f + 0.45f * min(1f, abs(sz) * 3f)
    val litSide = (sz >= 0f) == (viewZ >= 0f)
    val litGain = (256 * grazing).toInt()

    val row = IntArray(SIZE)
    for (y in 0 until SIZE) {
      val base = y * SIZE
      for (x in 0 until SIZE) {
        val i = base + x
        if (!inRing[i]) {
          row[x] = 0
          continue
        }
        // 每一圈按自己的角速度连续转动（内圈快、外圈慢）
        val th = theta[i]
        val rb = rIdx[i] * NT
        var ph = ((th - omega[i] * t) % twoPi) * toBin
        if (ph < 0f) ph += NT
        val i0 = ph.toInt() % NT
        val i1 = (i0 + 1) % NT
        val w1 = ((ph - ph.toInt()) * 256f).toInt()
        val cl = (clumps[rb + i0] * (256 - w1) + clumps[rb + i1] * w1) ushr 8
        // 细小明暗纹理：0.88～1.12 倍
        var f = 225 + (cl * 62 ushr 8)
        if (inB[i]) f = (f * spoke[((th + PI.toFloat()) * spokeScale).toInt().coerceIn(0, SPOKE_BINS - 1)]) ushr 8

        val c = src[i]
        val alpha = c ushr 24
        // 背光面：只有穿过环的散射光，越厚（越不透明）越暗
        f =
            if (litSide) (f * litGain) ushr 8
            else (f * (40 + ((255 - alpha) * 150 ushr 8))) ushr 8

        // 土星的影子：环上的点在土星背着太阳的一侧，且离"土星—太阳"连线小于土星半径
        val pxi = px[i]
        val pyi = py[i]
        val along = pxi * sx + pyi * sy
        if (along < 0f) {
          val perp2 = pxi * pxi + pyi * pyi - along * along
          if (perp2 < 1.1f) {
            val sh = ((perp2 - 0.9f) / 0.2f).coerceIn(0f, 1f) // 影子边缘柔和
            f = (f * (0.12f + 0.88f * sh)).toInt()
          }
        }

        val r = min(255, ((c and 255) * f) ushr 8)
        val g = min(255, (((c shr 8) and 255) * f) ushr 8)
        val b = min(255, (((c shr 16) and 255) * f) ushr 8)
        row[x] = (c and 0xFF000000.toInt()) or (b shl 16) or (g shl 8) or r
      }
      ints.position(base)
      ints.put(row)
    }
    out.rewind()
  }
}
