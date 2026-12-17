// 文件位置：app/src/main/java/io/github/xperia888/livingroom/SolarLayout.kt
// 作用：根据地板上可用的圆形区域半径 R（米），算出太阳和每颗行星的大小、轨道半径、
//      公转/自转速度。大小和距离都"不按真实比例"，但保持顺序和相对感觉：
//      - 行星直径按 sqrt(真实半径) 压缩，木星最大、水星最小；
//      - 轨道间距一半平均分配，一半按 sqrt(AU) 的差值分配，避免外侧行星挤出房间。

package io.github.xperia888.livingroom

import kotlin.math.max
import kotlin.math.sqrt

data class PlanetLayout(
    val body: CelestialBody,
    /** 在轨道上时的直径（米） */
    val diameter: Float,
    /** 被抓起来观察时的直径（米） */
    val inspectDiameter: Float,
    /** 轨道半径（米），太阳为 0 */
    val orbitRadius: Float,
    /** 绕太阳一圈需要的秒数，太阳为 0 */
    val orbitSeconds: Float,
    /** 自转一圈需要的秒数 */
    val spinSeconds: Float,
    /** 初始角度（弧度） */
    val startAngle: Float,
)

data class SystemLayout(
    val radius: Float,
    val sun: PlanetLayout,
    val planets: List<PlanetLayout>,
) {
  /** 最外面一颗行星占到的半径（含土星环），用来检查是否放得下 */
  val outerExtent: Float
    get() = planets.last().orbitRadius + extentOf(planets.last().body, planets.last().diameter)
}

object SolarLayout {
  const val MIN_RADIUS = 0.8f
  const val MAX_RADIUS = 1.8f
  private const val SMALLEST_D = 0.04f
  private const val LARGEST_D = 0.16f
  private const val SUN_D = 0.24f
  private const val MIN_GAP = 0.025f
  private const val GOLDEN_ANGLE = 2.39996f

  /**
   * 通用布局：给任意一颗恒星和它的行星（按离恒星从近到远排）算大小和轨道。
   * 太阳系用默认参数；其他星系（如开普勒-90）也可以用。
   */
  fun compute(
      radius: Float,
      planets: List<CelestialBody> = SolarSystemCatalog.PLANETS,
      star: CelestialBody = SolarSystemCatalog.SUN,
  ): SystemLayout {
    val r = radius.coerceIn(MIN_RADIUS, MAX_RADIUS)
    var scale = lerp(0.6f, 1f, invLerp(MIN_RADIUS, MAX_RADIUS, r))
    var result: SystemLayout? = null
    for (attempt in 0 until 12) {
      val layout = tryLayout(r, scale, planets, star)
      if (layout != null) {
        result = layout
        break
      }
      scale *= 0.9f
    }
    return result ?: tryLayout(r, scale, planets, star, force = true)!!
  }

  private fun tryLayout(
      r: Float,
      scale: Float,
      allPlanets: List<CelestialBody>,
      star: CelestialBody,
      force: Boolean = false,
  ): SystemLayout? {
    // 冥王星不参与间距分配（否则所有行星都要缩小），放在海王星外面一点
    val planets = allPlanets.filter { it.id != "pluto" }
    val n = planets.size
    val ds = planets.map { diameterOf(it, scale) }
    val ext = planets.mapIndexed { i, p -> extentOf(p, ds[i]) }
    val sunD = SUN_D * scale

    val first = sunD / 2f + 0.06f + ext[0]
    val last = r - 0.05f - ext[n - 1]
    var occupied = 0f
    for (i in 0 until n - 1) occupied += ext[i] + ext[i + 1]
    val free = (last - first) - occupied
    if (free < MIN_GAP * (n - 1) && !force) return null

    val sq = planets.map { sqrt(it.orbitAu) }
    val span = sq.last() - sq.first()
    val weights = (0 until n - 1).map { i -> 0.5f / (n - 1) + 0.5f * (sq[i + 1] - sq[i]) / span }
    val gaps = weights.map { max(0f, free) * it }
    if (!force && gaps.any { it < MIN_GAP }) return null

    val orbits = FloatArray(n)
    orbits[0] = first
    for (i in 1 until n) orbits[i] = orbits[i - 1] + ext[i - 1] + ext[i] + gaps[i - 1]

    val list =
        planets.mapIndexed { i, p ->
          PlanetLayout(
              body = p,
              diameter = ds[i],
              inspectDiameter = inspectDiameterOf(p),
              orbitRadius = orbits[i],
              orbitSeconds = 30f * sqrt(p.orbitPeriodDays / 365.26f),
              spinSeconds = spinSecondsOf(p),
              startAngle = (i + 1) * GOLDEN_ANGLE,
          )
        }
    val withPluto =
        allPlanets.firstOrNull { it.id == "pluto" }?.let { p ->
          val d = diameterOf(p, scale)
          list +
              PlanetLayout(
                  body = p,
                  diameter = d,
                  inspectDiameter = inspectDiameterOf(p),
                  orbitRadius = orbits[n - 1] + ext[n - 1] + d / 2f + 0.06f,
                  orbitSeconds = 30f * sqrt(p.orbitPeriodDays / 365.26f),
                  spinSeconds = spinSecondsOf(p),
                  startAngle = (n + 1) * GOLDEN_ANGLE,
              )
        } ?: list
    val sun =
        PlanetLayout(
            body = star,
            diameter = sunD,
            inspectDiameter = 0.32f,
            orbitRadius = 0f,
            orbitSeconds = 0f,
            spinSeconds = spinSecondsOf(star),
            startAngle = 0f,
        )
    return SystemLayout(r, sun, withPluto)
  }

  private fun k(p: CelestialBody) = sqrt(p.radiusKm / SolarSystemCatalog.LARGEST_PLANET_RADIUS_KM)

  private fun diameterOf(p: CelestialBody, scale: Float): Float {
    // 冥王星比水星还小，单独给一个最小尺寸
    if (p.id == "pluto") return SMALLEST_D * 0.75f * scale
    // 水星 k≈0.19，木星 k=1；把 k 线性映射到 [最小, 最大] 直径
    val kMin = sqrt(2439.7f / SolarSystemCatalog.LARGEST_PLANET_RADIUS_KM)
    val t = invLerp(kMin, 1f, k(p))
    return lerp(SMALLEST_D, LARGEST_D, t) * scale
  }

  private fun inspectDiameterOf(p: CelestialBody): Float = lerp(0.12f, 0.28f, k(p))

  private fun spinSecondsOf(p: CelestialBody): Float =
      // 地球约 20 秒转一圈（以前 6 秒，看起来像飞速旋转）；其他星球按真实自转周期的平方根缩放
      (20f * sqrt(p.rotationPeriodHours / 23.93f)).coerceIn(8f, 90f)

  fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

  fun invLerp(a: Float, b: Float, v: Float) = ((v - a) / (b - a)).coerceIn(0f, 1f)
}

/** 行星在水平面上占据的半宽：土星算上光环。 */
fun extentOf(p: CelestialBody, diameter: Float): Float =
    if (p.hasRings) diameter / 2f * Textures.RING_OUTER else diameter / 2f

