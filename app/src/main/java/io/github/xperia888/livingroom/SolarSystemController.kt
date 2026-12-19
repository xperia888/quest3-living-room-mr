// 文件位置：app/src/main/java/io/github/xperia888/livingroom/SolarSystemController.kt
// 作用：太阳系的全部"玩法"逻辑，每帧由 MainActivity.onSceneTick() 调用：
//   - 创建太阳、8 大行星、土星环、名牌、轨道线、知识卡片、提示牌；
//   - 行星公转 + 自转（带真实的自转轴倾角）；
//   - 用手抓起行星（远处的也会自动飞到手上）：一闪而过的同色"恒星爆炸"特效，行星在手指上方弹出放大、停止自转，
//     用另一只手拨动或用摇杆转动它，从星球中部横向散开同色冲击波，
//     头顶出现中英文知识卡片；松手后行星沿弧线飞回轨道；
//   - 动态效果：太阳光晕脉动、大气辉光、各纬度云带流动（FlowTexture.kt）、木星大红斑旋转、地球云层流动；
//   - 太阳系跟随孩子，始终在正前方腰部高度；
//   - 休息提醒（见 BreakReminder.kt）。

package io.github.xperia888.livingroom

import android.graphics.Bitmap
import java.util.concurrent.Future
import java.util.concurrent.Executors
import java.util.concurrent.Callable
import android.os.SystemClock
import android.graphics.Color
import android.net.Uri
import android.util.Log
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Query
import com.meta.spatial.core.Pose
import com.meta.spatial.core.Quaternion
import com.meta.spatial.core.Vector3
import com.meta.spatial.isdk.IsdkGrabState
import com.meta.spatial.isdk.IsdkGrabbable
import com.meta.spatial.isdk.IsdkSphereCollider
import com.meta.spatial.runtime.AlphaMode
import com.meta.spatial.runtime.ButtonBits
import com.meta.spatial.runtime.MaterialSidedness
import com.meta.spatial.runtime.SceneMaterial
import com.meta.spatial.runtime.SceneMesh
import com.meta.spatial.runtime.SceneTexture
import com.meta.spatial.toolkit.AppSystemActivity
import com.meta.spatial.toolkit.AvatarBody
import com.meta.spatial.toolkit.Controller
import com.meta.spatial.toolkit.Grabbable
import com.meta.spatial.toolkit.GrabbableType
import com.meta.spatial.toolkit.Mesh
import com.meta.spatial.toolkit.MeshCollision
import com.meta.spatial.toolkit.Scale
import com.meta.spatial.toolkit.Sphere
import com.meta.spatial.toolkit.Transform
import com.meta.spatial.toolkit.Visible
import com.meta.spatial.toolkit.getAbsoluteTransform
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class SolarSystemController(private val activity: AppSystemActivity) {

  companion object {
    private const val TAG = "LivingRoomSolar"
    /** 照亮星球的方向（指向光源），与 MainActivity 里 sunDirection 相反 */
    private val LIGHT_DIR = Vector3(1f, 3f, -2f).normalize()

    /** 太阳系半径（米）：跟随模式下固定大小，伸手就能够到外圈行星 */
    private const val FOLLOW_RADIUS = 1.0f

    /** 太阳在孩子正前方多远（米）：默认值，可以用摇杆或双手捏合推拉来调整 */
    private const val FOLLOW_DISTANCE = 0.75f
    private const val MIN_DISTANCE = 0.4f
    private const val MAX_DISTANCE = 2.5f

    /** 腰部高度 ≈ 眼睛高度 × 0.62（站着、坐着都适用） */
    private const val WAIST_RATIO = 0.62f

    /** 偏离超过这个距离（米）或角度（度），并且持续一段时间，才开始跟随 */
    private const val FOLLOW_START_DIST = 0.9f
    private const val FOLLOW_START_ANGLE = 70f
    private const val FOLLOW_DELAY = 1.5f
    private const val FOLLOW_SPEED = 1.2f

    /** 手靠近或抓过星球后，这么多秒内不跟随、不公转 */
    private const val INTERACT_HOLD = 4f

    /** 拿在手里的星球，表面离眼睛至少这么远（米），免得贴脸 */
    private const val VIEW_GAP = 0.42f

    /** 抓起时的弹出动画时长（秒） */
    private const val POP_SECONDS = 0.45f


    /** 松手后飞回轨道的时间（秒） */
    private const val RETURN_SECONDS = 0.9f

    /** 松手后知识卡片再停留的时间（秒） */
    private const val CARD_LINGER = 2f

    /** 碰撞球最小半径（米），小行星也要好抓 */
    private const val MIN_GRAB_RADIUS = 0.06f
    /** 月球紧挨着地球，碰撞球小一点，免得抓地球时抓到月球 */
    private const val MOON_GRAB_RADIUS = 0.028f
    /** 手离地球或月球多近（米）时，月球自动让开 */
    private const val MOON_REACH = 0.22f
    /** 移动太阳系的把手：直径、相对太阳系中心的位置（太阳正下方） */
    private const val MOVER_D = 0.05f
    private val MOVER_OFFSET = Vector3(0f, -0.17f, 0f)
    private const val EARTH_GRAB_RADIUS = 0.04f

    private const val TAG_W = 0.16f
    private const val TAG_H = 0.05f
    private const val CARD_W = 0.48f
    private const val CARD_H = 0.30f
    private const val MSG_W = 0.60f
    private const val MSG_H = MSG_W * 400f / 1024f
    private const val NOTE_W = 0.36f
    private const val NOTE_H = NOTE_W * 140f / 768f

    /**
     * 如果在头显里看到文字是左右镜像的，把这里改成 true 再重新安装即可。
     */
    private const val FLIP_TEXT_FACING = false

    private val UP = Vector3(0f, 1f, 0f)

    /**
     * "捏合"：手势追踪时左手食指捏合 = ButtonX、右手 = ButtonA（Meta 文档）；手柄用扳机。
     * 以前只认扳机，所以用手捏合拖动地面、双手推拉、双手拉伸都没反应。
     */
    private val PINCH_BITS =
        ButtonBits.ButtonTriggerL or ButtonBits.ButtonTriggerR or ButtonBits.ButtonX or ButtonBits.ButtonA

    /** 真实大小模式里太阳的直径（米） */
    private const val TRUE_SUN_D = 0.45f
    /** 真实距离模式：每 1 AU 多少米（海王星约 1.5 m） */
    private const val DIST_SCALE = 0.05f
    /** 彗星绕太阳一圈的秒数 */
    private const val COMET_SECONDS = 45f
  }

  private enum class Msg(val zh: String, val en: String) {
    HINT(
        "伸出手，捏住或抓住一颗行星，把它拿起来看看！双手捏合往前推、往回拉，可以调整太阳系的远近。",
        "Pinch or grab a planet to take a closer look! Pinch with both hands and push or pull to move the solar system.",
    ),
    BREAK(
        "休息一下吧！眨眨眼睛，看看远处的东西 20 秒。",
        "Time for a break! Blink and look at something far away for 20 seconds.",
    ),
    SYSTEM_SOLAR(
        "这是我们的太阳系：太阳、8 颗行星，还有矮行星冥王星和月球。",
        "This is our Solar System: the Sun, 8 planets, dwarf planet Pluto and the Moon.",
    ),
    SYSTEM_TRAPPIST(
        "这是 TRAPPIST-1 星系，离我们 40 光年：一颗红矮星和 7 颗像地球一样大的岩石行星。行星表面是想象图。",
        "This is TRAPPIST-1, 40 light-years away: a red dwarf star and seven Earth-sized rocky planets. Their surfaces are artist's impressions.",
    ),
    SYSTEM_KEPLER90(
        "这是开普勒-90 星系，离我们约 2,800 光年：一颗像太阳的恒星，也有 8 颗行星！行星表面是想象图。",
        "This is Kepler-90, about 2,800 light-years away: a Sun-like star that also has 8 planets! Their surfaces are artist's impressions.",
    ),
    SYSTEM_PROXIMA(
        "这是比邻星，离太阳最近的恒星（4.2 光年）。它的行星 b 在宜居带里。行星表面是想象图。",
        "This is Proxima Centauri, the closest star to the Sun (4.2 light-years). Its planet b is in the habitable zone. Surfaces are artist's impressions.",
    ),
    TRUE_SIZE(
        "真实大小：如果太阳像一个大健身球，地球只有一粒绿豆那么大！太阳里能装下 130 万个地球。",
        "True sizes: if the Sun were a big exercise ball, Earth would be the size of a bean! 1.3 million Earths could fit inside the Sun.",
    ),
    TRUE_DISTANCE(
        "真实距离：如果地球离太阳 5 厘米，海王星就在 1.5 米外！星球都放大了几千倍才看得见。",
        "True distances: if Earth were 5 cm from the Sun, Neptune would be 1.5 m away! The planets are enlarged thousands of times so you can see them.",
    ),
    SCHEMATIC(
        "回到示意图：大小和距离都缩小、压缩了，方便一起看。",
        "Back to the overview: sizes and distances are squeezed so everything fits.",
    ),
    NO_VOICE(
        "这种语言的讲解录音还没有装进来，先看文字吧。",
        "Voice recordings for this language are not installed yet, so please read the text.",
    ),
    SESSION_OVER(
        "今天的太空旅行结束啦！摘下头显，让眼睛休息一下吧。",
        "That's all for today's space trip! Take off the headset and rest your eyes.",
    ),
  }

  private inner class Body(var layout: PlanetLayout) {
    val body = layout.body
    /** 在轨道上的星球，也是用手抓的那个物体 */
    lateinit var entity: Entity
    /** 抓起时显示在手指前方的放大版星球 */
    lateinit var inspect: Entity
    var ring: Entity? = null
    var clouds: Entity? = null
    var halo: Entity? = null
    var halo2: Entity? = null
    /** 抓起时的"恒星爆炸"特效（第一次抓起时才创建） */
    var explosion: Explosion? = null
    lateinit var tag: Entity
    lateinit var card: Entity
    var swatch = Color.WHITE
    /** 会流动的表面 / 云层贴图（没有大气流动的星球为 null） */
    var flow: FlowTexture? = null
    var cloudFlow: FlowTexture? = null
    var ringFlow: RingFlow? = null

    var angle = layout.startAngle
    var spinDeg = 0f
    var cloudDeg = 0f
    /** 当前显示的位置和直径（抓着时 = 手指前方的放大版） */
    var pos = Vector3(0f)
    var diameter = layout.diameter
    var held = false
    var hovered = false
    var popT = 1f
    var returnT = -1f
    var returnFrom = Vector3(0f)
    var cardTimer = 0f
    var lastGrabTime = 0L
    /** 抓在手里时的姿态（停止自转，由手势或摇杆转动） */
    var inspectRot = Quaternion()
    var cloudHeldDeg = 0f
    /** 当前显示的姿态（自转 / 手里转动 / 飞回途中） */
    var curRot = Quaternion()
    /** 卫星（月球）绕着转的那颗行星 */
    var parent: Body? = null
    /** 0..1：手靠近地球时月球"让开"的程度 */
    var spread = 0f
    /** 潮汐锁定：一面永远朝着恒星（TRAPPIST-1 的行星） */
    var locked = false
    /** 双手拉伸后的放大倍数（相对抓起时的大小） */
    var zoom = 1f
    /** 抓起后还没开始讲解（拿稳 0.35 秒才讲，误碰一下不会把正在讲的打断） */
    var narratePending = false
    /** 表面贴图（站上星球、日月食演示要用） */
    var bmp: Bitmap? = null

    val tilt = Quaternion(0f, 0f, layout.body.axialTiltDeg)
  }

  private val reminder = BreakReminder()
  private val bodies = mutableListOf<Body>()
  private val sun: Body
    get() = bodies[0]

  private lateinit var orbits: Entity
  private lateinit var sunActivity: SunActivity
  private lateinit var note: Entity
  private val messages = HashMap<Msg, Entity>()
  private val visibleState = HashMap<Long, Boolean>()

  /** 输入事件计数：实体 id → 抓住 / 靠近它的手的数量 */
  /**
   * 每个物体现在被哪些"手"（输入源）抓着。按手分别记录：同一只手重复的"抓住"只算一次；
   * 一只手同一时间只能抓一个东西，抓新的就把它从旧的上面去掉——这样漏掉"松开"事件时不会卡住。
   */
  private val grabSources = HashMap<Long, MutableSet<Long>>()

  private fun grabCount(id: Long): Int = grabSources[id]?.size ?: 0

  private var layout = SolarLayout.compute(FOLLOW_RADIUS)
  private var center = Vector3(0f)
  private var placed = false

  /** 握住整个太阳系用的"把手"：太阳正下方一颗发光的小球 */
  private lateinit var mover: Entity
  private lateinit var moverTag: Entity
  private var moverHeld = false
  /** 握住把手那一刻：太阳系中心相对把手的偏移 */
  private var moverOffset = Vector3(0f)
  /** 用户调过的高度（相对腰部高度，米） */
  private var heightOffset = 0f
  /** 现在正拿在手里的那颗星球（同一时间只允许一颗） */
  private var activeBody: Body? = null
  /** 所有星系的天体和布局；bodies 是当前显示的那一组 */
  private val systems = mutableListOf<List<Body>?>()
  private val systemLayouts = mutableListOf<SystemLayout>()
  private var systemIndex = 0
  private lateinit var switcher: Entity
  private lateinit var switcherTag: Entity
  private var switcherHeld = false
  private lateinit var warp: WarpEffect
  private var warpSwitched = true
  /** 星系大小比例（星际穿越时 1 → 0 → 1） */
  private var appear = 1f
  private var pendingSystemMsg: Msg? = null
  private val grabEnabled = HashMap<Long, Boolean>()
  private var following = false
  private var offTimer = 0f
  private var interactTimer = 0f
  private var timeScale = 1f
  private var orbitVersion = 0
  private var elapsed = 0f
  private var lastNanos = 0L
  private var currentMsg: Msg? = null
  private var msgTimer = 0f
  private var msgPos: Vector3? = null
  private var everGrabbed = false
  private var hidden = false

  /** 被休息提醒收起来了（hidden 还包括：在看日月食演示、站在星球上） */
  private var reminderHidden = false
  private var lastHead = Pose(Vector3(0f, 1.2f, 0f))

  // ---------------------------------------------------------------- 新功能：卫星、小行星带、彗星、时间、对比、日月食、语音、问答、站上星球、探测器

  private val kit = SceneKit(activity)
  private lateinit var satellites: Satellites
  private lateinit var belt: AsteroidBelt
  private lateinit var cometTail: CometTail
  private lateinit var narrator: Narrator
  private lateinit var quiz: QuizGame
  private lateinit var eclipse: EclipseDemo
  private lateinit var stand: StandOnPlanet
  private lateinit var probe: ProbeMission
  private val buttons = mutableListOf<ToolButton>()
  private var voiceWarned = false

  /** 时间快慢：1 = 正常，0 = 暂停 */
  private val speeds = floatArrayOf(1f, 4f, 16f, 0.25f, 0f)
  private var speedIndex = 0
  private val userSpeed: Float
    get() = speeds[speedIndex]
  /** 地球已经绕太阳转了几圈（地球年） */
  private var yearsElapsed = 0f

  private enum class ScaleMode { SCHEMATIC, TRUE_SIZE, TRUE_DISTANCE }
  private var scaleMode = ScaleMode.SCHEMATIC
  /** 从对比模式回到示意图时，星球平滑飞回去的剩余时间 */
  private var modeLerp = 0f
  /** 真实大小模式：每个天体在一排里的位置（离太阳中心多远，米） */
  private val rowOffset = HashMap<String, Float>()

  private fun modeActive() = systemIndex == 0 && scaleMode != ScaleMode.SCHEMATIC

  /** 彗星在对比模式里不显示 */
  private fun bodyShown(b: Body): Boolean = !(b.body.id == "comet" && modeActive())

  private fun speak(zh: String, en: String) {
    narrator.speak(zh, en)
  }

  private fun createFeatures() {
    satellites = Satellites(kit)
    belt = AsteroidBelt(kit)
    cometTail = CometTail(kit)
    narrator = Narrator(activity)
    quiz = QuizGame(activity, kit, ::speak, { narrator.say(it) }, { narrator.isBusy() })
    eclipse =
        EclipseDemo(
            kit,
            { solarBmp("sun") },
            { solarBmp("earth") },
            { solarBmp("moon") },
            { dir -> setLight(dir) },
            ::speak,
            { narrator.isBusy() },
        )
    stand = StandOnPlanet(kit, ::handStates, ::speak) { narrator.say(it) }
    probe = ProbeMission(kit, ::locate, ::speak, { narrator.say(listOf(it), queue = true) }, { narrator.isBusy() })

    // 工具按钮：排在把手两边。左边：问答、时间、对比、语言；右边（换星系之后）：日月食、探测器、站上去
    buttons +=
        ToolButton("quiz", Color.rgb(255, 196, 60), -0.09f, { solarOnly() && !stand.active }) { toggleQuiz() }
    buttons += ToolButton("time", Color.rgb(120, 230, 160), -0.18f, { !stand.active }) { cycleSpeed() }
    buttons += ToolButton("scale", Color.rgb(255, 140, 110), -0.27f, { solarOnly() }) { cycleScaleMode() }
    buttons += ToolButton("voice", Color.rgb(200, 200, 210), -0.36f, { true }) { toggleVoice() }
    buttons += ToolButton("eclipse", Color.rgb(250, 120, 70), 0.18f, { systemIndex == 0 && solarReady && !stand.active }) { toggleEclipse() }
    buttons += ToolButton("probe", Color.rgb(140, 200, 255), 0.27f, { solarOnly() && scaleMode == ScaleMode.SCHEMATIC }) { startProbe() }
    buttons += ToolButton("stand", Color.rgb(230, 170, 255), 0.36f, { systemIndex == 0 && solarReady && !eclipse.active }) { toggleStand() }
    refreshButtonLabels()
  }

  /** 两只手的位置和是否在捏合（手柄：扳机） */
  private fun handStates(): List<Pair<Vector3, Boolean>> =
      handEntities().mapNotNull { h ->
        try {
          val pinch =
              h.hasComponent<Controller>() &&
                  h.getComponent<Controller>().let { c -> c.isActive && (c.buttonState and PINCH_BITS) != 0 }
          handPos(h) to pinch
        } catch (t: Throwable) {
          null
        }
      }

  /** 只在太阳系、而且不在日月食演示、不站在星球上时可用 */
  private fun solarOnly(): Boolean = systemIndex == 0 && solarReady && !eclipse.active && stand.standingOn == null

  private fun solarBody(id: String): Body? = systems.getOrNull(0)?.firstOrNull { it.body.id == id }

  private fun solarBmp(id: String): Bitmap =
      solarBody(id)?.bmp ?: Bitmap.createBitmap(4, 2, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }

  private fun locate(id: String): Pair<Vector3, Float>? {
    if (id == "out") {
      val dir = Vector3(center.x - lastHead.t.x, 0f, center.z - lastHead.t.z).let { if (it.length() < 1e-3f) Vector3(0f, 0f, -1f) else it.normalize() }
      return center + dir * (layout.outerExtent + 0.25f) to 0.02f
    }
    val b = bodies.firstOrNull { it.body.id == id } ?: return null
    return b.pos to b.diameter
  }

  private var lightDir: Vector3? = null
  private val defaultLight = Vector3(-1f, -3f, 2f).normalize()

  /** 改场景灯光照过来的方向（null = 恢复默认） */
  private fun setLight(dir: Vector3?) {
    val d = dir?.normalize() ?: defaultLight
    lightDir?.let { if (it.dot(d) > 0.9998f) return }
    lightDir = d
    try {
      activity.scene.setLightingEnvironment(
          ambientColor = Vector3(0.55f),
          sunColor = Vector3(2.2f, 2.1f, 2.0f),
          sunDirection = d,
          environmentIntensity = 0.3f,
      )
    } catch (t: Throwable) {
      Log.w(TAG, "setLightingEnvironment failed", t)
    }
  }

  private fun toggleQuiz() {
    if (!quiz.active) probe.stop()
    quiz.toggle(cometAvailable = scaleMode == ScaleMode.SCHEMATIC)
    if (quiz.active && scaleMode != ScaleMode.SCHEMATIC) setScaleMode(ScaleMode.SCHEMATIC)
    if (currentMsg == Msg.HINT) hideMessage()
    refreshButtonLabels()
  }

  private fun cycleSpeed() {
    speedIndex = (speedIndex + 1) % speeds.size
    val (zh, en) =
        when (userSpeed) {
          0f -> "时间暂停了。" to "Time is paused."
          0.25f -> "慢放：时间变慢 4 倍。" to "Slow motion: time runs 4 times slower."
          1f -> "时间恢复正常。地球绕太阳一圈 = 一年。" to "Normal time. One trip of Earth around the Sun is one year."
          4f -> "快进 4 倍！看，水星转得最快，海王星最慢。" to "Fast forward 4 times! Look, Mercury is fastest and Neptune is slowest."
          else -> "快进 16 倍！一眨眼，地球就绕太阳转了一圈。" to "Fast forward 16 times! Earth goes around the Sun in a blink."
        }
    speak(zh, en)
    refreshButtonLabels()
  }

  private fun cycleScaleMode() {
    setScaleMode(
        when (scaleMode) {
          ScaleMode.SCHEMATIC -> ScaleMode.TRUE_SIZE
          ScaleMode.TRUE_SIZE -> ScaleMode.TRUE_DISTANCE
          ScaleMode.TRUE_DISTANCE -> ScaleMode.SCHEMATIC
        }
    )
  }

  private fun setScaleMode(m: ScaleMode) {
    if (m == scaleMode) return
    scaleMode = m
    modeLerp = 2.5f
    if (m != ScaleMode.SCHEMATIC) {
      quiz.stop()
      probe.stop()
    }
    if (m == ScaleMode.TRUE_SIZE) computeRow()
    rebuildOrbits()
    // 碰撞球跟着新的大小调整：真实大小时地球只有几毫米，也要能抓到
    for (b in systems.getOrNull(0) ?: emptyList()) {
      val d = modeDiameter(b)
      val r = if (m == ScaleMode.SCHEMATIC) grabRadiusLocal(d, b.body.id) else max(0.55f, 0.018f / d)
      b.entity.setComponent(Sphere(r))
      b.entity.setComponent(IsdkSphereCollider(r))
    }
    val msg =
        when (m) {
          ScaleMode.TRUE_SIZE -> Msg.TRUE_SIZE
          ScaleMode.TRUE_DISTANCE -> Msg.TRUE_DISTANCE
          ScaleMode.SCHEMATIC -> Msg.SCHEMATIC
        }
    showMessage(msg, 12f)
    speak(msg.zh, msg.en)
    refreshButtonLabels()
  }

  private fun toggleVoice() {
    val l = narrator.toggle()
    refreshButtonLabels()
    if (narrator.isReady()) {
      speak("现在用中文讲解。", "Now speaking English.")
    } else {
      showMessage(Msg.NO_VOICE, 8f)
    }
  }

  private fun toggleEclipse() {
    if (eclipse.active) {
      eclipse.stop()
      setLight(null)
    } else {
      quiz.stop()
      probe.stop()
      stand.exit()
      setScaleMode(ScaleMode.SCHEMATIC)
      hideMessage()
      eclipse.start()
    }
    refreshButtonLabels()
  }

  private fun startProbe() {
    quiz.stop()
    if (currentMsg == Msg.HINT) hideMessage()
    probe.startNext()
  }

  private fun toggleStand() {
    if (stand.toggle()) {
      quiz.stop()
      probe.stop()
      setScaleMode(ScaleMode.SCHEMATIC)
      hideMessage()
    }
    refreshButtonLabels()
  }

  private var timeLabelKey = ""

  private fun refreshButtonLabels() {
    for (b in buttons) {
      val (zh, en) =
          when (b.key) {
            "quiz" -> if (quiz.active) "结束问答" to "Stop quiz" else "问答闯关" to "Quiz"
            "time" -> {
              val sp = when (userSpeed) { 0f -> "暂停"; 0.25f -> "慢放 ×¼"; else -> "×${userSpeed.toInt()}" }
              val spEn = when (userSpeed) { 0f -> "Paused"; 0.25f -> "Slow ×¼"; else -> "×${userSpeed.toInt()}" }
              "时间 $sp" to "$spEn · Year ${yearsElapsed.toInt() + 1}"
            }
            "scale" ->
                when (scaleMode) {
                  ScaleMode.SCHEMATIC -> "大小对比" to "Real sizes"
                  ScaleMode.TRUE_SIZE -> "距离对比" to "Real distances"
                  ScaleMode.TRUE_DISTANCE -> "回示意图" to "Overview"
                }
            "voice" -> if (narrator.lang == Narrator.Lang.ZH) "中文讲解" to "Tap for English" else "English" to "点我换中文"
            "eclipse" -> if (eclipse.active) "结束演示" to "Stop demo" else "日食月食" to "Eclipses"
            "probe" -> "探测器" to "Space probe"
            "stand" -> if (stand.active) "回到太空" to "Back to space" else "站上星球" to "Stand on it"
            else -> "" to ""
          }
      b.label.tag(zh, en)
    }
    timeLabelKey = "$speedIndex/${yearsElapsed.toInt()}"
  }

  /** 把手两边的一个小球按钮：捏一下（或握一下）就触发 */
  private inner class ToolButton(
      val key: String,
      color: Int,
      val slot: Float,
      val usable: () -> Boolean,
      val onPress: () -> Unit,
  ) {
    val entity: Entity
    val label = kit.TextBoard("btn/$key", 0.10f, 0.03125f)
    var wasHeld = false

    init {
      val uri = "mesh://btn/$key"
      activity.registerMeshCreator(uri) { _: Entity ->
        SceneMesh.sphere(0.5f, kit.unlitMaterial(SceneTexture(buttonBitmap(color))))
      }
      entity =
          Entity.create(
              listOf(
                  Mesh(Uri.parse(uri), MeshCollision.LineTest),
                  Transform(Pose(Vector3(0f, -10f, 0f))),
                  Scale(Vector3(MOVER_D * 0.9f)),
                  Sphere(0.9f),
                  IsdkSphereCollider(0.9f),
                  Grabbable(true, GrabbableType.PIVOT_Y),
              )
          )
    }
  }

  private fun buttonBitmap(color: Int): Bitmap {
    val w = 64
    val h = 32
    val px = IntArray(w * h)
    for (y in 0 until h) for (x in 0 until w) {
      val k = 0.75f + 0.25f * kotlin.math.sin(y / 32f * PI.toFloat())
      px[y * w + x] = Color.argb(200, (Color.red(color) * k).toInt(), (Color.green(color) * k).toInt(), (Color.blue(color) * k).toInt())
    }
    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
  }

  /**
   * 按钮一排的左右方向。以前每帧都按"人 → 太阳系"重新算，头一动按钮就左右滑，伸手去按时会"逃跑"。
   * 现在固定住：只在太阳系跟着人移动、被拖动、或人绕到侧面很多（超过 40°）时才更新。
   */
  private var barRight: Vector3? = null

  private fun toolbarRight(head: Pose): Vector3 {
    val view = Vector3(center.x - head.t.x, 0f, center.z - head.t.z)
    val now = if (view.length() < 1e-3f) Vector3(1f, 0f, 0f) else UP.cross(view.normalize()).normalize() * -1f
    val cur = barRight
    val handNear = toolbarHovered()
    if (cur == null || following || moverHeld || (!handNear && cur.dot(now) < 0.766f)) barRight = now
    return barRight ?: now
  }

  /** 手正靠近把手、换星系球或任意一个工具按钮 */
  private fun toolbarHovered(): Boolean =
      hoverSince.containsKey(mover.id) || hoverSince.containsKey(switcher.id) || buttons.any { hoverSince.containsKey(it.entity.id) }

  private fun updateButtons(head: Pose) {
    val right = toolbarRight(head)
    for (b in buttons) {
      val show = !reminderHidden && b.usable() && !warp.active
      val canUse = show && activeBody == null && !moverHeld
      val held = canUse && isGrabbed(b.entity)
      if (held && !b.wasHeld) {
        Log.i(TAG, "Button ${b.key}")
        b.onPress()
      }
      b.wasHeld = held
      val pos = center + MOVER_OFFSET + right * b.slot
      if (!held) b.entity.setComponent(Transform(Pose(pos, Quaternion())))
      setVisible(b.entity, show)
      setGrabEnabled(b.entity, canUse)
      kit.setVisible(b.label.entity, show)
      if (show) {
        val lp = pos + UP * -(MOVER_D / 2f + 0.025f)
        kit.place(b.label.entity, lp, facing(lp, head))
      }
    }
    if (timeLabelKey != "$speedIndex/${yearsElapsed.toInt()}") refreshButtonLabels()
  }

  // ------------------------------------------------ 对比模式的位置和大小

  private fun trueSizeD(b: CelestialBody): Float = TRUE_SUN_D * b.radiusKm / SolarSystemCatalog.SUN.radiusKm

  /** 真实大小：太阳在左边，行星按顺序排在右边一排（月球紧跟地球） */
  private fun computeRow() {
    rowOffset.clear()
    val order = listOf("mercury", "venus", "earth", "moon", "mars", "jupiter", "saturn", "uranus", "neptune", "pluto")
    // 太阳和第一颗行星之间留出一大段空，行星之间也拉开，名字一高一低错开，不会挤在一起
    var x = TRUE_SUN_D / 2f + 0.14f
    var prevExt = 0f
    rowIndex.clear()
    for ((i, id) in order.withIndex()) {
      val cb = solarBody(id)?.body ?: continue
      val ext = max(0.004f, extentOf(cb, trueSizeD(cb)))
      x += prevExt + ext + if (prevExt == 0f) 0f else 0.055f
      rowOffset[id] = x
      rowIndex[id] = i
      prevExt = ext
    }
    // 整排（太阳左边缘到最后一颗）居中摆在太阳系原来的中心
    rowMid = (x + prevExt - TRUE_SUN_D / 2f) / 2f
  }

  private val rowIndex = HashMap<String, Int>()
  private var rowMid = 0.25f

  private fun viewRight(): Vector3 {
    barRight?.let { return it }
    val view = Vector3(center.x - lastHead.t.x, 0f, center.z - lastHead.t.z)
    return if (view.length() < 1e-3f) Vector3(1f, 0f, 0f) else UP.cross(view.normalize()).normalize() * -1f
  }

  /** 对比模式下天体该在的位置；不在对比模式返回 null */
  private fun modeTarget(b: Body): Vector3? {
    if (!modeActive()) return null
    return when (scaleMode) {
      ScaleMode.TRUE_SIZE -> {
        val sunPos = center - viewRight() * rowMid
        if (b.body.isSun) sunPos else sunPos + viewRight() * (rowOffset[b.body.id] ?: 0f)
      }
      ScaleMode.TRUE_DISTANCE -> {
        if (b.body.isSun) return center
        if (b.parent != null) {
          val e = orbitTargetForMode(b.parent!!)
          return Vector3(e.x + cos(b.angle) * 0.012f, e.y, e.z - sin(b.angle) * 0.012f)
        }
        orbitTargetForMode(b)
      }
      else -> null
    }
  }

  private fun orbitTargetForMode(b: Body): Vector3 {
    val r = b.body.orbitAu * DIST_SCALE
    return Vector3(center.x + cos(b.angle) * r, center.y, center.z - sin(b.angle) * r)
  }

  private fun modeDiameter(b: Body): Float {
    if (!modeActive()) return b.layout.diameter
    return when (scaleMode) {
      ScaleMode.TRUE_SIZE -> max(0.0012f, trueSizeD(b.body))
      ScaleMode.TRUE_DISTANCE -> if (b.body.isSun) 0.02f else 0.006f + 0.012f * kotlin.math.sqrt(b.body.radiusKm / SolarSystemCatalog.LARGEST_PLANET_RADIUS_KM)
      else -> b.layout.diameter
    }
  }

  // ------------------------------------------------ 彗星轨道

  private fun cometLayout(): PlanetLayout =
      PlanetLayout(
          body = SolarSystemCatalog.COMET,
          diameter = 0.022f,
          inspectDiameter = 0.13f,
          orbitRadius = 0f,
          orbitSeconds = COMET_SECONDS,
          spinSeconds = 12f,
          startAngle = 2.8f,
      )

  /** 彗星轨道：很扁的椭圆，太阳在一个焦点上；近日点贴着太阳，远日点在冥王星外面 */
  private fun cometOrbit(): Triple<Float, Float, Float> {
    val l = systemLayouts.getOrNull(0) ?: layout
    val q = l.sun.diameter / 2f + 0.07f
    val big = l.outerExtent + 0.06f
    val a = (q + big) / 2f
    val e = (big - q) / (big + q)
    return Triple(a, e, q)
  }

  private fun cometRadius(theta: Float): Float {
    val (a, e, _) = cometOrbit()
    return a * (1f - e * e) / (1f + e * cos(theta))
  }

  /** 开普勒第二定律：离太阳近时飞得快，远时飞得慢 */
  private fun cometRate(theta: Float): Float {
    val (a, e, _) = cometOrbit()
    val r = cometRadius(theta)
    return 2f * PI.toFloat() * a * a * kotlin.math.sqrt(1f - e * e) / (COMET_SECONDS * r * r)
  }

  private fun cometPos(theta: Float): Vector3 {
    val r = cometRadius(theta)
    val x = r * cos(theta)
    val z = r * sin(theta)
    val inc = 0.3f // 轨道面倾斜约 17°
    val w = 0.9f // 近日点方向
    val lx = x
    val ly = z * sin(inc)
    val lz = z * cos(inc)
    return Vector3(center.x + lx * cos(w) - lz * sin(w), center.y + ly, center.z - (lx * sin(w) + lz * cos(w)))
  }

  private var cometPrev = Vector3(0f)

  private fun updateFeatures(head: Pose, dt: Float) {
    val visible = !reminderHidden
    // 卫星：拿起木星或土星时展开
    val held = activeBody?.takeIf { it.held }
    satellites.tick(dt, if (hidden) null else held?.body?.id, held?.pos ?: center, held?.diameter ?: 0.1f, held?.curRot ?: Quaternion(), head, userSpeed)

    // 小行星带
    val beltOn = systemIndex == 0 && !hidden && !modeActive() && solarReady
    val l0 = systemLayouts[0]
    val mars = l0.planets.first { it.body.id == "mars" }
    val jup = l0.planets.first { it.body.id == "jupiter" }
    val inner = mars.orbitRadius + mars.diameter / 2f + 0.015f
    val outer = max(inner + 0.03f, jup.orbitRadius - jup.diameter / 2f - 0.015f)
    belt.tick(dt, center, inner, outer, appear, beltOn, timeScale * userSpeed)

    // 彗星的尾巴
    val comet = bodies.firstOrNull { it.body.id == "comet" }
    if (comet != null) {
      val shown = !hidden && bodyShown(comet) && appear > 0.05f
      val vel = comet.pos - cometPrev
      cometPrev = comet.pos
      val r = comet.pos.distanceTo(sun.pos)
      val (_, _, q) = cometOrbit()
      val act = ((0.6f - r) / (0.6f - q)).coerceIn(0f, 1f)
      cometTail.tick(comet.pos, sun.pos, vel, comet.diameter, act, if (comet.held) 1f else appear, head, shown)
    } else {
      cometTail.tick(center, center, Vector3(0f), 0f, 0f, 1f, head, false)
    }

    quiz.tick(dt, center, head, visible && !hidden)
    probe.tick(dt, center, head, visible && !hidden)
    eclipse.tick(dt, center, head, eclipse.active && isGrabbed(eclipse.moon), userSpeed, visible)
    stand.tick(dt, head, elapsed)
    if (stand.selecting || stand.standingOn != null) refreshStandLabel()
  }

  private var standLabelState = false

  private fun refreshStandLabel() {
    if (standLabelState != stand.active) {
      standLabelState = stand.active
      refreshButtonLabels()
    }
  }

  /** 拿起星球时：问答 / 站上星球优先处理；否则朗读名字和一条小知识 */
  private fun onPickFeature(b: Body): Boolean {
    if (stand.selecting) {
      val bmp = b.bmp
      if (bmp != null && stand.enter(b.body.id, b.body.nameZh, b.body.nameEn, bmp, lastHead)) {
        refreshButtonLabels()
        return true
      }
      return true
    }
    if (quiz.onPick(b.body.id, b.body.nameZh, b.body.nameEn, b.pos)) return true
    b.narratePending = true
    return false
  }

  private fun narrateBody(b: Body) {
    b.narratePending = false
    val facts = b.body.facts
    if (facts.isNotEmpty()) {
      // 名字 + 卡片上的全部小知识（和卡片上的顺序一样）
      narrator.say(listOf(b.body.nameZh to b.body.nameEn) + facts.map { it.zh to it.en }, tag = "body:${b.body.id}")
      if (!narrator.isReady() && !voiceWarned && elapsed > 5f) {
        voiceWarned = true
        Log.w(TAG, "No TTS voice for ${narrator.lang}")
      }
    }
  }

  // ---------------------------------------------------------------- 创建

  fun create() {
    val t0 = SystemClock.elapsedRealtime()
    // 太阳系的贴图、流动纹理、光晕、名字牌全部在后台多线程并行准备（以前都在主线程一个个算，打开很慢）
    val solarBodies = listOf(SolarSystemCatalog.SUN) + SolarSystemCatalog.PLANETS + SolarSystemCatalog.MOON + SolarSystemCatalog.COMET
    val solarPreps = solarBodies.mapIndexed { i, b -> prepPool.submit(Callable { prepare(b, i + 1) }) }
    // 其他星系排在后面慢慢准备，启动后再悄悄建好
    val tl = Trappist.layout()
    val kl = ExoSystems.kepler90Layout()
    val pl = ExoSystems.proximaLayout()
    val exoDefs =
        listOf(
            listOf(Trappist.STAR) + Trappist.PLANETS to tl,
            listOf(ExoSystems.KEPLER90_STAR) + ExoSystems.KEPLER90_PLANETS to kl,
            listOf(ExoSystems.PROXIMA_STAR) + ExoSystems.PROXIMA_PLANETS to pl,
        )
    systemLayouts += listOf(layout, tl, kl, pl)
    systemPreps += solarPreps
    for ((list, _) in exoDefs) systemPreps += list.mapIndexed { i, b -> prepPool.submit(Callable { prepare(b, 100 + i) }) }

    // 不再等所有贴图都准备好：太阳先出现，行星准备好一颗就放一颗（见 buildSolarProgress）
    solarLayouts = listOf(layout.sun) + layout.planets + moonLayout() + cometLayout()
    systems += listOf(null, null, null, null)

    note =
        quadEntity("mesh://note", NOTE_W, NOTE_H) {
          Textures.noteTag("大小和距离不按真实比例", "Sizes and distances are not to scale")
        }
    for (m in Msg.values()) {
      val e = quadEntity("mesh://msg/${m.name.lowercase()}", MSG_W, MSG_H) { Textures.messageCard(m.zh, m.en) }
      setVisible(e, false)
      messages[m] = e
    }
    orbits = Entity.create(listOf(Transform(Pose(Vector3(0f, -10f, 0f)))))
    rebuildOrbits()
    sunActivity = SunActivity(activity).also { it.create() }
    warp = WarpEffect(activity).also { it.create() }
    createMover()
    createFeatures()
    Log.i(TAG, "startup: create() took ${SystemClock.elapsedRealtime() - t0} ms")
  }

  /** 后台准备好的一个天体：贴图、流动纹理、光晕、名字牌和信息卡的图片 */
  private class Prep(
      val b: CelestialBody,
      val bmp: Bitmap,
      val swatch: Int,
      val flow: FlowTexture?,
      val ring: RingFlow?,
      val cloudFlow: FlowTexture?,
      val halo: FadeTexture?,
      val halo2: FadeTexture?,
      val tagBmp: Bitmap,
      val cardBmp: Bitmap,
  )

  private val prepPool =
      Executors.newFixedThreadPool(3) { r -> Thread(r, "solar-prep").apply { isDaemon = true } }
  /** 每个星系的准备任务（按星系顺序：太阳系、TRAPPIST-1、开普勒-90、比邻星） */
  private val systemPreps = mutableListOf<List<Future<Prep>>>()

  /** 纯计算，可以在后台线程跑（不碰实体和 GPU） */
  private fun prepare(b: CelestialBody, seed: Int): Prep {
    val t0 = SystemClock.elapsedRealtime()
    val bmp = PlanetTextures.surface(activity, b, seed)
    val swatch = PlanetTextures.swatch(bmp)
    var flow: FlowTexture? = null
    if (b.id == "earth") flow = FlowTexture(bmp, 1024, 512, FlowProfiles.earthOcean, ocean = true)
    FlowProfiles.forBody(b.id)?.let { profile ->
      val big = b.id == "jupiter"
      val swirl = if (big) FlowTexture.findRedSpot(bmp) else null
      flow = FlowTexture(bmp, if (big) 1024 else 512, if (big) 512 else 256, profile, swirl, boil = b.isSun)
    }
    val ring = if (b.hasRings) RingFlow(PlanetTextures.saturnRing(activity), PlanetTextures.saturnRingProfile(activity)) else null
    val cloudFlow =
        when (b.id) {
          "mars" -> FlowTexture(PlanetTextures.marsDust(), 512, 256, FlowProfiles.marsDust, cloudAlpha = true)
          "earth" -> PlanetTextures.earthClouds(activity)?.let { FlowTexture(it, 512, 256, FlowProfiles.earthClouds, cloudAlpha = true) }
          else -> null
        }
    var halo: FadeTexture? = null
    var halo2: FadeTexture? = null
    if (b.isSun) {
      val red = b.style == SurfaceStyle.RED_DWARF
      halo = FadeTexture.fromBitmap(PlanetTextures.corona(1f / 3f, 11, 0.8f, red = red))
      halo2 = FadeTexture.fromBitmap(PlanetTextures.corona(1f / 3.6f, 29, 0.45f, red = red))
    } else {
      PlanetTextures.atmosphereColor(b.id)?.let { c -> halo = FadeTexture.fromBitmap(PlanetTextures.glow(c, 0.85f, 0.3f, 2.2f, size = 128)) }
    }
    flow?.prepareFirstFrame()
    ring?.prepareFirstFrame()
    cloudFlow?.prepareFirstFrame()
    val pr = Prep(b, bmp, swatch, flow, ring, cloudFlow, halo, halo2, Textures.nameTag(b.nameZh, b.nameEn), Textures.infoCard(b, swatch))
    Log.i(TAG, "startup: prepared ${b.id} in ${SystemClock.elapsedRealtime() - t0} ms")
    return pr
  }

  private var solarLayouts: List<PlanetLayout> = emptyList()
  private var solarReady = false

  /** 按顺序把准备好的太阳系天体放出来（每帧最多 2 个），全部放好后太阳系才算完整 */
  private fun buildSolarProgress() {
    if (solarReady) return
    val preps = systemPreps[0]
    var built = 0
    while (bodies.size < preps.size && built < 2 && preps[bodies.size].isDone) {
      val i = bodies.size
      val b = build(listOf(preps[i].get()), listOf(solarLayouts[i]))[0]
      if (b.body.id == "moon") b.parent = bodies.firstOrNull { it.body.id == "earth" }
      if (hidden) {
        setVisible(b.entity, false)
        setGrabEnabled(b.entity, false)
      }
      bodies += b
      built++
    }
    if (bodies.size == preps.size) {
      solarReady = true
      systems[0] = bodies.toList()
      Log.i(TAG, "startup: solar system complete at ${(elapsed * 1000).toInt()} ms after first frame")
    }
  }

  /** 第 idx 个星系还没建好就现在建（要用到时才会走到这里） */
  private fun ensureSystem(idx: Int): List<Body> {
    systems[idx]?.let { return it }
    val t0 = SystemClock.elapsedRealtime()
    val l = systemLayouts[idx]
    val list = build(systemPreps[idx].map { it.get() }, listOf(l.sun) + l.planets)
    deactivate(list)
    systems[idx] = list
    Log.i(TAG, "built system $idx in ${SystemClock.elapsedRealtime() - t0} ms")
    return list
  }

  /** 启动 2 秒后，哪个星系的贴图在后台准备好了，就趁空把它建好（每帧最多一个） */
  private fun buildPendingSystems() {
    if (elapsed < 2f || !solarReady) return
    for (i in systems.indices) {
      if (systems[i] == null && systemPreps[i].all { it.isDone }) {
        ensureSystem(i)
        return
      }
    }
  }

  /** 在主线程用准备好的数据创建网格、碰撞球、名字牌和信息卡。 */
  private fun build(preps: List<Prep>, layouts: List<PlanetLayout>): List<Body> {
    val out = mutableListOf<Body>()
    for ((i, pr) in preps.withIndex()) {
      val b = pr.b
      val body = Body(layouts[i])
      val bmp = pr.bmp
      body.swatch = pr.swatch
      body.bmp = bmp
      body.flow = pr.flow
      val surfaceUri = "mesh://body/${b.id}"
      activity.registerMeshCreator(surfaceUri) { _: Entity ->
        val tex = body.flow?.createTexture() ?: SceneTexture(bmp)
        val mat =
            if (b.isSun) SceneMaterial(tex, AlphaMode.OPAQUE, SceneMaterial.UNLIT_SHADER)
            else SceneMaterial(tex, AlphaMode.OPAQUE)
        if (!b.isSun) mat.setRoughness(0.9f)
        SceneMesh.sphere(0.5f, mat)
      }
      body.entity =
          Entity.create(
              listOf(
                  Mesh(Uri.parse(surfaceUri), MeshCollision.LineTest),
                  Transform(Pose(Vector3(0f, -10f, 0f))),
                  Scale(Vector3(body.diameter)),
                  // 碰撞球（相对物体自身大小，会随 Scale 缩放）；Sphere 会被 ISDK 自动转换成抓取用的碰撞体
                  Sphere(grabRadiusLocal(body.diameter, b.id)),
                  IsdkSphereCollider(grabRadiusLocal(body.diameter, b.id)),
                  Grabbable(true, GrabbableType.PIVOT_Y),
              )
          )
      body.inspect = plainEntity(surfaceUri)
      setVisible(body.inspect, false)

      pr.ring?.let { rf ->
        val ringUri = "mesh://ring/${b.id}"
        val half = 0.5f * Textures.RING_OUTER
        body.ringFlow = rf
        activity.registerMeshCreator(ringUri) { _: Entity ->
          val mat =
              SceneMaterial(rf.createTexture(), AlphaMode.TRANSLUCENT, SceneMaterial.UNLIT_SHADER).apply {
                setSidedness(MaterialSidedness.DOUBLE_SIDED)
              }
          SceneMesh.quad(Vector3(-half, -half, 0f), Vector3(half, half, 0f), mat)
        }
        body.ring = plainEntity(ringUri)
      }

      // 火星沙尘暴层 / 地球云层：比地表略大一点的半透明球
      pr.cloudFlow?.let { cf ->
        val uri = "mesh://clouds/${b.id}"
        body.cloudFlow = cf
        activity.registerMeshCreator(uri) { _: Entity ->
          SceneMesh.sphere(0.5f, SceneMaterial(cf.createTexture(), AlphaMode.TRANSLUCENT).apply { setRoughness(1f) })
        }
        body.clouds = plainEntity(uri)
      }

      // 光晕：恒星是两层会慢慢变化的日冕，有大气的行星是一圈贴着边缘的辉光
      pr.halo?.let { body.halo = fadeQuadEntity("mesh://halo/${b.id}", it) }
      pr.halo2?.let { body.halo2 = fadeQuadEntity("mesh://halo2/${b.id}", it) }

      body.tag = quadEntity("mesh://tag/${b.id}", TAG_W, TAG_H) { pr.tagBmp }
      body.card = quadEntity("mesh://card/${b.id}", CARD_W, CARD_H) { pr.cardBmp }
      setVisible(body.card, false)
      body.locked = ExoSystems.isLocked(b.id)
      out += body
    }
    return out
  }

  /** 把一组天体整个藏起来（不显示、不能抓、移到看不见的地方）。 */
  private fun deactivate(list: List<Body>) {
    for (b in list) {
      for (e in listOfNotNull(b.entity, b.inspect, b.ring, b.clouds, b.halo, b.halo2, b.tag, b.card)) setVisible(e, false)
      setGrabEnabled(b.entity, false)
      b.entity.setComponent(Transform(Pose(Vector3(0f, -10f, 0f))))
      b.held = false
      b.returnT = -1f
      b.cardTimer = 0f
      hoverSince.remove(b.entity.id)
    }
  }

  /** 星际穿越的时间线：旧星系缩没 → 换星系 → 光线飞过 → 新星系长出来 → 显示介绍 */
  private fun updateWarp(head: Pose, dt: Float) {
    if (!warp.active) {
      appear = 1f
      return
    }
    warp.tick(dt, head)
    if (!warpSwitched && (warp.t >= WarpEffect.SWITCH_AT || !warp.active)) {
      switchSystem()
      warpSwitched = true
    }
    appear = warp.appear()
    if (!warp.active) {
      appear = 1f
      pendingSystemMsg?.let { showMessage(it, 7f) }
      pendingSystemMsg = null
    }
  }

  /** 换到下一个星系：太阳系 → TRAPPIST-1 → 开普勒-90 → 比邻星 → 太阳系。 */
  private fun switchSystem() {
    if (scaleMode != ScaleMode.SCHEMATIC) setScaleMode(ScaleMode.SCHEMATIC)
    deactivate(bodies)
    modeLerp = 0f
    quiz.stop()
    probe.stop()
    stand.exit()
    systemIndex = (systemIndex + 1) % systems.size
    bodies.clear()
    bodies.addAll(ensureSystem(systemIndex))
    layout = systemLayouts[systemIndex]
    activeBody = null
    for (b in bodies) {
      setVisible(b.entity, !hidden)
      b.ring?.let { setVisible(it, !hidden) }
      b.clouds?.let { setVisible(it, !hidden) }
      b.pos = orbitTarget(b)
    }
    rebuildOrbits()
    refreshButtonLabels()
    pendingSystemMsg =
        when (systemIndex) {
          0 -> Msg.SYSTEM_SOLAR
          1 -> Msg.SYSTEM_TRAPPIST
          2 -> Msg.SYSTEM_KEPLER90
          else -> Msg.SYSTEM_PROXIMA
        }
    Log.i(TAG, "Switched to system $systemIndex")
  }

  private fun createMover() {
    val uri = "mesh://mover"
    activity.registerMeshCreator(uri) { _: Entity ->
      val mat =
          SceneMaterial(SceneTexture(moverBitmap()), AlphaMode.TRANSLUCENT, SceneMaterial.UNLIT_SHADER).apply {
            setSidedness(MaterialSidedness.DOUBLE_SIDED)
          }
      SceneMesh.sphere(0.5f, mat)
    }
    mover =
        Entity.create(
            listOf(
                Mesh(Uri.parse(uri), MeshCollision.LineTest),
                Transform(Pose(Vector3(0f, -10f, 0f))),
                Scale(Vector3(MOVER_D)),
                Sphere(0.9f),
                IsdkSphereCollider(0.9f),
                Grabbable(true, GrabbableType.PIVOT_Y),
            )
        )
    moverTag = quadEntity("mesh://tag/mover", TAG_W, TAG_H) { Textures.nameTag("握住移动太阳系", "Grab to move") }

    // 换星系按钮：把手右边一颗淡紫色的小球，捏一下就换到另一个星系
    val suri = "mesh://switcher"
    activity.registerMeshCreator(suri) { _: Entity ->
      val mat =
          SceneMaterial(SceneTexture(switcherBitmap()), AlphaMode.TRANSLUCENT, SceneMaterial.UNLIT_SHADER).apply {
            setSidedness(MaterialSidedness.DOUBLE_SIDED)
          }
      SceneMesh.sphere(0.5f, mat)
    }
    switcher =
        Entity.create(
            listOf(
                Mesh(Uri.parse(suri), MeshCollision.LineTest),
                Transform(Pose(Vector3(0f, -10f, 0f))),
                Scale(Vector3(MOVER_D)),
                Sphere(0.9f),
                IsdkSphereCollider(0.9f),
                Grabbable(true, GrabbableType.PIVOT_Y),
            )
        )
    switcherTag = quadEntity("mesh://tag/switcher", TAG_W, TAG_H) { Textures.nameTag("捏一下换星系", "Switch star system") }
  }

  private fun switcherBitmap(): Bitmap {
    val w = 64
    val h = 32
    val px = IntArray(w * h)
    for (y in 0 until h) for (x in 0 until w) {
      val star = ((x * 7 + y * 13) % 23 == 0)
      px[y * w + x] = if (star) Color.argb(230, 255, 255, 255) else Color.argb(170, 190, 130, 255)
    }
    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
  }

  /** 把手的颜色：淡蓝色、半透明，几条横纹像握把 */
  private fun moverBitmap(): Bitmap {
    val w = 64
    val h = 32
    val px = IntArray(w * h)
    for (y in 0 until h) for (x in 0 until w) {
      val band = if ((y / 4) % 2 == 0) 1f else 0.8f
      px[y * w + x] = Color.argb(170, (110 * band).toInt(), (190 * band).toInt(), (255 * band).toInt())
    }
    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
  }

  private fun setGrabEnabled(e: Entity, enabled: Boolean) {
    if (grabEnabled[e.id] == enabled) return
    grabEnabled[e.id] = enabled
    e.setComponent(Grabbable(enabled, GrabbableType.PIVOT_Y))
    if (!enabled) grabSources.remove(e.id)
  }

  private fun isGrabbed(e: Entity): Boolean {
    if (grabCount(e.id) > 0) return true
    if (e.hasComponent<Grabbable>() && e.getComponent<Grabbable>().isGrabbed) return true
    if (e.hasComponent<IsdkGrabbable>()) return e.getComponent<IsdkGrabbable>().grabState == IsdkGrabState.Grabbed
    return false
  }

  /**
   * 握住太阳正下方的把手，就能把整个太阳系往前、往后、往上、往下（也可以左右）挪；
   * 松手后太阳系就留在那个距离和高度，之后跟随时也保持这个距离和高度。
   */
  private fun updateMover(head: Pose, dt: Float) {
    val held = !hidden && activeBody == null && isGrabbed(mover)
    if (held) {
      val p = mover.getComponent<Transform>().transform.t
      if (!moverHeld) moverOffset = center - p
      var c = p + moverOffset
      c = Vector3(c.x, c.y.coerceIn(0.3f, 2.0f), c.z)
      center = c
      interactTimer = INTERACT_HOLD
      following = false
    } else {
      if (moverHeld) {
        // 记住新的距离和高度
        val flat = Vector3(center.x - head.t.x, 0f, center.z - head.t.z).length()
        followDistance = flat.coerceIn(MIN_DISTANCE, MAX_DISTANCE)
        heightOffset = center.y - max(0.45f, head.t.y * WAIST_RATIO)
        Log.i(TAG, "Solar system moved: distance=$followDistance heightOffset=$heightOffset")
      }
      mover.setComponent(Transform(Pose(center + MOVER_OFFSET, Quaternion())))
    }
    moverHeld = held
    setVisible(mover, !hidden)
    setGrabEnabled(mover, !hidden && activeBody == null)
    updateSwitcher(head)
    val showTag = !hidden && !held && isHoveredEntity(mover)
    setVisible(moverTag, showTag)
    if (showTag) {
      val tp = center + MOVER_OFFSET + UP * -(MOVER_D / 2f + 0.04f)
      moverTag.setComponent(Transform(Pose(tp, facing(tp, head))))
    }
  }

  private fun isHoveredEntity(e: Entity): Boolean = hoverSince.containsKey(e.id)

  /** 换星系按钮：在把手右边（从你的角度看）；捏住的那一刻换星系，松开后才能再换。 */
  private fun updateSwitcher(head: Pose) {
    val canUse = !hidden && solarReady && activeBody == null && !moverHeld && !warp.active
    val held = canUse && isGrabbed(switcher)
    if (held && !switcherHeld) {
      // 星际穿越：沿着"人 → 星系"的方向冲出去
      val dir = Vector3(center.x - head.t.x, 0f, center.z - head.t.z)
      warp.start(head, if (dir.length() < 1e-3f) RoomPlacement.flatForward(head) else dir)
      warpSwitched = false
    }
    switcherHeld = held
    val right = toolbarRight(head)
    val pos = center + MOVER_OFFSET + right * 0.09f
    if (!held) switcher.setComponent(Transform(Pose(pos, Quaternion())))
    setVisible(switcher, !hidden)
    setGrabEnabled(switcher, canUse)
    val showTag = !hidden && isHoveredEntity(switcher)
    setVisible(switcherTag, showTag)
    if (showTag) {
      val tp = pos + UP * -(MOVER_D / 2f + 0.04f)
      switcherTag.setComponent(Transform(Pose(tp, facing(tp, head))))
    }
  }

  /** IsdkSphereCollider 的半径是相对于物体自身（会随 Scale 一起缩放）。 */
  private fun grabRadiusLocal(diameter: Float, id: String): Float {
    // 地球和月球挨得很近，碰撞球都小一点，免得抓一个抓到另一个
    val min = when (id) {
      "moon" -> MOON_GRAB_RADIUS
      "earth" -> EARTH_GRAB_RADIUS
      else -> if (id.startsWith("kepler90")) 0.028f else if (ExoSystems.isLocked(id)) 0.035f else MIN_GRAB_RADIUS
    }
    return max(0.55f, min / diameter)
  }

  /**
   * 月球：直径约为地球的 27%（真实比例），离地球的距离压缩到紧挨着地球；
   * 绕地球一圈 12 秒，自转和公转同步（潮汐锁定），总是同一面朝着地球。
   */
  private fun moonLayout(): PlanetLayout {
    val earth = layout.planets.first { it.body.id == "earth" }
    return PlanetLayout(
        body = SolarSystemCatalog.MOON,
        diameter = max(0.016f, earth.diameter * 0.273f),
        inspectDiameter = 0.13f,
        // 紧挨着地球（中心距约 1 个地球直径），一眼看出是地球的卫星
        orbitRadius = earth.diameter * 1.0f,
        orbitSeconds = 12f,
        spinSeconds = 12f,
        startAngle = 0.7f,
    )
  }

  private fun quadMaterial(bmp: Bitmap): SceneMaterial =
      SceneMaterial(SceneTexture(bmp), AlphaMode.TRANSLUCENT, SceneMaterial.UNLIT_SHADER).apply {
        setSidedness(MaterialSidedness.DOUBLE_SIDED)
      }

  /** 用可上传像素的贴图（FadeTexture）做材质：避免某些 Bitmap 贴图显示成白色方块 */
  private fun fadeMaterial(tex: FadeTexture): SceneMaterial =
      SceneMaterial(tex.create(), AlphaMode.TRANSLUCENT, SceneMaterial.UNLIT_SHADER).apply {
        setSidedness(MaterialSidedness.DOUBLE_SIDED)
      }

  private fun fadeQuadEntity(uri: String, tex: FadeTexture): Entity {
    activity.registerMeshCreator(uri) { _: Entity ->
      SceneMesh.quad(Vector3(-0.5f, -0.5f, 0f), Vector3(0.5f, 0.5f, 0f), fadeMaterial(tex))
    }
    return plainEntity(uri)
  }

  private fun plainEntity(uri: String): Entity =
      Entity.create(
          listOf(Mesh(Uri.parse(uri), MeshCollision.NoCollision), Transform(Pose(Vector3(0f, -10f, 0f))), Scale(Vector3(1f)))
      )

  private fun quadEntity(uri: String, w: Float, h: Float, bitmap: () -> Bitmap): Entity {
    activity.registerMeshCreator(uri) { _: Entity ->
      SceneMesh.quad(Vector3(-w / 2f, -h / 2f, 0f), Vector3(w / 2f, h / 2f, 0f), quadMaterial(bitmap()))
    }
    return plainEntity(uri)
  }

  private fun rebuildOrbits() {
    orbitVersion++
    val uri = "mesh://orbits/$orbitVersion"
    val trueDist = systemIndex == 0 && scaleMode == ScaleMode.TRUE_DISTANCE
    val radii = if (trueDist) layout.planets.map { it.body.orbitAu * DIST_SCALE } else layout.planets.map { it.orbitRadius }
    val half = if (trueDist) radii.max() + 0.05f else max(layout.radius, layout.outerExtent + 0.02f)
    activity.registerMeshCreator(uri) { _: Entity ->
      SceneMesh.quad(Vector3(-half, -half, 0f), Vector3(half, half, 0f), quadMaterial(Textures.orbitLines(radii, half)))
    }
    orbits.setComponent(Mesh(Uri.parse(uri), MeshCollision.NoCollision))
  }

  // ---------------------------------------------------------------- 外部事件

  fun onGrabEvent(entity: Entity, grabbed: Boolean, source: Entity?) {
    val src = source?.id ?: -1L
    if (grabbed) {
      // 这只手如果还"挂"在别的物体上（漏了松开事件），先去掉
      for ((id, set) in grabSources) if (id != entity.id) set.remove(src)
      grabSources.getOrPut(entity.id) { HashSet() }.add(src)
    } else {
      grabSources[entity.id]?.let { set ->
        if (!set.remove(src)) set.clear() // 不知道是哪只手松开的：当作全部松开
      }
    }
    grabSources.entries.removeAll { it.value.isEmpty() }
  }

  fun onHoverEvent(entity: Entity, hovering: Boolean) {
    if (hovering) hoverSince[entity.id] = System.currentTimeMillis() else hoverSince.remove(entity.id)
  }

  /** 手靠近某个星球的时间；超过 3 秒没有新的"靠近"事件就当作已经离开（防止漏掉离开事件） */
  private val hoverSince = HashMap<Long, Long>()

  private fun count(map: HashMap<Long, Int>, entity: Entity, up: Boolean) {
    val id = entity.id
    val n = (map[id] ?: 0) + if (up) 1 else -1
    if (n <= 0) map.remove(id) else map[id] = n
  }

  fun onPause() = reminder.onPause()

  fun onResume() {
    if (reminder.onResume()) applyReminderState()
  }

  // ---------------------------------------------------------------- 每帧

  fun tick() {
    val now = System.nanoTime()
    val dt = if (lastNanos == 0L) 0f else ((now - lastNanos) / 1e9f).coerceIn(0f, 0.1f)
    lastNanos = now
    elapsed += dt
    buildSolarProgress()
    if (bodies.isEmpty()) return

    val head = activity.scene.getViewerPose()
    val headReady = head.t.y > 0.3f || elapsed > 3f
    if (!headReady) return
    lastHead = head
    // 看日月食演示、站在星球上时，太阳系先收起来
    setHidden(reminderHidden || eclipse.active || stand.standingOn != null)

    val nowMs = System.currentTimeMillis()
    hoverSince.entries.removeAll { nowMs - it.value > 3000 }
    // 手靠近或抓着星球时：太阳系停止跟随、行星慢慢停下来，方便抓
    // 手伸向按钮时太阳系也不要跟着跑
    val interacting = bodies.any { isHeld(it) || isHovered(it) } || toolbarHovered()
    interactTimer = if (interacting) INTERACT_HOLD else max(0f, interactTimer - dt)
    timeScale = approach(timeScale, if (interactTimer > 0f) 0f else 1f, dt, 3f)

    if (!bodies.any { it.held || it.hovered } && !moverHeld && !stand.active && !eclipse.active) adjustDistance(head, dt) else pinchStart = null
    updateMover(head, dt)
    updateButtons(head)
    updateWarp(head, dt)
    if (!warp.active) buildPendingSystems()
    updateFollow(head, dt)

    if (reminder.tick(dt)) applyReminderState()
    val frozen = reminder.state != BreakReminder.State.PLAYING

    updateBodies(head, dt, frozen)
    updateEffects(head, dt)
    if (!frozen && systemIndex == 0) {
      val earthSec = systemLayouts[0].planets.firstOrNull { it.body.id == "earth" }?.orbitSeconds ?: 30f
      yearsElapsed += timeScale * userSpeed * dt / earthSec
    }
    updateFeatures(head, dt)
    for (b in bodies) {
      val run = !frozen && !hidden
      b.flow?.tick(dt, run, b.held)
      b.cloudFlow?.tick(dt, run, b.held)
      b.ringFlow?.tick(dt, run, b.held)
    }
    val sunScale = if (sun.held) 1f else appear
    sunActivity.tick(dt, sun.pos, sun.diameter * sunScale, sun.curRot, head, !hidden && sunScale > 0.05f)
    logGrabDebug(dt)
    updateLabels(head, dt)
    updateMessage(head, dt)
  }

  /**
   * 跟随：太阳系始终在孩子正前方、腰部高度。
   * 只有走开或转身比较多、并持续 1.5 秒以上，才慢慢跟过来；
   * 手靠近或抓着星球时（以及之后 4 秒）不跟随。
   */
  /** 太阳系离人的距离（米） */
  private var followDistance = FOLLOW_DISTANCE
  /** 双手捏合开始时：两手到头的水平距离平均值、当时的太阳系距离 */
  private var pinchStart: Pair<Float, Float>? = null

  /**
   * 没有拿着、也没有靠近星球时，调整整个太阳系离自己的远近：
   *   - 手柄：任意摇杆往前推 = 推远，往后拉 = 拉近；
   *   - 手势：两只手同时捏合（拇指和食指捏住），一起往前推 = 推远，一起往回拉 = 拉近，松开就停。
   */
  private fun adjustDistance(head: Pose, dt: Float) {
    val hands = handEntities()
    var stick = 0f
    var pinches = 0
    for (h in hands) {
      try {
        if (!h.hasComponent<Controller>()) continue
        val c = h.getComponent<Controller>()
        if (!c.isActive) continue
        val st = c.buttonState
        if (st and (ButtonBits.ButtonThumbLU or ButtonBits.ButtonThumbRU) != 0) stick += 1f
        if (st and (ButtonBits.ButtonThumbLD or ButtonBits.ButtonThumbRD) != 0) stick -= 1f
        if (st and PINCH_BITS != 0) pinches++
      } catch (t: Throwable) {
        // 组件可能刚被回收，跳过
      }
    }
    var newDist = followDistance
    if (stick != 0f) {
      newDist += stick.coerceIn(-1f, 1f) * 0.6f * dt
      pinchStart = null
    } else if (pinches >= 2 && hands.size >= 2) {
      val fwd = RoomPlacement.flatForward(head)
      val reach =
          try {
            hands.map { (handPos(it) - head.t).let { v -> v.x * fwd.x + v.z * fwd.z } }.average().toFloat()
          } catch (t: Throwable) {
            return
          }
      val start = pinchStart ?: Pair(reach, followDistance).also { pinchStart = it }
      // 手推出去 10 cm，太阳系远 25 cm
      newDist = start.second + (reach - start.first) * 2.5f
    } else {
      pinchStart = null
    }
    newDist = newDist.coerceIn(MIN_DISTANCE, MAX_DISTANCE)
    if (abs(newDist - followDistance) > 1e-4f) {
      // 太阳系沿着"人 → 太阳系"的方向直接移动，马上看到变化
      val dir = Vector3(center.x - head.t.x, 0f, center.z - head.t.z).let { if (it.length() < 1e-3f) RoomPlacement.flatForward(head) else it.normalize() }
      center = center + dir * (newDist - followDistance)
      followDistance = newDist
    }
  }

  private fun updateFollow(head: Pose, dt: Float) {
    val fwd = RoomPlacement.flatForward(head)
    val waistY = (max(0.45f, head.t.y * WAIST_RATIO) + heightOffset).coerceIn(0.3f, 2.0f)
    val desired = Vector3(head.t.x + fwd.x * followDistance, waistY, head.t.z + fwd.z * followDistance)
    if (!placed) {
      center = desired
      placed = true
      showMessage(Msg.HINT, 20f)
      return
    }
    if (interactTimer > 0f) {
      following = false
      offTimer = 0f
      return
    }
    val offset = Vector3(desired.x - center.x, 0f, desired.z - center.z)
    val toCenter = Vector3(center.x - head.t.x, 0f, center.z - head.t.z)
    val angle = if (toCenter.length() < 1e-3f) 0f else toCenter.angleBetweenDegrees(fwd)
    val off = offset.length() > FOLLOW_START_DIST || angle > FOLLOW_START_ANGLE || abs(desired.y - center.y) > 0.25f
    offTimer = if (off) offTimer + dt else 0f
    if (!following && offTimer > FOLLOW_DELAY) following = true
    if (following) {
      center = center.lerp(desired, 1f - exp(-FOLLOW_SPEED * dt))
      if (center.distanceTo(desired) < 0.05f) following = false
    }
  }

  private var debugTimer = 0f

  /** 每 5 秒把抓取相关状态写进日志，方便排查（adb logcat -s LivingRoomSolar）。 */
  private fun logGrabDebug(dt: Float) {
    debugTimer += dt
    if (debugTimer < 5f) return
    debugTimer = 0f
    Log.i(TAG, "debug center=$center following=$following interact=$interactTimer timeScale=$timeScale grabs=$grabSources hovers=${hoverSince.keys}")
  }

  private fun isHeld(b: Body): Boolean {
    if (hidden) return false
    if (grabCount(b.entity.id) > 0) return true
    if (b.entity.hasComponent<Grabbable>() && b.entity.getComponent<Grabbable>().isGrabbed) return true
    if (b.entity.hasComponent<IsdkGrabbable>()) {
      return b.entity.getComponent<IsdkGrabbable>().grabState == IsdkGrabState.Grabbed
    }
    return false
  }

  /** 手真的靠近星球（30 cm 内）才算"靠近"；远处射线指着不算，免得太阳系一直停着 */
  private fun isHovered(b: Body): Boolean {
    if (hidden || !hoverSince.containsKey(b.entity.id)) return false
    val hands = handEntities()
    if (hands.isEmpty()) return true
    return try {
      hands.any { handPos(it).distanceTo(b.pos) < b.diameter / 2f + 0.3f }
    } catch (t: Throwable) {
      true
    }
  }

  /**
   * 月球和地球挨得很近，不好抓：手伸到地球或月球附近时，月球慢慢移到地球旁边
   * （从你的角度看在地球的左边或右边，不会躲在地球后面），并离地球远一倍多，
   * 这样两个都容易抓到；手拿开后再慢慢回到原来的轨道上。
   */
  private fun updateMoonSpread(b: Body, head: Pose, dt: Float) {
    val earth = b.parent ?: return
    val near =
        !earth.held &&
            try {
              handEntities().any { h ->
                val p = handPos(h)
                p.distanceTo(earth.pos) < MOON_REACH || p.distanceTo(b.pos) < MOON_REACH
              }
            } catch (t: Throwable) {
              false
            }
    b.spread = approach(b.spread, if (near) 1f else 0f, dt, 3f)
    val steer = b.spread
    if (steer <= 0.001f) return
    // 目标角度：地球的正左或正右（看月球现在在哪一边）
    val view = Vector3(earth.pos.x - head.t.x, 0f, earth.pos.z - head.t.z)
    if (view.length() < 1e-3f) return
    val right = UP.cross(view.normalize()).normalize()
    val cur = Vector3(cos(b.angle), 0f, -sin(b.angle))
    val side = if (cur.dot(right) >= 0f) right else right * -1f
    val want = atan2(-side.z, side.x)
    var d = want - b.angle
    d -= 2f * PI.toFloat() * kotlin.math.round(d / (2f * PI.toFloat()))
    b.angle += d * (1f - exp(-4f * dt)) * steer
  }

  /** 星系的轨道位置；星际穿越时整体按 appear 缩放（从中心缩没、再长出来） */
  private fun orbitTarget(b: Body): Vector3 {
    val raw = orbitTargetRaw(b)
    return if (appear >= 0.999f) raw else center + (raw - center) * appear
  }

  private fun orbitTargetRaw(b: Body): Vector3 {
    if (b.body.isSun) return center
    if (b.body.id == "comet") return cometPos(b.angle)
    b.parent?.let { p ->
      // 月球绕地球转（轨道面相对黄道倾斜约 5°），留在地球的轨道位置上；地球被拿起时月球不跟着走
      val c = orbitTargetRaw(p)
      val r = b.layout.orbitRadius * (1f + 1.3f * b.spread)
      return Vector3(c.x + cos(b.angle) * r, c.y + sin(b.angle) * r * 0.09f, c.z - sin(b.angle) * r)
    }
    val r = b.layout.orbitRadius
    // 从上往下看是逆时针公转（和真实太阳系一样）
    return Vector3(center.x + cos(b.angle) * r, center.y, center.z - sin(b.angle) * r)
  }

  // ---------------------------------------------------------------- 双手 / 手柄

  /** 每帧重新读取（组件对象会被 SDK 回收复用，不能缓存） */
  private var avatarEntity: Entity? = null

  private fun avatarBody(): AvatarBody? {
    try {
      avatarEntity?.let { e -> if (e.hasComponent<AvatarBody>()) return e.getComponent<AvatarBody>() }
      avatarEntity =
          Query.where { has(AvatarBody.id) }
              .eval()
              .filter { it.isLocal() && it.getComponent<AvatarBody>().isPlayerControlled }
              .firstOrNull()
      return avatarEntity?.getComponent<AvatarBody>()
    } catch (t: Throwable) {
      avatarEntity = null
      return null
    }
  }

  private fun handEntities(): List<Entity> =
      try {
        val body = avatarBody()
        if (body == null) emptyList() else listOf(body.leftHand, body.rightHand).filter { it.hasComponent<Transform>() }
      } catch (t: Throwable) {
        emptyList()
      }

  /** 手在世界坐标里的位置 */
  private fun handPos(e: Entity): Vector3 = getAbsoluteTransform(e).t

  /** 双手拉伸开始时：两手距离、当时的放大倍数 */
  private var stretchStart: Pair<Float, Float>? = null

  /**
   * 双手拉伸：一只手拿着星球，另一只手在星球附近也捏住（或也抓住星球），
   * 两手拉开 = 放大，靠拢 = 缩小（0.5～3 倍），松开另一只手就停在当前大小。
   */
  private fun updateStretch(b: Body, holding: Entity?) {
    val hands = handEntities()
    val other = hands.firstOrNull { holding == null || it.id != holding.id }
    if (holding == null || other == null) {
      stretchStart = null
      return
    }
    val pinching =
        try {
          if (!other.hasComponent<Controller>()) false
          else {
            val c = other.getComponent<Controller>()
            c.isActive && (c.buttonState and PINCH_BITS) != 0
          }
        } catch (t: Throwable) {
          false
        }
    val twoHandGrab = grabCount(b.entity.id) >= 2
    val dist =
        try {
          handPos(holding).distanceTo(handPos(other))
        } catch (t: Throwable) {
          stretchStart = null
          return
        }
    val otherNear =
        try {
          handPos(other).distanceTo(b.pos) < b.diameter / 2f + 0.15f
        } catch (t: Throwable) {
          false
        }
    val active = twoHandGrab || (pinching && (otherNear || stretchStart != null))
    if (!active || dist < 0.02f) {
      stretchStart = null
      return
    }
    val start = stretchStart ?: Pair(dist, b.zoom).also { stretchStart = it }
    b.zoom = (start.second * dist / start.first).coerceIn(0.5f, 3f)
  }

  /** 上一帧"空着的手"的位置，用来算拨动的速度 */
  private var lastFreeHand: Vector3? = null

  /** 被抓星球的转动速度（度/秒），松开拨动后会慢慢停下 */
  private var yawVel = 0f
  private var pitchVel = 0f

  /**
   * 抓着星球时转动它：
   *   - 手势：用另一只手在星球旁边左右/上下拨动，像拨地球仪一样；
   *   - 手柄：任意摇杆左右 = 左右转，上下 = 前后翻。
   */
  private fun rotateInspected(b: Body, head: Pose, holdingHand: Entity?, dt: Float) {
    val fwd = (b.pos - head.t).let { if (it.length() < 1e-3f) RoomPlacement.flatForward(head) else it.normalize() }
    val right = UP.cross(fwd).let { if (it.length() < 1e-3f) Vector3(1f, 0f, 0f) else it.normalize() }

    // 手势拨动（双手拉伸缩放时不拨动）
    val free = handEntities().firstOrNull { it != holdingHand && (holdingHand == null || it.id != holdingHand.id) }
    var swiped = false
    if (free != null && stretchStart == null) {
      val p = handPos(free)
      val prev = lastFreeHand
      val reach = b.diameter / 2f + 0.15f
      if (prev != null && p.distanceTo(b.pos) < reach && dt > 0f) {
        val d = p - prev
        val r = max(0.05f, b.diameter / 2f)
        // 手往右拨 → 星球表面跟着往右转（绕竖直轴）；往上拨 → 向后翻
        yawVel = -(d.dot(right) / r) * 57.3f / dt * 0.9f
        pitchVel = -(d.dot(UP) / r) * 57.3f / dt * 0.9f
        swiped = true
      }
      lastFreeHand = p
    } else {
      lastFreeHand = null
    }

    // 手柄摇杆
    var stickYaw = 0f
    var stickPitch = 0f
    for (h in handEntities()) {
      try {
        if (!h.hasComponent<Controller>()) continue
        val c = h.getComponent<Controller>()
        if (!c.isActive) continue
        val st = c.buttonState
        if (st and (ButtonBits.ButtonThumbLL or ButtonBits.ButtonThumbRL) != 0) stickYaw -= 1f
        if (st and (ButtonBits.ButtonThumbLR or ButtonBits.ButtonThumbRR) != 0) stickYaw += 1f
        if (st and (ButtonBits.ButtonThumbLU or ButtonBits.ButtonThumbRU) != 0) stickPitch -= 1f
        if (st and (ButtonBits.ButtonThumbLD or ButtonBits.ButtonThumbRD) != 0) stickPitch += 1f
      } catch (t: Throwable) {
        // 手柄组件可能刚被回收，跳过这一帧
      }
    }
    if (stickYaw != 0f || stickPitch != 0f) {
      yawVel = -stickYaw * 120f
      pitchVel = stickPitch * 120f
    } else if (!swiped) {
      // 惯性：慢慢停下
      val k = exp(-2.5f * dt)
      yawVel *= k
      pitchVel *= k
    }
    yawVel = yawVel.coerceIn(-720f, 720f)
    pitchVel = pitchVel.coerceIn(-720f, 720f)
    if (abs(yawVel) > 0.01f || abs(pitchVel) > 0.01f) {
      b.inspectRot =
          (Quaternion.fromAxisAngle(UP, yawVel * dt) * Quaternion.fromAxisAngle(right, pitchVel * dt) * b.inspectRot).normalize()
    }
  }

  private fun updateBodies(head: Pose, dt: Float, frozen: Boolean) {
    if (modeLerp > 0f) modeLerp = max(0f, modeLerp - dt)
    // 同一时间只能拿一颗星球：已经拿着的那颗优先，其余的暂时不能抓
    val grabbedNow = if (moverHeld) emptyList() else bodies.filter { isHeld(it) }
    val active = activeBody?.takeIf { it in grabbedNow } ?: grabbedNow.firstOrNull()
    activeBody = active
    for (b in bodies) setGrabEnabled(b.entity, !hidden && bodyShown(b) && !moverHeld && !warp.active && (active == null || b === active))
    for (b in bodies) {
      val heldNow = b === active
      b.hovered = isHovered(b)
      if (b.parent != null && !heldNow) updateMoonSpread(b, head, dt)
      if (!frozen) {
        if (b.body.id == "comet") b.angle += timeScale * userSpeed * dt * cometRate(b.angle)
        else if (b.layout.orbitSeconds > 0f) b.angle += timeScale * userSpeed * dt * 2f * PI.toFloat() / b.layout.orbitSeconds
        // 自转不停，看起来一直在"活动"；被抓着时停止自转，由手来转
        if (!heldNow && b.locked) {
          // 潮汐锁定：贴图正中（经度 0°）永远朝着恒星
          b.spinDeg = (b.angle * 180f / PI.toFloat() + 90f) % 360f
        } else if (!heldNow && b.parent != null) {
          // 潮汐锁定：月球转过的角度 = 绕地球转过的角度，始终同一面朝地球
          b.spinDeg = (b.angle * 180f / PI.toFloat()) % 360f
        } else if (!heldNow) {
          b.spinDeg = (b.spinDeg + userSpeed * dt * 360f / b.layout.spinSeconds) % 360f
          b.cloudDeg = (b.cloudDeg + userSpeed * dt * 360f / (b.layout.spinSeconds * 0.92f)) % 360f
        }
      }
      val orbitRot = b.tilt * Quaternion(0f, b.spinDeg, 0f)
      var rot = orbitRot
      var cloudRot = b.tilt * Quaternion(0f, b.cloudDeg, 0f)

      if (heldNow) {
        if (!b.held) {
          onGrabStart(b)
          b.zoom = 1f
          stretchStart = null
          b.inspectRot = orbitRot
          yawVel = 0f
          pitchVel = 0f
          lastFreeHand = null
        }
        // 被抓的物体跟着手（或远距离抓取的射线）走
        val handle = b.entity.getComponent<Transform>().transform.t
        // 找到正在抓的那只手：离被抓物体最近的手；远距离抓取时也用这只手，星球会自动飞到手上
        val hands = handEntities()
        val holding = try { hands.minByOrNull { handPos(it).distanceTo(handle) } } catch (t: Throwable) { null }
        val anchor =
            holding?.let { handPos(it) }?.takeIf { it.distanceTo(head.t) < 1.0f }
                ?: run {
                  // 拿不到手的位置时：把距离限制在手臂长度以内
                  val v = handle - head.t
                  val len = v.length()
                  if (len > 0.55f) head.t + v * (0.55f / len) else handle
                }
        b.popT = min(1f, b.popT + dt / POP_SECONDS)
        if (b.narratePending && System.nanoTime() - b.lastGrabTime > 350_000_000L) narrateBody(b)
        updateStretch(b, holding)
        b.diameter = SolarLayout.lerp(b.layout.diameter, b.layout.inspectDiameter, backOut(b.popT)) * b.zoom
        // 放大版星球浮在手指正上方；从远处抓时快速飞过来
        var target = anchor + UP * (b.diameter / 2f + 0.04f)
        // 不要贴脸：星球表面离眼睛至少 VIEW_GAP 米，太近就沿视线往外推
        val minDist = VIEW_GAP + b.diameter / 2f
        val fromEye = target - head.t
        val eyeDist = fromEye.length()
        if (eyeDist < minDist) {
          val dir = if (eyeDist < 1e-3f) RoomPlacement.flatForward(head) else fromEye * (1f / eyeDist)
          target = head.t + dir * minDist
        }
        b.pos = b.pos.lerp(target, 1f - exp(-14f * dt))
        rotateInspected(b, head, holding, dt)
        rot = b.inspectRot
        // 抓在手里时云层仍然相对地面慢慢漂移
        b.cloudHeldDeg = (b.cloudHeldDeg + dt * 8f) % 360f
        cloudRot = b.inspectRot * Quaternion(0f, b.cloudHeldDeg, 0f)
        b.inspect.setComponent(Transform(Pose(b.pos, rot)))
        b.inspect.setComponent(Scale(Vector3(b.diameter)))
      } else {
        if (b.held) onGrabEnd(b)
        val mt = modeTarget(b)
        val target = mt ?: orbitTarget(b)
        val smoothMode = systemIndex == 0 && (mt != null || modeLerp > 0f)
        b.pos =
            if (b.returnT >= 0f) {
              b.returnT += dt / RETURN_SECONDS
              val t = smooth(b.returnT.coerceAtMost(1f))
              val arc = sin(PI.toFloat() * t) * 0.15f
              val p = b.returnFrom.lerp(target, t) + UP * arc
              // 飞回去的路上，姿态从手里的角度慢慢转回自转姿态
              rot = b.inspectRot.slerp(orbitRot, t)
              cloudRot = rot
              if (b.returnT >= 1f) b.returnT = -1f
              p
            } else if (smoothMode) {
              // 切换"真实大小 / 真实距离"时平滑地飞过去
              b.pos.lerp(target, 1f - exp(-4f * dt))
            } else if (b.parent != null) {
              // 月球平滑地跟过去（地球被拿起、或让开时不会瞬移）
              b.pos.lerp(target, 1f - exp(-10f * dt))
            } else {
              target
            }
        val want = modeDiameter(b) * (if (b.hovered) 1.2f else 1f)
        b.diameter = approach(b.diameter, want, dt, if (smoothMode) 3f else 6f)
        setVisible(b.entity, !hidden && bodyShown(b))
        b.entity.setComponent(Transform(Pose(b.pos, rot)))
        b.entity.setComponent(Scale(Vector3(b.diameter * appear)))
        if (b.cardTimer > 0f) b.cardTimer -= dt
      }
      b.held = heldNow
      b.curRot = rot

      b.ring?.let { setVisible(it, !hidden) }
      b.clouds?.let { setVisible(it, !hidden) }
      b.ring?.let { ring ->
        // 光环始终在星球赤道面上；环自己的公转由 RingFlow 的贴图表现，不跟着星球自转
        val ringBase = if (heldNow || b.returnT >= 0f) rot else b.tilt
        val ringRot = ringBase * Quaternion(-90f, 0f, 0f)
        ring.setComponent(Transform(Pose(b.pos, ringRot)))
        // 光照方向和场景灯光一致（MainActivity 里的 sunDirection 的反方向），算土星投在环上的影子和背光面
        val inv = ringRot.inverse()
        val view = (head.t - b.pos).let { if (it.length() < 1e-3f) Vector3(0f, 0f, 1f) else it.normalize() }
        b.ringFlow?.setLighting((inv * LIGHT_DIR).normalize(), (inv * view).normalize())
        ring.setComponent(Scale(Vector3(b.diameter * (if (heldNow) 1f else appear))))
      }
      b.clouds?.let { c ->
        c.setComponent(Transform(Pose(b.pos, cloudRot)))
        c.setComponent(Scale(Vector3(b.diameter * 1.015f * (if (heldNow) 1f else appear))))
      }
    }
  }

  private fun onGrabStart(b: Body) {
    b.returnT = -1f
    b.popT = 0f
    b.lastGrabTime = System.nanoTime()
    everGrabbed = true
    setVisible(b.entity, false)
    setVisible(b.inspect, true)
    // 恒星爆炸特效：一闪而过
    val fx = b.explosion ?: Explosion(activity, b.body.id, b.swatch).also { b.explosion = it }
    fx.trigger(b.pos, b.layout.inspectDiameter)
    if (currentMsg == Msg.HINT) hideMessage()
    onPickFeature(b)
    Log.i(TAG, "Grabbed ${b.body.id}")
  }

  private fun onGrabEnd(b: Body) {
    b.narratePending = false
    setVisible(b.inspect, false)
    setVisible(b.entity, !hidden)
    b.returnT = 0f
    b.returnFrom = b.pos
    b.cardTimer = CARD_LINGER
    Log.i(TAG, "Released ${b.body.id}")
  }

  /** 光晕脉动、冲击波扩散。 */
  private fun updateEffects(head: Pose, dt: Float) {
    for (b in bodies) {
      val show = !hidden
      b.halo?.let { h ->
        setVisible(h, show)
        val pulse = if (b.body.isSun) 1f + 0.04f * sin(elapsed * 0.9f) + 0.02f * sin(elapsed * 2.3f) else 1f + 0.04f * sin(elapsed * 1.6f + b.layout.startAngle)
        val size = b.diameter * (if (b.body.isSun) 3f else 1.18f) * pulse
        // 光晕放在星球中心、正对眼睛，中间部分会被星球本身挡住，只露出外圈；日冕跟着太阳的姿态转
        val roll = if (b.body.isSun) elapsed * 2f + 15f * sin(elapsed * 0.21f) else elapsed * 4f
        h.setComponent(Transform(Pose(b.pos, Quaternion.lookRotation(b.pos - head.t, UP) * Quaternion(0f, 0f, roll))))
        h.setComponent(Scale(Vector3(size * (if (b.held) 1f else appear))))
      }
      b.halo2?.let { h ->
        setVisible(h, show)
        val pulse = 1f + 0.06f * sin(elapsed * 0.7f + 1f)
        h.setComponent(Transform(Pose(b.pos, Quaternion.lookRotation(b.pos - head.t, UP) * Quaternion(0f, 0f, -elapsed * 3f + 20f * sin(elapsed * 0.17f)))))
        h.setComponent(Scale(Vector3(b.diameter * 3.6f * pulse * (if (b.held) 1f else appear))))
      }

      b.explosion?.tick(dt, b.pos, head)
    }
  }

  private fun updateLabels(head: Pose, dt: Float) {
    // 只显示最近一次被抓起的星球的卡片
    val cardBody =
        bodies
            .filter { !hidden && (it.held || it.cardTimer > 0f) }
            .maxByOrNull { it.lastGrabTime }
    for (b in bodies) {
      // 月球离地球很近，名字牌只在手靠近月球时显示，免得和地球的挡在一起
      val showTag = !hidden && !warp.active && b !== cardBody && bodyShown(b) && (b.parent == null || b.hovered || modeActive())
      setVisible(b.tag, showTag)
      if (showTag) {
        val trueSize = modeActive() && scaleMode == ScaleMode.TRUE_SIZE && !b.body.isSun
        // 真实大小一排里：名字小一点、一高一低错开
        val lift = if (trueSize) (if ((rowIndex[b.body.id] ?: 0) % 2 == 0) 0.035f else 0.085f) else 0.045f
        val p = b.pos + UP * (b.diameter / 2f + lift)
        b.tag.setComponent(Transform(Pose(p, facing(p, head))))
        b.tag.setComponent(Scale(Vector3(if (trueSize) 0.6f else 1f)))
      }
      val showCard = b === cardBody
      setVisible(b.card, showCard)
      if (showCard) {
        val p = b.pos + UP * (b.diameter / 2f + CARD_H / 2f + 0.05f)
        b.card.setComponent(Transform(Pose(p, facing(p, head))))
      }
    }

    setVisible(note, !hidden && !warp.active && cardBody !== sun && !modeActive())
    if (!hidden) {
      val p = sun.pos + UP * (sun.diameter / 2f + 0.11f)
      note.setComponent(Transform(Pose(p, facing(p, head))))
    }

    setVisible(orbits, !hidden && !(modeActive() && scaleMode == ScaleMode.TRUE_SIZE))
    orbits.setComponent(Transform(Pose(Vector3(center.x, center.y - 0.002f, center.z), Quaternion(-90f, 0f, 0f))))
    orbits.setComponent(Scale(Vector3(max(0.001f, appear))))
  }

  // ---------------------------------------------------------------- 提示牌

  private fun showMessage(m: Msg, seconds: Float) {
    currentMsg = m
    msgTimer = seconds
    for ((k, e) in messages) setVisible(e, k == m)
  }

  private fun hideMessage() {
    currentMsg = null
    for (e in messages.values) setVisible(e, false)
  }

  private fun updateMessage(head: Pose, dt: Float) {
    val m = currentMsg ?: return
    if (msgTimer > 0f) {
      msgTimer -= dt
      if (msgTimer <= 0f) {
        hideMessage()
        return
      }
    }
    // 提示牌飘在视线前方偏下，慢慢跟随头部
    val target = head.t + RoomPlacement.flatForward(head) * 0.9f + UP * -0.12f
    val cur = msgPos?.lerp(target, 1f - exp(-3f * dt)) ?: target
    msgPos = cur
    val e = messages[m] ?: return
    e.setComponent(Transform(Pose(cur, facing(cur, head))))
  }

  private fun applyReminderState() {
    when (reminder.state) {
      BreakReminder.State.BREAK -> showMessage(Msg.BREAK, 0f)
      BreakReminder.State.SESSION_OVER -> {
        showMessage(Msg.SESSION_OVER, 0f)
        reminderHidden = true
        quiz.stop()
        probe.stop()
        stand.exit()
        if (eclipse.active) toggleEclipse()
        narrator.stop()
        setHidden(true)
      }
      BreakReminder.State.PLAYING -> {
        if (currentMsg == Msg.BREAK || currentMsg == Msg.SESSION_OVER) hideMessage()
        reminderHidden = false
      }
    }
  }

  private fun setHidden(h: Boolean) {
    if (hidden == h) return
    hidden = h
    for (b in bodies) {
      setVisible(b.entity, !h && bodyShown(b))
      if (h) setVisible(b.inspect, false)
      b.ring?.let { setVisible(it, !h) }
      b.clouds?.let { setVisible(it, !h) }
      setGrabEnabled(b.entity, !h)
    }
  }

  // ---------------------------------------------------------------- 工具

  private fun setVisible(e: Entity, v: Boolean) {
    if (visibleState[e.id] == v) return
    visibleState[e.id] = v
    e.setComponent(Visible(v))
  }

  /** 让一块平面（名牌、卡片）正对着头部，只绕竖直轴转。 */
  private fun facing(pos: Vector3, head: Pose): Quaternion {
    val d = if (FLIP_TEXT_FACING) head.t - pos else pos - head.t
    return Quaternion.lookRotationAroundY(d)
  }

  private fun approach(cur: Float, target: Float, dt: Float, rate: Float): Float =
      cur + (target - cur) * (1f - exp(-rate * dt))

  private fun smooth(t: Float) = t * t * (3f - 2f * t)

  /** 先冲过头一点再回来的缓动，用于"弹出"放大。 */
  private fun backOut(t: Float): Float {
    val c = 1.9f
    val x = t - 1f
    return 1f + (c + 1f) * x * x * x + c * x * x
  }
}
