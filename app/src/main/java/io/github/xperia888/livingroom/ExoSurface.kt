// 文件位置：app/src/main/java/io/github/xperia888/livingroom/ExoSurface.kt
// 作用：系外行星表面"想象图"生成器（没有真实照片，按科学推测画）。
// 等距圆柱投影，经度 0° = 贴图正中 = 潮汐锁定行星永远朝着恒星的那一点。
// 种类：lava（炽热岩石+熔岩裂纹）、rock（岩石）、drysea（干燥岩石+小片水域）、
//       eyeball（眼球行星：朝恒星一面有海，背面结冰）、iceocean（冰封+一小片海）、
//       icecrack（冰壳+裂纹）、frost（灰白霜冰）、minineptune（迷你海王星）、
//       puffy（蓬松气态巨行星）、jovian（类木星气态巨行星）。

package io.github.xperia888.livingroom

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object ExoSurface {
  /**
   * 行星表面想象图（等距圆柱投影，经度 0° = 贴图正中 = 永远朝着恒星的那一点）。
   */
  fun generate(kind: String, seed: Int, redLight: Boolean = false, w: Int = 512, h: Int = 256): Bitmap {
    val noise = MoonSurface.ValueNoise(seed)
    val bandSeed = MoonSurface.ValueNoise(seed + 7)
    val px = IntArray(w * h)
    val D2R = (Math.PI / 180.0).toFloat()
    for (y in 0 until h) {
      val lat = (0.5f - (y + 0.5f) / h) * 180f
      val cl = cos(lat * D2R)
      for (x in 0 until w) {
        val lon = ((x + 0.5f) / w - 0.5f) * 360f
        val vx = cl * cos(lon * D2R)
        val vy = sin(lat * D2R)
        val vz = cl * sin(lon * D2R)
        val n = noise.fbm(vx * 4f, vy * 4f, vz * 4f, 5)
        val f = noise.fbm(vx * 14f, vy * 14f, vz * 14f, 3)
        // day = 1 在朝恒星的正中心，0 在晨昏线，负数是黑夜一面
        val day = vx
        val c: Triple<Float, Float, Float> =
            when (kind) {
              "lava" -> {
                // 炽热的黑色岩石，朝恒星的一面有暗红色的熔岩裂纹
                val crack = (1f - abs(noise.fbm(vx * 9f, vy * 9f, vz * 9f, 3) - 0.5f) * 14f).coerceIn(0f, 1f)
                val g = 0.20f + 0.12f * n
                val hot = crack * day.coerceAtLeast(0f)
                Triple(g + 0.6f * hot, g * 0.9f + 0.18f * hot, g * 0.85f)
              }
              "rock" -> {
                val g = 0.38f + 0.22f * n + 0.06f * (f - 0.5f)
                Triple(g * 1.05f, g * 0.95f, g * 0.85f)
              }
              "drysea" -> {
                // 岩石为主，朝恒星一面干燥发红，晨昏线附近有小片水域
                val g = 0.45f + 0.2f * n
                val sea = n < 0.42f && abs(day) < 0.5f
                if (sea) Triple(0.10f, 0.22f + 0.1f * f, 0.38f) else Triple(g * 1.1f, g * 0.8f, g * 0.6f)
              }
              "eyeball" -> {
                // "眼球"行星：朝恒星一面是海洋和陆地，背面结冰，再加一些云
                val ice = day < -0.15f + 0.25f * (n - 0.5f) || abs(lat) > 62f + 10f * n
                val land = n > 0.56f
                val cloud = (noise.fbm(vx * 6f + 9f, vy * 9f, vz * 6f, 4) - 0.55f) * 3f
                var col =
                    when {
                      ice -> Triple(0.86f, 0.90f, 0.95f)
                      land -> Triple(0.45f + 0.2f * f, 0.36f + 0.15f * f, 0.24f)
                      else -> Triple(0.06f, 0.20f + 0.08f * n, 0.42f + 0.1f * n)
                    }
                val cl2 = cloud.coerceIn(0f, 0.8f)
                Triple(col.first + (0.95f - col.first) * cl2, col.second + (0.95f - col.second) * cl2, col.third + (0.97f - col.third) * cl2)
              }
              "iceocean" -> {
                // 冰封的世界，朝恒星正中有一小片融化的深蓝海洋
                val sea = day > 0.82f + 0.08f * (n - 0.5f)
                if (sea) Triple(0.08f, 0.24f, 0.45f + 0.1f * f)
                else {
                  val g = 0.78f + 0.12f * n
                  Triple(g * 0.93f, g * 0.97f, g)
                }
              }
              "icecrack" -> {
                // 像木卫二：白色冰壳上布满红褐色的裂纹
                val crack = (1f - abs(noise.fbm(vx * 7f, vy * 7f, vz * 7f, 4) - 0.5f) * 25f).coerceIn(0f, 1f)
                val g = 0.82f + 0.1f * n
                Triple(g - 0.35f * crack, g - 0.45f * crack, g - 0.5f * crack)
              }
              "minineptune" -> {
                // 迷你海王星：厚厚的氢氦大气，蓝绿色、带很淡的条纹和薄雾
                val band = 0.5f + 0.5f * sin(lat * 0.11f + 1.5f * (bandSeed.fbm(vx * 3f, vy * 9f, vz * 3f, 3) - 0.5f))
                val g = 0.75f + 0.12f * band
                Triple(0.42f * g, 0.70f * g, 0.78f * g)
              }
              "puffy" -> {
                // 蓬松的气态巨行星：密度很低，颜色淡黄、条纹柔和
                val band = 0.5f + 0.5f * sin(lat * 0.16f + 2f * (bandSeed.fbm(vx * 3f, vy * 10f, vz * 3f, 3) - 0.5f))
                Triple(0.86f - 0.12f * band, 0.78f - 0.14f * band, 0.60f - 0.14f * band)
              }
              "jovian" -> {
                // 像木星一样的气态巨行星：明暗相间的云带，还有一个椭圆风暴
                val warp = 2.2f * (bandSeed.fbm(vx * 4f, vy * 12f, vz * 4f, 4) - 0.5f)
                val band = 0.5f + 0.5f * sin(lat * 0.28f + warp)
                var cc = Triple(0.80f - 0.30f * band, 0.68f - 0.30f * band, 0.52f - 0.28f * band)
                var dl = lon - 60f
                dl -= 360f * kotlin.math.floor((dl + 180f) / 360f)
                val e = sqrt((dl / 14f) * (dl / 14f) + ((lat + 20f) / 7f) * ((lat + 20f) / 7f))
                if (e < 1f) cc = Triple(0.80f, 0.45f, 0.32f)
                cc
              }
              else -> {
                // frost：又小又冷，灰白色的霜和冰
                val g = 0.62f + 0.25f * n + 0.05f * (f - 0.5f)
                Triple(g * 0.95f, g * 0.97f, g)
              }
            }
        // 红矮星的光偏红：整体稍微染一点暖色
        val r = c.first.coerceIn(0f, 1f)
        val g = (c.second * (if (redLight) 0.94f else 1f)).coerceIn(0f, 1f)
        val b = (c.third * (if (redLight) 0.9f else 1f)).coerceIn(0f, 1f)
        px[y * w + x] = (0xFF shl 24) or ((r * 255).toInt() shl 16) or ((g * 255).toInt() shl 8) or (b * 255).toInt()
      }
    }
    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
  }
}
