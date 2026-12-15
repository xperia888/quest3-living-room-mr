// 文件位置：app/src/main/java/io/github/xperia888/livingroom/SolarSystemController.kt
// 作用：太阳系的全部"玩法"逻辑，每帧由 MainActivity.onSceneTick() 调用：
//   - 创建太阳、8 大行星、土星环、名牌、轨道线、知识卡片、提示牌；
//   - 行星公转 + 自转（带真实的自转轴倾角）；
//   - 用手抓起行星：行星变大、头顶出现中英文知识卡片；松手后行星沿弧线飞回轨道；
//   - 太阳系跟随孩子，始终在正前方腰部高度；
//   - 休息提醒（见 BreakReminder.kt）。

package io.github.xperia888.livingroom

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Pose
import com.meta.spatial.core.Quaternion
import com.meta.spatial.core.Vector3
import com.meta.spatial.isdk.IsdkGrabState
import com.meta.spatial.isdk.IsdkGrabbable
import com.meta.spatial.isdk.IsdkSphereCollider
import com.meta.spatial.runtime.AlphaMode
import com.meta.spatial.runtime.MaterialSidedness
import com.meta.spatial.runtime.SceneMaterial
import com.meta.spatial.runtime.SceneMesh
import com.meta.spatial.runtime.SceneTexture
import com.meta.spatial.toolkit.AppSystemActivity
import com.meta.spatial.toolkit.Grabbable
import com.meta.spatial.toolkit.GrabbableType
import com.meta.spatial.toolkit.Mesh
import com.meta.spatial.toolkit.MeshCollision
import com.meta.spatial.toolkit.Scale
import com.meta.spatial.toolkit.Sphere
import com.meta.spatial.toolkit.Transform
import com.meta.spatial.toolkit.Visible
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

class SolarSystemController(private val activity: AppSystemActivity) {

  companion object {
    private const val TAG = "LivingRoomSolar"

    /** 太阳系半径（米）：跟随模式下固定大小，伸手就能够到外圈行星 */
    private const val FOLLOW_RADIUS = 1.0f

    /** 太阳在孩子正前方多远（米） */
    private const val FOLLOW_DISTANCE = 0.75f

    /** 腰部高度 ≈ 眼睛高度 × 0.62（站着、坐着都适用） */
    private const val WAIST_RATIO = 0.62f

    /** 偏离超过这个距离（米）或角度（度）才开始跟随 */
    private const val FOLLOW_START_DIST = 0.45f
    private const val FOLLOW_START_ANGLE = 40f
    private const val FOLLOW_SPEED = 2.5f

    /** 松手后飞回轨道的时间（秒） */
    private const val RETURN_SECONDS = 0.9f

    /** 松手后知识卡片再停留的时间（秒） */
    private const val CARD_LINGER = 2f

    /** 碰撞球最小半径（米），小行星也要好抓 */
    private const val MIN_GRAB_RADIUS = 0.06f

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
  }

  private enum class Msg(val zh: String, val en: String) {
    HINT(
        "伸出手，捏住或抓住一颗行星，把它拿起来看看！",
        "Reach out and pinch or grab a planet to take a closer look!",
    ),
    BREAK(
        "休息一下吧！眨眨眼睛，看看远处的东西 20 秒。",
        "Time for a break! Blink and look at something far away for 20 seconds.",
    ),
    SESSION_OVER(
        "今天的太空旅行结束啦！摘下头显，让眼睛休息一下吧。",
        "That's all for today's space trip! Take off the headset and rest your eyes.",
    ),
  }

  private inner class Body(var layout: PlanetLayout) {
    val body = layout.body
    lateinit var entity: Entity
    var ring: Entity? = null
    lateinit var tag: Entity
    lateinit var card: Entity

    var angle = layout.startAngle
    var spinDeg = 0f
    var diameter = layout.diameter
    var pos = Vector3(0f)
    var held = false
    var returnT = -1f
    var returnFrom = Vector3(0f)
    var cardTimer = 0f
    var lastGrabTime = 0L

    val tilt = Quaternion(0f, 0f, layout.body.axialTiltDeg)
  }

  private val reminder = BreakReminder()
  private val bodies = mutableListOf<Body>()
  private val sun: Body
    get() = bodies[0]

  private lateinit var orbits: Entity
  private lateinit var note: Entity
  private val messages = HashMap<Msg, Entity>()
  private val visibleState = HashMap<Long, Boolean>()

  /** 被输入事件标记为"正在被抓"的实体 id → 抓住它的手的数量 */
  private val grabCounts = HashMap<Long, Int>()

  private var layout = SolarLayout.compute(FOLLOW_RADIUS)
  private var center = Vector3(0f)
  private var placed = false
  private var following = false
  private var orbitVersion = 0
  private var elapsed = 0f
  private var lastNanos = 0L
  private var currentMsg: Msg? = null
  private var msgTimer = 0f
  private var msgPos: Vector3? = null
  private var everGrabbed = false
  private var hidden = false

  // ---------------------------------------------------------------- 创建

  fun create() {
    val all = listOf(SolarSystemCatalog.SUN) + SolarSystemCatalog.PLANETS
    val layouts = listOf(layout.sun) + layout.planets
    for ((i, b) in all.withIndex()) {
      val body = Body(layouts[i])
      val surfaceUri = "mesh://body/${b.id}"
      activity.registerMeshCreator(surfaceUri) { _: Entity ->
        val bmp = Textures.surface(b.style, seed = i + 1)
        val mat =
            if (b.isSun) SceneMaterial(SceneTexture(bmp), AlphaMode.OPAQUE, SceneMaterial.UNLIT_SHADER)
            else SceneMaterial(SceneTexture(bmp), AlphaMode.OPAQUE)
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
                  Sphere(grabRadiusLocal(body.diameter)),
                  IsdkSphereCollider(grabRadiusLocal(body.diameter)),
                  Grabbable(true, GrabbableType.PIVOT_Y),
              )
          )

      if (b.hasRings) {
        val ringUri = "mesh://ring/${b.id}"
        val half = 0.5f * Textures.RING_OUTER
        activity.registerMeshCreator(ringUri) { _: Entity ->
          SceneMesh.quad(Vector3(-half, -half, 0f), Vector3(half, half, 0f), quadMaterial(Textures.saturnRing()))
        }
        body.ring =
            Entity.create(
                listOf(Mesh(Uri.parse(ringUri), MeshCollision.NoCollision), Transform(Pose(Vector3(0f, -10f, 0f))), Scale(Vector3(body.diameter)))
            )
      }

      body.tag = quadEntity("mesh://tag/${b.id}", TAG_W, TAG_H) { Textures.nameTag(b.nameZh, b.nameEn) }
      val swatch = Textures.swatch(b.style)
      body.card = quadEntity("mesh://card/${b.id}", CARD_W, CARD_H) { Textures.infoCard(b, swatch) }
      setVisible(body.card, false)
      bodies += body
    }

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
  }

  /** IsdkSphereCollider 的半径是相对于物体自身（会随 Scale 一起缩放）。 */
  private fun grabRadiusLocal(diameter: Float): Float = max(0.55f, MIN_GRAB_RADIUS / diameter)

  private fun quadMaterial(bmp: Bitmap): SceneMaterial =
      SceneMaterial(SceneTexture(bmp), AlphaMode.TRANSLUCENT, SceneMaterial.UNLIT_SHADER).apply {
        setSidedness(MaterialSidedness.DOUBLE_SIDED)
      }

  private fun quadEntity(uri: String, w: Float, h: Float, bitmap: () -> Bitmap): Entity {
    activity.registerMeshCreator(uri) { _: Entity ->
      SceneMesh.quad(Vector3(-w / 2f, -h / 2f, 0f), Vector3(w / 2f, h / 2f, 0f), quadMaterial(bitmap()))
    }
    return Entity.create(
        listOf(Mesh(Uri.parse(uri), MeshCollision.NoCollision), Transform(Pose(Vector3(0f, -10f, 0f))), Scale(Vector3(1f)))
    )
  }

  private fun rebuildOrbits() {
    orbitVersion++
    val uri = "mesh://orbits/$orbitVersion"
    val radii = layout.planets.map { it.orbitRadius }
    val half = layout.radius
    activity.registerMeshCreator(uri) { _: Entity ->
      SceneMesh.quad(Vector3(-half, -half, 0f), Vector3(half, half, 0f), quadMaterial(Textures.orbitLines(radii, half)))
    }
    orbits.setComponent(Mesh(Uri.parse(uri), MeshCollision.NoCollision))
  }

  // ---------------------------------------------------------------- 外部事件

  fun onGrabEvent(entity: Entity, grabbed: Boolean) {
    val id = entity.id
    val n = (grabCounts[id] ?: 0) + if (grabbed) 1 else -1
    if (n <= 0) grabCounts.remove(id) else grabCounts[id] = n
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

    val head = activity.scene.getViewerPose()
    val headReady = head.t.y > 0.3f || elapsed > 3f
    if (!headReady) return

    updateFollow(head, dt)

    if (reminder.tick(dt)) applyReminderState()
    val frozen = reminder.state != BreakReminder.State.PLAYING

    updateBodies(dt, frozen)
    logGrabDebug(dt)
    updateLabels(head, dt)
    updateMessage(head, dt)
  }

  /**
   * 跟随：太阳系始终在孩子正前方、腰部高度。
   * 走动或转身超过一定距离/角度时才慢慢跟过来（小幅移动不跟，方便伸手去抓）；
   * 手里抓着星球时不跟随。
   */
  private fun updateFollow(head: Pose, dt: Float) {
    val fwd = RoomPlacement.flatForward(head)
    val waistY = max(0.45f, head.t.y * WAIST_RATIO)
    val desired = Vector3(head.t.x + fwd.x * FOLLOW_DISTANCE, waistY, head.t.z + fwd.z * FOLLOW_DISTANCE)
    if (!placed) {
      center = desired
      placed = true
      showMessage(Msg.HINT, 20f)
      return
    }
    if (bodies.any { it.held }) return
    val offset = Vector3(desired.x - center.x, 0f, desired.z - center.z)
    val toCenter = Vector3(center.x - head.t.x, 0f, center.z - head.t.z)
    val angle = if (toCenter.length() < 1e-3f) 0f else toCenter.angleBetweenDegrees(fwd)
    if (!following && (offset.length() > FOLLOW_START_DIST || angle > FOLLOW_START_ANGLE || abs(desired.y - center.y) > 0.2f)) {
      following = true
    }
    if (following) {
      center = center.lerp(desired, 1f - exp(-FOLLOW_SPEED * dt))
      if (center.distanceTo(desired) < 0.03f) following = false
    }
  }

  private var debugTimer = 0f

  /** 每 5 秒把抓取相关状态写进日志，方便排查（adb logcat -s LivingRoomSolar）。 */
  private fun logGrabDebug(dt: Float) {
    debugTimer += dt
    if (debugTimer < 5f) return
    debugTimer = 0f
    val e = bodies.getOrNull(3)?.entity ?: return // 地球
    val isdk = if (e.hasComponent<IsdkGrabbable>()) e.getComponent<IsdkGrabbable>().grabState.name else "none"
    val col = if (e.hasComponent<IsdkSphereCollider>()) e.getComponent<IsdkSphereCollider>().radius else -1f
    val pos = e.getComponent<Transform>().transform.t
    Log.i(TAG, "debug earth isdkGrabbable=$isdk collider=$col scale=${bodies[3].diameter} pos=$pos center=$center counts=$grabCounts")
  }

  private fun isHeld(b: Body): Boolean {
    if ((grabCounts[b.entity.id] ?: 0) > 0) return true
    if (b.entity.hasComponent<Grabbable>() && b.entity.getComponent<Grabbable>().isGrabbed) return true
    if (b.entity.hasComponent<IsdkGrabbable>()) {
      return b.entity.getComponent<IsdkGrabbable>().grabState == IsdkGrabState.Grabbed
    }
    return false
  }

  private fun orbitTarget(b: Body): Vector3 {
    if (b.body.isSun) return center
    val r = b.layout.orbitRadius
    // 从上往下看是逆时针公转（和真实太阳系一样）
    return Vector3(center.x + cos(b.angle) * r, center.y, center.z - sin(b.angle) * r)
  }

  private fun updateBodies(dt: Float, frozen: Boolean) {
    for (b in bodies) {
      val heldNow = !hidden && isHeld(b)
      if (!frozen) {
        if (b.layout.orbitSeconds > 0f) b.angle += dt * 2f * PI.toFloat() / b.layout.orbitSeconds
        b.spinDeg = (b.spinDeg + dt * 360f / b.layout.spinSeconds) % 360f
      }

      if (heldNow) {
        if (!b.held) onGrabStart(b)
        b.pos = b.entity.getComponent<Transform>().transform.t
        b.diameter = approach(b.diameter, b.layout.inspectDiameter, dt, 8f)
      } else {
        if (b.held) {
          b.returnT = 0f
          b.returnFrom = b.pos
          b.cardTimer = CARD_LINGER
        }
        val target = orbitTarget(b)
        b.pos =
            if (b.returnT >= 0f) {
              b.returnT += dt / RETURN_SECONDS
              val t = smooth(b.returnT.coerceAtMost(1f))
              val arc = sin(PI.toFloat() * t) * 0.15f
              val p = b.returnFrom.lerp(target, t) + UP * arc
              if (b.returnT >= 1f) b.returnT = -1f
              p
            } else {
              target
            }
        b.diameter = approach(b.diameter, b.layout.diameter, dt, 6f)
        val rot = b.tilt * Quaternion(0f, b.spinDeg, 0f)
        b.entity.setComponent(Transform(Pose(b.pos, rot)))
        if (b.cardTimer > 0f) b.cardTimer -= dt
      }
      b.held = heldNow
      b.entity.setComponent(Scale(Vector3(b.diameter)))

      b.ring?.let { ring ->
        val rot = (if (heldNow) b.entity.getComponent<Transform>().transform.q else b.tilt) * Quaternion(-90f, 0f, 0f)
        ring.setComponent(Transform(Pose(b.pos, rot)))
        ring.setComponent(Scale(Vector3(b.diameter)))
      }
    }
  }

  private fun onGrabStart(b: Body) {
    b.returnT = -1f
    b.lastGrabTime = System.nanoTime()
    everGrabbed = true
    if (currentMsg == Msg.HINT) hideMessage()
    Log.i(TAG, "Grabbed ${b.body.id}")
  }

  private fun updateLabels(head: Pose, dt: Float) {
    // 只显示最近一次被抓起的星球的卡片
    val cardBody =
        bodies
            .filter { !hidden && (it.held || it.cardTimer > 0f) }
            .maxByOrNull { it.lastGrabTime }
    for (b in bodies) {
      val showTag = !hidden && b !== cardBody
      setVisible(b.tag, showTag)
      if (showTag) {
        val p = b.pos + UP * (b.diameter / 2f + 0.045f)
        b.tag.setComponent(Transform(Pose(p, facing(p, head))))
      }
      val showCard = b === cardBody
      setVisible(b.card, showCard)
      if (showCard) {
        val p = b.pos + UP * (b.diameter / 2f + CARD_H / 2f + 0.05f)
        b.card.setComponent(Transform(Pose(p, facing(p, head))))
      }
    }

    setVisible(note, !hidden && cardBody !== sun)
    if (!hidden) {
      val p = sun.pos + UP * (sun.diameter / 2f + 0.11f)
      note.setComponent(Transform(Pose(p, facing(p, head))))
    }

    setVisible(orbits, !hidden)
    orbits.setComponent(Transform(Pose(Vector3(center.x, center.y - 0.002f, center.z), Quaternion(-90f, 0f, 0f))))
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
        setHidden(true)
      }
      BreakReminder.State.PLAYING -> {
        if (currentMsg == Msg.BREAK || currentMsg == Msg.SESSION_OVER) hideMessage()
        setHidden(false)
      }
    }
  }

  private fun setHidden(h: Boolean) {
    if (hidden == h) return
    hidden = h
    for (b in bodies) {
      setVisible(b.entity, !h)
      b.ring?.let { setVisible(it, !h) }
      b.entity.setComponent(Grabbable(!h, GrabbableType.PIVOT_Y))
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
}
