// 文件位置：app/src/main/java/io/github/xperia888/livingroom/ExoSystems.kt
// 作用：更多真实的系外行星系统（数据来自 NASA Exoplanet Archive）：
//   - 开普勒-90：一颗和太阳差不多的恒星，有 8 颗行星——和我们的太阳系一样多；
//   - 比邻星：离太阳最近的恒星（4.2 光年），一颗红矮星，有 2 颗已确认的行星。
// 这些行星没有真实照片，表面是按科学推测画的"想象图"。

package io.github.xperia888.livingroom

import android.graphics.Bitmap

object ExoSystems {
  private const val EARTH_R = 6371f

  private fun planet(
      id: String,
      nameZh: String,
      nameEn: String,
      radiusEarth: Float,
      au: Float,
      days: Float,
      host: String,
      facts: List<Fact>,
      spinHours: Float = 24f,
  ) =
      CelestialBody(
          id = id,
          nameZh = nameZh,
          nameEn = nameEn,
          radiusKm = radiusEarth * EARTH_R,
          orbitAu = au,
          orbitPeriodDays = days,
          rotationPeriodHours = spinHours,
          axialTiltDeg = 0f,
          style = SurfaceStyle.MERCURY,
          hasRings = false,
          facts = facts,
          hostZh = host,
          imagined = true,
      )

  // ------------------------------------------------------------------ 开普勒-90

  val KEPLER90_STAR =
      CelestialBody(
          id = "kepler90",
          nameZh = "开普勒-90",
          nameEn = "Kepler-90",
          radiusKm = 1.2f * 695700f,
          orbitAu = 0f,
          orbitPeriodDays = 0f,
          rotationPeriodHours = 600f,
          axialTiltDeg = 0f,
          style = SurfaceStyle.SUN,
          hasRings = false,
          statsOverride = "比太阳大一点、热一点 · 离地球约 2,800 光年",
          facts =
              listOf(
                  Fact("开普勒-90 是一颗和太阳很像的恒星，只是大一点、热一点。", "Kepler-90 is a star a lot like our Sun, just a bit bigger and hotter."),
                  Fact("它有 8 颗行星，和我们的太阳系一样多！", "It has 8 planets, the same number as our Solar System!"),
                  Fact("它离我们大约 2,800 光年，非常非常远。", "It is about 2,800 light-years away, very very far."),
              ),
      )

  private const val K = "开普勒-90"

  val KEPLER90_PLANETS =
      listOf(
          planet("kepler90b", "开普勒-90b", "Kepler-90b", 1.31f, 0.074f, 7.01f, K,
              listOf(
                  Fact("离恒星最近，一年只有 7 天，表面非常热。", "Closest to its star. A year is only 7 days, and it is very hot."),
                  Fact("比地球大一点，是一颗“超级地球”。", "A little bigger than Earth. It is called a super-Earth."),
              )),
          planet("kepler90c", "开普勒-90c", "Kepler-90c", 1.18f, 0.089f, 8.72f, K,
              listOf(
                  Fact("一颗炽热的岩石行星，一年不到 9 天。", "A hot rocky planet. A year is less than 9 days."),
                  Fact("它和 b 挨得很近，就像一对兄弟。", "It orbits very close to planet b, like a pair of brothers."),
              )),
          planet("kepler90i", "开普勒-90i", "Kepler-90i", 1.32f, 0.107f, 14.45f, K,
              listOf(
                  Fact("2017 年，人工智能在望远镜数据里找到了它！", "In 2017, artificial intelligence found this planet in telescope data!"),
                  Fact("有了它，开普勒-90 才凑齐 8 颗行星。", "Finding it made Kepler-90's planet count reach eight."),
              )),
          planet("kepler90d", "开普勒-90d", "Kepler-90d", 2.88f, 0.32f, 59.7f, K,
              listOf(
                  Fact("一颗“迷你海王星”，外面包着厚厚的气体。", "A mini-Neptune wrapped in thick gas."),
                  Fact("大小约是地球的 3 倍。", "It is about 3 times as wide as Earth."),
              )),
          planet("kepler90e", "开普勒-90e", "Kepler-90e", 2.67f, 0.42f, 91.9f, K,
              listOf(
                  Fact("也是一颗迷你海王星，一年约 92 天。", "Another mini-Neptune. A year is about 92 days."),
                  Fact("太阳系里没有这种大小的行星。", "Our Solar System has no planet of this size."),
              )),
          planet("kepler90f", "开普勒-90f", "Kepler-90f", 2.89f, 0.48f, 124.9f, K,
              listOf(
                  Fact("迷你海王星三兄弟里最外面的一颗。", "The outermost of three mini-Neptune siblings."),
                  Fact("一年约 125 天，比地球的一年短。", "A year is about 125 days, shorter than Earth's."),
              )),
          planet("kepler90g", "开普勒-90g", "Kepler-90g", 8.13f, 0.71f, 210.6f, K,
              listOf(
                  Fact("一颗很“蓬松”的气态巨行星，个头大但很轻。", "A very puffy gas giant: big but light."),
                  Fact("它的密度比棉花糖还小得多。", "It is much less dense than a marshmallow."),
              )),
          planet("kepler90h", "开普勒-90h", "Kepler-90h", 11.32f, 1.01f, 331.6f, K,
              listOf(
                  Fact("最大的一颗，大小和木星差不多。", "The biggest one, about the size of Jupiter."),
                  Fact("它离恒星的距离和地球离太阳差不多，一年约 332 天。", "It is about as far from its star as Earth is from the Sun. A year is about 332 days."),
              )),
      )

  fun kepler90Layout(): SystemLayout {
    val l = SolarLayout.compute(1.0f, KEPLER90_PLANETS, KEPLER90_STAR)
    // 内圈行星一年才几天，按太阳系的速度会转得太快：最里面的 b 12 秒一圈，最外面的 h 约 80 秒
    return l.copy(planets = l.planets.map { it.copy(orbitSeconds = 12f * kotlin.math.sqrt(it.body.orbitPeriodDays / 7f)) })
  }

  // ------------------------------------------------------------------ 比邻星

  val PROXIMA_STAR =
      CelestialBody(
          id = "proxima",
          nameZh = "比邻星",
          nameEn = "Proxima Centauri",
          radiusKm = 0.154f * 695700f,
          orbitAu = 0f,
          orbitPeriodDays = 0f,
          rotationPeriodHours = 83f * 24f,
          axialTiltDeg = 0f,
          style = SurfaceStyle.RED_DWARF,
          hasRings = false,
          statsOverride = "离太阳最近的恒星 · 离地球约 4.2 光年 · 一颗小小的红矮星",
          facts =
              listOf(
                  Fact("比邻星是离太阳最近的恒星，光从那里到地球要 4 年多。", "Proxima Centauri is the closest star to the Sun. Its light takes over 4 years to reach us."),
                  Fact("它太暗了，只用眼睛看不见。", "It is too dim to see with our eyes alone."),
                  Fact("它旁边还有两颗明亮的恒星：南门二 A 和 B。", "It has two bright neighbor stars: Alpha Centauri A and B."),
              ),
      )

  private const val P = "比邻星"

  val PROXIMA_PLANETS =
      listOf(
          planet("proximad", "比邻星 d", "Proxima d", 0.81f, 0.029f, 5.12f, P,
              listOf(
                  Fact("2022 年才发现，是已知最轻的系外行星之一。", "Found in 2022, one of the lightest exoplanets known."),
                  Fact("离恒星很近，一年只有 5 天，可能很热。", "It is close to its star. A year is just 5 days, so it may be hot."),
              ),
              spinHours = 5.12f * 24f),
          planet("proximab", "比邻星 b", "Proxima b", 1.07f, 0.0485f, 11.19f, P,
              listOf(
                  Fact("它在“宜居带”里，表面也许有液态水。", "It is in the habitable zone and might have liquid water."),
                  Fact("它是离我们最近的系外行星，一年只有 11 天。", "It is the closest exoplanet to us. A year is only 11 days."),
              ),
              spinHours = 11.19f * 24f),
      )

  /** 比邻星只有两颗行星：轨道按真实比例线性排开，行星稍大一点方便看。 */
  fun proximaLayout(): SystemLayout {
    val maxAu = PROXIMA_PLANETS.last().orbitAu
    val list =
        PROXIMA_PLANETS.mapIndexed { i, p ->
          PlanetLayout(
              body = p,
              diameter = 0.05f * p.radiusKm / EARTH_R,
              inspectDiameter = 0.16f,
              orbitRadius = 0.18f + p.orbitAu / maxAu * 0.5f,
              orbitSeconds = p.orbitPeriodDays * 5f,
              spinSeconds = p.orbitPeriodDays * 5f,
              startAngle = 1f + i * 2.39996f,
          )
        }
    val star = PlanetLayout(PROXIMA_STAR, 0.14f, 0.26f, 0f, 0f, 30f, 0f)
    return SystemLayout(1.0f, star, list)
  }

  // ------------------------------------------------------------------ 表面

  private val KIND =
      mapOf(
          "kepler90b" to "lava",
          "kepler90c" to "rock",
          "kepler90i" to "lava",
          "kepler90d" to "minineptune",
          "kepler90e" to "minineptune",
          "kepler90f" to "minineptune",
          "kepler90g" to "puffy",
          "kepler90h" to "jovian",
          "proximad" to "rock",
          "proximab" to "eyeball",
      )

  /** 系外行星都是潮汐锁定吗（一面永远朝恒星） */
  fun isLocked(id: String) = Trappist.isTrappistPlanet(id) || id.startsWith("proxima") && id != "proxima"

  /** 系外行星的想象图；不是系外行星返回 null */
  fun surface(id: String): Bitmap? =
      when {
        Trappist.isTrappistPlanet(id) -> Trappist.surface(id)
        id.startsWith("proxima") && id != "proxima" -> ExoSurface.generate(KIND[id] ?: "rock", id.hashCode(), redLight = true)
        KIND.containsKey(id) -> ExoSurface.generate(KIND[id]!!, id.hashCode())
        else -> null
      }

}
