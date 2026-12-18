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
import kotlin.math.max
import kotlin.math.min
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
    /** true = 地球：只让海洋流动（波光粼粼的洋流纹理随洋流漂移），陆地不动 */
    private val ocean: Boolean = false,
    /** true = 太阳：整个表面像沸腾一样明暗起伏（对流），不做横向平移，避免"撕裂" */
    private val boil: Boolean = false,
    /** true = 地球云层：云不左右错位（避免撕裂），而是随漂移的噪声慢慢变浓、变淡，像云在生成和消散 */
    private val cloudAlpha: Boolean = false,
) {
  /** 旋转的风暴（大红斑）。坐标以贴图宽高为单位（0..1）。 */
  class Swirl(val cx: Float, val cy: Float, val rx: Float, val ry: Float, val degPerSec: Float)

  companion object {
    private const val TAG = "LivingRoomSolar"
    private const val PERIOD = 10f
    /**
     * 在轨道上的小星球只有几厘米大，每秒更新 4 次就够（带小数插值，每次只移动零点几个像素）；
     * 被抓起放大、凑近看时每秒 15 次，看起来更丝滑。这样省 CPU，头显不容易发热。
     */
    private const val FPS_IDLE = 4f
    private const val FPS_FOCUS = 15f
    private val executor =
        Executors.newSingleThreadExecutor { r ->
          Thread(r, "planet-flow").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
          }
        }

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
  private val boilLut = IntArray(256)
  private val rowSpeed = FloatArray(height)
  private val ready = AtomicReference<ByteBuffer?>(null)
  private val busy = AtomicBoolean(false)
  private val buffers = arrayOf(newBuffer(), newBuffer())
  private var next = 0
  private var sinceLast = 0f
  private var time = 0f
  var texture: SceneTexture? = null
    private set

  /** 太阳黑子：每个像素属于哪一群（-1 = 没有）、黑子深度、光斑亮度（0..255） */
  private var spotGroup: IntArray? = null
  private var spotDepth: IntArray? = null
  private var facula: IntArray? = null
  private val groupPhase = FloatArray(5) { it * 1.7f }
  private val groupRate = FloatArray(5) { 0.05f + it * 0.013f }

  /** 海洋遮罩和两层可横向无缝平铺的波纹噪声（0..255） */
  private var oceanMask: BooleanArray? = null
  private var noise1: IntArray? = null
  private var noise2: IntArray? = null

  init {
    val scaled = if (source.width == width && source.height == height) source else Bitmap.createScaledBitmap(source, width, height, true)
    scaled.getPixels(src, 0, width, 0, 0, width, height)
    // 预先转成 GPU 需要的字节顺序（小端 int = ABGR），之后只做整数混合
    for (i in src.indices) {
      val c = src[i]
      src[i] = (c and 0xFF00FF00.toInt()) or ((c shr 16) and 0xFF) or ((c and 0xFF) shl 16)
    }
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

    if (ocean || boil || cloudAlpha) {
      val mask = BooleanArray(width * height)
      for (i in src.indices) {
        if (boil || cloudAlpha) {
          mask[i] = true
          continue
        }
        val c = src[i]
        val r = c and 255
        val g = (c shr 8) and 255
        val b = (c shr 16) and 255
        mask[i] = b > r + 15 && b + 8 >= g
      }
      oceanMask = mask
      if (boil) makeSunspots()
      noise1 = if (boil) tileNoise(96, 48, 2, 11) else if (cloudAlpha) tileNoise(48, 24, 3, 11) else tileNoise(24, 12, 3, 11)
      noise2 = if (boil) tileNoise(80, 40, 2, 37) else tileNoise(40, 20, 3, 37)
    }
  }

  /**
   * 太阳黑子群：集中在南北纬 8°～30° 的"活动带"，每群几个黑子（中间深色的本影 + 外圈的半影），
   * 周围一圈稍亮的光斑。各群会慢慢长大、消退（真实的黑子群寿命几天到几个月）。
   */
  private fun makeSunspots() {
    val n = width * height
    val group = IntArray(n) { -1 }
    val depth = IntArray(n)
    val fac = IntArray(n)
    val rnd = java.util.Random(3)
    for (g in 0 until 5) {
      val lat = (if (rnd.nextBoolean()) 1 else -1) * (8f + rnd.nextFloat() * 22f) * (PI.toFloat() / 180f)
      val lon = rnd.nextFloat() * 2f * PI.toFloat()
      val spots = 2 + rnd.nextInt(4)
      for (k in 0 until spots) {
        val sl = lat + (rnd.nextFloat() - 0.5f) * 0.06f
        val so = lon + (rnd.nextFloat() - 0.5f) * 0.25f
        val umbra = (0.6f + rnd.nextFloat() * 1.4f) * (PI.toFloat() / 180f)
        val pen = umbra * 2.2f
        val cy = ((0.5f - sl / PI.toFloat()) * height).toInt()
        val ry = (pen * 3.5f / PI.toFloat() * height).toInt() + 2
        val rx = (pen * 3.5f / (2f * PI.toFloat()) * width / cos(sl)).toInt() + 2
        val cx = (so / (2f * PI.toFloat()) * width).toInt()
        for (y in (cy - ry)..(cy + ry)) {
          if (y !in 0 until height) continue
          val la = (0.5f - (y + 0.5f) / height) * PI.toFloat()
          for (xx in (cx - rx)..(cx + rx)) {
            val x = Math.floorMod(xx, width)
            val lo = (x + 0.5f) / width * 2f * PI.toFloat()
            var dl = lo - so
            if (dl > PI) dl -= 2f * PI.toFloat()
            if (dl < -PI) dl += 2f * PI.toFloat()
            val d = sqrt((dl * cos(la)).let { it * it } + (la - sl).let { it * it })
            val i = y * width + x
            val dep =
                when {
                  d < umbra -> 190
                  d < pen -> (95 * (1f - ((d - umbra) / (pen - umbra)).pow(3f))).toInt().coerceAtLeast(40)
                  else -> 0
                }
            if (dep > depth[i]) {
              depth[i] = dep
              group[i] = g
            }
            if (d in pen..(pen * 3.5f)) {
              val f = (28 * sin(PI.toFloat() * (d - pen) / (pen * 2.5f))).toInt()
              if (f > fac[i]) {
                fac[i] = f
                if (group[i] < 0) group[i] = g
              }
            }
          }
        }
      }
    }
    spotGroup = group
    spotDepth = depth
    facula = fac
  }

  /** 横向可无缝平铺的分形值噪声。cellsX/cellsY = 最粗一层的格子数。 */
  private fun tileNoise(cellsX: Int, cellsY: Int, octaves: Int, seed: Int): IntArray {
    val out = FloatArray(width * height)
    var amp = 1f
    var total = 0f
    var cx = cellsX
    var cy = cellsY
    for (o in 0 until octaves) {
      for (y in 0 until height) {
        val fy = y.toFloat() / height * cy
        val y0 = fy.toInt()
        val ty = fy - y0
        for (x in 0 until width) {
          val fx = x.toFloat() / width * cx
          val x0 = fx.toInt()
          val tx = fx - x0
          val x1 = (x0 + 1) % cx
          fun h(ix: Int, iy: Int): Float {
            var n = ix * 374761393 + iy * 668265263 + (seed + o * 101) * 2147483
            n = (n xor (n ushr 13)) * 1274126177
            return ((n xor (n ushr 16)) and 0xFFFF) / 65535f
          }
          val sx = tx * tx * (3 - 2 * tx)
          val sy = ty * ty * (3 - 2 * ty)
          val a = h(x0 % cx, y0) + (h(x1, y0) - h(x0 % cx, y0)) * sx
          val b = h(x0 % cx, y0 + 1) + (h(x1, y0 + 1) - h(x0 % cx, y0 + 1)) * sx
          out[y * width + x] += (a + (b - a) * sy) * amp
        }
      }
      total += amp
      amp *= 0.5f
      cx *= 2
      cy *= 2
    }
    return IntArray(out.size) { ((out[it] / total) * 255f).toInt().coerceIn(0, 255) }
  }

  /** 海洋：陆地保持原样；海面亮度随两层漂移的波纹变化，亮处带一点白色波光。 */
  private fun renderOcean(t: Float, out: ByteBuffer) {
    val ints = out.asIntBuffer()
    val mask = oceanMask!!
    val n1 = noise1!!
    val n2 = noise2!!
    val row = IntArray(width)
    // 米粒组织：每个相位值对应的亮度（0..256），随时间循环
    if (boil) for (k in 0 until 256) boilLut[k] = (128f + 127f * sin(t * 0.8f + k * (2f * PI.toFloat() / 256f) * 3f)).toInt()
    // 黑子群强度（0..256）：各群以不同速度慢慢长大、消退
    val gw = IntArray(5) { g -> ((0.55f + 0.45f * sin(groupPhase[g] + t * groupRate[g])) * 256f).toInt() }
    // 云层用：两个错开半个周期的相位（同 render()），平移量带小数，取样时左右两个像素插值，避免锯齿和撕裂
    val pa = (t / PERIOD) % 1f
    val pb = (pa + 0.5f) % 1f
    val wa = ((1f - abs(2f * pa - 1f)) * 256f).toInt().coerceIn(0, 256)
    val wb = 256 - wa
    val ta = (pa - 0.5f) * PERIOD
    val tb = (pb - 0.5f) * PERIOD
    for (y in 0 until height) {
      val base = y * width
      val shA = rowSpeed[y] * ta * width
      val shB = rowSpeed[y] * tb * width
      val fA = ((shA - floor(shA)) * 256f).toInt()
      val fB = ((shB - floor(shB)) * 256f).toInt()
      var ja = Math.floorMod(-floor(shA).toInt() - 1, width)
      var jb = Math.floorMod(-floor(shB).toInt() - 1, width)
      // 太阳：较差自转让米粒组织一条条纬度带以不同速度流过（放大 2 倍，看得出来）；
      // 海洋：洋流其实很慢，只保留缓缓漂移
      val flowK = if (boil) 2f else if (ocean) 0.25f else 1f
      var i1 = Math.floorMod(-(rowSpeed[y] * flowK * t * width).toInt(), width)
      var i2 = Math.floorMod((rowSpeed[y] * 0.6f * flowK * t * width + t * 0.004f * flowK * width).toInt(), width)
      for (x in 0 until width) {
        val c = src[base + x]
        if (!mask[base + x]) {
          row[x] = c
        } else {
          val n = (n1[base + i1] + n2[base + i2]) ushr 1
          if (cloudAlpha) {
            // 云随风带漂移（插值取样 + 双相位混合），同时浓淡慢慢变化（不透明度 0.6～1.3 倍）
            val ja1 = if (ja + 1 == width) 0 else ja + 1
            val jb1 = if (jb + 1 == width) 0 else jb + 1
            val sa = blend(src[base + ja1], src[base + ja], 256 - fA, fA)
            val sb = blend(src[base + jb1], src[base + jb], 256 - fB, fB)
            val cc = blend(sa, sb, wa, wb)
            val fa = 140 + (n * 160 ushr 8)
            val a = min(255, ((cc ushr 24) * fa) ushr 8)
            row[x] = (cc and 0x00FFFFFF) or (a shl 24)
            if (++i1 == width) i1 = 0
            if (++i2 == width) i2 = 0
            if (++ja == width) ja = 0
            if (++jb == width) jb = 0
            continue
          }
          var f: Int
          if (boil) {
            // 米粒组织"沸腾"：每个对流泡按自己的相位变亮、变暗，像一锅翻滚的热等离子体
            val gran = min(255, (n1[base + i1] * boilLut[n2[base + i2] and 255]) ushr 7)
            f = 222 + (gran * 68 ushr 8)
          } else {
            // 洋流：明暗对比加大，海面随洋流漂移的纹理更明显
            f = 178 + (n * 150 ushr 8)
          }
          if (boil) {
            val g = spotGroup!![base + x]
            if (g >= 0) {
              val w = gw[g]
              f = f * (256 - ((spotDepth!![base + x] * w) ushr 8)) / 256 + ((facula!![base + x] * w) ushr 8)
            }
          }
          val glint = if (boil) 0 else if (n > 150) min(110, (n - 150) * 2) else 0
          // 洋流较强处海水偏青绿色（浮游生物和泥沙），较弱处偏深蓝
          val teal = if (boil) 0 else max(0, (n - 128) shr 3)
          val r = min(255, ((c and 255) * f ushr 8) + glint)
          val g = min(255, (((c shr 8) and 255) * f ushr 8) + glint + teal)
          val b = min(255, (((c shr 16) and 255) * f ushr 8) + glint)
          row[x] = (c and 0xFF000000.toInt()) or (b shl 16) or (g shl 8) or r
        }
        if (++i1 == width) i1 = 0
        if (++i2 == width) i2 = 0
        if (++ja == width) ja = 0
        if (++jb == width) jb = 0
      }
      ints.position(base)
      ints.put(row)
    }
    out.rewind()
  }

  private fun newBuffer(): ByteBuffer = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.LITTLE_ENDIAN)

  /** 第一次调用时创建 GPU 贴图并填入第一帧（在网格创建时调用）。 */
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
    if (ocean || boil || cloudAlpha) return renderOcean(t, out)
    val ints = out.asIntBuffer()
    // 两个错开半个周期的相位，权重呈三角形，交替接力
    val pa = (t / PERIOD) % 1f
    val pb = (pa + 0.5f) % 1f
    val wa = ((1f - abs(2f * pa - 1f)) * 256f).toInt().coerceIn(0, 256)
    val wb = 256 - wa
    val ta = (pa - 0.5f) * PERIOD
    val tb = (pb - 0.5f) * PERIOD
    val row = IntArray(width)
    val s = swirl
    val sy0 = if (s != null) ((s.cy - s.ry) * height).toInt() - 1 else Int.MAX_VALUE
    val sy1 = if (s != null) ((s.cy + s.ry) * height).toInt() + 1 else Int.MIN_VALUE
    for (y in 0 until height) {
      val base = y * width
      // 整行平移（带小数，左右两个像素插值，移动很顺滑）+ 两个相位整数混合
      val shA = rowSpeed[y] * ta * width
      val shB = rowSpeed[y] * tb * width
      val fA = ((shA - floor(shA)) * 256f).toInt()
      val fB = ((shB - floor(shB)) * 256f).toInt()
      var ia = Math.floorMod(-floor(shA).toInt() - 1, width)
      var ib = Math.floorMod(-floor(shB).toInt() - 1, width)
      for (x in 0 until width) {
        val ia1 = if (ia + 1 == width) 0 else ia + 1
        val ib1 = if (ib + 1 == width) 0 else ib + 1
        val sa = blend(src[base + ia1], src[base + ia], 256 - fA, fA)
        val sb = blend(src[base + ib1], src[base + ib], 256 - fB, fB)
        row[x] = blend(sa, sb, wa, wb)
        if (++ia == width) ia = 0
        if (++ib == width) ib = 0
      }
      // 大红斑所在的几行：椭圆内的像素按旋转重新取样
      if (s != null && y in sy0..sy1) {
        val x0 = ((s.cx - s.rx) * width).toInt() - 1
        val x1 = ((s.cx + s.rx) * width).toInt() + 1
        for (xx in x0..x1) {
          val x = Math.floorMod(xx, width)
          val ca = swirlSample(x, y, ta, s) ?: continue
          val cb = swirlSample(x, y, tb, s) ?: continue
          row[x] = blend(ca, cb, wa, wb)
        }
      }
      ints.position(base)
      ints.put(row)
    }
    out.rewind()
  }

  /** 椭圆外返回 null。风暴所在纬度的平移速度为 0（见 init），所以这里只需要旋转。 */
  private fun swirlSample(x: Int, y: Int, phaseT: Float, s: Swirl): Int? {
    var dx = (x + 0.5f) / width - s.cx
    if (dx > 0.5f) dx -= 1f
    if (dx < -0.5f) dx += 1f
    val nx = dx / s.rx
    val ny = ((y + 0.5f) / height - s.cy) / s.ry
    val r2 = nx * nx + ny * ny
    if (r2 >= 1f) return null
    // 边缘转得快、中心慢；南半球反气旋，从外面看是逆时针
    val k = (1f - r2).pow(0.6f) * sqrt(r2)
    val ang = (s.degPerSec * phaseT * k / 0.5f) * (PI.toFloat() / 180f)
    val c = cos(ang)
    val sn = sin(ang)
    val rx = nx * c - ny * sn
    val ry = nx * sn + ny * c
    var ix = floor((s.cx + rx * s.rx) * width).toInt() % width
    if (ix < 0) ix += width
    val iy = ((s.cy + ry * s.ry) * height).toInt().coerceIn(0, height - 1)
    return src[iy * width + ix]
  }

  /** 两个颜色按 wa:wb（合计 256）混合，四个通道同时算。 */
  private fun blend(a: Int, b: Int, wa: Int, wb: Int): Int {
    val rb = (((a and 0xFF00FF) * wa + (b and 0xFF00FF) * wb) ushr 8) and 0xFF00FF
    val ag = (((a ushr 8) and 0xFF00FF) * wa + ((b ushr 8) and 0xFF00FF) * wb) and 0xFF00FF00.toInt()
    return rb or ag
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
        "sun", "trappist1", "kepler90", "proxima" -> { lat -> 0.004f * (1f - sin(lat) * sin(lat)) }
        else -> null
      }

  /** 地球云层：热带信风向西、中纬度西风带向东 */
  val earthClouds: (Float) -> Float = { lat -> 0.004f * -cos(3f * lat) }

  /** 火星沙尘：随大气环流缓慢漂移 */
  val marsDust: (Float) -> Float = { lat -> 0.004f * -cos(2f * lat) + 0.002f }

  /** 地球洋流：赤道洋流向西、中纬度向东（北太平洋/北大西洋环流的简化） */
  val earthOcean: (Float) -> Float = { lat -> 0.012f * -cos(3f * lat) + 0.004f }

  private fun deg(rad: Float) = rad * 180f / PI.toFloat()
}
