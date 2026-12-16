// 文件位置：dino/src/main/java/io/github/xperia888/livingroom/dino/DinoVisuals.kt
// 作用：恐龙博物馆里的"文字牌"：名牌、资料卡、按钮、量身高的尺子、提示牌。
//   - 都是用 Android Canvas 画在 Bitmap 上，再贴到一块平面（quad）上；
//   - 贴图用"上传像素"的方式创建（和太阳系一样），避免有的 Bitmap 贴图显示成白色方块；
//   - 所有牌子都有圆角半透明底，边缘透明，看不到方形边框。
// 这个文件只给恐龙模式用，不依赖太阳系的代码。

package io.github.xperia888.livingroom.dino

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.meta.spatial.runtime.SamplerConfig
import com.meta.spatial.runtime.SceneTexture
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** 把 Bitmap 上传成 GPU 贴图（预乘透明度，按 GPU 字节顺序）。 */
object DinoTex {
  fun upload(bmp: Bitmap): SceneTexture {
    val tex = SceneTexture(bmp.width, bmp.height, 1, SamplerConfig(), null)
    write(tex, bmp)
    return tex
  }

  /** 把新的 Bitmap 内容写进已有贴图（尺寸必须相同） */
  fun write(tex: SceneTexture, bmp: Bitmap) {
    val w = bmp.width
    val h = bmp.height
    val px = IntArray(w * h)
    bmp.getPixels(px, 0, w, 0, 0, w, h)
    val buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.LITTLE_ENDIAN)
    val ints = buf.asIntBuffer()
    for (i in px.indices) {
      val c = px[i]
      val a = c ushr 24
      val r = ((c shr 16) and 0xFF) * a / 255
      val g = ((c shr 8) and 0xFF) * a / 255
      val b = (c and 0xFF) * a / 255
      // 小端 int = ABGR
      ints.put((a shl 24) or (b shl 16) or (g shl 8) or r)
    }
    buf.rewind()
    tex.update(buf, w, h, w * 4)
  }
}

object DinoVisuals {
  private val BOLD = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
  private val BG = Color.argb(215, 22, 18, 12)
  private val ZH = Color.WHITE
  private val EN = Color.rgb(255, 222, 170)
  private val DIM = Color.rgb(220, 205, 180)

  /** 卡片宽高比（宽:高）。资料卡贴到 0.56 m × 0.70 m 的平面上。 */
  const val CARD_W = 0.56f
  const val CARD_H = 0.70f

  private fun roundBg(canvas: Canvas, w: Int, h: Int, color: Int, radius: Float, accent: Int? = null) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    // 留 4 像素透明边，保证贴图边缘完全透明
    val r = RectF(4f, 4f, w - 4f, h - 4f)
    canvas.drawRoundRect(r, radius, radius, p)
    if (accent != null) {
      val s =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = accent
            style = Paint.Style.STROKE
            strokeWidth = 6f
          }
      canvas.drawRoundRect(RectF(7f, 7f, w - 7f, h - 7f), radius - 3f, radius - 3f, s)
    }
  }

  private fun layout(text: String, paint: TextPaint, width: Int, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL): StaticLayout =
      StaticLayout.Builder.obtain(text, 0, text.length, paint, width).setAlignment(align).setLineSpacing(0f, 1.08f).build()

  private fun draw(canvas: Canvas, l: StaticLayout, x: Float, y: Float): Float {
    canvas.save()
    canvas.translate(x, y)
    l.draw(canvas)
    canvas.restore()
    return l.height.toFloat()
  }

  private fun tp(size: Float, color: Int, bold: Boolean = false) =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        if (bold) typeface = BOLD
      }

  /** 展台上小恐龙下面的名牌（512×160，贴到 0.16 m × 0.05 m） */
  fun shelfTag(s: DinoSpecies, selected: Boolean): Bitmap {
    val w = 512
    val h = 160
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val bg = if (selected) Color.argb(235, 200, 120, 30) else Color.argb(205, 22, 18, 12)
    roundBg(c, w, h, bg, 40f, if (selected) Color.rgb(255, 230, 150) else null)
    val zh = tp(72f, ZH, true).apply { textAlign = Paint.Align.CENTER }
    val en = tp(40f, EN).apply { textAlign = Paint.Align.CENTER }
    c.drawText(s.nameZh, w / 2f, 82f, zh)
    c.drawText(s.nameEn, w / 2f, 136f, en)
    return bmp
  }

  /** 文字按钮（512×160，贴到 0.16 m × 0.05 m） */
  fun button(zh: String, en: String, active: Boolean): Bitmap {
    val w = 512
    val h = 160
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val bg = if (active) Color.argb(235, 40, 120, 90) else Color.argb(215, 30, 50, 70)
    roundBg(c, w, h, bg, 40f, Color.argb(200, 200, 230, 255))
    val zhP = tp(64f, ZH, true).apply { textAlign = Paint.Align.CENTER }
    val enP = tp(38f, Color.rgb(200, 230, 255)).apply { textAlign = Paint.Align.CENTER }
    c.drawText(zh, w / 2f, 80f, zhP)
    c.drawText(en, w / 2f, 134f, enP)
    return bmp
  }

  /** 资料卡（896×1120，贴到 CARD_W × CARD_H） */
  fun infoCard(s: DinoSpecies, sizeNote: String): Bitmap {
    val w = 896
    val h = 1120
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    roundBg(c, w, h, BG, 56f, s.color or 0xFF000000.toInt())
    val pad = 56f
    val inner = (w - pad * 2).toInt()
    var y = 44f
    y += draw(c, layout(s.nameZh, tp(92f, ZH, true), inner), pad, y)
    y += draw(c, layout(s.nameEn, tp(46f, EN, true), inner), pad, y) + 18f

    val stats =
        "体长 Length：${s.lengthText}\n" +
            "体重 Weight：${s.weightText}\n" +
            "食物 Diet：${s.dietZh} · ${s.dietEn}\n" +
            "年代：${s.eraZh}\n" +
            "产地：${s.placeZh}"
    y += draw(c, layout(stats, tp(36f, DIM), inner), pad, y) + 22f

    val line = Paint().apply { color = Color.argb(120, 255, 220, 170); strokeWidth = 3f }
    c.drawLine(pad, y, w - pad, y, line)
    y += 22f

    for (i in s.factsZh.indices) {
      val bullet = "★ "
      y += draw(c, layout(bullet + s.factsZh[i], tp(38f, ZH, true), inner), pad, y) + 4f
      y += draw(c, layout("   " + s.factsEn[i], tp(28f, EN), inner), pad, y) + 18f
    }
    if (sizeNote.isNotEmpty()) {
      draw(c, layout(sizeNote, tp(30f, Color.rgb(170, 230, 190), true), inner, Layout.Alignment.ALIGN_CENTER), pad, h - 92f)
    }
    return bmp
  }

  /**
   * 量身高的尺子：竖条，每 0.5 米一个刻度，每 1 米写数字。
   * 返回的 Bitmap 高度 = heightM × PX_PER_M，宽 RULER_W × PX_PER_M 像素；贴到 RULER_W × heightM 的平面上。
   */
  const val PX_PER_M = 400
  const val RULER_W = 0.32f

  fun ruler(heightM: Float): Bitmap {
    // 横竖像素密度一致（PX_PER_M 像素/米），贴上去才不会被拉长
    val w = (RULER_W * PX_PER_M).roundToInt()
    val h = max(PX_PER_M, ceil(heightM * PX_PER_M).toInt())
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    // 尺身：半透明白色竖条（右边 3 厘米宽）
    val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(160, 255, 248, 230) }
    c.drawRoundRect(RectF(w - 40f, 0f, w - 4f, h.toFloat()), 8f, 8f, body)
    val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(240, 40, 30, 20) }
    val num = tp(38f, Color.WHITE, true).apply { textAlign = Paint.Align.RIGHT }
    val numStroke =
        tp(38f, Color.argb(200, 0, 0, 0), true).apply {
          textAlign = Paint.Align.RIGHT
          style = Paint.Style.STROKE
          strokeWidth = 6f
        }
    var m = 0.5f
    while (m < heightM + 0.01f) {
      val yy = h - m * PX_PER_M
      val whole = (m * 2).toInt() % 2 == 0
      c.drawLine(if (whole) w - 56f else w - 44f, yy, w - 4f, yy, tick.apply { strokeWidth = if (whole) 4f else 3f })
      if (whole) {
        val t = "${m.toInt()}米"
        c.drawText(t, w - 60f, yy + 13f, numStroke)
        c.drawText(t, w - 60f, yy + 13f, num)
      }
      m += 0.5f
    }
    return bmp
  }

  /**
   * 尺子旁边的小标签（例如"你 1.2 米"）。
   * 普通：512×112，贴到 0.30 m × 0.066 m；wide = true：1024×112，贴到 0.60 m × 0.066 m。
   * 文字太长时自动缩小字号。
   */
  fun marker(text: String, color: Int, wide: Boolean = false): Bitmap {
    val w = if (wide) 1024 else 512
    val h = 112
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    roundBg(c, w, h, color, 50f)
    val p = tp(56f, Color.WHITE, true).apply { textAlign = Paint.Align.CENTER }
    val maxW = w - 60f
    val tw = p.measureText(text)
    if (tw > maxW) p.textSize = 56f * maxW / tw
    c.drawText(text, w / 2f, 56f + p.textSize * 0.33f, p)
    return bmp
  }

  /** 提示牌（1024×400，贴到 0.6 m × 0.234 m） */
  fun message(zh: String, en: String): Bitmap {
    val w = 1024
    val h = 400
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    roundBg(c, w, h, BG, 48f, Color.argb(200, 255, 200, 120))
    val zhL = layout(zh, tp(50f, ZH, true), w - 96, Layout.Alignment.ALIGN_CENTER)
    val enL = layout(en, tp(32f, EN), w - 96, Layout.Alignment.ALIGN_CENTER)
    val total = zhL.height + 20 + enL.height
    var y = (h - total) / 2f
    y += draw(c, zhL, 48f, y) + 20f
    draw(c, enL, 48f, y)
    return bmp
  }

  /** 展台底座：深色圆角板（512×128），贴到展台大小 */
  fun shelfBase(): Bitmap {
    val w = 1024
    val h = 192
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    roundBg(c, w, h, Color.argb(150, 30, 24, 16), 60f, Color.argb(120, 255, 210, 150))
    return bmp
  }
}
