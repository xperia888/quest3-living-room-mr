// 文件位置：app/src/main/java/io/github/xperia888/livingroom/PlutoSurface.kt
// 作用：用代码画冥王星表面（参考 2015 年新视野号拍到的样子，等距圆柱投影，中间是经度 0°）：
//   - 淡黄褐色的底色，带细碎起伏；
//   - 著名的"心形"：左半边是又白又平的氮冰平原（斯普特尼克平原），右半边稍暗一点的冰原；
//   - 赤道附近一长条深红褐色区域（克苏鲁区），是复杂有机物"托林"的颜色；
//   - 北极一带偏灰蓝。

package io.github.xperia888.livingroom

import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object PlutoSurface {
  private const val D2R = (Math.PI / 180.0).toFloat()

  /** 到椭圆中心的"归一化距离"，经度差自动绕回 -180～180 */
  private fun ell(lat: Float, lon: Float, cLat: Float, cLon: Float, rLon: Float, rLat: Float): Float {
    var dl = lon - cLon
    dl -= 360f * floor((dl + 180f) / 360f)
    val ex = dl * cos(lat * D2R).coerceAtLeast(0.3f) / rLon
    val ey = (lat - cLat) / rLat
    return sqrt(ex * ex + ey * ey)
  }

  private fun smooth(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
  }

  fun generate(w: Int, h: Int): IntArray {
    val noise = MoonSurface.ValueNoise(2015)
    val out = IntArray(w * h)
    for (y in 0 until h) {
      val lat = (0.5f - (y + 0.5f) / h) * 180f
      val cl = cos(lat * D2R)
      for (x in 0 until w) {
        val lon = ((x + 0.5f) / w - 0.5f) * 360f
        val px = cl * cos(lon * D2R)
        val py = sin(lat * D2R)
        val pz = cl * sin(lon * D2R)
        val n = noise.fbm(px * 5f, py * 5f, pz * 5f, 5)
        val fine = noise.fbm(px * 30f, py * 30f, pz * 30f, 3)
        val wob = (noise.fbm(px * 8f + 4f, py * 8f, pz * 8f, 4) - 0.5f) * 0.9f

        // 底色：淡黄褐
        var r = 0.78f + 0.12f * (n - 0.5f)
        var g = 0.66f + 0.10f * (n - 0.5f)
        var b = 0.52f + 0.08f * (n - 0.5f)

        // 克苏鲁区：赤道附近深红褐色长条（经度约 20°～160°E）
        val cth = 1f - smooth(0.75f, 1.15f, ell(lat, lon, -8f, 95f, 70f, 18f) + wob)
        // 其他赤道暗斑（沿赤道断续分布）
        val belt = (1f - smooth(0.7f, 1.2f, ell(lat, lon, -10f, -60f, 55f, 12f) + wob)) * 0.7f
        val dark = maxOf(cth, belt)
        val mott = noise.fbm(px * 16f, py * 16f, pz * 16f, 3) - 0.5f
        r = r * (1f - dark) + (0.38f + 0.25f * mott) * dark
        g = g * (1f - dark) + (0.21f + 0.15f * mott) * dark
        b = b * (1f - dark) + (0.15f + 0.10f * mott) * dark

        // 北极：偏灰蓝
        val pole = smooth(45f, 75f, lat + wob * 20f)
        r = r * (1f - 0.35f * pole) + 0.62f * 0.35f * pole
        g = g * (1f - 0.35f * pole) + 0.62f * 0.35f * pole
        b = b * (1f - 0.35f * pole) + 0.66f * 0.35f * pole

        // 心形：左半边斯普特尼克平原（很白、很平，有淡淡的多边形纹路），右半边亮色冰原
        val sp = 1f - smooth(0.85f, 1.05f, ell(lat, lon, 18f - 0.25f * (lat - 18f).coerceAtMost(0f), 176f, 15f, 30f) + wob * 0.4f)
        val tr = (1f - smooth(0.8f, 1.15f, ell(lat, lon, 5f, -162f, 20f, 26f) + wob)) * 0.8f
        val heart = maxOf(sp, tr)
        val cells = 0.04f * (fine - 0.5f) * sp
        r = r * (1f - heart) + (0.95f + cells) * heart
        g = g * (1f - heart) + (0.92f + cells) * heart
        b = b * (1f - heart) + (0.86f + cells) * heart

        // 细节起伏（平原上更平）
        val k = 1f + 0.08f * (fine - 0.5f) * (1f - sp)
        val ri = (r * k * 255f).toInt().coerceIn(0, 255)
        val gi = (g * k * 255f).toInt().coerceIn(0, 255)
        val bi = (b * k * 255f).toInt().coerceIn(0, 255)
        out[y * w + x] = (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
      }
    }
    return out
  }
}
