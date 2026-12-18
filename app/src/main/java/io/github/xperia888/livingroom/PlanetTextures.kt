// 文件位置：app/src/main/java/io/github/xperia888/livingroom/PlanetTextures.kt
// 作用：
//   1. 读取真实星球贴图（app/src/main/assets/textures/，来自 Solar System Scope，CC BY 4.0）。
//      找不到贴图时自动退回 Textures.kt 里用代码画的表面。
//   2. 画动态效果用的贴图：太阳光晕、大气辉光、抓取冲击波、地球云层。

package io.github.xperia888.livingroom

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.util.Log
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

object PlanetTextures {
  private const val TAG = "LivingRoomSolar"

  private fun assetName(id: String): String =
      when (id) {
        "venus" -> "2k_venus_atmosphere.jpg"
        "earth" -> "2k_earth_daymap.jpg"
        // 开普勒-90 和太阳很像，借用太阳的贴图
        "kepler90" -> "2k_sun.jpg"
        else -> "2k_$id.jpg"
      }

  /** 大行星用 2048 宽，小的用 1024 宽，省显存。 */
  private fun sampleSize(id: String): Int = if (id in setOf("earth", "jupiter", "saturn")) 1 else 2

  fun load(context: Context, name: String, sample: Int = 1): Bitmap? =
      try {
        context.assets.open("textures/$name").use { input ->
          BitmapFactory.decodeStream(input, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
      } catch (t: Throwable) {
        Log.w(TAG, "texture $name not found, using procedural")
        null
      }

  /** 星球表面：优先真实贴图，否则用代码画。 */
  fun surface(context: Context, body: CelestialBody, seed: Int): Bitmap =
      load(context, assetName(body.id), sampleSize(body.id))
          ?: when (body.id) {
            "moon" -> cached(context, "moon_v1.png") { Bitmap.createBitmap(MoonSurface.generate(1024, 512), 1024, 512, Bitmap.Config.ARGB_8888) }
            "comet" -> cometSurface()
            "pluto" -> cached(context, "pluto_v1.png") { Bitmap.createBitmap(PlutoSurface.generate(1024, 512), 1024, 512, Bitmap.Config.ARGB_8888) }
            else -> ExoSystems.surface(body.id) ?: Textures.surface(body.style, seed = seed)
          }

  /** 彗核：很黑的尘土外壳（反射率只有 4%，比煤还黑），几块亮一点的冰斑和坑 */
  private fun cometSurface(w: Int = 256, h: Int = 128): Bitmap {
    val n = MoonSurface.ValueNoise(1986)
    val px = IntArray(w * h)
    for (y in 0 until h) for (x in 0 until w) {
      val lat = (0.5f - (y + 0.5f) / h) * Math.PI.toFloat()
      val lon = (x + 0.5f) / w * 2f * Math.PI.toFloat()
      val vx = kotlin.math.cos(lat) * kotlin.math.cos(lon)
      val vy = kotlin.math.sin(lat)
      val vz = kotlin.math.cos(lat) * kotlin.math.sin(lon)
      val b = n.fbm(vx * 3f, vy * 3f, vz * 3f, 5)
      val d = n.fbm(vx * 12f + 5f, vy * 12f, vz * 12f, 3)
      var v = 0.16f + 0.14f * b + 0.08f * d
      if (n.noise(vx * 6f + 9f, vy * 6f, vz * 6f) > 0.78f) v += 0.35f
      val c = (v.coerceIn(0f, 1f) * 255).toInt()
      px[y * w + x] = Color.rgb(c, (c * 0.97f).toInt(), (c * 0.93f).toInt())
    }
    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
  }

  /**
   * 用代码画的大贴图（月球、冥王星）第一次生成后存到应用缓存里，以后打开直接读，不用再算几秒。
   * 改了画法时把文件名里的版本号加一。
   */
  private fun cached(context: Context, name: String, make: () -> Bitmap): Bitmap {
    val f = java.io.File(context.cacheDir, name)
    try {
      if (f.exists()) BitmapFactory.decodeFile(f.path)?.let { return it }
    } catch (t: Throwable) {
      Log.w(TAG, "cache read failed: $name", t)
    }
    val bmp = make()
    try {
      f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    } catch (t: Throwable) {
      Log.w(TAG, "cache write failed: $name", t)
    }
    return bmp
  }

  /** 地球云层：把云图的亮度当作透明度（白云，其余透明）。没有贴图时返回 null。 */
  fun earthClouds(context: Context): Bitmap? {
    val src = load(context, "2k_earth_clouds.jpg", 2) ?: return null
    val w = src.width
    val h = src.height
    val px = IntArray(w * h)
    src.getPixels(px, 0, w, 0, 0, w, h)
    for (i in px.indices) {
      val l = Color.red(px[i])
      // 云整体淡一些（只保留约 6 成浓度），能看到更多海洋和陆地
      px[i] = Color.argb((l * 0.6f).toInt(), 255, 255, 255)
    }
    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
  }

  /**
   * 火星沙尘暴：几团半透明的赭黄色沙尘（大部分区域透明）。
   * 真实的火星沙尘暴会在几周内扩散、漂移，这里用 FlowTexture 让它们慢慢漂移和变浓变淡。
   */
  fun marsDust(width: Int = 512, height: Int = 256): Bitmap {
    val rnd = java.util.Random(5)
    val lat = FloatArray(4) { (rnd.nextFloat() - 0.5f) * 1.6f }
    val lon = FloatArray(4) { rnd.nextFloat() * 6.283f }
    val size = FloatArray(4) { 0.35f + rnd.nextFloat() * 0.35f }
    val px = IntArray(width * height)
    for (y in 0 until height) {
      val la = (0.5f - (y + 0.5f) / height) * 3.1416f
      for (x in 0 until width) {
        val lo = (x + 0.5f) / width * 6.2832f
        var a = 0f
        for (k in 0 until 4) {
          var dl = lo - lon[k]
          if (dl > 3.1416f) dl -= 6.2832f
          if (dl < -3.1416f) dl += 6.2832f
          val d = sqrt((dl * kotlin.math.cos(la)).let { it * it } + (la - lat[k]).let { it * it }) / size[k]
          a += (1f - d).coerceIn(0f, 1f)
        }
        // 边缘加一点碎云状的起伏
        val wobble = 0.75f + 0.25f * kotlin.math.sin(lo * 7f + la * 5f) * kotlin.math.sin(lo * 13f - la * 9f)
        val alpha = (a * wobble * 0.55f).coerceIn(0f, 0.55f)
        px[y * width + x] = Color.argb((alpha * 255).toInt(), 214, 160, 104)
      }
    }
    return Bitmap.createBitmap(px, width, height, Bitmap.Config.ARGB_8888)
  }

  /** 土星环：用真实的环图（一条从内到外的色带）画成正方形圆环；没有贴图时用代码画。 */
  /** 土星环的径向颜色剖面（从内到外 2048 个采样，带透明度）；缺文件时返回 null。 */
  fun saturnRingProfile(context: Context): IntArray? {
    val strip = load(context, "2k_saturn_ring_alpha.png") ?: return null
    val row = IntArray(strip.width)
    strip.getPixels(row, 0, strip.width, 0, strip.height / 2, strip.width, 1)
    return row
  }

  fun saturnRing(context: Context): Bitmap {
    val strip = load(context, "2k_saturn_ring_alpha.png") ?: return Textures.saturnRing()
    val sw = strip.width
    val sh = strip.height
    val row = IntArray(sw)
    strip.getPixels(row, 0, sw, 0, sh / 2, sw, 1)
    val size = 512
    val px = IntArray(size * size)
    val half = size / 2f
    for (y in 0 until size) {
      for (x in 0 until size) {
        val dx = (x + 0.5f - half) / half
        val dy = (y + 0.5f - half) / half
        val r = sqrt(dx * dx + dy * dy) * Textures.RING_OUTER
        if (r < Textures.RING_INNER || r > Textures.RING_OUTER) continue
        val u = (r - Textures.RING_INNER) / (Textures.RING_OUTER - Textures.RING_INNER)
        px[y * size + x] = row[min(sw - 1, (u * sw).toInt())]
      }
    }
    return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
  }

  /** 星球的代表色：取赤道附近的平均色，再提高饱和度，让冲击波颜色更鲜明。 */
  fun swatch(bmp: Bitmap): Int {
    val small = Bitmap.createScaledBitmap(bmp, 64, 32, true)
    var r = 0L
    var g = 0L
    var b = 0L
    var n = 0
    for (y in 8 until 24) for (x in 0 until 64) {
      val c = small.getPixel(x, y)
      r += Color.red(c)
      g += Color.green(c)
      b += Color.blue(c)
      n++
    }
    val hsv = FloatArray(3)
    Color.RGBToHSV((r / n).toInt(), (g / n).toInt(), (b / n).toInt(), hsv)
    hsv[1] = min(1f, hsv[1] * 1.6f + 0.15f)
    hsv[2] = max(0.85f, hsv[2])
    return Color.HSVToColor(hsv)
  }

  /**
   * 柔和的圆形光晕（太阳光晕、大气辉光）。
   *
   * @param edge 星球边缘在贴图里的半径（0..1，1 = 贴图边缘）
   * @param strength 最亮处的不透明度
   * @param falloff 越大，光晕越贴近星球边缘
   */
  fun glow(color: Int, edge: Float, strength: Float, falloff: Float, size: Int = 256): Bitmap {
    val px = IntArray(size * size)
    val half = size / 2f
    val cr = Color.red(color)
    val cg = Color.green(color)
    val cb = Color.blue(color)
    for (y in 0 until size) {
      for (x in 0 until size) {
        val dx = (x + 0.5f - half) / half
        val dy = (y + 0.5f - half) / half
        val r = sqrt(dx * dx + dy * dy)
        if (r >= 1f) continue
        val a =
            if (r < edge) {
              // 星球内部（会被星球挡住），从内向外淡入，避免边缘出现硬线
              strength * ((r - edge * 0.85f) / (edge * 0.15f)).coerceIn(0f, 1f)
            } else {
              strength * ((1f - (r - edge) / (1f - edge)).coerceIn(0f, 1f)).pow(falloff)
            }
        px[y * size + x] = Color.argb((a * 255).toInt().coerceIn(0, 255), cr, cg, cb)
      }
    }
    return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
  }

  /**
   * 日冕：不是一圈均匀的光，而是一条条长短不一的"冕流"（像花瓣一样向外伸出的光芒），
   * 中间夹着细细的放射状条纹。sunR = 太阳半径占贴图半径的比例。
   */
  fun corona(sunR: Float, seed: Int, strength: Float, size: Int = 256, red: Boolean = false): Bitmap {
    val rnd = java.util.Random(seed.toLong())
    val n = 7
    val ang = FloatArray(n) { rnd.nextFloat() * 6.2832f }
    val wid = FloatArray(n) { 0.06f + rnd.nextFloat() * 0.22f }
    val amp = FloatArray(n) { 0.6f + rnd.nextFloat() * 2.2f }
    val stri = FloatArray(96) { rnd.nextFloat() }
    val px = IntArray(size * size)
    val half = size / 2f
    for (y in 0 until size) for (x in 0 until size) {
      val dx = (x + 0.5f - half) / half
      val dy = (y + 0.5f - half) / half
      val r = sqrt(dx * dx + dy * dy)
      if (r >= 1f) continue
      val th = kotlin.math.atan2(dy, dx)
      var k = 0.5f
      for (i in 0 until n) {
        var d = th - ang[i]
        d -= 6.2832f * Math.round(d / 6.2832f)
        k += amp[i] * kotlin.math.exp(-(d * d) / (wid[i] * wid[i]))
      }
      // 细放射条纹（按角度插值，平滑）
      val f = (th + 3.14159f) / 6.2832f * stri.size
      val i0 = f.toInt() % stri.size
      val i1 = (i0 + 1) % stri.size
      val fr = f - f.toInt()
      val st = 0.75f + 0.5f * (stri[i0] * (1 - fr) + stri[i1] * fr)
      val out = (r - sunR).coerceAtLeast(0f)
      var a = strength * kotlin.math.exp(-out / (0.06f * k)) * st
      // 太阳边缘以内淡入（会被太阳挡住），外边缘淡出到 0
      a *= ((r - sunR * 0.85f) / (sunR * 0.15f)).coerceIn(0f, 1f)
      a *= ((1f - r) / 0.25f).coerceIn(0f, 1f)
      val warm = (out / 0.3f).coerceIn(0f, 1f)
      px[y * size + x] =
          if (red) Color.argb((a * 255).toInt().coerceIn(0, 255), 255, (150 - 70 * warm).toInt(), (90 - 60 * warm).toInt())
          else Color.argb((a * 255).toInt().coerceIn(0, 255), 255, (238 - 60 * warm).toInt(), (205 - 120 * warm).toInt())
    }
    return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
  }

  /** 冲击波圆环：外圈一道亮边（中心偏白），向内拖出一段渐淡的尾迹，中间透明。 */
  fun shockwave(color: Int, size: Int = 256): Bitmap {
    val px = IntArray(size * size)
    val half = size / 2f
    for (y in 0 until size) {
      for (x in 0 until size) {
        val dx = (x + 0.5f - half) / half
        val dy = (y + 0.5f - half) / half
        val r = sqrt(dx * dx + dy * dy)
        if (r >= 1f) continue
        val band = exp(-((r - 0.9f) / 0.045f).let { it * it })
        val trail = if (r < 0.9f) ((r - 0.45f) / 0.45f).coerceIn(0f, 1f).pow(2f) * 0.45f else 0f
        val a = (band + trail).coerceIn(0f, 1f)
        val whiten = band * 0.55f
        val cr = (Color.red(color) + (255 - Color.red(color)) * whiten).toInt()
        val cg = (Color.green(color) + (255 - Color.green(color)) * whiten).toInt()
        val cb = (Color.blue(color) + (255 - Color.blue(color)) * whiten).toInt()
        px[y * size + x] = Color.argb((a * 255).toInt(), cr, cg, cb)
      }
    }
    return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
  }

  /** 各星球大气辉光的颜色；没有明显大气的返回 null。 */
  fun atmosphereColor(id: String): Int? =
      when (id) {
        "venus" -> Color.rgb(255, 226, 160)
        "earth" -> Color.rgb(110, 170, 255)
        "mars" -> Color.rgb(255, 150, 110)
        "jupiter" -> Color.rgb(255, 220, 180)
        "saturn" -> Color.rgb(255, 230, 170)
        "uranus" -> Color.rgb(160, 240, 255)
        "neptune" -> Color.rgb(110, 150, 255)
        else -> null
      }
}
