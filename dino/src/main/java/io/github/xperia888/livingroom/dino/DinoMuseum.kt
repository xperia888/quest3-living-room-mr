// 文件位置：dino/src/main/java/io/github/xperia888/livingroom/dino/DinoMuseum.kt
// 作用：恐龙博物馆模式的"总管"，每帧由 DinoActivity 调用。
//
// 孩子怎么玩（只用手，不用手柄）：
//   1. 面前腰部高度有一个小展台，上面站着 6 只小恐龙模型，下面有中英文名字；
//   2. 用手碰一下某只小恐龙 → 真实大小的这种恐龙从沙发后面或者墙里走出来，
//      走到你面前停下吼一声，旁边出现资料卡（名字、体长、体重、年代、3 条小知识）；
//   3. 比大小：恐龙旁边立起一把尺子，标出"你有多高"和"恐龙臀部有多高"；
//      把手举高，尺子上会显示"你的手"能够到的高度；
//   4. 用手摸一摸恐龙，它会转过来叫一声；
//   5. 展台下面四个按钮："真实大小 / 房间大小"切换、"比大小"尺子、"远古世界"、"再见"让恐龙离开。
//   7. 可以同时叫出好几只（客厅里最多 3 只，排开站，不重叠）；
//   8. "远古世界"：透视换成一亿年前的虚拟场景，十几只史前生物在周围自由活动（吃东西、散步、
//      躲开掠食者、互相让路），翼龙在天上盘旋；走到真实的墙或家具附近会自动切回透视。
//   6. 每玩 15 分钟提醒休息 20 秒，玩满 30 分钟就收起来（和太阳系一样）。

package io.github.xperia888.livingroom.dino

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.util.Log
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Pose
import com.meta.spatial.core.Quaternion
import com.meta.spatial.core.Query
import com.meta.spatial.core.Vector3
import com.meta.spatial.runtime.AlphaMode
import com.meta.spatial.runtime.DepthTest
import com.meta.spatial.runtime.DepthWrite
import com.meta.spatial.runtime.MaterialSidedness
import com.meta.spatial.runtime.SceneMaterial
import com.meta.spatial.runtime.SceneMesh
import com.meta.spatial.runtime.SceneTexture
import com.meta.spatial.toolkit.Animated
import com.meta.spatial.toolkit.AppSystemActivity
import com.meta.spatial.toolkit.AvatarBody
import com.meta.spatial.toolkit.Controller
import com.meta.spatial.toolkit.ControllerType
import com.meta.spatial.runtime.ButtonBits
import com.meta.spatial.toolkit.Mesh
import com.meta.spatial.toolkit.MeshCollision
import com.meta.spatial.toolkit.PlaybackState
import com.meta.spatial.toolkit.PlaybackType
import com.meta.spatial.toolkit.Scale
import com.meta.spatial.toolkit.Transform
import com.meta.spatial.toolkit.Visible
import com.meta.spatial.toolkit.getAbsoluteTransform
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class DinoMuseum(private val activity: AppSystemActivity) {
  companion object {
    private const val TAG = "DinoMuseum"
    private val UP = Vector3(0f, 1f, 0f)

    /** 展台离眼睛的水平距离（米）、高度（眼高的比例，约在胸口和腰之间） */
    private const val SHELF_DIST = 0.68f
    private const val SHELF_HEIGHT_RATIO = 0.72f
    /** 小恐龙模型的长度（米）和间距 */
    private const val MINI_LEN = 0.12f
    private const val MINI_GAP = 0.155f
    /** 第二排比第一排低多少（米） */
    private const val ROW2_DY = -0.13f
    /** 按钮列：离最外面那只小恐龙多远、往孩子这边靠多少、最上面一个的高度、上下间距（米） */
    private const val BTN_SIDE_GAP = 0.15f
    private const val BTN_TOWARD = 0.18f
    private const val BTN_TOP = 0.0f
    private const val BTN_ROW = 0.105f
    /** 按钮的感应半径（米），只认离手最近的那个按钮，所以可以给大一点 */
    private const val BTN_R = 0.09f
    /** 手碰到小恐龙/按钮的距离（米）。手的位置大约在手掌中心，所以留得宽一点。 */
    private const val TOUCH_R = 0.10f
    /** 手靠近到这个距离，小恐龙就放大一点，告诉孩子"要选它了" */
    private const val HOVER_R = 0.20f
    /** 小恐龙：手伸进去停这么久（秒）才算选中（防止手扫过时误选） */
    private const val MINI_DWELL = 0.12f
    /** 按钮：要停更久，防止伸手拿小恐龙时顺手碰到 */
    private const val BTN_DWELL = 0.35f
    /** 手离恐龙身体多近算"摸到"（米） */
    private const val DINO_TOUCH = 0.12f
    /** 资料卡显示多久（秒） */
    private const val CARD_SECONDS = 45f
    /** 文字牌朝向：如果在头显里看到文字是镜像的，改成 true */
    private const val FLIP_TEXT_FACING = false

    private const val MSG_W = 0.6f
    private const val MSG_H = 0.234f
    private const val TAG_W = 0.13f
    private const val TAG_H = 0.0406f
    private const val BTN_W = 0.16f
    private const val BTN_H = 0.05f
    private const val MARK_W = 0.30f
    private const val MARK_H = 0.066f
  }

  /** 一块可以更换文字的平面牌子 */
  private inner class TextQuad(uri: String, val w: Float, val h: Float, first: Bitmap, bottomAnchored: Boolean = false) {
    private val tex: SceneTexture = DinoTex.upload(first)
    val entity: Entity
    var visible = true
      private set

    init {
      activity.registerMeshCreator(uri) { _: Entity ->
        val y0 = if (bottomAnchored) 0f else -h / 2f
        SceneMesh.quad(
            Vector3(-w / 2f, y0, 0f),
            Vector3(w / 2f, y0 + h, 0f),
            SceneMaterial(tex, AlphaMode.TRANSLUCENT, SceneMaterial.UNLIT_SHADER).apply {
              setSidedness(MaterialSidedness.DOUBLE_SIDED)
              // 文字牌永远画在最上面：不会被桌子、柜子等真实家具的遮挡体挡住
              setDepthTest(DepthTest.ALWAYS)
              setDepthWrite(DepthWrite.DISABLE)
            },
        )
      }
      entity =
          Entity.create(
              listOf(Mesh(Uri.parse(uri), MeshCollision.NoCollision), Transform(Pose(Vector3(0f, -20f, 0f))), Scale(Vector3(1f)))
          )
      show(false)
    }

    fun set(bmp: Bitmap) = DinoTex.write(tex, bmp)

    fun show(v: Boolean) {
      if (v == visible) return
      visible = v
      entity.setComponent(Visible(v))
    }

    fun place(p: Vector3, q: Quaternion, scale: Float = 1f) {
      entity.setComponent(Transform(Pose(p, q)))
      entity.setComponent(Scale(Vector3(scale)))
    }

    fun destroy() = entity.destroy()
  }

  private enum class Msg(val zh: String, val en: String) {
    HINT("用手碰一碰展台上的小恐龙，真的恐龙就会走出来！", "Touch a little dinosaur on the stand to call the real one!"),
    NO_ROOM(
        "没有读到房间扫描数据：恐龙会从远处走过来。到 Quest 设置里扫描房间，恐龙就能从沙发后面、墙里面走出来。",
        "No room scan found – dinosaurs will walk in from afar. Scan your room in Quest settings for the full effect.",
    ),
    BREAK("休息一下吧！眨眨眼睛，看看远处的东西 20 秒。", "Time for a break! Blink and look at something far away for 20 seconds."),
    OVER("今天的恐龙博物馆就逛到这里啦！摘下头显，休息一下眼睛吧。", "That's all for today! Take off the headset and rest your eyes."),
    WORLD(
        "欢迎来到一亿年前！转身看看四周，恐龙们正在散步、吃东西，翼龙在天上飞，湖里和河里还有沧龙在游。看着一只恐龙招招手，它会走过来；按\"去湖边\"能一下子走过去。用手碰展台上的小模型，还能再叫来一只。",
        "Welcome to 100 million years ago! Look around – dinosaurs are roaming, pterosaurs are flying and sea reptiles swim in the lake. Wave at a dinosaur and it will come to you. Touch a model to call one more.",
    ),
    SPOT_LAKE("来到湖边啦！看看水里游的沧龙和皮氏吐龙。", "Welcome to the lake! Look for the swimming sea reptiles."),
    SPOT_RIVER("来到河边啦！小心别掉进水里哦。", "Welcome to the river bank!"),
    SPOT_START("回到出发的地方啦。", "Back to where you started."),
    CAREFUL("小心！前面有真实的墙或家具，先切回客厅画面。往房间中间走一走就能回到远古世界。", "Careful! A real wall or furniture is near. Step back to the middle of the room to return."),
  }

  private val room = DinoRoom(activity)
  private val sounds = DinoSounds(activity.scene)
  private val voice = DinoVoice(activity)
  private val reminder = BreakReminder()
  private val world = DinoWorld(activity)
  /** 现在场景里所有的史前生物（不含正在离开的） */
  private val dinos = mutableListOf<Dinosaur>()
  /** 孩子自己叫出来的（按先后顺序），客厅里最多留 3 只 */
  private val summoned = mutableListOf<Dinosaur>()
  /** 孩子离墙/家具太近的时间、离开的时间（切回透视的防抖） */
  private var nearObstacleT = 0f
  private var clearT = 0f

  private var realSize = true
  private var current: Dinosaur? = null
  private val leaving = mutableListOf<Dinosaur>()
  private var selected: DinoSpecies? = null

  // ---- 展台 ----
  private val minis = mutableListOf<Pair<DinoSpecies, Entity>>()
  private val tags = mutableListOf<TextQuad>()
  private lateinit var sizeBtn: TextQuad
  private lateinit var byeBtn: TextQuad
  private lateinit var rulerBtn: TextQuad
  private lateinit var worldBtn: TextQuad
  /** 远古世界里的"走一走"按钮：一下子走到湖边、河边，再回到起点 */
  private lateinit var exploreBtn: TextQuad
  private lateinit var voiceBtn: TextQuad
  private var spotIdx = 0
  private var wildAreaCur: Dinosaur.WildArea? = null
  /** 恐龙宝宝被摸头时头上冒出的"开心"牌子 */
  private lateinit var heart: TextQuad
  private var heartTimer = 0f
  /** 回正检测：上一帧的头位置/朝向 */
  private var lastHeadPos: Vector3? = null
  private var lastHeadYaw = 0f
  private var roomCheckTimer = 1f
  /** 孩子站定多久（秒），用来决定展台要不要回到孩子身边 */
  private var userStillT = 0f
  private var userStillAnchor: Vector3? = null
  /** 比大小的尺子：默认关，按展台上的"比大小"按钮打开/关闭 */
  private var rulerOn = false
  private var shelfPos: Vector3? = null
  private var shelfYaw = 0f
  private var shelfDrift = 0f
  /** 有恐龙时孩子离开展台去参观，展台留在原地；看不到展台太久才跟过来 */
  private var shelfOutOfView = 0f
  private var rulerSide = 0f
  private var shelfHidden = false

  // ---- 资料卡、尺子、标记、提示 ----
  private var card: TextQuad? = null
  private var cardSpecies: DinoSpecies? = null
  private var cardTimer = 0f
  private var cardPos: Vector3? = null
  private var ruler: TextQuad? = null
  private var rulerFor: Dinosaur? = null
  private lateinit var youMark: TextQuad
  private lateinit var handMark: TextQuad
  private lateinit var hipMark: TextQuad
  private var youText = ""
  private var handText = ""
  private var hipText = ""
  private var markTimer = 0f
  private val messages = HashMap<Msg, TextQuad>()
  private var currentMsg: Msg? = null
  private var msgTimer = 0f
  private var msgPos: Vector3? = null

  // ---- 手 ----
  private val handInside = HashMap<String, Boolean>()
  /** 手在某个目标里停留了多久（秒）；-1 = 还没"解锁"（手得先离开一次） */
  private val dwell = HashMap<String, Float>()
  /** 手正靠近的小恐龙（放大提示） */
  private var hoverMini = -1
  private var tickDt = 0f
  private var touchCooldown = 0f
  private var avatarEntity: Entity? = null

  private var lastNanos = 0L
  private var elapsed = 0f
  private var uriCount = 0
  private var everSummoned = false
  /** 房间扫描已经有结果（读到或确定读不到）。之前不接受触摸，免得恐龙在读到墙之前就出来 */
  private var roomSettled = false

  private fun uri(name: String) = "mesh://dino/$name/${uriCount++}"

  /** 展台第一排的小模型数量（后面的是第二排：新加的史前生物 + 宝宝） */
  private val mainCount: Int get() = DinoCatalog.ROW1.size

  /** 展台小模型的长度：宝宝小一号；翼龙翅膀很宽，按翼展算 */
  private fun miniLen(s: DinoSpecies): Float = if (s.baby) MINI_LEN * 0.6f else if (s.flyer) MINI_LEN * 0.6f else MINI_LEN

  fun create() {
    sounds.preload(DinoCatalog.ALL)
    for (s in DinoCatalog.ALL) {
      val e =
          Entity.create(
              listOf(
                  // 展台上的小恐龙用静态模型（不带骨骼动画），省性能
                  Mesh(Uri.parse("apk:///" + s.staticModel), MeshCollision.NoCollision),
                  Transform(Pose(Vector3(0f, -20f, 0f))),
                  Scale(Vector3(miniLen(s) / s.modelLength)),
              )
          )
      minis += s to e
      tags += TextQuad(uri("tag-${s.id}"), TAG_W, TAG_H, DinoVisuals.shelfTag(s, false))
    }
    sizeBtn = TextQuad(uri("btn-size"), BTN_W, BTN_H, sizeButtonBitmap())
    byeBtn = TextQuad(uri("btn-bye"), BTN_W, BTN_H, DinoVisuals.button("再见", "Bye-bye", false))
    rulerBtn = TextQuad(uri("btn-ruler"), BTN_W, BTN_H, rulerButtonBitmap())
    worldBtn = TextQuad(uri("btn-world"), BTN_W, BTN_H, worldButtonBitmap())
    exploreBtn = TextQuad(uri("btn-explore"), BTN_W, BTN_H, exploreButtonBitmap())
    voiceBtn = TextQuad(uri("btn-voice"), BTN_W, BTN_H, voiceButtonBitmap())
    heart = TextQuad(uri("heart"), MARK_W, MARK_H, DinoVisuals.marker("♥ 好开心！ Happy!", Color.argb(235, 220, 70, 120)))
    youMark = TextQuad(uri("mark-you"), MARK_W, MARK_H, DinoVisuals.marker("你", Color.argb(230, 40, 110, 200)))
    handMark = TextQuad(uri("mark-hand"), MARK_W, MARK_H, DinoVisuals.marker("你的手", Color.argb(230, 40, 150, 90)))
    hipMark = TextQuad(uri("mark-hip"), MARK_W * 2f, MARK_H, DinoVisuals.marker("臀高", Color.argb(230, 190, 100, 30), wide = true))
    for (m in Msg.values()) messages[m] = TextQuad(uri("msg-${m.name}"), MSG_W, MSG_H, DinoVisuals.message(m.zh, m.en))
    showMessage(Msg.HINT, 12f)
  }

  /** 房间扫描读到了（DinoActivity 调用） */
  fun onRoomLoaded(r: com.meta.spatial.mruk.MRUKRoom?) {
    if (r == null) {
      Log.w(TAG, "no room")
      showMessage(Msg.NO_ROOM, 10f)
      roomSettled = true
      return
    }
    room.load(r)
    roomSettled = true
  }

  fun onRoomUnavailable() {
    showMessage(Msg.NO_ROOM, 10f)
    roomSettled = true
  }

  fun onPause() {
    reminder.onPause()
    sounds.stopAll()
    voice.stop()
  }

  fun onResume() {
    if (reminder.onResume()) applyReminderState()
  }

  // ------------------------------------------------------------------ 每帧

  fun tick() {
    val now = System.nanoTime()
    val dt = if (lastNanos == 0L) 0f else ((now - lastNanos) / 1e9f).coerceIn(0f, 0.1f)
    lastNanos = now
    elapsed += dt
    tickDt = dt

    val head = activity.scene.getViewerPose()
    if (head.t.y < 0.3f && elapsed < 3f) return
    val user = Vector3(head.t.x, room.floorY, head.t.z)
    detectRecenter(head)
    roomCheckTimer -= dt
    if (roomCheckTimer <= 0f) {
      roomCheckTimer = 1f
      room.refreshIfMoved()
    }
    val sa = userStillAnchor
    if (sa == null || (user - sa).length() > 0.3f) {
      userStillAnchor = user
      userStillT = 0f
    } else {
      userStillT += dt
    }

    if (reminder.tick(dt)) applyReminderState()
    val frozen = reminder.state != BreakReminder.State.PLAYING

    touchCooldown = max(0f, touchCooldown - dt)
    val hands = handPositions()
    detectShelfReset(head, hands, dt)

    updateShelf(head, dt, hands)
    // 刚启动时手的位置还不准（会误触展台），等 2 秒、并等房间读完（最多 8 秒）
    val touchReady = elapsed > 2f && (roomSettled || elapsed > 8f)
    if (!frozen && !shelfHidden && touchReady) handleTouches(head, hands)

    if (!frozen) detectWave(head, hands, dt)
    for (d in dinos.toList()) d.tick(dt, head.t, frozen)
    dinos.removeAll { it.state == Dinosaur.State.GONE }
    summoned.removeAll { it.state == Dinosaur.State.GONE }
    if (current?.state == Dinosaur.State.GONE) current = summoned.lastOrNull()
    for (d in leaving.toList()) d.tick(dt, head.t, false)
    leaving.removeAll { it.state == Dinosaur.State.GONE }
    updateWorldSafety(head, dt)

    updateHeart(head, dt)
    updateCard(head, dt)
    updateRuler(head, dt, hands)
    updateMessage(head, dt)
    debugLog(head, hands, dt)
  }

  private var debugTimer = 1f

  // ------------------------------------------------------------------ 招手

  /** 每只手：手在左右方向上的位置、上一次往哪边动、动的起点、最近几次换方向的时间 */
  private class WaveTrack {
    var lastX = Float.NaN
    var dir = 0
    var extreme = 0f
    var peak = 0f
    val flips = ArrayDeque<Float>()
  }

  private val waveTracks = listOf(WaveTrack(), WaveTrack())
  private var waveCooldown = 0f

  /**
   * 招手：手举到大约肩膀以上、离开身体，左右来回摆 3 次（每次至少 6 厘米，1.6 秒内）。
   * 招手时看着哪只恐龙（视线方向 30° 以内最近的那只），那只就走过来。
   */
  private fun detectWave(head: Pose, hands: List<Vector3>, dt: Float) {
    waveCooldown = max(0f, waveCooldown - dt)
    val fwd = room.flat(head.forward())
    val right = Vector3(fwd.z, 0f, -fwd.x)
    for ((i, h) in hands.withIndex()) {
      if (i >= waveTracks.size) break
      val t = waveTracks[i]
      val raised = h.y > head.t.y - 0.30f && Vector3(h.x - head.t.x, 0f, h.z - head.t.z).length() > 0.12f
      if (!raised) {
        t.lastX = Float.NaN
        t.dir = 0
        t.flips.clear()
        continue
      }
      val x = (h - head.t).dot(right)
      if (t.lastX.isNaN()) {
        t.lastX = x
        t.extreme = x
        continue
      }
      t.lastX = x
      if (t.dir == 0) {
        // 还没定方向：离起点超过 2 厘米再定
        if (abs(x - t.extreme) > 0.02f) {
          t.dir = if (x > t.extreme) 1 else -1
          t.peak = x
        }
      } else if ((x - t.peak) * t.dir > 0f) {
        t.peak = x
      } else if ((t.peak - x) * t.dir > 0.02f) {
        // 往回摆了 2 厘米以上 = 换方向；这一下（上一个拐点到这个拐点）摆得够大才算一次
        if (abs(t.peak - t.extreme) >= 0.06f) t.flips.addLast(elapsed)
        t.extreme = t.peak
        t.dir = -t.dir
        t.peak = x
      }
      while (t.flips.isNotEmpty() && elapsed - t.flips.first() > 1.6f) t.flips.removeFirst()
      if (t.flips.size >= 3 && waveCooldown <= 0f) {
        t.flips.clear()
        waveCooldown = 3f
        onWave(head, fwd)
      }
    }
  }

  private fun onWave(head: Pose, fwd: Vector3) {
    var best: Dinosaur? = null
    var bestScore = Float.MAX_VALUE
    for (d in dinos) {
      if (d.state == Dinosaur.State.GONE || d.state == Dinosaur.State.LEAVE) continue
      val to = Vector3(d.pos.x - head.t.x, 0f, d.pos.z - head.t.z)
      val dist = to.length()
      if (dist < 0.3f || dist > 45f) continue
      val cosA = to.dot(fwd) / dist
      if (cosA < 0.866f) continue
      // 越正对着视线、越近，越优先
      val score = (1f - cosA) * 40f + dist * 0.05f
      if (score < bestScore) {
        bestScore = score
        best = d
      }
    }
    val d = best ?: return
    Log.i(TAG, "wave -> ${d.species.id}")
    if (d.beckon(head.t)) {
      current = d
      if (!shelfHidden) showCard(d.species)
    }
  }

  /** 每 5 秒打一行位置日志（adb logcat -s DinoMuseum），排查"看不到"之类的问题 */
  private fun debugLog(head: Pose, hands: List<Vector3>, dt: Float) {
    debugTimer -= dt
    if (debugTimer > 0f) return
    debugTimer = 5f
    val d = current
    Log.i(
        TAG,
        "dbg head=${head.t} fwd=${head.forward()} shelf=$shelfPos yaw=$shelfYaw hidden=$shelfHidden " +
            "mini0=${if (minis.isNotEmpty()) miniPos(0) else null} hands=$hands msg=$currentMsg " +
            "dino=${d?.species?.id} state=${d?.state} pos=${d?.pos} scale=${d?.scale} card=${card?.visible} " +
            "world=${world.on} peek=${world.peeking} count=${dinos.size}",
    )
  }

  // ------------------------------------------------------------------ 展台

  private fun updateShelf(head: Pose, dt: Float, hands: List<Vector3>) {
    val fwd = room.flat(head.forward())
    val eyeH = max(0.6f, head.t.y - room.floorY)
    var targetPos = Vector3(head.t.x, room.floorY + eyeH * SHELF_HEIGHT_RATIO, head.t.z) + fwd * SHELF_DIST
    val targetYaw = atan2(fwd.x, fwd.z)
    liftAboveFurniture(targetPos, head)?.let { targetPos = it }
    val cur = shelfPos
    if (cur == null) {
      shelfPos = targetPos
      shelfYaw = targetYaw
    } else {
      // 展台固定在原地（不再自己跟着跑）；要拿回面前：双手举过头顶 1 秒，或按手柄 A/B/X/Y，或系统回正
      // 当前位置在家具里面（例如房间刚读完）：马上抬上去
      liftAboveFurniture(cur, head)?.let { shelfPos = cur.lerp(it, 1f - exp(-6f * dt)) }
    }
    layoutShelf(head)
  }

  /**
   * 展台如果落在桌子、柜子里（比如坐在桌边玩），就把它抬到家具顶面上，像放在桌上一样；
   * 否则真实家具的遮挡体会把展台整个挡住。家具比眼睛还高时没法放上去，就不管。
   */
  private fun liftAboveFurniture(p: Vector3, head: Pose): Vector3? {
    var y = p.y
    val half = (mainCount / 2f) * MINI_GAP + 0.05f
    for (b in room.furniture) {
      if (!b.contains(p.x, p.z, half)) continue
      if (b.top + 0.02f <= y - 0.03f) continue
      if (b.top > head.t.y - 0.25f) continue
      y = max(y, b.top + 0.02f)
    }
    return if (y > p.y) Vector3(p.x, y, p.z) else null
  }

  private fun shelfRight(): Vector3 = Vector3(cos(shelfYaw), 0f, -sin(shelfYaw))

  private fun shelfForward(): Vector3 = Vector3(sin(shelfYaw), 0f, cos(shelfYaw))

  /** 展台上第 i 只小恐龙的位置（脚底） */
  private fun miniPos(i: Int): Vector3 {
    val p = shelfPos ?: Vector3(0f, -20f, 0f)
    val n = mainCount
    if (i >= n) {
      // 第二排：在第一排名牌下面，稍微靠近孩子一点，互相不挡
      val nb = minis.size - n
      val x = (i - n - (nb - 1) / 2f) * MINI_GAP
      val z = -abs(x) * 0.25f - 0.03f
      return p + shelfRight() * x + shelfForward() * z + UP * ROW2_DY
    }
    val x = (i - (n - 1) / 2f) * MINI_GAP
    // 两边的稍微往前一点，排成弧形
    val z = -abs(x) * 0.25f
    return p + shelfRight() * x + shelfForward() * z
  }

  private fun miniCenter(i: Int): Vector3 {
    val s = minis[i].first
    // 游泳的模型原点在身体中间（抬高了 modelTop 放在展台上），其他的原点在脚底
    return miniPos(i) + UP * (s.modelTop * miniLen(s) / s.modelLength * (if (s.swimmer) 1f else 0.5f))
  }

  /**
   * 按钮放在展台左右两边竖着排（不在小恐龙下面），伸手按按钮时不会碰到小恐龙。
   * side = -1 左边 / +1 右边；row = 0,1,2 从上往下。两列稍微往孩子这边靠，不用伸太远。
   */
  private fun btnPos(side: Int, row: Int): Vector3 {
    val p = shelfPos ?: Vector3(0f, -20f, 0f)
    val half = (mainCount - 1) / 2f * MINI_GAP
    return p + shelfRight() * (side * (half + BTN_SIDE_GAP)) - shelfForward() * BTN_TOWARD + UP * (BTN_TOP - row * BTN_ROW)
  }

  private fun sizeBtnPos(): Vector3 = btnPos(-1, 0)

  private fun rulerBtnPos(): Vector3 = btnPos(-1, 1)

  private fun byeBtnPos(): Vector3 = btnPos(-1, 2)

  private fun worldBtnPos(): Vector3 = btnPos(1, 0)

  /** "去湖边/去河边/回起点"在"回到客厅"下面（只在远古世界里出现） */
  private fun exploreBtnPos(): Vector3 = btnPos(1, 1)

  /** "讲解：中文 / 英文 / 关"在右边第三个 */
  private fun voiceBtnPos(): Vector3 = btnPos(1, 2)

  private fun voiceButtonBitmap(): Bitmap =
      when (voice.mode) {
        DinoVoice.Mode.ZH -> DinoVisuals.button("讲解：中文", "Voice: Chinese", true)
        DinoVoice.Mode.EN -> DinoVisuals.button("讲解：英文", "Voice: English", true)
        DinoVoice.Mode.OFF -> DinoVisuals.button("讲解：关", "Voice: off", false)
      }

  private fun exploreButtonBitmap(): Bitmap {
    val next = (spotIdx + 1) % DinoWorld.SPOTS.size
    return when (next) {
      1 -> DinoVisuals.button("去湖边", "To the lake", false)
      2 -> DinoVisuals.button("去河边", "To the river", false)
      else -> DinoVisuals.button("回起点", "Back to start", false)
    }
  }

  private fun worldButtonBitmap(): Bitmap =
      if (world.on) DinoVisuals.button("回到客厅", "Back home", true) else DinoVisuals.button("远古世界", "Ancient world", false)

  private fun rulerButtonBitmap(): Bitmap = DinoVisuals.button(if (rulerOn) "比大小：开" else "比大小", if (rulerOn) "Compare: on" else "Compare", rulerOn)

  private fun layoutShelf(head: Pose) {
    val hidden = shelfHidden
    val faceQ = textFacing(shelfPos ?: head.t, head)
    for ((i, pair) in minis.withIndex()) {
      val (s, e) = pair
      e.setComponent(Visible(!hidden))
      if (hidden) continue
      // 小恐龙侧身 3/4 对着孩子，看得到整个身体
      val p = miniPos(i)
      val toUser = room.flat(head.t - p)
      val side = Vector3(-toUser.z, 0f, toUser.x)
      val look = (side * 0.8f + toUser * 0.6f).normalize()
      val sel = s == selected
      val sc = miniLen(s) / s.modelLength * (if (sel) 1.15f else 1f) * (if (i == hoverMini) 1.3f else 1f)
      val lift = if (s.swimmer) UP * (s.modelTop * sc) else Vector3(0f)
      e.setComponent(Transform(Pose(p + lift, Quaternion.lookRotationAroundY(look))))
      e.setComponent(Scale(Vector3(sc)))
      val t = tags[i]
      t.show(true)
      t.place(p + UP * -0.03f, faceQ)
    }
    if (hidden) {
      for (t in tags) t.show(false)
      sizeBtn.show(false)
      byeBtn.show(false)
      rulerBtn.show(false)
      worldBtn.show(false)
      exploreBtn.show(false)
      voiceBtn.show(false)
      return
    }
    voiceBtn.show(true)
    voiceBtn.place(voiceBtnPos(), textFacing(voiceBtnPos(), head))
    exploreBtn.show(world.on)
    if (world.on) exploreBtn.place(exploreBtnPos(), textFacing(exploreBtnPos(), head))
    worldBtn.show(true)
    worldBtn.place(worldBtnPos(), textFacing(worldBtnPos(), head))
    sizeBtn.show(true)
    sizeBtn.place(sizeBtnPos(), textFacing(sizeBtnPos(), head))
    byeBtn.show(current != null)
    byeBtn.place(byeBtnPos(), textFacing(byeBtnPos(), head))
    rulerBtn.show(current != null)
    rulerBtn.place(rulerBtnPos(), textFacing(rulerBtnPos(), head))
  }

  private fun sizeButtonBitmap(): Bitmap =
      if (realSize) DinoVisuals.button("真实大小", "Real size", true) else DinoVisuals.button("房间大小", "Room size", false)

  // ------------------------------------------------------------------ 手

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

  private fun handPositions(): List<Vector3> =
      try {
        val body = avatarBody()
        if (body == null) emptyList()
        else
            listOf(body.leftHand, body.rightHand)
                .filter { it.hasComponent<Transform>() }
                .map { getAbsoluteTransform(it).t }
                .filter { it.y > -5f && (it.x != 0f || it.z != 0f) }
      } catch (t: Throwable) {
        emptyList()
      }

  /**
   * 手伸进目标、并停留 [hold] 秒才算一次触碰；一直放着不会重复触发，手要先离开再伸进来。
   * 刚看到时如果手已经在里面，也要先离开一次（防止启动时误触）。
   */
  private fun touched(key: String, center: Vector3, radius: Float, hands: List<Vector3>, hold: Float = 0f): Boolean {
    val inside = hands.any { (it - center).length() < radius }
    val t = dwell[key] ?: (if (inside) -1f else 0f)
    if (!inside) {
      dwell[key] = 0f
      return false
    }
    if (t < 0f) return false
    val nt = t + tickDt
    if (nt >= hold) {
      dwell[key] = -1f
      return true
    }
    dwell[key] = nt
    return false
  }

  private fun handleTouches(head: Pose, hands: List<Vector3>) {
    if (hands.isEmpty()) {
      hoverMini = -1
      return
    }
    // 离手最近的那只小恐龙（只认这一只，不会因为挨得近而选错）
    var best = -1
    var bestD = Float.MAX_VALUE
    for (i in minis.indices) {
      val c = miniCenter(i)
      val d = hands.minOf { (it - c).length() }
      if (d < bestD) {
        bestD = d
        best = i
      }
    }
    hoverMini = if (bestD < HOVER_R) best else -1
    for (i in minis.indices) {
      val hit = touched("mini$i", miniCenter(i), TOUCH_R, if (i == best) hands else emptyList(), MINI_DWELL)
      if (hit && touchCooldown <= 0f) {
        touchCooldown = 1.0f
        summon(minis[i].first, head)
        return
      }
    }
    val nearMini = bestD < TOUCH_R
    // 按钮：只认离手最近的那个（按钮之间、按钮和小恐龙之间不会互相抢）
    val btns = buildList {
      add("size" to sizeBtnPos())
      add("world" to worldBtnPos())
      if (current != null) {
        add("ruler" to rulerBtnPos())
        add("bye" to byeBtnPos())
      }
      if (world.on) add("explore" to exploreBtnPos())
      add("voice" to voiceBtnPos())
    }
    val nearest = btns.minByOrNull { (_, c) -> hands.minOf { (it - c).length() } }
    var pressed: String? = null
    for ((key, c) in btns) {
      if (touched(key, c, BTN_R, if (nearMini || key != nearest?.first) emptyList() else hands, BTN_DWELL) && touchCooldown <= 0f) pressed = key
    }
    when (pressed) {
      "size" -> {
        touchCooldown = 1.0f
        realSize = !realSize
        sizeBtn.set(sizeButtonBitmap())
        selected?.let { summon(it, head, force = true) }
        return
      }
      "ruler" -> {
        touchCooldown = 1.0f
        rulerOn = !rulerOn
        rulerBtn.set(rulerButtonBitmap())
        return
      }
      "bye" -> {
        touchCooldown = 1.0f
        dismiss()
        return
      }
      "explore" -> {
        touchCooldown = 1.5f
        explore(head)
        return
      }
      "voice" -> {
        touchCooldown = 1.0f
        voice.cycle()
        voiceBtn.set(voiceButtonBitmap())
        current?.let { voice.say(DinoNarration.parts(it.species), it.species.id) }
        return
      }
      "world" -> {
        touchCooldown = 1.5f
        setWorld(!world.on, head)
        return
      }
    }
    // 摸恐龙：离手最近的那一只
    var d: Dinosaur? = null
    var dBest = Float.MAX_VALUE
    for (c in dinos) {
      val dd = hands.minOf { c.distanceToBody(it) }
      if (dd < dBest) {
        dBest = dd
        d = c
      }
    }
    if (d == null) return
    if (d.species.baby) {
      val hp = d.headPos()
      val r = max(0.15f, d.top * 0.35f)
      val onHead = hands.any { (it - hp).length() < r }
      val wasHead = handInside["pet"] ?: true
      handInside["pet"] = onHead
      if (onHead && !wasHead && d.onPetted(head.t)) {
        current = d
        heartTimer = 1.8f
        return
      }
    }
    val near = dBest < DINO_TOUCH
    val was = handInside["dino"] ?: true
    handInside["dino"] = near
    if (near && !was) {
      d.onTouched(head.t)
      current = d
      showCard(d.species)
    }
  }

  // ------------------------------------------------------------------ 回正 / 开心牌子

  /**
   * 按住 Meta 键回正后，头的位置/朝向会突然跳一下（世界锁定校正时也会）。
   * 发现跳变就把展台立刻放回孩子面前。
   */
  private var raiseT = 0f
  private var lastButtons = 0

  /** 把展台叫回孩子面前 */
  private fun resetShelf(why: String) {
    Log.i(TAG, "shelf reset: $why")
    shelfPos = null
    shelfDrift = 0f
    shelfOutOfView = 0f
  }

  /** 双手举过头顶停 1 秒，或者按手柄 A/B/X/Y：展台回到面前 */
  private fun detectShelfReset(head: Pose, hands: List<Vector3>, dt: Float) {
    raiseT = if (hands.size == 2 && hands.all { it.y > head.t.y + 0.08f }) raiseT + dt else 0f
    if (raiseT > 1.0f) {
      raiseT = -2f // 放下手之前不重复触发
      resetShelf("hands up")
    }
    try {
      val body = avatarBody() ?: return
      var b = 0
      for (h in listOf(body.leftHand, body.rightHand)) if (h.hasComponent<Controller>()) {
        val c = h.getComponent<Controller>()
        if (c.type == ControllerType.CONTROLLER) b = b or c.buttonState
      }
      val mask = ButtonBits.ButtonA or ButtonBits.ButtonB or ButtonBits.ButtonX or ButtonBits.ButtonY
      val pressed = b and mask and lastButtons.inv()
      lastButtons = b
      if (pressed != 0) resetShelf("controller")
    } catch (_: Throwable) {}
  }

  private fun detectRecenter(head: Pose) {
    val f = head.forward()
    val yaw = atan2(f.x, f.z)
    val lp = lastHeadPos
    if (lp != null) {
      var dy = yaw - lastHeadYaw
      while (dy > Math.PI) dy -= (2 * Math.PI).toFloat()
      while (dy < -Math.PI) dy += (2 * Math.PI).toFloat()
      val jump = Vector3(head.t.x - lp.x, 0f, head.t.z - lp.z).length()
      if (jump > 0.3f || abs(dy) > Math.toRadians(35.0)) {
        Log.i(TAG, "recenter detected: jump=$jump yaw=${Math.toDegrees(dy.toDouble())}")
        resetShelf("recenter")
        room.refreshIfMoved()
        // 远古世界：回正后重新把场景放到孩子脚下、面前
        if (world.on) setWorld(true, head)
      }
    }
    lastHeadPos = head.t
    lastHeadYaw = yaw
  }

  private fun updateHeart(head: Pose, dt: Float) {
    val d = current
    if (heartTimer <= 0f || d == null) {
      heart.show(false)
      return
    }
    heartTimer -= dt
    val p = d.headPos() + UP * (0.12f + (1.8f - heartTimer) * 0.08f)
    heart.show(true)
    heart.place(p, textFacing(p, head))
  }

  // ------------------------------------------------------------------ 召唤 / 离开

  private fun scaleFor(s: DinoSpecies): Float {
    // 翼龙在客厅里：翼展缩到约 1.4 米，免得翅膀穿墙
    if (s.flyer && !world.on) return min(s.realScale, 1.4f / s.modelWidth)
    // 沧龙、皮氏吐龙在客厅里：缩到 1.8 米长，在孩子身边的半空中游
    if (s.swimmer && !world.on) return min(s.realScale, 1.8f / s.modelLength)
    if (realSize || world.on) return s.realScale
    // 房间大小：最高不超过 1.6 米、最长不超过 3.5 米（小的保持真实大小）
    val roomH = (room.ceilingY - room.floorY - 0.4f).coerceIn(1.2f, 1.6f)
    return min(s.realScale, min(roomH / s.modelTop, 3.5f / s.modelLength))
  }

  private fun summon(s: DinoSpecies, head: Pose, force: Boolean = false) {
    if (!force && current?.species == s && current?.state != Dinosaur.State.LEAVE) {
      // 已经是这只了：再显示一次资料卡（正在讲就接着讲，不从头来）
      showCard(s)
      voice.say(DinoNarration.parts(s), s.id)
      return
    }
    if (force) {
      // 切换真实大小/房间大小：孩子叫出来的那几只都换掉
      for (d in summoned) {
        d.destroy()
        dinos.remove(d)
      }
      summoned.clear()
      current = null
    }
    // 客厅里最多 3 只（远古世界里最多 6 只）：再多就让最早叫出来的那只离开
    val cap = if (world.on) 6 else 3
    while (summoned.size >= cap) {
      val old = summoned.removeAt(0)
      dinos.remove(old)
      old.leave()
      leaving += old
    }
    val oldSel = selected
    selected = s
    refreshTags(oldSel, s)
    val scale = scaleFor(s)
    val top = s.modelTop * scale
    val half = s.modelLength * scale / 2f
    val front = s.modelFront * scale
    // 恐龙出现在展台正前方（展台朝向 = 孩子面对的方向）；前面已经有恐龙了，就往左右错开站
    val fwd0 = if (shelfPos != null) shelfForward() else room.flat(head.forward())
    val user = Vector3(head.t.x, room.floorY, head.t.z)
    var fwd = fwd0
    for (deg in listOf(0f, 35f, -35f, 65f, -65f, 95f, -95f)) {
      val r = Math.toRadians(deg.toDouble()).toFloat()
      val f = Vector3(fwd0.x * cos(r) - fwd0.z * sin(r), 0f, fwd0.x * sin(r) + fwd0.z * cos(r))
      val spot = user + f * ((if (half * 2f < 3f) 1.2f else 1.8f) + front)
      val clash =
          dinos.any {
            !it.species.airOrWater && !s.airOrWater && Vector3(it.pos.x - spot.x, 0f, it.pos.z - spot.z).length() < (it.length + half * 2f) * 0.4f + 0.6f
          }
      if (!clash) {
        fwd = f
        break
      }
    }
    val entrance =
        if (world.on) {
          // 远古世界：从远处的蕨丛里走过来（大恐龙照样会冲过来）
          Entrance(user + fwd * (16f + half), user + fwd * 7f, "从远处的蕨丛里走过来", Vector3(-fwd.x, 0f, -fwd.z), 30f)
        } else room.chooseEntrance(user, fwd, top, half, front, preferCouch = top < 1.3f)
    Log.i(TAG, "summon ${s.id} scale=$scale top=$top ${entrance.kindZh}")
    val d = Dinosaur(s, scale, room, sounds, entrance, head.t, area = if (world.on) wildArea() else null, others = { dinos })
    dinos += d
    summoned += d
    current = d
    everSummoned = true
    if (currentMsg == Msg.HINT) hideMessage()
    showCard(s)
    voice.say(DinoNarration.parts(s), s.id)
  }

  private fun dismiss() {
    voice.stop()
    current?.let {
      it.leave()
      dinos.remove(it)
      summoned.remove(it)
      leaving += it
    }
    current = summoned.lastOrNull()
    val old = selected
    selected = current?.species
    refreshTags(old, selected)
    if (current == null) {
      card?.show(false)
      cardTimer = 0f
    }
  }

  // ------------------------------------------------------------------ 远古世界

  /** 远古世界里所有生物共用一个活动范围（"走一走"时一起平移） */
  private fun wildArea(): Dinosaur.WildArea =
      wildAreaCur
          ?: Dinosaur.WildArea(world.center, 5f, 30f, world.lake, DinoWorld.LAKE_R, water = { x, z -> world.waterDist(x, z) }, river = world.river, blocked = { x, z, r -> world.blocked(x, z, r) }).also {
            wildAreaCur = it
          }

  /**
   * "走一走"：孩子不用真的走路（房间没那么大），把整个远古世界连同恐龙一起平移，
   * 让下一个地方（湖边 → 河边 → 起点）来到孩子脚下。
   */
  private fun explore(head: Pose) {
    if (!world.on) return
    spotIdx = (spotIdx + 1) % DinoWorld.SPOTS.size
    val target = world.toWorld(DinoWorld.SPOTS[spotIdx])
    val d = Vector3(head.t.x - target.x, 0f, head.t.z - target.z)
    world.shift(d)
    wildAreaCur?.shift(d)
    for (x in dinos) x.shift(d)
    for (x in leaving) x.shift(d)
    // 把湖/河转到孩子正看着的方向（不然可能正背对着水）
    if (spotIdx != 0) {
      val pivot = Vector3(head.t.x, room.floorY, head.t.z)
      val tgt = if (spotIdx == 1) world.lake else world.nearestRiver(pivot)
      val fwd = room.flat(head.forward())
      val want = atan2(fwd.x, fwd.z)
      val have = atan2(tgt.x - pivot.x, tgt.z - pivot.z)
      var ang = want - have
      while (ang > Math.PI) ang -= (2 * Math.PI).toFloat()
      while (ang < -Math.PI) ang += (2 * Math.PI).toFloat()
      world.rotateAbout(pivot, ang)
      wildAreaCur?.rotateAbout(pivot, ang)
      for (x in dinos) x.rotateAbout(pivot, ang)
      for (x in leaving) x.rotateAbout(pivot, ang)
      Log.i(TAG, "explore: turned world ${Math.toDegrees(ang.toDouble()).toInt()} deg so the water is in front")
    }
    exploreBtn.set(exploreButtonBitmap())
    showMessage(
        when (spotIdx) {
          1 -> Msg.SPOT_LAKE
          2 -> Msg.SPOT_RIVER
          else -> Msg.SPOT_START
        },
        6f,
    )
    Log.i(TAG, "explore -> spot $spotIdx shift $d")
  }

  /** 打开/关闭远古世界。打开时在周围放一群史前生物，关闭时它们都消失、回到客厅 */
  private fun setWorld(on: Boolean, head: Pose) {
    voice.stop()
    for (d in dinos) d.destroy()
    dinos.clear()
    summoned.clear()
    for (d in leaving) d.destroy()
    leaving.clear()
    current = null
    val old = selected
    selected = null
    refreshTags(old, null)
    card?.show(false)
    cardTimer = 0f
    wildAreaCur = null
    spotIdx = 0
    exploreBtn.set(exploreButtonBitmap())
    val user = Vector3(head.t.x, room.floorY, head.t.z)
    if (on) {
      world.enable(user, room.floorY, room.flat(head.forward()))
      initWorldSafety(head)
      room.virtual = true
      spawnHerd()
      showMessage(Msg.WORLD, 14f)
    } else {
      world.disable()
      room.virtual = false
      if (currentMsg == Msg.WORLD || currentMsg == Msg.CAREFUL) hideMessage()
    }
    worldBtn.set(worldButtonBitmap())
    // 切换客厅/远古世界时展台留在原地，不跳
  }

  /**
   * 远古世界开场的一群：每种放在孩子周围不同方向（角度相对孩子面对的方向，度），互相隔开。
   * 共 13 只：太多会让头显变卡。
   */
  private fun spawnHerd() {
    data class Spot(val s: DinoSpecies, val count: Int, val dMin: Float, val dMax: Float, val aMin: Float, val aMax: Float)
    val plan =
        listOf(
            Spot(DinoCatalog.TRICERATOPS, 2, 12f, 16f, -25f, 25f),
            Spot(DinoCatalog.SAUROPOSEIDON, 1, 24f, 28f, 40f, 75f),
            Spot(DinoCatalog.STEGOSAURUS, 1, 13f, 17f, -75f, -45f),
            Spot(DinoCatalog.IGUANODON, 2, 10f, 14f, 95f, 140f),
            Spot(DinoCatalog.TREX, 1, 22f, 26f, 160f, 200f),
            Spot(DinoCatalog.VELOCIRAPTOR, 2, 8f, 10f, -135f, -100f),
            Spot(DinoCatalog.PACHYCEPHALOSAURUS, 1, 9f, 12f, 55f, 85f),
            Spot(DinoCatalog.ORNITHOCHEIRUS, 2, 0f, 0f, 0f, 360f),
            // 水里的：出生点不重要，它们自己会游到湖里、河里
            Spot(DinoCatalog.MOSASAURUS, 1, 0f, 0f, 0f, 360f),
            Spot(DinoCatalog.PISTOSAURUS, 2, 0f, 0f, 0f, 360f),
        )
    val area = wildArea()
    val c = world.center
    for (p in plan) {
      for (k in 0 until p.count) {
        var spot = c
        for (tries in 0 until 12) {
          val deg = p.aMin + (p.aMax - p.aMin) * kotlin.random.Random.nextFloat()
          val dist = p.dMin + (p.dMax - p.dMin) * kotlin.random.Random.nextFloat()
          spot = world.toWorld(Vector3(sin(Math.toRadians(deg.toDouble()).toFloat()) * dist, 0f, cos(Math.toRadians(deg.toDouble()).toFloat()) * dist))
          val len = p.s.lengthM
          val clash =
              dinos.any { !it.species.airOrWater && Vector3(it.pos.x - spot.x, 0f, it.pos.z - spot.z).length() < (it.length + len) * 0.45f + 1f } ||
                  world.waterDist(spot.x, spot.z) < len * 0.3f + 1.5f ||
                  world.blocked(spot.x, spot.z, len * 0.12f + 0.5f)
          if (!clash || p.s.airOrWater) break
        }
        addWild(p.s, spot, area)
      }
    }
    // 棘龙在湖边
    val lake = world.lake
    val toUser = room.flat(c - lake)
    addWild(DinoCatalog.SPINOSAURUS, lake + toUser * (DinoWorld.LAKE_R * 1.12f + 4f), area)
    // 一只三角龙宝宝跟在孩子身边
    val baby = DinoCatalog.TRICERATOPS_BABY
    val bspot = world.toWorld(Vector3(1.6f, 0f, 2.2f))
    val be = Entrance(bspot + Vector3(0f, 0f, 0.01f), bspot, "宝宝", null, 0f)
    dinos += Dinosaur(baby, baby.realScale, room, sounds, be, Vector3(c.x, c.y + 1.5f, c.z), area = area, others = { dinos })
  }

  private fun addWild(s: DinoSpecies, spot: Vector3, area: Dinosaur.WildArea) {
    // 随便朝一个方向（侧身对着孩子的更好看）
    val toUser = room.flat(world.center - spot)
    val side = Vector3(-toUser.z, 0f, toUser.x) * (if (kotlin.random.Random.nextBoolean()) 1f else -1f)
    val e = Entrance(Vector3(spot.x, room.floorY, spot.z), Vector3(spot.x, room.floorY, spot.z) + side, "生态", null, 0f)
    dinos += Dinosaur(s, s.realScale, room, sounds, e, world.center + UP * 1.5f, area = area, others = { dinos }, spawnWild = true)
  }

  /** 进远古世界时孩子就站在里面的家具框（不算障碍），以及房间边界是否可靠 */
  private var safetyIgnore: Set<FloorBox> = emptySet()
  private var safetyWalls = true
  private var lastSafetyReason: String? = null

  private fun initWorldSafety(head: Pose) {
    // 开场时离孩子 0.8 米以内的家具（坐在桌边、扫描框画大了）先不算，否则一进去就被藏起来；
    // 孩子离开它 1.2 米以上之后再算（之后再走近才会提醒）
    safetyIgnore = room.boxesContaining(head.t.x, head.t.z, 0.8f)
    safetyWalls = room.inRoom(head.t.x, head.t.z) && room.obstacleReason(head.t.x, head.t.z, 0.30f, safetyIgnore, true) == null
    Log.i(TAG, "world safety: ignore=${safetyIgnore.map { it.label }} walls=$safetyWalls")
  }

  /** 远古世界里看不到真实房间：孩子走到离墙或家具约 0.3 米以内，就切回透视并提醒 */
  private fun updateWorldSafety(head: Pose, dt: Float) {
    if (!world.on) return
    if (safetyIgnore.isNotEmpty()) {
      val still = safetyIgnore.filter { it.contains(head.t.x, head.t.z, 1.2f) }.toSet()
      if (still.size != safetyIgnore.size) {
        Log.i(TAG, "world safety: re-arm ${(safetyIgnore - still).map { it.label }}")
        safetyIgnore = still
      }
    }
    val reason = room.obstacleReason(head.t.x, head.t.z, 0.30f, safetyIgnore, safetyWalls)
    val near = reason != null
    if (reason != lastSafetyReason) {
      Log.i(TAG, "world safety: ${reason ?: "clear"} at ${head.t}")
      lastSafetyReason = reason
    }
    if (near) {
      nearObstacleT += dt
      clearT = 0f
    } else {
      clearT += dt
      nearObstacleT = 0f
    }
    // 要连续 0.3 秒都太近才切回透视（避免手部/头部抖动一下就闪）
    if (near && nearObstacleT > 0.3f && !world.peeking) {
      world.peek(true)
      showMessage(Msg.CAREFUL, 0f)
    } else if (!near && world.peeking && clearT > 1.0f) {
      world.peek(false)
      if (currentMsg == Msg.CAREFUL) hideMessage()
    }
  }

  private fun refreshTags(old: DinoSpecies?, now: DinoSpecies?) {
    for ((i, pair) in minis.withIndex()) {
      val s = pair.first
      if (s == old || s == now) tags[i].set(DinoVisuals.shelfTag(s, s == now))
    }
  }

  // ------------------------------------------------------------------ 资料卡

  private fun showCard(s: DinoSpecies) {
    val d = current
    val note =
        if (d == null || d.ratio > 0.98f) "这是真实大小！ This is its real size!"
        else "缩小版：真实大小的 1/${(1f / d.ratio).roundToInt()}  Scaled down 1:${(1f / d.ratio).roundToInt()}"
    if (card == null) {
      card = TextQuad(uri("card"), DinoVisuals.CARD_W, DinoVisuals.CARD_H, DinoVisuals.infoCard(s, note))
    } else {
      card!!.set(DinoVisuals.infoCard(s, note))
    }
    cardSpecies = s
    cardTimer = CARD_SECONDS
  }

  private fun updateCard(head: Pose, dt: Float) {
    val c = card ?: return
    if (cardTimer <= 0f || shelfHidden || current == null) {
      c.show(false)
      return
    }
    cardTimer -= dt
    // 卡片放在孩子左前方，不挡住恐龙
    val d = current!!
    val toDino = room.flat(d.pos - head.t)
    val left = Vector3(toDino.z, 0f, -toDino.x) * -1f
    val eyeY = head.t.y
    val target = Vector3(head.t.x, eyeY - 0.12f, head.t.z) + toDino * 0.85f + left * 0.55f
    val p = cardPos?.lerp(target, 1f - exp(-2f * dt)) ?: target
    cardPos = p
    c.show(true)
    c.place(p, textFacing(p, head))
  }

  // ------------------------------------------------------------------ 比大小（尺子）

  private fun updateRuler(head: Pose, dt: Float, hands: List<Vector3>) {
    val d = current
    val show = rulerOn && d != null && !d.species.airOrWater && !shelfHidden && (d.state == Dinosaur.State.IDLE || d.state == Dinosaur.State.WANDER || d.state == Dinosaur.State.FLEE || d.state == Dinosaur.State.REACT || d.state == Dinosaur.State.ARRIVE_ROAR)
    if (!show) {
      ruler?.show(false)
      youMark.show(false)
      handMark.show(false)
      hipMark.show(false)
      return
    }
    d!!
    val youH = (head.t.y - room.floorY + 0.10f).coerceIn(0.5f, 2.2f)
    val rulerH = ceil((max(d.hip, youH) + 0.6f) * 2f) / 2f
    if (rulerFor !== d) {
      ruler?.destroy()
      ruler = TextQuad(uri("ruler"), DinoVisuals.RULER_W, rulerH, DinoVisuals.ruler(rulerH), bottomAnchored = true)
      rulerFor = d
      rulerSide = 0f
    }
    val r = ruler!!
    // 尺子立在恐龙前半身旁边、靠孩子的一侧
    val f = Vector3(sin(d.yaw), 0f, cos(d.yaw))
    val side0 = Vector3(-f.z, 0f, f.x)
    val toUser = room.flat(head.t - d.pos)
    // 尺子放在靠孩子的一侧；孩子绕到另一边走远一点才换边（不来回跳）
    val dSide = side0.dot(toUser)
    if (rulerSide == 0f || dSide * rulerSide < -0.4f) rulerSide = if (dSide >= 0f) 1f else -1f
    val side = side0 * rulerSide
    var base = Vector3(d.pos.x, room.floorY, d.pos.z) + f * (d.front * 0.3f) + side * (d.halfWidth + 0.35f)
    // 大恐龙的身体可能在墙外面：尺子要放在房间里面（否则会被墙挡住），往孩子这边挪
    var steps = 0
    while (room.hasRoom && !room.isFree(base.x, base.z, 0.05f) && steps < 30) {
      base = base + toUser * 0.2f
      steps++
    }
    val q = textFacing(base, head)
    // 离得远时整体放大一点（尺子本身高度不变，只把标签放大）
    val dist = (base - head.t).length()
    val labelScale = max(1f, dist / 1.6f)
    r.show(true)
    r.place(base, q)

    markTimer -= dt
    val handTop = hands.maxOfOrNull { it.y - room.floorY } ?: 0f
    val showHand = handTop > youH - 0.05f
    if (markTimer <= 0f) {
      markTimer = 0.5f
      val yt = "你 ${fmt(youH)} 米"
      if (yt != youText) {
        youText = yt
        youMark.set(DinoVisuals.marker(yt, Color.argb(230, 40, 110, 200)))
      }
      val times = d.hip / youH
      val ht =
          if (times >= 1.15f) "${d.species.nameZh}臀高 ${fmt(d.hip)} 米 ≈ 你的 ${fmt1(times)} 倍"
          else "${d.species.nameZh}臀高 ${fmt(d.hip)} 米"
      if (ht != hipText) {
        hipText = ht
        hipMark.set(DinoVisuals.marker(ht, Color.argb(230, 190, 100, 30), wide = true))
      }
      if (showHand) {
        val t = "你的手 ${fmt(handTop)} 米"
        if (t != handText) {
          handText = t
          handMark.set(DinoVisuals.marker(t, Color.argb(230, 40, 150, 90)))
        }
      }
    }
    // 标签放在尺子左侧（从孩子看过去）
    val toward = room.flat(head.t - base)
    val leftDir = Vector3(-toward.z, 0f, toward.x)
    fun markAt(m: TextQuad, y: Float, widthMul: Float) {
      val p = base + UP * y + leftDir * (DinoVisuals.RULER_W / 2f + MARK_W * widthMul * labelScale / 2f) + toward * 0.02f
      m.show(true)
      m.place(p, q, labelScale)
    }
    markAt(youMark, youH, 1f)
    markAt(hipMark, d.hip, 2f)
    if (showHand && abs(handTop - youH) > 0.08f) markAt(handMark, handTop, 1f) else handMark.show(false)
  }

  private fun fmt(v: Float): String = String.format("%.1f", v)

  private fun fmt1(v: Float): String = if (v >= 10f) v.roundToInt().toString() else String.format("%.1f", v)

  // ------------------------------------------------------------------ 提示牌

  private fun showMessage(m: Msg, seconds: Float) {
    currentMsg = m
    msgTimer = seconds
    for ((k, q) in messages) q.show(k == m)
  }

  private fun hideMessage() {
    currentMsg = null
    for (q in messages.values) q.show(false)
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
    val target = head.t + room.flat(head.forward()) * 0.9f + UP * 0.05f
    val cur = msgPos?.lerp(target, 1f - exp(-3f * dt)) ?: target
    msgPos = cur
    messages[m]?.place(cur, textFacing(cur, head))
  }

  private fun applyReminderState() {
    when (reminder.state) {
      BreakReminder.State.BREAK -> showMessage(Msg.BREAK, 0f)
      BreakReminder.State.SESSION_OVER -> {
        if (world.on) setWorld(false, activity.scene.getViewerPose())
        dismiss()
        shelfHidden = true
        showMessage(Msg.OVER, 0f)
      }
      BreakReminder.State.PLAYING -> {
        shelfHidden = false
        hideMessage()
      }
    }
  }

  // ------------------------------------------------------------------ 工具

  private fun textFacing(pos: Vector3, head: Pose): Quaternion {
    val d = if (FLIP_TEXT_FACING) head.t - pos else pos - head.t
    return Quaternion.lookRotationAroundY(Vector3(d.x, 0f, d.z))
  }
}
