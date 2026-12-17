// 文件位置：app/src/main/java/io/github/xperia888/livingroom/Trappist.kt
// 作用：TRAPPIST-1 星系——一颗红矮星和 7 颗大小和地球差不多的岩石行星。
// 数据来源：NASA Exoplanet Archive / Agol et al. 2021（行星半径、轨道半长轴、公转周期）。
// 这些行星没有真实照片，表面是按科学推测画的"想象图"，信息卡上会写明。
// 7 颗行星都被潮汐锁定：一面永远朝着恒星（白天），另一面永远是黑夜。

package io.github.xperia888.livingroom

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object Trappist {
  private const val EARTH_R = 6371f
  private const val HOST = "TRAPPIST-1"

  val STAR =
      CelestialBody(
          id = "trappist1",
          nameZh = "TRAPPIST-1",
          nameEn = "red dwarf star",
          radiusKm = 0.1192f * 695700f,
          orbitAu = 0f,
          orbitPeriodDays = 0f,
          rotationPeriodHours = 3.3f * 24f,
          axialTiltDeg = 0f,
          style = SurfaceStyle.RED_DWARF,
          hasRings = false,
          statsOverride = "直径约 166,000 km · 离地球约 40 光年 · 温度只有太阳的一半左右",
          facts =
              listOf(
                  Fact(
                      "TRAPPIST-1 是一颗红矮星，比太阳小得多、冷得多，只比木星大一点。",
                      "TRAPPIST-1 is a red dwarf star. It is much smaller and cooler than the Sun, only a bit bigger than Jupiter.",
                  ),
                  Fact(
                      "它离我们大约 40 光年，光要走 40 年才能从那里到达地球。",
                      "It is about 40 light-years away. Its light takes 40 years to reach us.",
                  ),
                  Fact(
                      "它常常突然闪亮一下，这叫“耀斑”。",
                      "It often flares up suddenly. These bright bursts are called flares.",
                  ),
              ),
      )

  private fun planet(
      letter: String,
      radiusEarth: Float,
      au: Float,
      days: Float,
      facts: List<Fact>,
  ) =
      CelestialBody(
          id = "trappist1$letter",
          nameZh = "TRAPPIST-1$letter",
          nameEn = "planet $letter",
          radiusKm = radiusEarth * EARTH_R,
          orbitAu = au,
          orbitPeriodDays = days,
          rotationPeriodHours = days * 24f,
          axialTiltDeg = 0f,
          style = SurfaceStyle.MERCURY,
          hasRings = false,
          facts = facts,
          hostZh = HOST,
          imagined = true,
      )

  val PLANETS =
      listOf(
          planet(
              "b", 1.116f, 0.01154f, 1.51f,
              listOf(
                  Fact("离恒星最近，一年只有一天半！", "It is closest to its star. A year there is only one and a half days!"),
                  Fact("韦布太空望远镜测到它白天很热，可能没有厚厚的大气层。", "The Webb telescope found its day side is very hot. It may have no thick air."),
              ),
          ),
          planet(
              "c", 1.097f, 0.01580f, 2.42f,
              listOf(
                  Fact("大小和地球差不多，是一颗岩石行星。", "It is a rocky planet about the size of Earth."),
                  Fact("科学家发现它没有像金星那样厚的二氧化碳大气。", "Scientists found it does not have thick carbon dioxide air like Venus."),
              ),
          ),
          planet(
              "d", 0.788f, 0.02227f, 4.05f,
              listOf(
                  Fact("7 颗行星里第二小的一颗，比地球小一些。", "The second smallest of the seven, a bit smaller than Earth."),
                  Fact("它在“宜居带”的内侧边缘，可能有点太热。", "It sits at the inner edge of the habitable zone, maybe a little too warm."),
              ),
          ),
          planet(
              "e", 0.920f, 0.02925f, 6.10f,
              listOf(
                  Fact("在“宜居带”里，大小和密度都很像地球，表面也许有液态水。", "It is in the habitable zone and is very Earth-like. It might have liquid water."),
                  Fact("它一面永远是白天，另一面永远是黑夜。", "One side always has daytime, and the other side always has night."),
              ),
          ),
          planet(
              "f", 1.045f, 0.03849f, 9.21f,
              listOf(
                  Fact("在“宜居带”里，可能是一颗被冰覆盖、冰下有海洋的行星。", "It is in the habitable zone. It may be covered in ice with an ocean underneath."),
                  Fact("从它上面看，邻居行星有时比我们看到的月亮还大。", "From here, neighbor planets can look bigger than our Moon looks to us."),
              ),
          ),
          planet(
              "g", 1.129f, 0.04683f, 12.35f,
              listOf(
                  Fact("7 颗行星里最大的一颗，比地球大一点。", "The biggest of the seven, a little bigger than Earth."),
                  Fact("离恒星比较远，表面很可能结满了冰。", "It is farther from its star, so its surface is probably icy."),
              ),
          ),
          planet(
              "h", 0.755f, 0.06189f, 18.77f,
              listOf(
                  Fact("最外面、也是最小的一颗，非常冷。", "The outermost and smallest planet. It is very cold."),
                  Fact("7 颗行星都挤在一起，比水星离太阳还近得多。", "All seven planets are packed closer to their star than Mercury is to our Sun."),
              ),
          ),
      )

  /** 俯瞰布局：轨道半径按真实比例（线性）排开，行星大小按真实半径比例。 */
  fun layout(): SystemLayout {
    val starD = 0.15f
    val maxAu = PLANETS.last().orbitAu
    val list =
        PLANETS.mapIndexed { i, p ->
          PlanetLayout(
              body = p,
              diameter = 0.042f * p.radiusKm / EARTH_R,
              inspectDiameter = 0.16f,
              orbitRadius = 0.10f + p.orbitAu / maxAu * 0.95f,
              // 每个地球日 = 5 秒：最里面的 b 7.6 秒一圈，最外面的 h 约 94 秒
              orbitSeconds = p.orbitPeriodDays * 5f,
              spinSeconds = p.orbitPeriodDays * 5f,
              startAngle = i * 2.39996f,
          )
        }
    val star =
        PlanetLayout(
            body = STAR,
            diameter = starD,
            inspectDiameter = 0.28f,
            orbitRadius = 0f,
            orbitSeconds = 0f,
            spinSeconds = 30f,
            startAngle = 0f,
        )
    return SystemLayout(1.0f, star, list)
  }

  fun isTrappistPlanet(id: String) = id.startsWith("trappist1") && id.length > "trappist1".length

  /**
   * 行星表面想象图（等距圆柱投影，经度 0° = 贴图正中 = 永远朝着恒星的那一点）。
   */
  fun surface(id: String, w: Int = 512, h: Int = 256): Bitmap {
    val noise = MoonSurface.ValueNoise(id.hashCode())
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
            when (id) {
              "trappist1b" -> {
                // 炽热的黑色岩石，朝恒星的一面有暗红色的熔岩裂纹
                val crack = (1f - abs(noise.fbm(vx * 9f, vy * 9f, vz * 9f, 3) - 0.5f) * 14f).coerceIn(0f, 1f)
                val g = 0.20f + 0.12f * n
                val hot = crack * day.coerceAtLeast(0f)
                Triple(g + 0.6f * hot, g * 0.9f + 0.18f * hot, g * 0.85f)
              }
              "trappist1c" -> {
                val g = 0.38f + 0.22f * n + 0.06f * (f - 0.5f)
                Triple(g * 1.05f, g * 0.95f, g * 0.85f)
              }
              "trappist1d" -> {
                // 岩石为主，朝恒星一面干燥发红，晨昏线附近有小片水域
                val g = 0.45f + 0.2f * n
                val sea = n < 0.42f && abs(day) < 0.5f
                if (sea) Triple(0.10f, 0.22f + 0.1f * f, 0.38f) else Triple(g * 1.1f, g * 0.8f, g * 0.6f)
              }
              "trappist1e" -> {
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
              "trappist1f" -> {
                // 冰封的世界，朝恒星正中有一小片融化的深蓝海洋
                val sea = day > 0.82f + 0.08f * (n - 0.5f)
                if (sea) Triple(0.08f, 0.24f, 0.45f + 0.1f * f)
                else {
                  val g = 0.78f + 0.12f * n
                  Triple(g * 0.93f, g * 0.97f, g)
                }
              }
              "trappist1g" -> {
                // 像木卫二：白色冰壳上布满红褐色的裂纹
                val crack = (1f - abs(noise.fbm(vx * 7f, vy * 7f, vz * 7f, 4) - 0.5f) * 25f).coerceIn(0f, 1f)
                val g = 0.82f + 0.1f * n
                Triple(g - 0.35f * crack, g - 0.45f * crack, g - 0.5f * crack)
              }
              else -> {
                // h：又小又冷，灰白色的霜和冰
                val g = 0.62f + 0.25f * n + 0.05f * (f - 0.5f)
                Triple(g * 0.95f, g * 0.97f, g)
              }
            }
        // 红矮星的光偏红：整体稍微染一点暖色
        val r = (c.first * 1.0f).coerceIn(0f, 1f)
        val g = (c.second * 0.94f).coerceIn(0f, 1f)
        val b = (c.third * 0.9f).coerceIn(0f, 1f)
        px[y * w + x] = (0xFF shl 24) or ((r * 255).toInt() shl 16) or ((g * 255).toInt() shl 8) or (b * 255).toInt()
      }
    }
    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
  }
}
