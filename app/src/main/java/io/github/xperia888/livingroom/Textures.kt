// 文件位置：app/src/main/java/io/github/xperia888/livingroom/Textures.kt
// 作用：在运行时用代码"画"出所有贴图，不需要任何图片素材：
//   - 太阳和行星表面（木星大红斑、地球海陆和云、火星极冠……）
//   - 土星环（带卡西尼缝，中间透明）
//   - 地板上的轨道线
//   - 行星头顶的中英文名牌
//   - 知识卡片、提示牌（文字自动换行）

package io.github.xperia888.livingroom

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

object Textures {

  // ---------- 行星表面 ----------

  /** 等距圆柱投影（经纬度）贴图，宽:高 = 2:1。 */
  fun surface(style: SurfaceStyle, width: Int = 512, height: Int = 256, seed: Int = 0): Bitmap {
    val pixels = IntArray(width * height)
    val off = seed * 17.31f
    for (y in 0 until height) {
      // 图片第 0 行是北极
      val lat = (0.5f - (y + 0.5f) / height) * PI.toFloat()
      val cosLat = cos(lat)
      val sinLat = sin(lat)
      for (x in 0 until width) {
        val lon = (x + 0.5f) / width * 2f * PI.toFloat()
        // 球面上的 3D 点：用 3D 噪声采样，贴图左右没有接缝，两极也不会被拉伸
        val px = cosLat * cos(lon) + off
        val py = sinLat + off * 0.7f
        val pz = cosLat * sin(lon) + off * 1.3f
        pixels[y * width + x] = shade(style, px, py, pz, lat, lon)
      }
    }
    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
  }

  private fun shade(s: SurfaceStyle, x: Float, y: Float, z: Float, lat: Float, lon: Float): Int =
      when (s) {
        SurfaceStyle.SUN -> {
          val n = fbm(x * 6, y * 6, z * 6, 4)
          val spots = fbm(x * 2 + 5, y * 2, z * 2, 3)
          var c = mix(rgb(1.00f, 0.62f, 0.15f), rgb(1.00f, 0.92f, 0.55f), n)
          if (spots > 0.72f) c = scale(c, 0.75f) // 太阳黑子（简化）
          c
        }
        SurfaceStyle.RED_DWARF -> {
          val n = fbm(x * 6, y * 6, z * 6, 4)
          mix(rgb(0.85f, 0.22f, 0.05f), rgb(1.00f, 0.55f, 0.25f), n)
        }
        SurfaceStyle.PLUTO -> mix(rgb(0.62f, 0.50f, 0.38f), rgb(0.90f, 0.82f, 0.70f), fbm(x * 4, y * 4, z * 4, 4))
        SurfaceStyle.MOON -> {
          // 浅灰色高地 + 大片暗色"月海" + 环形山
          val n = fbm(x * 5, y * 5, z * 5, 5)
          val maria = fbm(x * 1.6f + 7, y * 1.6f + 2, z * 1.6f, 3)
          val crater = abs(fbm(x * 11 + 3, y * 11 + 3, z * 11 + 3, 3) - 0.5f)
          var c = mix(rgb(0.52f, 0.51f, 0.49f), rgb(0.78f, 0.77f, 0.75f), n)
          if (maria > 0.56f && y > -0.3f) c = scale(c, 0.62f)
          if (crater < 0.035f) c = scale(c, 0.82f) else if (crater < 0.05f) c = scale(c, 1.08f)
          c
        }
        SurfaceStyle.MERCURY -> {
          val n = fbm(x * 4, y * 4, z * 4, 5)
          val crater = abs(fbm(x * 9 + 3, y * 9 + 3, z * 9 + 3, 3) - 0.5f)
          var c = mix(rgb(0.35f, 0.33f, 0.31f), rgb(0.68f, 0.65f, 0.62f), n)
          if (crater < 0.04f) c = scale(c, 0.8f)
          c
        }
        SurfaceStyle.VENUS -> {
          // 厚厚的黄色云层
          val swirl = fbm(x * 3, y * 3, z * 3, 4)
          val bands = 0.5f + 0.5f * sin(lat * 10f + swirl * 4f)
          mix(rgb(0.80f, 0.64f, 0.38f), rgb(0.93f, 0.82f, 0.55f), bands * 0.6f + swirl * 0.4f)
        }
        SurfaceStyle.EARTH -> earth(x, y, z, lat)
        SurfaceStyle.MARS -> {
          val absLat = abs(lat) * RAD2DEG
          val n = fbm(x * 3, y * 3, z * 3, 5)
          var c = mix(rgb(0.45f, 0.20f, 0.10f), rgb(0.76f, 0.36f, 0.18f), clamp01(n * 1.6f - 0.2f))
          c = mix(c, rgb(0.85f, 0.55f, 0.35f), clamp01((n - 0.6f) * 3f))
          if (absLat > 80f) c = rgb(0.95f, 0.93f, 0.90f) // 极冠
          c
        }
        SurfaceStyle.JUPITER -> jupiter(x, y, z, lat, lon)
        SurfaceStyle.SATURN -> {
          val t = fbm(x * 4, y * 4, z * 4, 3) - 0.5f
          val band = sin(lat * 12f + t * 1.2f)
          mix(rgb(0.80f, 0.68f, 0.48f), rgb(0.94f, 0.87f, 0.68f), 0.5f + 0.5f * band)
        }
        SurfaceStyle.URANUS -> {
          val band = sin(lat * 8f + (fbm(x * 3, y * 3, z * 3, 3) - 0.5f))
          mix(rgb(0.55f, 0.80f, 0.84f), rgb(0.62f, 0.86f, 0.88f), 0.5f + 0.5f * band)
        }
        SurfaceStyle.NEPTUNE -> {
          val t = fbm(x * 4, y * 4, z * 4, 4) - 0.5f
          val band = sin(lat * 10f + t * 2f)
          var c = mix(rgb(0.16f, 0.28f, 0.70f), rgb(0.25f, 0.42f, 0.85f), 0.5f + 0.5f * band)
          // 暗斑（旅行者 2 号曾拍到"大暗斑"）
          val dLon = deltaAngleRad(lon, 200f / RAD2DEG)
          val dLat = lat - (-20f / RAD2DEG)
          val d = sqrt((dLon / 0.25f) * (dLon / 0.25f) + (dLat / 0.10f) * (dLat / 0.10f))
          if (d < 1f) c = mix(c, rgb(0.08f, 0.14f, 0.40f), (1f - d) * 0.9f)
          c
        }
      }

  private fun earth(x: Float, y: Float, z: Float, lat: Float): Int {
    val absLat = abs(lat) * RAD2DEG
    val continent = fbm(x * 1.8f, y * 1.8f, z * 1.8f, 5)
    val detail = fbm(x * 8, y * 8, z * 8, 3)
    var c =
        if (continent > 0.54f) {
          // 陆地：副热带偏黄（沙漠），其他地方偏绿
          val desert = clamp01(1f - abs(absLat - 25f) / 15f) * detail
          val land = mix(rgb(0.20f, 0.45f, 0.18f), rgb(0.72f, 0.62f, 0.38f), desert)
          mix(land, rgb(0.45f, 0.40f, 0.32f), clamp01((continent - 0.68f) * 5f))
        } else {
          mix(rgb(0.05f, 0.18f, 0.45f), rgb(0.10f, 0.35f, 0.65f), clamp01((continent - 0.35f) * 4f))
        }
    if (absLat > 72f + detail * 6f) c = rgb(0.95f, 0.97f, 1.00f) // 两极冰盖
    val cloud = fbm(x * 4 + 11, y * 4 + 3, z * 4 + 7, 4)
    return mix(c, rgb(1f, 1f, 1f), clamp01((cloud - 0.55f) * 4f) * 0.85f)
  }

  private fun jupiter(x: Float, y: Float, z: Float, lat: Float, lon: Float): Int {
    val t = fbm(x * 5, y * 5, z * 5, 4) - 0.5f
    val band = sin(lat * 14f + t * 2.5f)
    val cream = rgb(0.93f, 0.87f, 0.76f)
    val tan = rgb(0.80f, 0.64f, 0.46f)
    val brown = rgb(0.58f, 0.40f, 0.28f)
    var c = if (band > 0f) mix(tan, cream, band) else mix(tan, brown, -band)

    // 大红斑：南纬约 22°
    val dLon = deltaAngleRad(lon, 1.2f)
    val dx = dLon / 0.30f
    val dy = (lat - (-22f / RAD2DEG)) / 0.11f
    val d = sqrt(dx * dx + dy * dy)
    if (d < 1.15f) {
      val red = rgb(0.78f, 0.36f, 0.24f)
      val swirl = 0.5f + 0.5f * sin(d * 12f + atan2(dy, dx) * 2f)
      var spot = mix(red, scale(red, 0.85f), swirl)
      if (d > 0.9f) spot = mix(spot, rgb(0.90f, 0.78f, 0.66f), (d - 0.9f) / 0.25f)
      c = mix(c, spot, clamp01((1.15f - d) * 4f))
    }
    return c
  }

  // ---------- 土星环 ----------

  /** 土星环尺寸，以土星赤道半径为单位（参考 NASA 数据并简化）。 */
  const val RING_INNER = 1.24f // C 环内边缘
  const val RING_CASSINI_IN = 1.95f // 卡西尼缝内边缘
  const val RING_CASSINI_OUT = 2.03f // 卡西尼缝外边缘
  const val RING_OUTER = 2.27f // A 环外边缘

  /** 正方形贴图，画一个圆环（外圈对应 RING_OUTER），中间和卡西尼缝透明。 */
  fun saturnRing(size: Int = 512): Bitmap {
    val pixels = IntArray(size * size)
    val half = size / 2f
    for (y in 0 until size) {
      for (x in 0 until size) {
        val dx = (x + 0.5f - half) / half
        val dy = (y + 0.5f - half) / half
        val r = sqrt(dx * dx + dy * dy) * RING_OUTER // 以土星半径为单位
        var alpha: Float
        var bright: Float
        when {
          r < RING_INNER || r > RING_OUTER -> {
            alpha = 0f
            bright = 0f
          }
          r < 1.53f -> { // C 环：暗、半透明
            alpha = 0.45f
            bright = 0.55f
          }
          r < RING_CASSINI_IN -> { // B 环：最亮
            alpha = 0.95f
            bright = 0.95f
          }
          r < RING_CASSINI_OUT -> { // 卡西尼缝
            alpha = 0.08f
            bright = 0.3f
          }
          else -> { // A 环
            alpha = 0.8f
            bright = 0.78f
          }
        }
        // 细小的同心条纹
        bright *= 0.85f + 0.15f * sin(r * 220f)
        // 边缘柔化
        alpha *= clamp01((r - RING_INNER) * 40f) * clamp01((RING_OUTER - r) * 40f)
        pixels[y * size + x] =
            argb(alpha, 0.86f * bright, 0.78f * bright, 0.62f * bright)
      }
    }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
  }

  // ---------- 轨道线 ----------

  /**
   * 正方形贴图，以中心为太阳，画出每条轨道（细圆圈）。
   *
   * @param radii 每条轨道的半径（米）
   * @param halfExtent 贴图边缘对应的半径（米）
   */
  fun orbitLines(radii: List<Float>, halfExtent: Float, size: Int = 1024): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.STROKE
          color = Color.argb(110, 255, 255, 255)
          strokeWidth = max(2f, size / 512f)
        }
    val c = size / 2f
    for (r in radii) {
      canvas.drawCircle(c, c, r / halfExtent * c, paint)
    }
    return bmp
  }

  // ---------- 名牌 ----------

  /** 行星头顶的名牌：中文大字 + 英文小字，透明背景、带黑色描边，在任何背景上都看得清。 */
  fun nameTag(zh: String, en: String, width: Int = 512, height: Int = 160): Bitmap {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)

    fun drawOutlined(text: String, size: Float, baseline: Float, color: Int) {
      val stroke =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = bold
            textSize = size
            textAlign = Paint.Align.CENTER
            style = Paint.Style.STROKE
            strokeWidth = size * 0.16f
            strokeJoin = Paint.Join.ROUND
            this.color = Color.argb(200, 0, 0, 0)
          }
      val fill =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = bold
            textSize = size
            textAlign = Paint.Align.CENTER
            this.color = color
          }
      // 字太长（例如"冥王星（矮行星）"）就缩小字号，免得两边被切掉
      val maxW = width * 0.94f
      val w = fill.measureText(text) + stroke.strokeWidth
      if (w > maxW) {
        val k = maxW / w
        fill.textSize = size * k
        stroke.textSize = size * k
        stroke.strokeWidth = size * k * 0.16f
      }
      canvas.drawText(text, width / 2f, baseline, stroke)
      canvas.drawText(text, width / 2f, baseline, fill)
    }

    drawOutlined(zh, height * 0.46f, height * 0.52f, Color.WHITE)
    drawOutlined(en, height * 0.28f, height * 0.88f, Color.rgb(191, 212, 255))
    return bmp
  }

  /** 圆角半透明底的说明牌（例如"大小和距离不按真实比例"）。 */
  fun noteTag(zh: String, en: String, width: Int = 768, height: Int = 140): Bitmap {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(170, 10, 18, 46) }
    canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), 36f, 36f, bg)
    val zhPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          textSize = height * 0.36f
          textAlign = Paint.Align.CENTER
          color = Color.WHITE
        }
    val enPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          textSize = height * 0.22f
          textAlign = Paint.Align.CENTER
          color = Color.rgb(191, 212, 255)
        }
    canvas.drawText(zh, width / 2f, height * 0.48f, zhPaint)
    canvas.drawText(en, width / 2f, height * 0.82f, enPaint)
    return bmp
  }

  // ---------- 知识卡片 / 提示牌 ----------

  /** 知识卡片的像素尺寸（宽:高 = 1.6:1，对应 3D 里 0.48 m × 0.30 m）。 */
  const val CARD_W = 1024
  const val CARD_H = 640

  /** 抓起行星时显示的卡片：名字 + 数据行 + 3 条中英文小知识。 */
  fun infoCard(body: CelestialBody, swatch: Int): Bitmap {
    val bmp = Bitmap.createBitmap(CARD_W, CARD_H, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(225, 12, 20, 52) }
    val border =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.STROKE
          strokeWidth = 6f
          color = Color.argb(255, 120, 160, 255)
        }
    val rect = RectF(4f, 4f, CARD_W - 4f, CARD_H - 4f)
    canvas.drawRoundRect(rect, 44f, 44f, bg)
    canvas.drawRoundRect(rect, 44f, 44f, border)

    val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    // 左上角的小圆点：行星的主色
    canvas.drawCircle(78f, 80f, 34f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = swatch })
    val title =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          typeface = bold
          textSize = 72f
          color = Color.WHITE
        }
    canvas.drawText(body.nameZh, 134f, 104f, title)
    val titleEn =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          textSize = 40f
          color = Color.rgb(191, 212, 255)
        }
    canvas.drawText(body.nameEn, 140f + title.measureText(body.nameZh) + 16f, 102f, titleEn)

    val stats = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 30f; color = Color.rgb(255, 214, 120) }
    canvas.drawText(statsLine(body), 48f, 160f, stats)

    val zh = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 36f; color = Color.WHITE }
    val en = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 26f; color = Color.rgb(170, 190, 230) }
    var y = 186f
    val textW = CARD_W - 96
    for (fact in body.facts) {
      y += drawWrapped(canvas, "• " + fact.zh, zh, 48f, y, textW) + 2f
      y += drawWrapped(canvas, fact.en, en, 72f, y, textW - 24) + 16f
    }
    return bmp
  }

  /** 例如："直径 12,742 km · 离太阳 1 AU · 一年 365 天" */
  fun statsLine(b: CelestialBody): String {
    val d = String.format(java.util.Locale.US, "%,d", (b.radiusKm * 2).toInt())
    b.statsOverride?.let { return it }
    if (b.isSun) return "直径 $d km · 太阳系的中心 the center of the Solar System"
    if (b.id == "moon") return "直径 $d km · 离地球约 38 万 km · 绕地球一圈约 27 天"
    val au = if (b.orbitAu < 10) String.format(java.util.Locale.US, "%.2f", b.orbitAu) else String.format(java.util.Locale.US, "%.1f", b.orbitAu)
    val year =
        if (b.orbitPeriodDays < 10) "一年 ${String.format(java.util.Locale.US, "%.1f", b.orbitPeriodDays)} 天"
        else if (b.orbitPeriodDays < 1000) "一年 ${b.orbitPeriodDays.toInt()} 天"
        else "一年约 ${String.format(java.util.Locale.US, "%.1f", b.orbitPeriodDays / 365.25f)} 个地球年"
    val au2 = if (b.orbitAu < 0.1f) String.format(java.util.Locale.US, "%.3f", b.orbitAu) else au
    return "直径 $d km · 离${b.hostZh} $au2 AU · $year" + if (b.imagined) " · 表面为想象图" else ""
  }

  /** 提示牌：一段中文 + 一段英文，自动换行，深色圆角底。尺寸 1024 × 400。 */
  fun messageCard(zh: String, en: String): Bitmap {
    val w = 1024
    val h = 400
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(215, 12, 20, 52) }
    canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 48f, 48f, bg)
    val zhP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 50f; color = Color.WHITE; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
    val enP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 32f; color = Color.rgb(191, 212, 255) }
    val zhL = layout(zh, zhP, w - 96, Layout.Alignment.ALIGN_CENTER)
    val enL = layout(en, enP, w - 96, Layout.Alignment.ALIGN_CENTER)
    val total = zhL.height + 20 + enL.height
    var y = (h - total) / 2f
    canvas.save(); canvas.translate(48f, y); zhL.draw(canvas); canvas.restore()
    y += zhL.height + 20
    canvas.save(); canvas.translate(48f, y); enL.draw(canvas); canvas.restore()
    return bmp
  }

  private fun layout(text: String, paint: TextPaint, width: Int, align: Layout.Alignment): StaticLayout =
      StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
          .setAlignment(align)
          .setLineSpacing(0f, 1.05f)
          .build()

  /** 画一段自动换行的文字，返回占用的高度。 */
  private fun drawWrapped(canvas: Canvas, text: String, paint: TextPaint, x: Float, y: Float, width: Int): Float {
    val l = layout(text, paint, width, Layout.Alignment.ALIGN_NORMAL)
    canvas.save()
    canvas.translate(x, y)
    l.draw(canvas)
    canvas.restore()
    return l.height.toFloat()
  }

  /** 行星的"代表色"，用于卡片上的小圆点。 */
  fun swatch(style: SurfaceStyle): Int {
    val b = surface(style, 32, 16, 1)
    var r = 0L; var g = 0L; var bl = 0L
    for (yy in 4 until 12) for (xx in 0 until 32) {
      val c = b.getPixel(xx, yy)
      r += Color.red(c); g += Color.green(c); bl += Color.blue(c)
    }
    val n = 8 * 32
    return Color.rgb((r / n).toInt(), (g / n).toInt(), (bl / n).toInt())
  }

  // ---------- 工具函数 ----------

  private const val RAD2DEG = 57.29578f

  private fun clamp01(v: Float) = min(1f, max(0f, v))

  private fun rgb(r: Float, g: Float, b: Float): Int = argb(1f, r, g, b)

  private fun argb(a: Float, r: Float, g: Float, b: Float): Int =
      Color.argb(
          (clamp01(a) * 255f).toInt(),
          (clamp01(r) * 255f).toInt(),
          (clamp01(g) * 255f).toInt(),
          (clamp01(b) * 255f).toInt(),
      )

  private fun mix(c1: Int, c2: Int, t: Float): Int {
    val k = clamp01(t)
    fun ch(a: Int, b: Int) = (a + (b - a) * k).toInt()
    return Color.argb(
        255,
        ch(Color.red(c1), Color.red(c2)),
        ch(Color.green(c1), Color.green(c2)),
        ch(Color.blue(c1), Color.blue(c2)),
    )
  }

  private fun scale(c: Int, k: Float): Int =
      Color.argb(
          255,
          (Color.red(c) * k).toInt().coerceIn(0, 255),
          (Color.green(c) * k).toInt().coerceIn(0, 255),
          (Color.blue(c) * k).toInt().coerceIn(0, 255),
      )

  /** 两个角度（弧度）之差，范围 -π..π。 */
  private fun deltaAngleRad(a: Float, b: Float): Float {
    var d = (a - b) % (2f * PI.toFloat())
    if (d > PI) d -= 2f * PI.toFloat()
    if (d < -PI) d += 2f * PI.toFloat()
    return d
  }

  /** 分形噪声，返回值约 0..1。 */
  private fun fbm(x0: Float, y0: Float, z0: Float, octaves: Int): Float {
    var x = x0
    var y = y0
    var z = z0
    var sum = 0f
    var amp = 0.5f
    var norm = 0f
    repeat(octaves) {
      sum += valueNoise(x, y, z) * amp
      norm += amp
      x *= 2.03f
      y *= 2.03f
      z *= 2.03f
      amp *= 0.5f
    }
    return sum / norm
  }

  /** 平滑的 3D 值噪声，返回 0..1。 */
  private fun valueNoise(x: Float, y: Float, z: Float): Float {
    val xi = floor(x).toInt()
    val yi = floor(y).toInt()
    val zi = floor(z).toInt()
    val xf = x - xi
    val yf = y - yi
    val zf = z - zi
    val u = xf * xf * (3 - 2 * xf)
    val v = yf * yf * (3 - 2 * yf)
    val w = zf * zf * (3 - 2 * zf)
    fun l(a: Float, b: Float, t: Float) = a + (b - a) * t
    val x00 = l(hash(xi, yi, zi), hash(xi + 1, yi, zi), u)
    val x10 = l(hash(xi, yi + 1, zi), hash(xi + 1, yi + 1, zi), u)
    val x01 = l(hash(xi, yi, zi + 1), hash(xi + 1, yi, zi + 1), u)
    val x11 = l(hash(xi, yi + 1, zi + 1), hash(xi + 1, yi + 1, zi + 1), u)
    return l(l(x00, x10, v), l(x01, x11, v), w)
  }

  private fun hash(x: Int, y: Int, z: Int): Float {
    var h = x * 374761393 + y * 668265263 + z * 2147483647
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0x00FFFFFF) / 16777215f
  }
}
