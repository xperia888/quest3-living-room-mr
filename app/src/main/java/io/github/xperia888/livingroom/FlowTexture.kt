// 文件位置：app/src/main/java/io/github/xperia888/livingroom/FlowTexture.kt
// 作用：让星球表面的大气"流动"起来。
//   - 不同纬度的云带按不同速度、不同方向漂移（木星、土星的带状气流，海王星的强风，
//     金星的超级自转，太阳赤道转得比两极快，地球云层的信风/西风带）；
//   - 木星大红斑在原地逆时针旋转（它是南半球的反气旋风暴）。
// 做法：后台线程每秒约 12 次重新计算贴图像素，主线程把最新一帧上传到 GPU。
//      为避免越漂越花，用两个错开半个周期的相位交替混合（常用的 flow map 技巧）。

package io.github.xperia888.livingroom

import android.graphics.Bitmap
import android.graphics.Color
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
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class FlowTexture(
    source: Bitmap,
    val width: Int,
    val height: Int,
    /** 纬度（弧度，北正南负）→ 漂移速度（每秒移动贴图宽度的几分之一，正 = 向东） */
    private val speedAt: (Float) -> Float,
    private val swirl: Swirl? = null,
) {
  /** 旋转的风暴（大红斑）。坐标以贴图宽高为单位（0..1）。 */
  class Swirl(val cx: Float, val cy: Float, val rx: Float, val ry: Float, val degPerSec: Float)

  companion object {
    private const val TAG = "LivingRoomSolar"
    private const val PERIOD = 10f
    /** 平时每秒更新 4 次就够顺滑（每次只移动不到 1 个像素）；被抓起放大时每秒 12 次 */
    private const val FPS_IDLE = 4f
    private const val FPS_FOCUS = 12f
    private val executor = Executors.newFixedThreadPool(2) { r -> Thread(r, "planet-flow").apply { isDaemon = true } }

    /** 在南纬 15°～30° 之间找最"红"的一块，当作大红斑。 */
    fun findRedSpot(bmp: Bitmap): Swirl {
      val w = 256
      val h = 128
      val small = Bitmap.createScaledBitmap(bmp, w, h, true)
      val y0 = ((90f + 15f) / 180f * h).toInt()
      val y1 = ((90f + 30f) / 180f * h).toInt()
      var bestX = 0
      var bestY = (y0 + y1) / 2
      var best = -1e9f
      for (y in y0..y1) {
        for (x in 0 until w) {
          var s = 0f
          for (dx in -4..4) for (dy in -2..2) {
            val c = small.getPixel((x + dx + w) % w, (y + dy).coerceIn(0, h - 1))
            s += Color.red(c) - (Color.green(c) + Color.blue(c)) * 0.5f
          }
          if (s > best) {
            best = s
            bestX = x
            bestY = y
          }
        }
      }
      // 大红斑约 16° 经度 × 12° 纬度
      return Swirl((bestX + 0.5f) / w, (bestY + 0.5f) / h, 16f / 360f / 2f * 1.15f, 12f / 180f / 2f * 1.15f, 6f)
    }
  }

  private val src = IntArray(width * height)
  private val rowSpeed = FloatArray(height)
  private val ready = AtomicReference<ByteBuffer?>(null)
  private val busy = AtomicBoolean(false)
  private val buffers = arrayOf(newBuffer(), newBuffer())
  private var next = 0
  private var sinceLast = 0f
  private var time = 0f
  var texture: SceneTexture? = null
    private set

  init {
    val scaled = if (source.width == width && source.height == height) source else Bitmap.createScaledBitmap(source, width, height, true)
    scaled.getPixels(src, 0, width, 0, 0, width, height)
    for (y in 0 until height) {
      val lat = ((0.5f - (y + 0.5f) / height) * PI).toFloat()
      rowSpeed[y] = speedAt(lat)
    }
    // 以风暴所在的纬度为参照系，让大红斑本身不漂移，避免它被拖花
    // 没有风暴时减去平均速度（整体转动交给自转），漂移量更小、画面更清晰
    val ref =
        if (swirl != null) rowSpeed[(swirl.cy * height).toInt().coerceIn(0, height - 1)]
        else {
          var sum = 0f
          var wsum = 0f
          for (y in 0 until height) {
            val w = cos(((0.5f - (y + 0.5f) / height) * PI).toFloat())
            sum += rowSpeed[y] * w
            wsum += w
          }
          sum / wsum
        }
    for (y in 0 until height) rowSpeed[y] -= ref
  }

  private fun newBuffer(): ByteBuffer = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.LITTLE_ENDIAN)

  /** 第一次调用时创建 GPU 贴图并填入第一帧（在网格创建时调用）。 */
  fun createTexture(): SceneTexture {
    texture?.let { return it }
    val buf = buffers[0]
    render(0f, buf)
    val tex = SceneTexture(width, height, 1, SamplerConfig(), null)
    tex.update(buf, width, height, width * 4)
    texture = tex
    return tex
  }

  /** 每帧在主线程调用：上传算好的帧，并按需安排下一帧的计算。 */
  fun tick(dt: Float, running: Boolean, focused: Boolean = false) {
    val tex = texture ?: return
    ready.getAndSet(null)?.let { buf ->
      try {
        tex.update(buf, width, height, width * 4)
      } catch (t: Throwable) {
        Log.e(TAG, "texture update failed", t)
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
        Log.e(TAG, "flow render failed", e)
      } finally {
        busy.set(false)
      }
    }
  }

  private fun render(t: Float, out: ByteBuffer) {
    val ints = out.asIntBuffer()
    // 两个错开半个周期的相位，权重呈三角形，交替接力
    val pa = (t / PERIOD) % 1f
    val pb = (pa + 0.5f) % 1f
    val wa = 1f - abs(2f * pa - 1f)
    val ta = (pa - 0.5f) * PERIOD
    val tb = (pb - 0.5f) * PERIOD
    val row = IntArray(width)
    val s = swirl
    for (y in 0 until height) {
      val shiftA = rowSpeed[y] * ta * width
      val shiftB = rowSpeed[y] * tb * width
      for (x in 0 until width) {
        val ca = sample(x, y, shiftA, ta, s)
        val cb = sample(x, y, shiftB, tb, s)
        row[x] = blendToAbgr(ca, cb, wa)
      }
      ints.position(y * width)
      ints.put(row)
    }
    out.rewind()
  }

  private fun sample(x: Int, y: Int, shift: Float, phaseT: Float, s: Swirl?): Int {
    var fx = x + 0.5f
    var fy = y + 0.5f
    if (s != null) {
      // 输出坐标 → 风暴局部坐标（椭圆归一化），按反方向旋转找到来源像素
      var dx = fx / width - s.cx
      if (dx > 0.5f) dx -= 1f
      if (dx < -0.5f) dx += 1f
      val nx = dx / s.rx
      val ny = (fy / height - s.cy) / s.ry
      val r2 = nx * nx + ny * ny
      if (r2 < 1f) {
        // 边缘转得快、中心慢；南半球反气旋 → 从外面看是逆时针（贴图里 y 向下，所以取负）
        val k = (1f - r2).pow(0.6f) * sqrt(r2)
        val ang = (s.degPerSec * phaseT * k / 0.5f) * (PI.toFloat() / 180f)
        val c = cos(ang)
        val sn = sin(ang)
        val rx = nx * c - ny * sn
        val ry = nx * sn + ny * c
        fx = (s.cx + rx * s.rx) * width
        fy = (s.cy + ry * s.ry) * height
      }
    }
    fx -= shift
    var ix = floor(fx).toInt() % width
    if (ix < 0) ix += width
    val iy = fy.toInt().coerceIn(0, height - 1)
    return src[iy * width + ix]
  }

  private fun blendToAbgr(a: Int, b: Int, wa: Float): Int {
    val wb = 1f - wa
    val al = ((a ushr 24) * wa + (b ushr 24) * wb).toInt()
    val r = (((a shr 16) and 255) * wa + ((b shr 16) and 255) * wb).toInt()
    val g = (((a shr 8) and 255) * wa + ((b shr 8) and 255) * wb).toInt()
    val bl = ((a and 255) * wa + (b and 255) * wb).toInt()
    // 内存里按 R,G,B,A 字节排列（小端 int = ABGR）
    return (al shl 24) or (bl shl 16) or (g shl 8) or r
  }
}

/** 各星球的大气流动速度（每秒移动贴图宽度的比例）。没有明显大气流动的返回 null。 */
object FlowProfiles {
  fun forBody(id: String): ((Float) -> Float)? =
      when (id) {
        // 木星：每隔约 8° 纬度交替的东风/西风急流，赤道有强东风
        "jupiter" -> { lat -> 0.0045f * sin(deg(lat) / 8f * PI.toFloat()) + 0.004f * cos(lat).pow(8) }
        // 土星：很宽很强的赤道东风急流
        "saturn" -> { lat -> 0.007f * cos(lat).pow(10) + 0.0015f * sin(deg(lat) / 12f * PI.toFloat()) }
        // 天王星：赤道西风（逆向）、高纬度东风
        "uranus" -> { lat -> -0.004f * cos(2f * lat) }
        // 海王星：太阳系最强的风，赤道附近强烈逆向
        "neptune" -> { lat -> -0.008f * cos(lat).pow(3) + 0.003f }
        // 金星：云层超级自转，赤道快、两极慢，看起来像一个流动的"Y"字
        "venus" -> { lat -> 0.007f * cos(lat) }
        // 太阳：较差自转，赤道比两极转得快
        "sun" -> { lat -> 0.005f * (1f - sin(lat) * sin(lat)) }
        else -> null
      }

  /** 地球云层：热带信风向西、中纬度西风带向东 */
  val earthClouds: (Float) -> Float = { lat -> 0.006f * -cos(3f * lat) }

  private fun deg(rad: Float) = rad * 180f / PI.toFloat()
}
