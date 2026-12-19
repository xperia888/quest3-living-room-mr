// 文件位置：app/src/main/java/io/github/xperia888/livingroom/QuizGame.kt
// 作用：问答闯关 + 徽章。
//   - 捏一下"问答"按钮开始一轮：每轮 5 道题，题目牌浮在太阳上方，孩子伸手抓起答案（行星、月球、太阳或彗星）；
//   - 答对：金色烟花 + 一句讲解；答错：告诉他抓到的是谁，再给一个提示，可以继续找；
//   - 一轮答完得到一枚徽章（共 8 种，按顺序解锁），保存在头显里，下次打开还在；
//   - 题目会朗读（见 Narrator.kt）。

package io.github.xperia888.livingroom

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Pose
import com.meta.spatial.core.Quaternion
import com.meta.spatial.core.Vector3
import com.meta.spatial.toolkit.AppSystemActivity
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class QuizGame(
    private val activity: AppSystemActivity,
    private val kit: SceneKit,
    private val speak: (String, String) -> Unit,
    private val say: (List<Pair<String, String>>) -> Unit,
    /** 讲解还没读完时不翻到下一题（以前下一题会把讲解打断） */
    private val busy: () -> Boolean,
) {

  private class Question(
      val zh: String,
      val en: String,
      val answer: String,
      val hintZh: String,
      val hintEn: String,
      val explainZh: String,
      val explainEn: String,
  )

  private val questions =
      listOf(
          Question("哪颗行星最大？", "Which planet is the biggest?", "jupiter",
              "它有一个大红斑。", "It has a Great Red Spot.",
              "答对了！木星最大，里面能装下 1,300 多个地球！", "Right! Jupiter is the biggest. More than 1,300 Earths could fit inside!"),
          Question("哪颗行星离太阳最近？", "Which planet is closest to the Sun?", "mercury",
              "它在最里面那一圈。", "It's on the innermost orbit.",
              "答对了！水星离太阳最近，跑得也最快。", "Right! Mercury is closest to the Sun, and it's the fastest too."),
          Question("哪颗行星最热？", "Which planet is the hottest?", "venus",
              "不是离太阳最近的那颗哦，是第二颗。", "Not the closest one. Try the second planet.",
              "答对了！金星最热，厚厚的大气像被子一样把热量捂住了。", "Right! Venus is the hottest. Its thick air traps heat like a blanket."),
          Question("哪颗是“红色星球”？", "Which one is the Red Planet?", "mars",
              "它在地球外面一圈。", "It's just outside Earth.",
              "答对了！火星的土里有铁锈，所以是红色的。", "Right! Mars has rusty soil, so it looks red."),
          Question("哪颗行星有最漂亮的光环？", "Which planet has the most beautiful rings?", "saturn",
              "它是第六颗行星。", "It's the sixth planet.",
              "答对了！土星环是由无数冰块和石头组成的。", "Right! Saturn's rings are made of countless pieces of ice and rock."),
          Question("我们住在哪颗行星上？", "Which planet do we live on?", "earth",
              "蓝色的，有海洋和白云。", "It's blue, with oceans and clouds.",
              "答对了！地球是我们的家，有水、有空气。", "Right! Earth is our home, with water and air."),
          Question("哪颗行星是“躺着”转的？", "Which planet spins on its side?", "uranus",
              "它是淡蓝绿色的，第七颗。", "It's pale blue-green, the seventh planet.",
              "答对了！天王星的自转轴几乎是横着的。", "Right! Uranus is tilted almost onto its side."),
          Question("哪颗行星离太阳最远？", "Which planet is farthest from the Sun?", "neptune",
              "深蓝色的，最外面的大行星。", "It's deep blue, the outermost big planet.",
              "答对了！海王星最远，绕太阳一圈要 165 年。", "Right! Neptune is the farthest. One trip around the Sun takes 165 years."),
          Question("哪个是矮行星，身上有一颗“爱心”？", "Which dwarf planet has a heart on it?", "pluto",
              "它在海王星外面，很小。", "It's tiny, beyond Neptune.",
              "答对了！冥王星上的爱心是一大片冰原。", "Right! Pluto's heart is a huge plain of ice."),
          Question("地球的天然卫星是哪个？", "What is Earth's natural satellite?", "moon",
              "它就在地球旁边。", "It's right next to Earth.",
              "答对了！月球绕着地球转，一个月转一圈。", "Right! The Moon goes around Earth about once a month."),
          Question("哪个是恒星，给我们光和热？", "Which one is a star that gives us light and heat?", "sun",
              "它在正中间，会发光。", "It's in the middle, and it glows.",
              "答对了！太阳是一颗恒星，所有行星都绕着它转。", "Right! The Sun is a star. All the planets go around it."),
          Question("哪颗行星上有比地球还大的风暴？", "Which planet has a storm bigger than Earth?", "jupiter",
              "它是最大的行星。", "It's the biggest planet.",
              "答对了！木星的大红斑是一场刮了几百年的风暴。", "Right! Jupiter's Great Red Spot is a storm that has lasted hundreds of years."),
          Question("哪颗行星最小？", "Which planet is the smallest?", "mercury",
              "它离太阳最近。", "It's closest to the Sun.",
              "答对了！水星最小，只比月球大一点。", "Right! Mercury is the smallest, just a bit bigger than the Moon."),
          Question("哪颗行星上有太阳系最高的火山？", "Which planet has the tallest volcano in the Solar System?", "mars",
              "红色的那颗。", "The red one.",
              "答对了！火星上的奥林帕斯山比珠穆朗玛峰高两倍多。", "Right! Olympus Mons on Mars is more than twice as tall as Mount Everest."),
          Question("哪颗行星的一天比一年还长？", "On which planet is a day longer than a year?", "venus",
              "它是第二颗行星，也是最热的。", "It's the second planet, and the hottest.",
              "答对了！金星转得特别慢，一天比一年还长。", "Right! Venus spins so slowly that its day is longer than its year."),
          Question("哪个拖着长长的尾巴，靠近太阳时会发光？", "Which one has a long tail that glows near the Sun?", "comet",
              "等它飞过来，抓住它！", "Wait for it to fly by, then grab it!",
              "答对了！彗星是脏雪球，靠近太阳时冰化成气，形成尾巴。", "Right! A comet is a dirty snowball. Near the Sun its ice turns to gas and makes a tail."),
      )

  private val badgeNames =
      listOf(
          "太阳系小达人" to "Solar System Star",
          "行星探险家" to "Planet Explorer",
          "星环观察员" to "Ring Watcher",
          "月球漫步者" to "Moon Walker",
          "彗星猎人" to "Comet Hunter",
          "宇宙学霸" to "Space Genius",
          "银河旅行家" to "Galaxy Traveler",
          "星际船长" to "Star Captain",
      )
  private val badgeColors =
      intArrayOf(
          Color.rgb(255, 196, 60), Color.rgb(90, 180, 255), Color.rgb(230, 200, 140), Color.rgb(200, 200, 215),
          Color.rgb(120, 220, 255), Color.rgb(255, 120, 160), Color.rgb(180, 130, 255), Color.rgb(120, 230, 150),
      )

  private enum class State { IDLE, ASKING, FEEDBACK, DONE }

  private val prefs = activity.getSharedPreferences("quiz", Context.MODE_PRIVATE)
  private var state = State.IDLE
  private var round = listOf<Question>()
  private var index = 0
  private var correct = 0
  private var tries = 0
  private var timer = 0f
  private var created = false
  private lateinit var board: SceneKit.TextBoard
  private lateinit var progress: SceneKit.TextBoard
  private lateinit var medal: Entity
  private var medalIndex = -1
  private val shelf = mutableListOf<Entity>()
  private var fireworks: Explosion? = null
  private var fireworkPos = Vector3(0f)
  private var spin = 0f

  val active: Boolean
    get() = state != State.IDLE

  val badgeCount: Int
    get() = prefs.getInt("badges", 0)

  private fun ensureCreated() {
    if (created) return
    created = true
    board = kit.TextBoard("quiz/board", 0.62f, 0.62f * 400f / 1024f)
    progress = kit.TextBoard("quiz/progress", 0.30f, 0.30f * 140f / 768f)
    kit.setVisible(board.entity, false)
    kit.setVisible(progress.entity, false)
  }

  /** 开始一轮（已在进行就结束这一轮） */
  fun toggle(cometAvailable: Boolean) {
    ensureCreated()
    if (state != State.IDLE) {
      stop()
      return
    }
    round = questions.filter { cometAvailable || it.answer != "comet" }.shuffled().take(5)
    index = 0
    correct = 0
    ask()
  }

  fun stop() {
    state = State.IDLE
    if (!created) return
    kit.setVisible(board.entity, false)
    kit.setVisible(progress.entity, false)
    hideMedals()
  }

  private fun ask() {
    state = State.ASKING
    tries = 0
    val q = round[index]
    board.message("第 ${index + 1} 题：${q.zh}", "Question ${index + 1}: ${q.en}")
    updateProgress()
    speak(q.zh, q.en)
  }

  private fun updateProgress() {
    val stars = "★".repeat(correct) + "☆".repeat(round.size - correct)
    progress.set("p$index$correct") { Textures.noteTag("问答闯关 ${index + 1}/${round.size}  $stars", "Quiz ${index + 1}/${round.size} · grab your answer") }
  }

  /** 孩子抓起了一个天体。返回 true 表示问答处理了这次抓取。 */
  fun onPick(id: String, nameZh: String, nameEn: String, pos: Vector3): Boolean {
    if (state != State.ASKING) return false
    val q = round[index]
    if (id == q.answer) {
      if (tries == 0) correct++
      state = State.FEEDBACK
      // 至少停 3 秒；讲解读完后再多停一会儿
      timer = 3f
      board.message(q.explainZh, q.explainEn)
      speak(q.explainZh, q.explainEn)
      val fx = fireworks ?: Explosion(activity, "quiz", Color.rgb(255, 210, 80)).also { fireworks = it }
      fireworkPos = pos
      fx.trigger(pos, 0.35f)
    } else {
      tries++
      val zh = "这是$nameZh。再找找看！提示：${q.hintZh}"
      val en = "That's $nameEn. Try again! Hint: ${q.hintEn}"
      board.message(zh, en)
      // 分段朗读（每段都有提前录好的语音）
      say(listOf("这是" to "That's", nameZh to nameEn, "再找找看！提示：" to "Try again! Hint:", q.hintZh to q.hintEn))
    }
    updateProgress()
    return true
  }

  fun tick(dt: Float, anchor: Vector3, head: Pose, visible: Boolean) {
    fireworks?.tick(dt, fireworkPos, head)
    if (state == State.IDLE || !created) return
    when (state) {
      State.FEEDBACK -> {
        timer -= dt
        if (timer <= 0f && !busy()) {
          index++
          if (index >= round.size) finish() else ask()
        }
      }
      State.DONE -> {
        timer -= dt
        if (timer <= 0f && !busy()) stop()
      }
      else -> {}
    }
    if (state == State.IDLE) return
    kit.setVisible(board.entity, visible)
    kit.setVisible(progress.entity, visible && state != State.DONE)
    val bp = anchor + SceneKit.UP * 0.42f
    kit.place(board.entity, bp, kit.facing(bp, head))
    val pp = bp + SceneKit.UP * 0.15f
    kit.place(progress.entity, pp, kit.facing(pp, head))
    if (state == State.DONE) {
      spin += dt * 90f
      val mp = bp + SceneKit.UP * 0.25f
      kit.place(medal, mp, kit.facing(mp, head) * Quaternion(0f, spin, 0f), 1f)
      kit.setVisible(medal, visible)
      // 已得到的徽章排成一排
      val right = Vector3(head.t.z - mp.z, 0f, mp.x - head.t.x).let { if (it.length() < 1e-3f) Vector3(1f, 0f, 0f) else it.normalize() } * -1f
      val n = shelf.size
      for ((i, e) in shelf.withIndex()) {
        val sp = bp + SceneKit.UP * -0.17f + right * ((i - (n - 1) / 2f) * 0.07f)
        kit.place(e, sp, kit.facing(sp, head), 1f)
        kit.setVisible(e, visible)
      }
    }
  }

  private fun finish() {
    val total = badgeCount + 1
    prefs.edit().putInt("badges", total).apply()
    val bi = (total - 1) % badgeNames.size
    val (zh, en) = badgeNames[bi]
    state = State.DONE
    timer = 9f
    val msgZh = "闯关成功！答对 $correct/${round.size} 题，得到徽章「$zh」！你一共有 $total 枚徽章。"
    val msgEn = "Quiz complete! $correct/${round.size} correct. You earned the \"$en\" badge! You have $total badges."
    board.message(msgZh, msgEn)
    say(listOf("闯关成功！你得到了一枚新徽章：" to "Quiz complete! You earned a new badge:", zh to en))
    hideMedals()
    if (medalIndex != bi) {
      medal = kit.quad("quiz/medal$bi", 0.16f, 0.16f) { medalBitmap(bi, 256) }
      medalIndex = bi
    }
    for (i in 0 until min(total, badgeNames.size)) {
      shelf += kit.quad("quiz/shelf$i", 0.06f, 0.06f) { medalBitmap(i, 128) }
    }
    fireworks?.trigger(fireworkPos, 0.5f)
  }

  private fun hideMedals() {
    if (medalIndex >= 0) kit.setVisible(medal, false)
    for (e in shelf) kit.setVisible(e, false)
    shelf.clear()
  }

  /** 画一枚徽章：两条彩带 + 金属圆牌 + 星星 + 名字 */
  private fun medalBitmap(i: Int, size: Int): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val s = size.toFloat()
    val col = badgeColors[i % badgeColors.size]
    val ribbon = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(200, 40, 60) }
    val ribbon2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(40, 80, 200) }
    c.drawPath(Path().apply { moveTo(s * 0.30f, 0f); lineTo(s * 0.46f, 0f); lineTo(s * 0.56f, s * 0.42f); lineTo(s * 0.40f, s * 0.42f); close() }, ribbon)
    c.drawPath(Path().apply { moveTo(s * 0.54f, 0f); lineTo(s * 0.70f, 0f); lineTo(s * 0.60f, s * 0.42f); lineTo(s * 0.44f, s * 0.42f); close() }, ribbon2)
    val cx = s / 2f
    val cy = s * 0.62f
    val r = s * 0.34f
    val disc =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          shader = RadialGradient(cx - r * 0.3f, cy - r * 0.3f, r * 1.4f, Color.WHITE, col, Shader.TileMode.CLAMP)
        }
    c.drawCircle(cx, cy, r, disc)
    val rim =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.STROKE
          strokeWidth = s * 0.03f
          shader = LinearGradient(0f, cy - r, 0f, cy + r, Color.rgb(255, 240, 180), Color.rgb(150, 100, 20), Shader.TileMode.CLAMP)
        }
    c.drawCircle(cx, cy, r, rim)
    // 五角星
    val star = Path()
    for (k in 0 until 10) {
      val a = -Math.PI / 2 + k * Math.PI / 5
      val rr = if (k % 2 == 0) r * 0.62f else r * 0.26f
      val x = cx + (cos(a) * rr).toFloat()
      val y = cy - r * 0.08f + (sin(a) * rr).toFloat()
      if (k == 0) star.moveTo(x, y) else star.lineTo(x, y)
    }
    star.close()
    c.drawPath(star, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(235, 255, 255, 255) })
    val text =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = Color.rgb(40, 30, 10)
          textSize = s * 0.075f
          textAlign = Paint.Align.CENTER
          typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    c.drawText(badgeNames[i].first, cx, cy + r * 0.78f, text)
    return bmp
  }
}
