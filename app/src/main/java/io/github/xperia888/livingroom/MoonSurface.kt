// 文件位置：app/src/main/java/io/github/xperia888/livingroom/MoonSurface.kt
// 作用：用代码画一张接近真实的月球表面（等距圆柱投影，经度 -180°～180°，中间是经度 0°）：
//   - 浅灰色高地，带细碎起伏；
//   - 按真实位置画出主要"月海"（暗色熔岩平原）：风暴洋、雨海、澄海、静海、危海、丰富海、
//     酒海、云海、湿海、冷海……边缘不规则；
//   - 上千个大小不一的环形山（小的多、大的少），亮边、略暗的底，月海里少、高地上多；
//   - 第谷、哥白尼、开普勒、阿里斯塔克等年轻环形山很亮，第谷还有向四周放射的亮纹。
// 没有 assets/textures/2k_moon.jpg 时使用这张图。

package io.github.xperia888.livingroom

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

object MoonSurface {
  private const val D2R = (PI / 180.0).toFloat()

  /** 月海：纬度、经度（度）、东西半径、南北半径（度）、暗度（0..1） */
  private val MARIA =
      arrayOf(
          floatArrayOf(18f, -57f, 30f, 28f, 0.85f), // 风暴洋
          floatArrayOf(5f, -45f, 18f, 22f, 0.7f), // 风暴洋南部
          floatArrayOf(33f, -16f, 17f, 13f, 1f), // 雨海
          floatArrayOf(28f, 17.5f, 9f, 8.5f, 1f), // 澄海
          floatArrayOf(8.5f, 31f, 12f, 9f, 1f), // 静海
          floatArrayOf(17f, 59f, 7f, 5.5f, 1f), // 危海
          floatArrayOf(-8f, 51f, 8f, 9f, 0.9f), // 丰富海
          floatArrayOf(-15f, 35f, 5f, 5f, 0.9f), // 酒海
          floatArrayOf(-21f, -17f, 11f, 8f, 0.8f), // 云海
          floatArrayOf(-24f, -39f, 5f, 4.5f, 0.95f), // 湿海
          floatArrayOf(55f, 0f, 30f, 3.5f, 0.5f), // 冷海（东西很长，较淡）
          floatArrayOf(-11f, -16f, 6f, 5f, 0.7f), // 知海
          floatArrayOf(13f, 3f, 5f, 4f, 0.75f), // 中央湾/汽海
          floatArrayOf(-20f, 87f, 5f, 6f, 0.7f), // 史密斯海（边缘）
          floatArrayOf(-19f, -93f, 4f, 4f, 0.85f), // 东海（中心）
          floatArrayOf(-57f, 162f, 3f, 3f, 0.6f), // 背面：英格拉米/阿波罗附近
          floatArrayOf(27f, 147f, 4f, 3.5f, 0.75f), // 背面：莫斯科海
      )

  /** 年轻亮环形山：纬度、经度、半径（度）、亮纹长度（度，0 = 没有亮纹） */
  private val BRIGHT =
      arrayOf(
          floatArrayOf(-43.3f, -11.2f, 2.6f, 55f), // 第谷
          floatArrayOf(9.6f, -20.1f, 2.8f, 18f), // 哥白尼
          floatArrayOf(8.1f, -38f, 1.1f, 12f), // 开普勒
          floatArrayOf(23.7f, -47.4f, 1.2f, 10f), // 阿里斯塔克
          floatArrayOf(-8.9f, 61.1f, 1.0f, 8f), // 朗格伦
          floatArrayOf(37f, -22f, 0.9f, 0f),
      )

  fun generate(w: Int, h: Int): IntArray {
    val alb = FloatArray(w * h)
    val rnd = Random(1969)
    val noise = ValueNoise(rnd.nextInt())

    // 1. 高地底色 + 月海
    val mare = FloatArray(w * h)
    for (y in 0 until h) {
      val lat = (0.5f - (y + 0.5f) / h) * 180f
      val cl = cos(lat * D2R)
      for (x in 0 until w) {
        val lon = ((x + 0.5f) / w - 0.5f) * 360f
        val px = cl * cos(lon * D2R)
        val py = sin(lat * D2R)
        val pz = cl * sin(lon * D2R)
        val n = noise.fbm(px * 6f, py * 6f, pz * 6f, 5)
        val fine = noise.fbm(px * 40f, py * 40f, pz * 40f, 3)
        var m = 0f
        for (a in MARIA) {
          var dl = lon - a[1]
          dl -= 360f * floor((dl + 180f) / 360f)
          val ex = dl * cl.coerceAtLeast(0.3f) / a[2]
          val ey = (lat - a[0]) / a[3]
          // 边缘用噪声扰动，形状不规则
          val wob = 1f + 0.5f * (noise.fbm(px * 7f + a[0], py * 7f, pz * 7f + a[1], 4) - 0.5f) * 2f
          val d = sqrt(ex * ex + ey * ey) / wob
          if (d < 1.4f) m = max(m, a[4] * (((1.4f - d) / 0.55f).coerceIn(0f, 1f)).pow(0.8f))
        }
        mare[y * w + x] = m
        // 高地较亮、起伏明显，月海较暗
        val high = 0.54f + 0.26f * n + 0.08f * (fine - 0.5f)
        // 月海里有深浅不同的熔岩流（斑驳）
        val mott = noise.fbm(px * 14f + 3f, py * 14f, pz * 14f, 3)
        val low = 0.27f + 0.10f * n + 0.08f * (mott - 0.5f) + 0.03f * (fine - 0.5f)
        alb[y * w + x] = high * (1f - m) + low * m
      }
    }

    // 2. 环形山：幂律分布，小的很多
    fun stamp(lat: Float, lon: Float, rDeg: Float, bright: Float) {
      val cl = cos(lat * D2R).coerceAtLeast(0.15f)
      val ry = rDeg * 1.6f / 180f * h
      val rx = rDeg * 1.6f / 360f * w / cl
      val cy = (0.5f - lat / 180f) * h
      val cx = (lon / 360f + 0.5f) * w
      val y0 = max(0, (cy - ry).toInt())
      val y1 = min(h - 1, (cy + ry).toInt())
      for (yy in y0..y1) {
        val la = (0.5f - (yy + 0.5f) / h) * 180f
        for (xr in (cx - rx).toInt()..(cx + rx).toInt()) {
          val xx = Math.floorMod(xr, w)
          val lo = ((xr + 0.5f) / w - 0.5f) * 360f
          // 球面上的角距离（度）
          val dLat = (la - lat) * D2R
          val dLon = (lo - lon) * D2R
          val a = sin(dLat / 2).pow(2) + cos(la * D2R) * cos(lat * D2R) * sin(dLon / 2).pow(2)
          val dist = 2f * asin(sqrt(a.coerceIn(0f, 1f))) / D2R
          val r = dist / rDeg
          if (r > 1.6f) continue
          val i = yy * w + xx
          // 碗底略暗，边缘一圈稍亮；内壁按光照方向（左上方来光）一边亮一边暗，看起来有立体感；
          // 外面一圈淡淡的溅射物
          val ux = if (dist > 1e-4f) (dLon * cos(lat * D2R) / D2R) / dist else 0f
          val uy = if (dist > 1e-4f) (dLat / D2R) / dist else 0f
          val side = -0.6f * ux + 0.8f * uy // >0：朝光的那边
          val v =
              when {
                r < 0.7f -> -0.025f
                r < 1.0f -> -0.02f + 0.11f * side * ((r - 0.7f) / 0.3f)
                r < 1.12f -> 0.035f - 0.05f * side
                else -> 0.012f * (1f - (r - 1.12f) / 0.48f)
              }
          alb[i] = (alb[i] + v * bright).coerceIn(0.05f, 1f)
        }
      }
    }

    repeat(2600) {
      val u = rnd.nextFloat()
      val rDeg = 0.3f * (1f - u).pow(-0.75f).coerceAtMost(20f) // 0.3°～约 6°，小的多大的少
      val lat = asin(rnd.nextFloat() * 2f - 1f) / D2R
      val lon = rnd.nextFloat() * 360f - 180f
      val x = ((lon / 360f + 0.5f) * w).toInt().coerceIn(0, w - 1)
      val y = ((0.5f - lat / 180f) * h).toInt().coerceIn(0, h - 1)
      // 月海是后来熔岩填平的，环形山少很多
      val inMare = mare[y * w + x]
      if (rnd.nextFloat() < inMare * 0.8f) return@repeat
      // 大环形山年代久、被侵蚀，轮廓更淡
      stamp(lat, lon, min(rDeg, 6f), (0.5f + 0.7f * rnd.nextFloat()) * (if (rDeg > 2.5f) 0.6f else 1f))
    }

    // 3. 年轻亮环形山和放射状亮纹
    for (b in BRIGHT) {
      stamp(b[0], b[1], b[2], 1.6f)
      // 年轻环形山周围是一圈亮色的新鲜溅射物
      run {
        val cl0 = cos(b[0] * D2R)
        val rr = b[2] * 2.2f
        for (y in 0 until h) {
          val lat = (0.5f - (y + 0.5f) / h) * 180f
          if (abs(lat - b[0]) > rr) continue
          for (x in 0 until w) {
            val lon = ((x + 0.5f) / w - 0.5f) * 360f
            var dl = lon - b[1]
            dl -= 360f * floor((dl + 180f) / 360f)
            val d = sqrt((dl * cl0).pow(2) + (lat - b[0]).pow(2)) / rr
            if (d < 1f) {
              val i = y * w + x
              alb[i] = (alb[i] + 0.16f * (1f - d).pow(1.5f)).coerceAtMost(1f)
            }
          }
        }
      }
      val len = b[3]
      if (len <= 0f) continue
      val rays = 26
      val ang = FloatArray(rays) { rnd.nextFloat() * 2f * PI.toFloat() }
      val rl = FloatArray(rays) { len * (0.4f + 0.6f * rnd.nextFloat()) }
      val cl = cos(b[0] * D2R)
      for (y in 0 until h) {
        val lat = (0.5f - (y + 0.5f) / h) * 180f
        if (abs(lat - b[0]) > len) continue
        for (x in 0 until w) {
          val lon = ((x + 0.5f) / w - 0.5f) * 360f
          var dl = lon - b[1]
          dl -= 360f * floor((dl + 180f) / 360f)
          val dx = dl * cl
          val dy = lat - b[0]
          val dist = sqrt(dx * dx + dy * dy)
          if (dist < b[2] * 1.2f || dist > len) continue
          val th = atan2(dy, dx)
          var add = 0f
          for (k in 0 until rays) {
            var d = th - ang[k]
            d -= 2f * PI.toFloat() * floor((d + PI.toFloat()) / (2f * PI.toFloat()))
            val width = 0.012f + 0.03f / dist.coerceAtLeast(1f)
            if (dist < rl[k]) add += exp(-(d * d) / (width * width)) * (1f - dist / rl[k]).pow(1.5f)
          }
          val i = y * w + x
          // 亮纹断断续续（被地形打散）
          val brk = 0.4f + 0.6f * ((sin(dist * 1.7f + th * 13f) + sin(dist * 3.1f - th * 7f)) * 0.25f + 0.5f)
          alb[i] = (alb[i] + min(0.12f, add * 0.1f * brk)).coerceAtMost(1f)
        }
      }
    }

    // 4. 转成颜色：月球是带一点暖色的灰，月海略偏蓝灰
    val out = IntArray(w * h)
    for (i in out.indices) {
      val a = alb[i]
      val m = mare[i]
      val r = (a * (238 - 10 * m)).toInt().coerceIn(0, 255)
      val g = (a * (234 - 4 * m)).toInt().coerceIn(0, 255)
      val bl = (a * (226 + 8 * m)).toInt().coerceIn(0, 255)
      out[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
    }
    return out
  }

  /** 简单的 3D 值噪声（可重复），用于月面细节。 */
  private class ValueNoise(seed: Int) {
    private val perm = IntArray(512)
    private val vals = FloatArray(256)

    init {
      val r = Random(seed)
      val p = IntArray(256) { it }
      for (i in 255 downTo 1) {
        val j = r.nextInt(i + 1)
        val t = p[i]; p[i] = p[j]; p[j] = t
      }
      for (i in 0 until 512) perm[i] = p[i and 255]
      for (i in 0 until 256) vals[i] = r.nextFloat()
    }

    private fun v(x: Int, y: Int, z: Int) = vals[perm[perm[perm[x and 255] + (y and 255)] + (z and 255)]]

    private fun s(t: Float) = t * t * (3 - 2 * t)

    fun noise(x: Float, y: Float, z: Float): Float {
      val xi = floor(x).toInt(); val yi = floor(y).toInt(); val zi = floor(z).toInt()
      val xf = s(x - xi); val yf = s(y - yi); val zf = s(z - zi)
      fun l(a: Float, b: Float, t: Float) = a + (b - a) * t
      return l(
          l(l(v(xi, yi, zi), v(xi + 1, yi, zi), xf), l(v(xi, yi + 1, zi), v(xi + 1, yi + 1, zi), xf), yf),
          l(l(v(xi, yi, zi + 1), v(xi + 1, yi, zi + 1), xf), l(v(xi, yi + 1, zi + 1), v(xi + 1, yi + 1, zi + 1), xf), yf),
          zf,
      )
    }

    fun fbm(x: Float, y: Float, z: Float, oct: Int): Float {
      var a = 0.5f; var f = 1f; var sum = 0f; var norm = 0f
      for (i in 0 until oct) {
        sum += a * noise(x * f, y * f, z * f)
        norm += a
        a *= 0.5f; f *= 2f
      }
      return sum / norm
    }
  }
}
