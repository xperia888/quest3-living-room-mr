// 文件位置：app/src/main/java/io/github/xperia888/livingroom/RingFlow.kt
// 作用：让土星环"转起来"，尽量接近真实：
//   - 环由无数冰块和岩石组成，各自绕土星公转，内圈比外圈快（开普勒定律：角速度 ∝ 半径^-1.5）。
//     用一层沿圆周拉长的明暗"团块"纹理表现，内圈团块明显跑得比外圈快；
//   - B 环上的"辐条"：卡西尼号拍到的径向暗纹，随土星磁场一起转，会慢慢出现、消失；
//   - 冰块反射阳光的闪烁：几十个很小的亮点随所在轨道公转，偶尔轻轻一闪。
// 做法同 FlowTexture：后台线程算像素，主线程上传。

package io.github.xperia888.livingroom

import android.graphics.Bitmap
import android.util.Log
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
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class RingFlow(base: Bitmap) {
  companion object {
    private const val TAG = "LivingRoomSolar"
    private const val SIZE = 512
    private const val PERIOD = 10f
    private const val FPS = 8f
    private const val NT = 1024 // 团块纹理：圆周方向格数
    private const val NR = 96 // 团块纹理：半径方向格数
    private const val SPARKLES = 70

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
  private val inRing = BooleanArray(n)
  private val inB = BooleanArray(n)
  private val clumps = IntArray(NT * NR)

  private val spR = FloatArray(SPARKLES)
  private val spT0 = FloatArray(SPARKLES)
  private val spPhase = FloatArray(SPARKLES)
  private val spFreq = FloatArray(SPARKLES)

  private val buffers = arrayOf(newBuffer(), newBuffer())
  private var next = 0
  private val ready = AtomicReference<ByteBuffer?>(null)
  private val busy = AtomicBoolean(false)
  private var time = 0f
  private var sinceLast = 0f
  var texture: SceneTexture? = null
    private set

  init {
    val scaled = if (base.width == SIZE && base.height == SIZE) base else Bitmap.createScaledBitmap(base, SIZE, SIZE, true)
    val px = IntArray(n)
    scaled.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
    val half = SIZE / 2f
    for (y in 0 until SIZE) for (x in 0 until SIZE) {
      val i = y * SIZE + x
      val c = px[i]
      src[i] = (c and 0xFF00FF00.toInt()) or ((c shr 16) and 0xFF) or ((c and 0xFF) shl 16)
      val dx = (x + 0.5f - half) / half
      val dy = (y + 0.5f - half) / half
      val r = sqrt(dx * dx + dy * dy) * Textures.RING_OUTER // 以土星半径为单位
      theta[i] = atan2(dy, dx)
      val ring = r >= Textures.RING_INNER && r <= Textures.RING_OUTER
      inRing[i] = ring && (c ushr 24) > 0
      inB[i] = r in 1.53f..Textures.RING_CASSINI_IN
      omega[i] = if (ring) OMEGA_INNER * (r / Textures.RING_INNER).pow(-1.5f) else 0f
      rIdx[i] = if (ring) (((r - Textures.RING_INNER) / (Textures.RING_OUTER - Textures.RING_INNER)) * (NR - 1)).toInt() else 0
    }
    // 团块纹理：圆周方向很长、半径方向很窄（像一条条被拉长的小环）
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
      val v = sampleWrap(coarse, NT / 32) * 0.65f + sampleWrap(fine, NT / 8) * 0.35f
      clumps[ri * NT + ti] = (v * 255).toInt()
    }
    // 闪烁的亮点：随机分布在环上（避开卡西尼缝）
    for (k in 0 until SPARKLES) {
      var r: Float
      do {
        r = Textures.RING_INNER + 0.05f + rnd.nextFloat() * (Textures.RING_OUTER - Textures.RING_INNER - 0.1f)
      } while (r > Textures.RING_CASSINI_IN - 0.02f && r < Textures.RING_CASSINI_OUT + 0.02f)
      spR[k] = r
      spT0[k] = rnd.nextFloat() * 2f * PI.toFloat()
      spPhase[k] = rnd.nextFloat() * 6.28f
      spFreq[k] = 1.5f + rnd.nextFloat() * 3.5f
    }
  }

  private fun newBuffer(): ByteBuffer = ByteBuffer.allocateDirect(SIZE * SIZE * 4).order(ByteOrder.LITTLE_ENDIAN)

  fun createTexture(): SceneTexture {
    texture?.let { return it }
    val buf = buffers[0]
    render(0f, buf)
    val tex = SceneTexture(SIZE, SIZE, 1, SamplerConfig(), null)
    tex.update(buf, SIZE, SIZE, SIZE * 4)
    texture = tex
    return tex
  }

  fun tick(dt: Float, running: Boolean) {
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
    if (sinceLast < 1f / FPS || busy.get()) return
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
    val pa = (t / PERIOD) % 1f
    val pb = (pa + 0.5f) % 1f
    val wa = ((1f - abs(2f * pa - 1f)) * 256f).toInt().coerceIn(0, 256)
    val wb = 256 - wa
    val ta = (pa - 0.5f) * PERIOD
    val tb = (pb - 0.5f) * PERIOD
    val toBin = NT / (2f * PI.toFloat())

    // 辐条：随磁场整体转动（约 40 秒一圈），强度慢慢起伏
    val spokeRot = t * (2f * PI.toFloat() / 40f)
    val spokeStrength = 0.5f + 0.5f * sin(t * 0.35f)
    val spokeAngles = floatArrayOf(0.3f, 1.1f, 1.35f, 2.6f, 4.0f, 5.2f)

    val row = IntArray(SIZE)
    for (y in 0 until SIZE) {
      val base = y * SIZE
      for (x in 0 until SIZE) {
        val i = base + x
        if (!inRing[i]) {
          row[x] = src[i]
          continue
        }
        val th = theta[i]
        val om = omega[i]
        val rb = rIdx[i] * NT
        // 两个相位的团块纹理（各自按本圈的角速度转过去），交替混合
        var ia = ((th - om * ta) * toBin).toInt() % NT
        if (ia < 0) ia += NT
        var ib = ((th - om * tb) * toBin).toInt() % NT
        if (ib < 0) ib += NT
        val cl = (clumps[rb + ia] * wa + clumps[rb + ib] * wb) ushr 8
        // 亮度 0.8～1.2 倍
        var f = 205 + (cl * 100 ushr 8)
        if (inB[i] && spokeStrength > 0.05f) {
          var sp = 0f
          for (a in spokeAngles) {
            var d = th - (a + spokeRot)
            d -= (2f * PI.toFloat()) * Math.round(d / (2f * PI.toFloat()))
            sp += exp(-(d * d) / 0.006f)
          }
          f = (f * (1f - min(0.35f, sp * 0.35f * spokeStrength))).toInt()
        }
        val c = src[i]
        val r = min(255, ((c and 255) * f) ushr 8)
        val g = min(255, (((c shr 8) and 255) * f) ushr 8)
        val b = min(255, (((c shr 16) and 255) * f) ushr 8)
        row[x] = (c and 0xFF000000.toInt()) or (b shl 16) or (g shl 8) or r
      }
      ints.position(base)
      ints.put(row)
    }

    // 闪烁的冰块：亮白小点，随各自轨道公转
    val half = SIZE / 2f
    for (k in 0 until SPARKLES) {
      val tw = sin(spPhase[k] + spFreq[k] * t)
      if (tw < 0.93f) continue
      // 很短、很弱的一闪
      val amt = ((tw - 0.93f) / 0.07f).pow(2f) * 0.55f
      val ang = spT0[k] + OMEGA_INNER * (spR[k] / Textures.RING_INNER).pow(-1.5f) * t
      val rr = spR[k] / Textures.RING_OUTER * half
      val cx = (half + cos(ang) * rr).toInt()
      val cy = (half + sin(ang) * rr).toInt()
      for (oy in 0..0) for (ox in 0..0) {
        val px = cx + ox
        val py = cy + oy
        if (px !in 0 until SIZE || py !in 0 until SIZE) continue
        val idx = py * SIZE + px
        val add = (255 * amt * (if (ox == 0 && oy == 0) 1f else 0.55f)).toInt()
        val c = ints.get(idx)
        val r = min(255, (c and 255) + add)
        val g = min(255, ((c shr 8) and 255) + add)
        val b = min(255, ((c shr 16) and 255) + add)
        val a = max(c ushr 24, min(255, add))
        ints.put(idx, (a shl 24) or (b shl 16) or (g shl 8) or r)
      }
    }
    out.rewind()
  }
}
