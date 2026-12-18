// 文件位置：app/src/main/java/io/github/xperia888/livingroom/CelestialData.kt
// 作用：太阳、8 颗行星、矮行星冥王星和月球的科学数据、中英文名称、儿童小知识。
// 数据来源：NASA Planetary Fact Sheet（https://nssdc.gsfc.nasa.gov/planetary/factsheet/）
// 想改名称或小知识，只改这个文件就行。

package io.github.xperia888.livingroom

/** 表面贴图风格，用于程序化生成贴图。 */
enum class SurfaceStyle {
  SUN,
  MERCURY,
  VENUS,
  EARTH,
  MARS,
  JUPITER,
  SATURN,
  URANUS,
  NEPTUNE,
  MOON,
  PLUTO,
  RED_DWARF,
}

/** 一条中英双语小知识。 */
data class Fact(val zh: String, val en: String)

/** 一个天体（太阳或行星）的数据。 */
data class CelestialBody(
    val id: String,
    val nameZh: String,
    val nameEn: String,
    /** 赤道半径（千米） */
    val radiusKm: Float,
    /** 到太阳的平均距离（天文单位 AU），太阳为 0 */
    val orbitAu: Float,
    /** 公转周期（地球日） */
    val orbitPeriodDays: Float,
    /** 自转周期（小时，取正值；逆向自转由倾角大于 90° 表示） */
    val rotationPeriodHours: Float,
    /** 自转轴倾角（度）。金星 177.4° 表示"倒着转"，天王星 97.8° 表示"躺着转" */
    val axialTiltDeg: Float,
    val style: SurfaceStyle,
    val hasRings: Boolean,
    val facts: List<Fact>,
    /** 绕着转的恒星叫什么（信息卡上"离 xx 多远"） */
    val hostZh: String = "太阳",
    /** 表面是按科学推测画的想象图（没有真实照片） */
    val imagined: Boolean = false,
    /** 信息卡上的一行数据，不填就自动生成 */
    val statsOverride: String? = null,
) {
  val isSun: Boolean
    get() = orbitAu <= 0f
}

object SolarSystemCatalog {
  val SUN =
      CelestialBody(
          id = "sun",
          nameZh = "太阳",
          nameEn = "Sun",
          radiusKm = 695700f,
          orbitAu = 0f,
          orbitPeriodDays = 0f,
          rotationPeriodHours = 609.12f,
          axialTiltDeg = 7.25f,
          style = SurfaceStyle.SUN,
          hasRings = false,
          facts =
              listOf(
          Fact(
              "太阳是一颗恒星，也是离我们最近的恒星。",
              "The Sun is a star. It is the closest star to us.",
          ),
          Fact(
              "太阳非常大，里面能装下一百多万个地球！",
              "The Sun is so big that more than one million Earths could fit inside it!",
          ),
          Fact(
              "太阳光跑到地球大约需要 8 分钟。",
              "Sunlight takes about 8 minutes to reach Earth.",
          ),
              ),
      )

  val PLANETS =
      listOf(
      CelestialBody(
          id = "mercury",
          nameZh = "水星",
          nameEn = "Mercury",
          radiusKm = 2439.7f,
          orbitAu = 0.387f,
          orbitPeriodDays = 88.0f,
          rotationPeriodHours = 1407.6f,
          axialTiltDeg = 0.034f,
          style = SurfaceStyle.MERCURY,
          hasRings = false,
          facts =
              listOf(
          Fact(
              "水星是离太阳最近的行星，也是最小的行星。",
              "Mercury is the closest planet to the Sun, and the smallest planet.",
          ),
          Fact(
              "水星跑得最快，绕太阳一圈只要 88 天。",
              "Mercury is the fastest planet. It goes around the Sun in just 88 days.",
          ),
          Fact(
              "水星几乎没有空气，所以白天特别热，晚上特别冷。",
              "Mercury has almost no air, so its days are very hot and its nights are very cold.",
          ),
              ),
      ),
      CelestialBody(
          id = "venus",
          nameZh = "金星",
          nameEn = "Venus",
          radiusKm = 6051.8f,
          orbitAu = 0.723f,
          orbitPeriodDays = 224.7f,
          rotationPeriodHours = 5832.5f,
          axialTiltDeg = 177.4f,
          style = SurfaceStyle.VENUS,
          hasRings = false,
          facts =
              listOf(
          Fact(
              "金星是太阳系里最热的行星，比水星还要热！",
              "Venus is the hottest planet in our solar system, even hotter than Mercury!",
          ),
          Fact(
              "金星是倒着转的，在金星上太阳从西边升起。",
              "Venus spins backwards, so on Venus the Sun rises in the west.",
          ),
          Fact(
              "在夜空里，金星是除了月亮以外最亮的星星。",
              "Apart from the Moon, Venus is the brightest thing in the night sky.",
          ),
              ),
      ),
      CelestialBody(
          id = "earth",
          nameZh = "地球",
          nameEn = "Earth",
          radiusKm = 6371.0f,
          orbitAu = 1.0f,
          orbitPeriodDays = 365.26f,
          rotationPeriodHours = 23.93f,
          axialTiltDeg = 23.44f,
          style = SurfaceStyle.EARTH,
          hasRings = false,
          facts =
              listOf(
          Fact(
              "地球是我们的家，是目前知道的唯一有生命的星球。",
              "Earth is our home. It is the only planet we know that has life.",
          ),
          Fact(
              "地球表面大约 70% 都是水，所以从太空看是蓝色的。",
              "About 70% of Earth is covered by water, so it looks blue from space.",
          ),
          Fact(
              "地球有一颗卫星，就是我们晚上看到的月亮。",
              "Earth has one moon. It is the Moon we see at night.",
          ),
              ),
      ),
      CelestialBody(
          id = "mars",
          nameZh = "火星",
          nameEn = "Mars",
          radiusKm = 3389.5f,
          orbitAu = 1.524f,
          orbitPeriodDays = 687.0f,
          rotationPeriodHours = 24.62f,
          axialTiltDeg = 25.19f,
          style = SurfaceStyle.MARS,
          hasRings = false,
          facts =
              listOf(
          Fact(
              "火星是红色的，因为它的土里有很多铁锈。",
              "Mars is red because its soil has lots of rust in it.",
          ),
          Fact(
              "火星上有太阳系最高的火山，叫奥林匹斯山，大约有珠穆朗玛峰的两倍半那么高。",
              "Mars has the tallest volcano in the solar system, Olympus Mons. It is about two and a half times as tall as Mount Everest.",
          ),
          Fact(
              "火星有两颗小卫星，叫火卫一和火卫二。",
              "Mars has two small moons called Phobos and Deimos.",
          ),
              ),
      ),
      CelestialBody(
          id = "jupiter",
          nameZh = "木星",
          nameEn = "Jupiter",
          radiusKm = 69911f,
          orbitAu = 5.203f,
          orbitPeriodDays = 4331f,
          rotationPeriodHours = 9.93f,
          axialTiltDeg = 3.13f,
          style = SurfaceStyle.JUPITER,
          hasRings = false,
          facts =
              listOf(
          Fact(
              "木星是太阳系最大的行星，里面能装下 1000 多个地球！",
              "Jupiter is the biggest planet. More than 1,000 Earths could fit inside it!",
          ),
          Fact(
              "木星上的大红斑是一场超级大风暴，比整个地球还大。",
              "Jupiter's Great Red Spot is a giant storm that is bigger than the whole Earth.",
          ),
          Fact(
              "木星主要是由气体组成的，没有可以站立的地面。",
              "Jupiter is made mostly of gas. There is no ground to stand on.",
          ),
              ),
      ),
      CelestialBody(
          id = "saturn",
          nameZh = "土星",
          nameEn = "Saturn",
          radiusKm = 58232f,
          orbitAu = 9.537f,
          orbitPeriodDays = 10747f,
          rotationPeriodHours = 10.66f,
          axialTiltDeg = 26.73f,
          style = SurfaceStyle.SATURN,
          hasRings = true,
          facts =
              listOf(
          Fact(
              "土星有美丽的光环，光环是由无数冰块和石头组成的。",
              "Saturn has beautiful rings made of countless pieces of ice and rock.",
          ),
          Fact(
              "土星的密度比水还小，如果有一个超级大的浴缸，土星可以浮在水上！",
              "Saturn is less dense than water. In a giant bathtub, Saturn would float!",
          ),
          Fact(
              "土星是太阳系第二大的行星，仅次于木星。",
              "Saturn is the second biggest planet, after Jupiter.",
          ),
              ),
      ),
      CelestialBody(
          id = "uranus",
          nameZh = "天王星",
          nameEn = "Uranus",
          radiusKm = 25362f,
          orbitAu = 19.19f,
          orbitPeriodDays = 30589f,
          rotationPeriodHours = 17.24f,
          axialTiltDeg = 97.77f,
          style = SurfaceStyle.URANUS,
          hasRings = false,
          facts =
              listOf(
          Fact(
              "天王星是躺着转的，它的自转轴几乎倒在一边。",
              "Uranus spins on its side. It is tipped over almost all the way.",
          ),
          Fact(
              "天王星是蓝绿色的，因为它的大气里有一种叫甲烷的气体。",
              "Uranus looks blue-green because of a gas called methane in its air.",
          ),
          Fact(
              "天王星是第一颗用望远镜发现的行星。",
              "Uranus was the first planet found with a telescope.",
          ),
              ),
      ),
      CelestialBody(
          id = "neptune",
          nameZh = "海王星",
          nameEn = "Neptune",
          radiusKm = 24622f,
          orbitAu = 30.07f,
          orbitPeriodDays = 59800f,
          rotationPeriodHours = 16.11f,
          axialTiltDeg = 28.32f,
          style = SurfaceStyle.NEPTUNE,
          hasRings = false,
          facts =
              listOf(
          Fact(
              "海王星是离太阳最远的行星，绕太阳一圈要 165 年。",
              "Neptune is the farthest planet from the Sun. One trip around the Sun takes 165 years.",
          ),
          Fact(
              "海王星上的风是太阳系里最快的，比最强的台风还快得多。",
              "Neptune has the fastest winds in the solar system, much faster than the strongest hurricane on Earth.",
          ),
          Fact(
              "科学家先用数学算出海王星在哪里，然后才用望远镜找到它。",
              "Scientists used math to work out where Neptune was before they found it with a telescope.",
          ),
              ),
      ),
      // 冥王星：2006 年起归为"矮行星"，不是第 9 颗行星，名字牌上会写明
      CelestialBody(
          id = "pluto",
          nameZh = "冥王星（矮行星）",
          nameEn = "Pluto (dwarf planet)",
          radiusKm = 1188.3f,
          orbitAu = 39.48f,
          orbitPeriodDays = 90560f,
          rotationPeriodHours = 153.3f,
          axialTiltDeg = 122.5f,
          style = SurfaceStyle.PLUTO,
          hasRings = false,
          facts =
              listOf(
                  Fact(
                      "冥王星以前被叫作第九大行星，2006 年科学家把它改称为“矮行星”。",
                      "Pluto used to be called the ninth planet. In 2006 scientists renamed it a dwarf planet.",
                  ),
                  Fact(
                      "冥王星比月球还小。它表面有一大块白色的“心形”冰原。",
                      "Pluto is smaller than our Moon. It has a big white heart-shaped plain made of ice.",
                  ),
                  Fact(
                      "冥王星离太阳很远很远，绕太阳一圈要 248 年。",
                      "Pluto is very far from the Sun. One trip around the Sun takes 248 years.",
                  ),
              ),
      ),
      )

  /** 月球：地球唯一的天然卫星，绕地球转（orbitAu 填地球的距离，只用于判断"不是太阳"）。 */
  val MOON =
      CelestialBody(
          id = "moon",
          nameZh = "月球",
          nameEn = "Moon",
          radiusKm = 1737.4f,
          orbitAu = 1f,
          orbitPeriodDays = 27.32f,
          rotationPeriodHours = 655.7f,
          axialTiltDeg = 6.68f,
          style = SurfaceStyle.MOON,
          hasRings = false,
          facts =
              listOf(
                  Fact(
                      "月球绕地球转一圈大约 27 天，而且总是用同一面对着地球。",
                      "The Moon goes around Earth about every 27 days, and always shows Earth the same side.",
                  ),
                  Fact(
                      "月球上的暗色斑块叫“月海”，其实是很久以前火山熔岩凝固形成的平原，里面没有水。",
                      "The dark patches on the Moon are called \"seas\", but they are old lava plains with no water.",
                  ),
                  Fact(
                      "1969 年，宇航员第一次登上月球。月球上没有风，他们的脚印到现在可能还在。",
                      "Astronauts first walked on the Moon in 1969. There is no wind there, so their footprints may still be there.",
                  ),
              ),
      )

  /** 哈雷彗星：彗核其实是土豆形的"脏雪球"（约 15 × 8 km），这里按平均半径 5.5 km。 */
  val COMET =
      CelestialBody(
          id = "comet",
          nameZh = "哈雷彗星",
          nameEn = "Halley's Comet",
          radiusKm = 5.5f,
          orbitAu = 17.8f,
          orbitPeriodDays = 27510f,
          rotationPeriodHours = 52.8f,
          axialTiltDeg = 20f,
          style = SurfaceStyle.MERCURY,
          hasRings = false,
          statsOverride = "彗核长约 15 km · 绕太阳一圈约 76 年 · 下次回来：2061 年",
          facts =
              listOf(
                  Fact(
                      "彗星是冰、尘土和石头组成的“脏雪球”，平时又黑又小。",
                      "A comet is a \"dirty snowball\" of ice, dust and rock. Most of the time it is small and dark.",
                  ),
                  Fact(
                      "靠近太阳时，冰变成气体喷出来，形成长长的尾巴。尾巴永远背着太阳！",
                      "Near the Sun its ice turns to gas and forms long tails. The tails always point away from the Sun!",
                  ),
                  Fact(
                      "哈雷彗星大约 76 年回来一次，上次是 1986 年，下次是 2061 年。",
                      "Halley's Comet comes back about every 76 years. It last visited in 1986 and returns in 2061.",
                  ),
              ),
      )

  /** 木星半径，用于把行星大小归一化。 */
  const val LARGEST_PLANET_RADIUS_KM = 69911f
}
