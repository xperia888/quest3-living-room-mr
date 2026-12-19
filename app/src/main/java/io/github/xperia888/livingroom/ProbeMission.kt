// 文件位置：app/src/main/java/io/github/xperia888/livingroom/ProbeMission.kt
// 作用：探测器小任务。捏一下"探测器"按钮，就从地球放出一艘真实的探测器，沿着弯弯的轨道飞向目标，
//      身后留下一串发光的尾迹；每到一站，牌子和语音讲一段它的故事。再捏一下换下一个任务。
//      任务：嫦娥四号、天问一号、毅力号、朱诺号、卡西尼号、新视野号、旅行者 1 号。
// 资料来源：NASA / CNSA 公开任务资料（年份为发射 / 到达年份）。

package io.github.xperia888.livingroom

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Pose
import com.meta.spatial.core.Vector3
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

class ProbeMission(
    private val kit: SceneKit,
    /** 天体当前位置和直径；"out" 表示飞出太阳系 */
    private val locate: (String) -> Pair<Vector3, Float>?,
    private val speak: (String, String) -> Unit,
    /** 排在正在讲的话后面读（不打断） */
    private val speakQueued: (Pair<String, String>) -> Unit,
    private val busy: () -> Boolean,
) {
  private class Stop(val target: String, val zh: String, val en: String)

  private class Mission(val zh: String, val en: String, val color: Int, val introZh: String, val introEn: String, val stops: List<Stop>)

  private val missions =
      listOf(
          Mission("嫦娥四号", "Chang'e 4", Color.rgb(255, 200, 80),
              "2018 年，中国的嫦娥四号从地球出发，飞向月球。", "In 2018, China's Chang'e 4 left Earth for the Moon.",
              listOf(Stop("moon", "2019 年，嫦娥四号第一次降落在月球背面！玉兔二号月球车在那里慢慢探索。",
                  "In 2019, Chang'e 4 made the first ever landing on the far side of the Moon! The Yutu-2 rover explores there."))),
          Mission("天问一号", "Tianwen-1", Color.rgb(255, 150, 90),
              "2020 年，中国的天问一号出发去火星，飞了大约 7 个月。", "In 2020, China's Tianwen-1 set off for Mars. The trip took about 7 months.",
              listOf(Stop("mars", "2021 年，祝融号火星车降落在火星的乌托邦平原，拍下了火星的照片。",
                  "In 2021, the Zhurong rover landed on Utopia Planitia on Mars and took pictures."))),
          Mission("毅力号", "Perseverance", Color.rgb(230, 230, 240),
              "2020 年，美国的毅力号火星车出发去火星。", "In 2020, NASA's Perseverance rover left for Mars.",
              listOf(Stop("mars", "2021 年，毅力号降落在耶泽罗陨石坑，那里以前是一个湖。它在找古代生命的痕迹，还带着小直升机「机智号」。",
                  "In 2021, Perseverance landed in Jezero Crater, once a lake. It looks for signs of ancient life and brought the Ingenuity helicopter."))),
          Mission("朱诺号", "Juno", Color.rgb(120, 200, 255),
              "2011 年，朱诺号出发去木星，它用三块巨大的太阳能板发电。", "In 2011, Juno left for Jupiter, powered by three giant solar panels.",
              listOf(Stop("jupiter", "2016 年，朱诺号进入木星轨道，从木星两极上方飞过，研究木星的内部和极光。",
                  "In 2016, Juno began orbiting Jupiter, flying over its poles to study its insides and auroras."))),
          Mission("卡西尼号", "Cassini", Color.rgb(255, 215, 120),
              "1997 年，卡西尼号出发去土星。它太重了，要先绕金星借力加速。", "In 1997, Cassini set off for Saturn. It was so heavy it first swung by Venus to speed up.",
              listOf(
                  Stop("venus", "经过金星：借金星的引力像弹弓一样把自己甩出去，这叫引力弹弓。", "Passing Venus: its gravity flings Cassini forward like a slingshot."),
                  Stop("saturn", "2004 年到达土星，研究了 13 年，发现土卫二会往太空喷水！", "In 2004 it reached Saturn and studied it for 13 years. It found that the moon Enceladus sprays water into space!"),
              )),
          Mission("新视野号", "New Horizons", Color.rgb(200, 220, 255),
              "2006 年，新视野号出发去冥王星，它是当时飞得最快的探测器之一。", "In 2006, New Horizons left for Pluto. It was one of the fastest probes ever launched.",
              listOf(
                  Stop("jupiter", "2007 年经过木星，借力加速，省了 3 年路程。", "In 2007 it swung past Jupiter for a speed boost, saving 3 years."),
                  Stop("pluto", "2015 年飞过冥王星，第一次拍到冥王星的「爱心」！", "In 2015 it flew past Pluto and took the first pictures of Pluto's heart!"),
              )),
          Mission("旅行者 1 号", "Voyager 1", Color.rgb(240, 240, 255),
              "1977 年，旅行者 1 号出发，带着一张记录地球声音的金唱片。", "In 1977, Voyager 1 launched, carrying a Golden Record of sounds from Earth.",
              listOf(
                  Stop("jupiter", "1979 年经过木星，发现木卫一上有正在喷发的火山！", "In 1979 it passed Jupiter and discovered erupting volcanoes on Io!"),
                  Stop("saturn", "1980 年经过土星，近距离拍下土星环和土卫六。", "In 1980 it passed Saturn and photographed its rings and Titan up close."),
                  Stop("out", "2012 年飞出太阳风吹到的范围，进入星际空间。它现在离我们 240 多亿千米，还在继续飞！", "In 2012 it entered interstellar space. It is now over 24 billion km away and still flying!"),
              )),
      )

  private enum class State { IDLE, FLYING, ARRIVED }

  private var created = false
  private lateinit var probe: Entity
  private lateinit var tag: SceneKit.TextBoard
  private lateinit var board: SceneKit.TextBoard
  private val trail = mutableListOf<Entity>()
  private val trailPos = ArrayDeque<Vector3>()
  private var trailTimer = 0f
  private var next = 0
  private var mission: Mission? = null
  private var stopIndex = 0
  private var state = State.IDLE
  private var t = 0f
  private var from = Vector3(0f)
  private var probePos = Vector3(0f)
  private var holdTimer = 0f
  private var side = 1f

  val active: Boolean
    get() = state != State.IDLE

  private fun create() {
    created = true
    probe = kit.quad("probe/icon", 0.05f, 0.05f) { probeBitmap() }
    tag = kit.TextBoard("probe/tag", 0.12f, 0.0375f)
    board = kit.TextBoard("probe/board", 0.62f, 0.62f * 400f / 1024f)
    val dot =
        FadeTexture(32, 1f) { x, y ->
          val r = sqrt(x * x + y * y)
          Color.argb(((1f - r).coerceIn(0f, 1f) * 230).toInt(), 160, 220, 255)
        }
    repeat(28) { trail += kit.fadeQuad("probe/trail$it", dot) }
  }

  /** 按钮：开始下一个任务 */
  fun startNext() {
    if (!created) create()
    val m = missions[next % missions.size]
    next++
    mission = m
    stopIndex = 0
    trailPos.clear()
    from = locate("earth")?.first ?: return
    probePos = from
    side = if (next % 2 == 0) 1f else -1f
    state = State.FLYING
    t = 0f
    tag.tag(m.zh, m.en)
    board.message("${m.zh}：${m.introZh}", "${m.en}: ${m.introEn}")
    speak(m.introZh, m.introEn)
  }

  fun stop() {
    state = State.IDLE
    mission = null
    if (!created) return
    for (e in trail + listOf(probe, tag.entity, board.entity)) kit.setVisible(e, false)
  }

  fun tick(dt: Float, center: Vector3, head: Pose, visible: Boolean) {
    if (state == State.IDLE || !created) return
    val m = mission ?: return
    val stop = m.stops[stopIndex]
    val target = locate(stop.target) ?: run { stop(); return }
    val (tp, td) = target
    val legSeconds = 4f + min(5f, from.distanceTo(tp) * 5f)
    when (state) {
      State.FLYING -> {
        t = min(1f, t + dt / legSeconds)
        val e = t * t * (3f - 2f * t)
        // 弯弯的轨道：二次贝塞尔曲线，控制点向一侧、向上偏
        val mid = (from + tp) * 0.5f
        val dir = (tp - from).let { Vector3(it.x, 0f, it.z) }
        val perp = if (dir.length() < 1e-4f) Vector3(1f, 0f, 0f) else SceneKit.UP.cross(dir.normalize())
        val ctrl = mid + perp * (from.distanceTo(tp) * 0.35f * side) + SceneKit.UP * 0.05f
        val endPos = tp + (from - tp).let { if (it.length() < 1e-4f) Vector3(0f) else it.normalize() } * (td / 2f + 0.03f)
        val a = from.lerp(ctrl, e)
        val b = ctrl.lerp(endPos, e)
        probePos = a.lerp(b, e)
        if (t >= 1f) {
          state = State.ARRIVED
          holdTimer = 7f
          board.message(stop.zh, stop.en)
          // 出发时的介绍可能还没讲完：排在后面，不打断
          speakQueued(stop.zh to stop.en)
        }
      }
      State.ARRIVED -> {
        // 故事讲完才飞下一站
        if (holdTimer > 1.5f || !busy()) holdTimer -= dt
        // 在目标旁边绕圈（飞出太阳系的就继续往外飘）
        val ang = holdTimer * 1.4f
        probePos =
            if (stop.target == "out") probePos + (probePos - center).let { Vector3(it.x, 0f, it.z) }.normalize() * (dt * 0.02f)
            else tp + Vector3(cos(ang), 0.25f, sin(ang)).normalize() * (td / 2f + 0.035f)
        if (holdTimer <= 0f) {
          if (stopIndex + 1 < m.stops.size) {
            stopIndex++
            from = probePos
            t = 0f
            state = State.FLYING
          } else {
            stop()
            return
          }
        }
      }
      else -> {}
    }
    // 尾迹：每隔一小段时间记一个点
    trailTimer += dt
    if (trailTimer > 0.12f) {
      trailTimer = 0f
      trailPos.addFirst(probePos)
      while (trailPos.size > trail.size) trailPos.removeLast()
    }
    for ((i, e) in trail.withIndex()) {
      val p = trailPos.getOrNull(i)
      kit.setVisible(e, visible && p != null)
      if (p != null) kit.place(e, p, kit.billboard(p, head), 0.012f * (1f - i / trail.size.toFloat()) + 0.003f)
    }
    kit.setVisible(probe, visible)
    val wobble = sin(t * 30f) * 3f
    kit.place(probe, probePos, kit.billboard(probePos, head) * com.meta.spatial.core.Quaternion(0f, 0f, wobble))
    kit.setVisible(tag.entity, visible)
    val tagPos = probePos + SceneKit.UP * 0.045f
    kit.place(tag.entity, tagPos, kit.facing(tagPos, head))
    kit.setVisible(board.entity, visible)
    val bp = center + SceneKit.UP * 0.42f
    kit.place(board.entity, bp, kit.facing(bp, head))
  }

  /** 探测器小图标：金色机身 + 白色天线锅 + 两侧蓝色太阳能板 */
  private fun probeBitmap(): Bitmap {
    val s = 128
    val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val panel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(50, 90, 200) }
    val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(140, 180, 255); strokeWidth = 2f }
    c.drawRect(8f, 54f, 46f, 74f, panel)
    c.drawRect(82f, 54f, 120f, 74f, panel)
    for (x in listOf(17f, 27f, 37f, 91f, 101f, 111f)) c.drawLine(x, 54f, x, 74f, grid)
    c.drawRect(46f, 62f, 82f, 66f, Paint().apply { color = Color.rgb(180, 180, 180) })
    c.drawRect(50f, 50f, 78f, 80f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(220, 175, 60) })
    c.drawArc(RectF(40f, 14f, 88f, 56f), 0f, 180f, true, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(235, 235, 240) })
    c.drawLine(64f, 35f, 64f, 20f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = 3f })
    return bmp
  }
}
