// 文件位置：dino/src/main/java/io/github/xperia888/livingroom/dino/Dinosaur.kt
// 作用：客厅里的一只恐龙（真实大小或"房间大小"）。
//   - 从出场点（沙发后面 / 墙外面）走出来，走到孩子面前合适的距离停下，转向孩子吼一声；
//   - 然后在附近慢慢走动、转身给孩子看侧面，偶尔喘气、哼哼；
//   - 孩子用手摸它时，它会转过来叫一声（有冷却时间，不会一直叫）；
//   - 换恐龙时，它会转身跑回出场的地方离开。
// 动画来自模型自带的 Idle / Walk / Run / Attack 动作。模型朝 +Z 方向。

package io.github.xperia888.livingroom.dino

import android.net.Uri
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Pose
import com.meta.spatial.core.Quaternion
import com.meta.spatial.core.Vector3
import com.meta.spatial.toolkit.Animated
import com.meta.spatial.toolkit.Mesh
import com.meta.spatial.toolkit.MeshCollision
import com.meta.spatial.toolkit.PlaybackState
import android.util.Log
import com.meta.spatial.toolkit.PlaybackType
import com.meta.spatial.toolkit.Scale
import com.meta.spatial.toolkit.Transform
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class Dinosaur(
    val species: DinoSpecies,
    /** 缩放比例（真实大小 = species.realScale） */
    val scale: Float,
    private val room: DinoRoom,
    private val sounds: DinoSounds,
    entrance: Entrance,
    /** 孩子的位置（出场时），用来决定站在哪里 */
    user: Vector3,
    /** 远古世界（生态模式）的活动范围；null = 客厅模式 */
    private val area: WildArea? = null,
    /** 生态模式里的其他生物（用来互相避让、躲避掠食者） */
    private val others: () -> List<Dinosaur> = { emptyList() },
    /** true = 直接出现在出生点自由活动（生态模式开场的那一群）；false = 先走到孩子面前吼一声，之后再自由活动 */
    spawnWild: Boolean = false,
) {
  /** 远古世界里的活动范围：以 center 为圆心的圆环，另有一个湖（不进湖里） */
  class WildArea(
      var center: Vector3,
      val rMin: Float,
      val rMax: Float,
      var lake: Vector3?,
      val lakeR: Float,
      /** 到水边的距离（x,z 世界坐标）：<0 = 在水里；null = 只有那个圆湖 */
      val water: ((Float, Float) -> Float)? = null,
      /** 河道中心线（世界坐标） */
      var river: List<Vector3> = emptyList(),
      /** (x, z, 半径)：周围有没有石头、树干（世界坐标）；null = 没有障碍物地图 */
      val blocked: ((Float, Float, Float) -> Boolean)? = null,
  ) {
    /** 整个世界平移（"走一走"） */
    fun shift(d: Vector3) {
      center = center + d
      lake = lake?.let { it + d }
      river = river.map { it + d }
    }

    fun rotateAbout(pivot: Vector3, ang: Float) {
      center = DinoWorld.rotY(center, pivot, ang)
      lake = lake?.let { DinoWorld.rotY(it, pivot, ang) }
      river = river.map { DinoWorld.rotY(it, pivot, ang) }
    }
  }

  enum class State {
    ENTER,
    ARRIVE_ROAR,
    IDLE,
    /** 小恐龙：孩子走得太近，赶紧跑开几步 */
    FLEE,
    /** 大恐龙：出场后朝孩子冲过来 */
    CHARGE,
    /** 恐龙宝宝：被摸头，开心地蹦两下 */
    HAPPY,
    WANDER,
    REACT,
    /** 孩子对它招手：走到孩子面前 */
    COME,
    /** 两只大恐龙碰上了：面对面轮流吼叫、扑一下，几秒后输的那只走开 */
    FIGHT,
    LEAVE,
    GONE,
  }

  companion object {
    /** 如果在头显里发现恐龙倒着走（尾巴在前），把这里改成 true */
    const val MODEL_FACES_BACKWARD = false
    private val UP = Vector3(0f, 1f, 0f)
  }

  var state = State.ENTER
    private set
  val entity: Entity
  /** 恐龙原点（臀部正下方的地面）位置 */
  var pos: Vector3
    private set
  /** 朝向（弧度，0 = 世界 +Z 方向） */
  var yaw: Float
    private set

  /** 调试：用不带骨骼动画的静态模型（见 DinoDebug.kt） */
  private val useStatic = DinoDebug.staticDinos
  private var exitPoint = entrance.start
  private val wallInward: Vector3? = entrance.inward
  private val path = ArrayDeque<Vector3>()
  private var stateTimer = 0f
  private var idleTimer = 4f
  private var murmurTimer = 6f
  private var reactCooldown = 0f
  /** 孩子绕着恐龙走动参观时，恐龙站着不动：记录孩子上次站定的位置和站定了多久 */
  private var userAnchor: Vector3? = null
  private var userStill = 0f
  private var fleeCooldown = 0f
  /** 大恐龙出场后要冲向孩子；冲到哪里停下 */
  private var chargeSpot: Vector3? = null
  /** 加快播放的动画进度（秒） */
  private var fastAnimT = 0f
  private var happyT = 0f
  private var followCheck = 0f
  private var stepTimer = 0f
  private var faceTarget: Vector3? = null
  private var curAnim = -1
  private var homeSpot: Vector3
  // ---- 互相避让 / 打架 ----
  private var fightFoe: Dinosaur? = null
  private var fightT = 0f
  /** 0 = 我先吼，1 = 对方先吼 */
  private var fightRole = 0
  private var fightWin = false
  private var fightPhase = -1
  /** 打完一架之后过一阵才会再打 */
  private var fightCooldown = 20f + Random.nextFloat() * 30f
  /** 和别的恐龙碰面时"掷骰子"决定打不打，掷过之后隔一段时间再掷 */
  private var encounterCooldown = 0f

  // ---- 尺寸（米）----
  val length: Float get() = species.modelLength * scale
  val top: Float get() = species.modelTop * scale
  val hip: Float get() = species.modelHip * scale
  val halfWidth: Float get() = species.modelWidth * scale / 2f
  val front: Float get() = species.modelFront * scale
  val back: Float get() = species.modelBack * scale
  /** 和真实大小相比的比例（1 = 真实大小） */
  val ratio: Float get() = scale / species.realScale

  /** 动画时长（秒）：从模型文件里读出来的 */
  private val walkCycle: Float
  private val roarClip: Float

  /** 生态模式：自由活动（走动、吃东西、躲掠食者、互相让路） */
  var wild = false
    private set
  // ---- 翼龙飞行 ----
  private var flyAngle = Random.nextFloat() * 2f * PI.toFloat()
  private var flyRadius = 0f
  private var flyRadiusTarget = 0f
  private var flyHeight = 0f
  private var flyHeightTarget = 0f
  private val flyDir = if (Random.nextBoolean()) 1f else -1f
  private var flyT = 0f
  private var flyRot = Quaternion()
  private var swoopTimer = 15f + Random.nextFloat() * 20f
  private var callTimer = 8f + Random.nextFloat() * 10f
  private var eatTimer = 0f
  // ---- 游泳（沧龙、皮氏吐龙）----
  /** 在河里来回游（否则在湖里绕圈） */
  private var inRiver = false
  /** 河道上走过的距离（米）和方向 */
  private var riverS = 0f
  private var riverDir = 1f
  private var riverOffset = 0f
  private var riverPts: List<Vector3>? = null
  /** 身体中心在水面下多深（米，正数 = 在水下） */
  private var swimDepth = 0f
  private var swimDepthTarget = 0f
  private var diveTimer = 10f + Random.nextFloat() * 15f
  private var surfaceT = 0f

  init {
    walkCycle = species.walkClip
    roarClip = species.roarClip

    pos = Vector3(entrance.start.x, room.floorY, entrance.start.z)
    val dir = entrance.reveal - entrance.start
    yaw = atan2(dir.x, dir.z)
    entity =
        Entity.create(
            listOf(
                Mesh(Uri.parse("apk:///" + (if (useStatic) species.staticModel else species.model)), MeshCollision.NoCollision),
                Transform(Pose(pos, rotation())),
                Scale(Vector3(scale)),
            )
        )
    // 站的位置：恐龙鼻子离孩子约 1.8 米（小恐龙 1.2 米），身体在孩子前面
    val u = Vector3(user.x, room.floorY, user.z)
    val toUser = room.flat(u - entrance.reveal)
    val wantNose = if (length < 3f) 1.2f else 1.8f
    var spot: Vector3
    val inward = entrance.inward
    if (inward != null) {
      // 站在孩子正前方：鼻子至少伸进墙里 1.1 米（房间小时离孩子近一点，但在展台外面，不少于 1.0 米）
      val nose = min(wantNose, entrance.wallDepth - 1.1f).coerceAtLeast(1.0f)
      spot = u - inward * (nose + front)
    } else {
      spot = u - toUser * (wantNose + front)
    }
    // 别站进家具里：往回退直到空地（最多退 3 米）
    var tries = 0
    // 大恐龙身体在墙外面也没关系（墙会挡住），只避开家具
    while (!room.isFree(spot.x, spot.z, halfWidth * 0.6f, checkRoom = false) && tries < 12) {
      spot = spot - toUser * 0.25f
      tries++
    }
    homeSpot = spot
    // 先走到"露面点"（比如绕出沙发侧面），再走到站的位置；
    // 如果站的位置比露面点离孩子还远（大恐龙只把头伸进墙里），就直接走到站的位置
    val reveal = Vector3(entrance.reveal.x, room.floorY, entrance.reveal.z)
    val big = length >= 6f && !species.baby && inward != null
    if (big) {
      // 大恐龙：先走到稍远的地方（鼻子离孩子约 3 米），再猛地冲过来，鼻子停在离孩子 1.3 米处吼叫
      val noseStart = max(2.6f, min(4f, entrance.wallDepth - 0.3f))
      path.add(u - inward!! * (noseStart + front))
      chargeSpot = u - inward * (1.3f + front)
    } else {
      if ((reveal - u).length() > (homeSpot - u).length() + 0.3f) path.add(reveal)
      path.add(homeSpot)
    }
    faceTarget = u
    play(species.animWalk)
    if (species.flyer) {
      path.clear()
      chargeSpot = null
      state = State.WANDER
      flyRadius = if (area != null) 10f + Random.nextFloat() * 12f else 1.7f
      flyRadiusTarget = flyRadius
      flyHeight = if (area != null) 6f + Random.nextFloat() * 8f else 0f
      flyHeightTarget = flyHeight
    } else if (species.swimmer) {
      path.clear()
      chargeSpot = null
      state = State.WANDER
      flyRadius = if (area != null) 0f else 1.5f
      flyHeight = if (area != null) 0f else 1.1f
      wild = area != null
    } else if (spawnWild && area != null) {
      path.clear()
      chargeSpot = null
      wild = true
      state = State.IDLE
      idleTimer = 1f + Random.nextFloat() * 6f
      murmurTimer = 4f + Random.nextFloat() * 15f
      play(species.animIdle)
    }
  }

  /** 模型的 +Z（头的方向）对准 forward() */
  private fun rotation(): Quaternion {
    val f = forward()
    return Quaternion.lookRotationAroundY(if (MODEL_FACES_BACKWARD) -f else f)
  }

  private fun forward(): Vector3 = Vector3(sin(yaw), 0f, cos(yaw))

  /** 嘴巴附近的位置（用来放叫声） */
  fun headPos(): Vector3 = if (species.airOrWater) pos + forward() * (front * 0.8f) else pos + forward() * (front * 0.85f) + UP * (top * 0.85f)

  private fun play(track: Int, type: PlaybackType = PlaybackType.LOOP) {
    if (useStatic || track == curAnim) return
    curAnim = track
    fastAnimT = 0f
    entity.setComponent(Animated(System.currentTimeMillis(), 0f, PlaybackState.PLAYING, type, track))
  }

  /** 以 rate 倍速播放（冲锋、逃跑时腿要倒腾得快，脚才不会在地上滑） */
  private fun playFast(track: Int, rate: Float, dt: Float) {
    if (useStatic) return
    if (track != curAnim) {
      curAnim = track
      fastAnimT = 0f
    }
    fastAnimT += dt * rate
    val start = System.currentTimeMillis() - (fastAnimT * 1000f).toLong()
    entity.setComponent(Animated(start, 0f, PlaybackState.PLAYING, PlaybackType.LOOP, track))
  }

  /** 恐龙宝宝被摸头 */
  fun onPetted(user: Vector3): Boolean {
    if (!species.baby || reactCooldown > 0f || state == State.LEAVE || state == State.GONE || state == State.ENTER) return false
    reactCooldown = 2.5f
    faceTarget = Vector3(user.x, room.floorY, user.z)
    state = State.HAPPY
    stateTimer = 1.6f
    happyT = 0f
    path.clear()
    play(species.animRoar)
    species.roars.randomOrNull()?.let { sounds.play(it, headPos(), 0.9f, "mouth-" + species.id) }
    return true
  }

  // ------------------------------------------------------------------ 外部调用

  /** 孩子摸到它了 */
  fun onTouched(user: Vector3) {
    if (reactCooldown > 0f || state == State.LEAVE || state == State.GONE || state == State.ENTER) return
    reactCooldown = 7f
    if (species.flyer) {
      roar()
      return
    }
    if (species.swimmer) {
      // 浮出水面，张嘴叫一声
      surfaceT = max(2.2f, roarClip * 1.5f)
      roar()
      return
    }
    faceTarget = Vector3(user.x, room.floorY, user.z)
    state = State.REACT
    stateTimer = max(1.8f, roarClip * 2f)
    play(species.animRoar)
    roar()
  }

  /**
   * 孩子对着它招手：陆地上的走到孩子面前（鼻子离孩子约 1.6 米），翼龙俯冲下来，水里的浮出水面叫一声。
   * 返回 true = 它响应了。
   */
  fun beckon(user: Vector3): Boolean {
    if (state == State.LEAVE || state == State.GONE || state == State.ENTER || state == State.CHARGE || state == State.COME) return false
    if (species.flyer) {
      if (area != null) swoopTimer = 0f
      roar()
      return true
    }
    if (species.swimmer) {
      surfaceT = max(2.2f, roarClip * 1.5f)
      roar()
      return true
    }
    val uf = Vector3(user.x, room.floorY, user.z)
    val toMe = room.flat(pos - uf)
    val nose = if (species.baby) 0.8f else if (length < 3f) 1.0f else 1.6f
    var spot = uf + toMe * (nose + front)
    if (Vector3(spot.x - pos.x, 0f, spot.z - pos.z).length() < 0.5f) {
      // 已经在面前了：转过来看着孩子哼一声
      faceTarget = uf
      species.murmurs.randomOrNull()?.let { sounds.play(it, headPos(), 1f, "mouth-" + species.id + "-" + entity.id) }
      return true
    }
    val a = area
    if (a != null) {
      if (wet(a, spot, halfWidth + 0.3f) || !dryPath(a, pos, spot)) return false
    } else {
      var tries = 0
      while (!room.isFree(spot.x, spot.z, halfWidth * 0.6f, checkRoom = false) && tries < 12) {
        spot = spot + toMe * 0.25f
        tries++
      }
    }
    wild = false
    path.clear()
    path.add(spot)
    faceTarget = uf
    state = State.COME
    stateTimer = 25f
    eatTimer = 0f
    play(species.animWalk)
    species.murmurs.randomOrNull()?.let { sounds.play(it, headPos(), 1f, "mouth-" + species.id + "-" + entity.id) }
    return true
  }

  /** 整个远古世界平移 d（"走一走"）：恐龙和它要去的地方一起挪 */
  fun shift(d: Vector3) {
    pos = pos + d
    exitPoint = exitPoint + d
    homeSpot = homeSpot + d
    faceTarget = faceTarget?.let { it + d }
    chargeSpot = chargeSpot?.let { it + d }
    val ps = path.map { it + d }
    path.clear()
    path.addAll(ps)
    riverPts = null
    userAnchor = null
    if (state != State.GONE) entity.setComponent(Transform(Pose(pos, entity.getComponent<Transform>().transform.q)))
  }

  /** 整个世界绕 pivot 转 ang 弧度（"走一走"让湖转到孩子面前时） */
  fun rotateAbout(pivot: Vector3, ang: Float) {
    val r = { p: Vector3 -> DinoWorld.rotY(p, pivot, ang) }
    pos = r(pos)
    exitPoint = r(exitPoint)
    homeSpot = r(homeSpot)
    faceTarget = faceTarget?.let(r)
    chargeSpot = chargeSpot?.let(r)
    val ps = path.map(r)
    path.clear()
    path.addAll(ps)
    yaw += ang
    flyAngle += ang
    riverPts = null
    userAnchor = null
    if (state != State.GONE) entity.setComponent(Transform(Pose(pos, rotation())))
  }

  /** 让它离开（换恐龙或关闭时） */
  fun leave() {
    if (state == State.LEAVE || state == State.GONE) return
    state = State.LEAVE
    stateTimer = 0f
    path.clear()
    if (species.airOrWater) return
    path.add(Vector3(exitPoint.x, room.floorY, exitPoint.z))
    faceTarget = null
    play(species.animRun)
  }

  fun destroy() {
    state = State.GONE
    entity.destroy()
  }

  /** 手到恐龙身体表面的大概距离（米）；<0 表示手在身体里 */
  fun distanceToBody(p: Vector3): Float {
    if (species.flyer) return (p - pos).length() - halfWidth * 0.45f
    if (species.swimmer) {
      // 身体是一根从尾巴到鼻子的"胶囊"
      val f = forward()
      val a = pos - f * (back * 0.8f)
      val ab = f * (front * 0.9f + back * 0.8f)
      val t = ((p - a).dot(ab) / max(1e-4f, ab.dot(ab))).coerceIn(0f, 1f)
      return (p - (a + ab * t)).length() - top * 0.8f
    }
    if (p.y > room.floorY + top + 0.1f) return 99f
    val f = forward()
    val a = pos - f * (back * 0.75f)
    val b = pos + f * (front * 0.9f)
    val ab = b - a
    val ap = Vector3(p.x - a.x, 0f, p.z - a.z)
    val abFlat = Vector3(ab.x, 0f, ab.z)
    val t = (ap.dot(abFlat) / max(1e-4f, abFlat.dot(abFlat))).coerceIn(0f, 1f)
    val closest = Vector3(a.x + abFlat.x * t, 0f, a.z + abFlat.z * t)
    val d = sqrt((p.x - closest.x) * (p.x - closest.x) + (p.z - closest.z) * (p.z - closest.z))
    // 尾巴尖和鼻子尖比较细
    val taper = if (t < 0.3f) 0.4f + t * 2f else 1f
    return d - halfWidth * 0.8f * taper
  }

  // ------------------------------------------------------------------ 每帧

  fun tick(dt: Float, user: Vector3, frozen: Boolean) {
    if (state == State.GONE) return
    reactCooldown = max(0f, reactCooldown - dt)
    fleeCooldown = max(0f, fleeCooldown - dt)
    fightCooldown = max(0f, fightCooldown - dt)
    encounterCooldown = max(0f, encounterCooldown - dt)
    if (species.flyer) {
      tickFlyer(dt, user, frozen)
      return
    }
    if (species.swimmer) {
      tickSwimmer(dt, user, frozen)
      return
    }
    // 地面高度可能在房间对齐后变化：每帧都贴着地面（棘龙走进浅水时跟着湖底往下沉，腿在水下）
    pos = Vector3(pos.x, room.floorY - wadeSink(), pos.z)
    val uf = Vector3(user.x, room.floorY, user.z)
    val anchor = userAnchor
    if (anchor == null || (uf - anchor).length() > 0.3f) {
      userAnchor = uf
      userStill = 0f
    } else {
      userStill += dt
    }
    stateTimer -= dt
    if (frozen && state != State.LEAVE) {
      play(species.animIdle)
      return
    }
    if (state != State.FIGHT && state != State.LEAVE && maybeFight()) {
      entity.setComponent(Transform(Pose(pos, rotation())))
      return
    }
    if (wild && state != State.LEAVE && state != State.REACT && state != State.HAPPY && state != State.FIGHT) {
      tickWild(dt, uf)
      separate(dt)
      entity.setComponent(Transform(Pose(pos, rotation())))
      return
    }

    when (state) {
      State.ENTER -> {
        if (walkPath(dt, species.walkSpeed * ratio.coerceAtLeast(0.35f)) && chargeSpot != null) {
          // 冲！朝孩子现在的位置冲过来
          val dir = room.flat(pos - uf)
          val target = uf + dir * (1.3f + front)
          chargeSpot = target
          path.clear()
          path.add(target)
          state = State.CHARGE
          stateTimer = 6f
          faceTarget = uf
          roar()
        } else if (state == State.ENTER && path.isEmpty()) {
          state = State.ARRIVE_ROAR
          stateTimer = max(2.2f, roarClip * 2f)
          faceTarget = Vector3(user.x, room.floorY, user.z)
          play(species.animRoar)
          roar()
        }
      }
      State.COME -> {
        if (walkPath(dt, species.walkSpeed * 1.3f * ratio.coerceAtLeast(0.35f)) || stateTimer < 0f) {
          path.clear()
          homeSpot = pos
          // 走到了：看着孩子叫一声（远古世界里叫完之后继续自由活动）
          state = State.REACT
          faceTarget = uf
          stateTimer = max(2.2f, roarClip * 1.6f)
          play(species.animRoar)
          roar()
          userStill = 0f
        }
      }
      State.ARRIVE_ROAR,
      State.REACT -> {
        turnTowards(faceTarget, dt)
        if (stateTimer <= 0f) {
          state = State.IDLE
          idleTimer = 5f + Random.nextFloat() * 4f
          play(species.animIdle)
          // 远古世界里：吼完之后就加入大家自由活动（宝宝继续跟着孩子）
          if (area != null && !species.baby) wild = true
        }
      }
      State.IDLE -> {
        if (species.baby && followUser(uf, dt)) {
          entity.setComponent(Transform(Pose(pos, rotation())))
          return
        }
        if (maybeFlee(uf)) {
          entity.setComponent(Transform(Pose(pos, rotation())))
          return
        }
        play(species.animIdle)
        turnTowards(faceTarget, dt)
        idleTimer -= dt
        murmurTimer -= dt
        if (murmurTimer <= 0f) {
          murmurTimer = 9f + Random.nextFloat() * 8f
          species.murmurs.randomOrNull()?.let { sounds.play(it, headPos(), 1f, "mouth-" + species.id) }
        }
        // 孩子在走动（绕着看）或者站得离恐龙很近时，恐龙站着不动，方便从各个角度看；
        // 孩子站定 8 秒以上、离恐龙有一段距离，它才会走两步
        if (idleTimer <= 0f) {
          if (!species.baby && userStill > 8f && distanceToBody(uf) > 1.5f) startWander(user) else idleTimer = 2f
        }
      }
      State.CHARGE -> {
        if (walkPath(dt, species.walkSpeed * 2.2f * ratio.coerceAtLeast(0.35f)) || stateTimer < 0f) {
          chargeSpot = null
          homeSpot = pos
          state = State.ARRIVE_ROAR
          stateTimer = max(2.4f, roarClip * 2f)
          faceTarget = uf
          play(species.animRoar)
          species.roars.randomOrNull()?.let { sounds.play(it.copy(volume = min(1f, it.volume * 1.3f)), headPos(), 1f, "mouth-" + species.id) }
        }
      }
      State.HAPPY -> {
        // 开心地原地蹦两下
        happyT += dt
        turnTowards(faceTarget, dt)
        val hop = abs(sin(happyT * 2f * PI.toFloat() * 1.5f)) * 0.05f * (top / 0.6f).coerceIn(0.5f, 1.5f)
        if (stateTimer <= 0f) {
          state = State.IDLE
          idleTimer = 3f
          play(species.animIdle)
        } else {
          entity.setComponent(Transform(Pose(pos + UP * hop, rotation())))
          return
        }
      }
      State.FLEE -> {
        if (walkPath(dt, species.walkSpeed * 1.8f * ratio.coerceAtLeast(0.35f), allowBackTurn = true) || stateTimer < 0f) {
          // 跑到安全的地方，转回来看着孩子
          path.clear()
          state = State.IDLE
          idleTimer = 4f
          faceTarget = uf
          fleeCooldown = 1.0f
          play(species.animIdle)
        }
      }
      State.WANDER -> {
        if (maybeFlee(uf)) {
          entity.setComponent(Transform(Pose(pos, rotation())))
          return
        }
        if (blockedByOther()) {
          // 前面贴着别的恐龙：停下，不硬挤过去
          path.clear()
          state = State.IDLE
          idleTimer = 2f + Random.nextFloat() * 2f
          play(species.animIdle)
          entity.setComponent(Transform(Pose(pos, rotation())))
          return
        }
        if (walkPath(dt, species.walkSpeed * ratio.coerceAtLeast(0.35f))) {
          state = State.IDLE
          idleTimer = 6f + Random.nextFloat() * 6f
          // 一半的时候侧身给孩子看（看得到整个身体），一半转向孩子
          faceTarget =
              if (Random.nextBoolean()) Vector3(user.x, room.floorY, user.z)
              else {
                val toUser = room.flat(user - pos)
                val side = Vector3(-toUser.z, 0f, toUser.x) * (if (Random.nextBoolean()) 1f else -1f)
                pos + side * 3f
              }
        }
      }
      State.LEAVE -> {
        if (walkPath(dt, species.walkSpeed * 2.2f * ratio.coerceAtLeast(0.35f), allowBackTurn = true) || stateTimer < -8f) {
          destroy()
          return
        }
      }
      State.FIGHT -> tickFight(dt)
      State.GONE -> return
    }
    if (state != State.LEAVE) separate(dt)
    entity.setComponent(Transform(Pose(pos, rotation())))
  }

  // ------------------------------------------------------------------ 互相避让、打架

  /** 地上走的、还在场上的其他恐龙 */
  private fun groundOthers(): List<Dinosaur> =
      others().filter { it !== this && it.state != State.GONE && !it.species.airOrWater }

  /** 身体（俯视）近似成一根从尾巴到鼻子的线段 */
  private fun axisPoint(t: Float): Vector3 {
    val f = forward()
    val a = pos - f * (back * 0.9f)
    val b = pos + f * (front * 0.95f)
    return a + (b - a) * t
  }

  /** 两只恐龙身体之间的空隙（米，<0 = 已经重叠）和把我推开的方向 */
  private fun gapTo(o: Dinosaur): Pair<Float, Vector3> {
    var best = Float.MAX_VALUE
    var dir = Vector3(1f, 0f, 0f)
    for (i in 0..6) {
      val p = axisPoint(i / 6f)
      for (j in 0..6) {
        val q = o.axisPoint(j / 6f)
        val dx = p.x - q.x
        val dz = p.z - q.z
        val d = sqrt(dx * dx + dz * dz)
        if (d < best) {
          best = d
          dir = if (d > 1e-4f) Vector3(dx / d, 0f, dz / d) else Vector3(cos(yaw), 0f, -sin(yaw))
        }
      }
    }
    return Pair(best - halfWidth - o.halfWidth, dir)
  }

  /** 快碰到时提前的反应距离（米） */
  private fun lookAhead(o: Dinosaur): Float = 1.5f + 0.3f * max(length, o.length).coerceAtMost(12f)

  /** 身体之间至少留这么宽（米） */
  private val keepGap = 0.35f

  /** 已经挨在一起了：两边各往外让，保证身体绝不穿插 */
  private fun separate(dt: Float) {
    if (state == State.GONE) return
    var push = Vector3(0f)
    var hard = 0f
    for (o in groundOthers()) {
      val (gap, dir) = gapTo(o)
      if (gap < keepGap) push = push + dir * (keepGap - gap)
      if (gap < 0f) hard = max(hard, -gap)
    }
    val l = push.length()
    if (l < 1e-4f) return
    // 已经重叠：这一帧就各退一半，马上分开；只是太近：每秒慢慢让开
    val soft = 1.2f * ratio.coerceIn(0.4f, 1f) * dt
    val step = if (hard > 0f) max(hard * 0.5f + 0.02f, min(l * 0.5f, soft)) else min(l * 0.5f, soft)
    val np = pos + push * (step / l)
    pos = Vector3(np.x, pos.y, np.z)
  }

  /** 走路时提前绕开前面的恐龙：返回一个侧向的偏移（加到行走方向上）和是否该放慢 */
  private fun avoidance(): Pair<Vector3, Float> {
    val f = forward()
    var side = Vector3(0f)
    var slow = 1f
    for (o in groundOthers()) {
      val look = lookAhead(o)
      val (gap, _) = gapTo(o)
      if (gap > look) continue
      val to = Vector3(o.pos.x - pos.x, 0f, o.pos.z - pos.z)
      val d = to.length()
      if (d < 1e-3f) continue
      val ahead = f.dot(to * (1f / d))
      if (ahead < 0.1f) continue
      val w = (1f - gap.coerceAtLeast(0f) / look) * ahead
      // 往远离对方的那一侧拐
      val right = Vector3(f.z, 0f, -f.x)
      val sgn = if (right.dot(to) > 0f) -1f else 1f
      side = side + right * (sgn * w * 1.6f)
      if (gap < 0.6f && ahead > 0.4f) slow = min(slow, 0.15f)
    }
    return Pair(side, slow)
  }

  /** 两只差不多大的恐龙碰上了，偶尔会打一架（轮流吼叫、扑一下，然后输的那只走开） */
  private fun maybeFight(): Boolean {
    if (fightCooldown > 0f || encounterCooldown > 0f) return false
    if (species.baby || species.airOrWater || length < 2.5f) return false
    if (state != State.IDLE && state != State.WANDER) return false
    for (o in groundOthers()) {
      if (o.fightCooldown > 0f || o.species.baby || o.length < 2.5f) continue
      if (o.state != State.IDLE && o.state != State.WANDER) continue
      val r = length / o.length
      if (r < 0.5f || r > 2f) continue
      val (gap, _) = gapTo(o)
      if (gap > lookAhead(o) + 0.5f) continue
      // 碰面了：掷骰子，三成机会打一架；不打的话这一阵就不再掷
      encounterCooldown = 15f + Random.nextFloat() * 10f
      o.encounterCooldown = encounterCooldown
      if (Random.nextFloat() > 0.3f) return false
      val iWin = if (abs(length - o.length) > 0.15f * max(length, o.length)) length > o.length else Random.nextBoolean()
      startFight(o, 0, iWin)
      o.startFight(this, 1, !iWin)
      Log.i("DinoMuseum", "fight: ${species.id} vs ${o.species.id}")
      return true
    }
    return false
  }

  private fun startFight(o: Dinosaur, role: Int, win: Boolean) {
    fightFoe = o
    fightRole = role
    fightWin = win
    fightT = 0f
    fightPhase = -1
    path.clear()
    eatTimer = 0f
    state = State.FIGHT
    faceTarget = o.pos
  }

  private fun tickFight(dt: Float) {
    val o = fightFoe
    if (o == null || o.state != State.FIGHT || o.fightFoe !== this) {
      endFight()
      return
    }
    fightT += dt
    val to = Vector3(o.pos.x - pos.x, 0f, o.pos.z - pos.z)
    if (to.length() > 1e-3f) turn(atan2(to.x, to.z), dt, 1.5f)
    val phaseIdx = (fightT / 1.4f).toInt()
    val myTurn = (phaseIdx + fightRole) % 2 == 0
    val (gap, _) = gapTo(o)
    val sp = ratio.coerceIn(0.3f, 1f)
    if (myTurn) {
      play(species.animRoar)
      if (phaseIdx != fightPhase) {
        fightPhase = phaseIdx
        species.roars.randomOrNull()?.let { sounds.play(it, headPos(), 1f, "mouth-" + species.id + "-" + entity.id) }
      }
      // 吼的时候往前扑一下（不碰到对方）
      if (gap > 0.7f && fightT % 1.4f < 0.6f) pos = pos + forward() * (1.4f * sp * dt)
    } else {
      play(species.animIdle)
      // 对方吼的时候往后退半步
      if (gap < 1.5f) pos = pos - forward() * (0.5f * sp * dt)
    }
    if (fightT > 5.6f) endFight()
  }

  private fun endFight() {
    val o = fightFoe
    fightFoe = null
    fightCooldown = 40f + Random.nextFloat() * 40f
    encounterCooldown = 10f
    path.clear()
    if (fightWin || o == null) {
      state = State.IDLE
      idleTimer = 3f + Random.nextFloat() * 2f
      play(species.animIdle)
      return
    }
    // 输了：转身走开
    val away = room.flat(pos - o.pos)
    val dist = if (area != null) 6f + Random.nextFloat() * 4f else 1.4f
    val a = area
    for (deg in listOf(0f, 35f, -35f, 70f, -70f)) {
      val r = Math.toRadians(deg.toDouble()).toFloat()
      val dir = Vector3(away.x * cos(r) - away.z * sin(r), 0f, away.x * sin(r) + away.z * cos(r))
      val p = Vector3(pos.x + dir.x * dist, room.floorY, pos.z + dir.z * dist)
      if (a != null) {
        if (wet(a, p, halfWidth + 0.5f) || !dryPath(a, pos, p)) continue
      } else if (!room.isFree(p.x, p.z, halfWidth * 0.6f, checkRoom = length < 6f)) continue
      path.add(p)
      if (a == null) homeSpot = p
      state = State.WANDER
      play(species.animWalk)
      return
    }
    state = State.IDLE
    idleTimer = 2f
    play(species.animIdle)
  }

  /** 恐龙宝宝：孩子走远了（超过 1.8 米）就跟过去，停在孩子身边约 0.9 米处 */
  private fun followUser(user: Vector3, dt: Float): Boolean {
    followCheck -= dt
    if (followCheck > 0f) return false
    followCheck = 0.5f
    val d = (pos - user).length()
    if (d < 1.8f) return false
    val dir = room.flat(pos - user)
    val side = Vector3(-dir.z, 0f, dir.x)
    for (k in listOf(0f, 0.6f, -0.6f, 1.2f, -1.2f)) {
      val p = user + (dir + side * k).normalize() * (0.9f + front)
      if (!room.isFree(p.x, p.z, halfWidth * 0.8f)) continue
      path.clear()
      path.add(p)
      state = State.WANDER
      play(species.animWalk)
      return true
    }
    return false
  }

  /** 小恐龙（体长 3 米以下）：孩子离它不到 1 米就转身跑开 1.5～2 米，再回头看 */
  private fun maybeFlee(user: Vector3): Boolean {
    if (length >= 3f || species.baby || fleeCooldown > 0f) return false
    if (distanceToBody(user) > 1.0f) return false
    val away = room.flat(pos - user)
    val side = Vector3(-away.z, 0f, away.x)
    for (deg in listOf(0f, 35f, -35f, 70f, -70f, 110f, -110f)) {
      val r = Math.toRadians(deg.toDouble()).toFloat()
      val dir = away * cos(r) + side * sin(r)
      val p = pos + dir * (1.5f + Random.nextFloat() * 0.5f)
      if (!room.isFree(p.x, p.z, halfWidth * 0.8f)) continue
      if ((p - user).length() < (pos - user).length() + 0.5f) continue
      path.clear()
      path.add(p)
      state = State.FLEE
      stateTimer = 3f
      faceTarget = null
      play(species.animRun)
      species.murmurs.randomOrNull()?.let { sounds.play(it.copy(pitch = it.pitch * 1.15f), headPos(), 1f, "mouth-" + species.id) }
      return true
    }
    fleeCooldown = 1.0f
    return false
  }

  private fun roar() {
    species.roars.randomOrNull()?.let { sounds.play(it, headPos(), 1f, "mouth-" + species.id) }
  }

  private fun startWander(user: Vector3) {
    // 在"家"附近随便找一个点，保证鼻子离孩子不太近、不站进家具里
    val u = Vector3(user.x, room.floorY, user.z)
    val inward = wallInward
    if (inward != null) {
      // 从墙里出来的恐龙：只沿着墙左右挪一点、前后挪一点，保证头还在房间里
      val right = Vector3(-inward.z, 0f, inward.x)
      for (i in 0 until 10) {
        val p = homeSpot + right * ((Random.nextFloat() * 2f - 1f) * 1.0f) + inward * ((Random.nextFloat() - 0.6f) * 0.5f)
        if ((p - u).length() < front + 0.6f) continue
        path.clear()
        path.add(p)
        state = State.WANDER
        play(species.animWalk)
        return
      }
      idleTimer = 4f
      return
    }
    val minDist = (if (length < 3f) 1.0f else 1.6f) + front
    for (i in 0 until 10) {
      val a = Random.nextFloat() * 2f * PI.toFloat()
      val r = 0.6f + Random.nextFloat() * min(2.0f, max(0.8f, length * 0.25f))
      val p = homeSpot + Vector3(cos(a) * r, 0f, sin(a) * r)
      if ((p - u).length() < minDist) continue
      if (!room.isFree(p.x, p.z, halfWidth * 0.6f, checkRoom = length < 6f)) continue
      path.clear()
      path.add(p)
      state = State.WANDER
      play(species.animWalk)
      return
    }
    idleTimer = 4f
  }

  // ------------------------------------------------------------------ 生态模式

  private fun tickWild(dt: Float, user: Vector3) {
    val a = area ?: return
    when (state) {
      State.FLEE -> {
        if (walkPath(dt, species.walkSpeed * 1.9f * ratio.coerceAtLeast(0.35f), allowBackTurn = true) || stateTimer < 0f) {
          path.clear()
          state = State.IDLE
          idleTimer = 3f + Random.nextFloat() * 3f
          fleeCooldown = 4f
          play(species.animIdle)
        }
      }
      State.WANDER -> {
        if (maybeFlee(user) || fleeFromPredator(a)) return
        if (blockedByOther() || solidAhead(a)) {
          // 前面有别的恐龙：停下来，过一会儿换个方向
          path.clear()
          state = State.IDLE
          idleTimer = 1.5f + Random.nextFloat() * 2f
          play(species.animIdle)
          return
        }
        if (walkPath(dt, species.walkSpeed * ratio.coerceAtLeast(0.35f))) {
          state = State.IDLE
          idleTimer = 5f + Random.nextFloat() * 9f
          // 植食恐龙一半的时候低头吃东西
          eatTimer = if (!species.carnivore && species.animEat >= 0 && Random.nextFloat() < 0.5f) 4f + Random.nextFloat() * 5f else 0f
          play(if (eatTimer > 0f) species.animEat else species.animIdle)
        }
      }
      else -> {
        // IDLE（以及其他停着的状态）
        if (state != State.IDLE) {
          state = State.IDLE
          play(species.animIdle)
        }
        if (maybeFlee(user) || fleeFromPredator(a)) return
        if (eatTimer > 0f) {
          eatTimer -= dt
          if (eatTimer <= 0f) play(species.animIdle)
        }
        murmurTimer -= dt
        if (murmurTimer <= 0f) {
          murmurTimer = 12f + Random.nextFloat() * 18f
          // 偶尔大吼一声，平时哼哼
          val call = if (Random.nextFloat() < 0.25f) species.roars.randomOrNull() else species.murmurs.randomOrNull()
          call?.let { sounds.play(it, headPos(), 1f, "mouth-" + species.id + "-" + entity.id) }
          if (call != null && call in species.roars && eatTimer <= 0f) {
            play(species.animRoar)
            eatTimer = roarClip
          }
        }
        idleTimer -= dt
        if (idleTimer <= 0f) wildWander(a, user)
      }
    }
  }

  /** 生态模式：在活动范围里找一个新地方走过去 */
  private fun wildWander(a: WildArea, user: Vector3) {
    val cur = Vector3(pos.x - a.center.x, 0f, pos.z - a.center.z)
    val curAng = atan2(cur.x, cur.z)
    for (i in 0 until 14) {
      val p: Vector3
      val lk = a.lake
      if (species.id == "spinosaurus" && lk != null) {
        // 棘龙喜欢在湖边转悠
        // 棘龙是半水生的：一半时间走进湖边浅水里（像在捉鱼），一半时间在岸上
        val ang = Random.nextFloat() * 2f * PI.toFloat()
        val r = if (Random.nextBoolean()) a.lakeR - 0.5f - Random.nextFloat() * 2.5f else a.lakeR * 1.12f + 1.5f + Random.nextFloat() * 4f
        p = Vector3(lk.x + sin(ang) * r, room.floorY, lk.z + cos(ang) * r)
      } else {
        val ang = curAng + (Random.nextFloat() * 2f - 1f) * 1.1f
        val r = a.rMin + Random.nextFloat() * (a.rMax - a.rMin)
        p = Vector3(a.center.x + sin(ang) * r, room.floorY, a.center.z + cos(ang) * r)
      }
      if (!wildSpotOk(a, p, user)) continue
      path.clear()
      path.add(p)
      state = State.WANDER
      play(species.animWalk)
      return
    }
    idleTimer = 3f
  }

  private fun wildSpotOk(a: WildArea, p: Vector3, user: Vector3): Boolean {
    if (wader) {
      // 棘龙可以下到浅水（离岸 3.5 米以内），不去深水
      val w = a.water?.invoke(p.x, p.z) ?: 1f
      if (w < -3.5f || solid(a, p, halfWidth + 0.4f) || !dryPath(a, pos, p)) return false
    } else if (wet(a, p, halfWidth + 0.8f) || solid(a, p, halfWidth + 0.4f) || !dryPath(a, pos, p)) return false
    val toUser = Vector3(p.x - user.x, 0f, p.z - user.z).length()
    if (toUser < (if (length < 3f) 2.5f else 3f + front)) return false
    for (o in others()) {
      if (o === this || o.state == State.GONE || o.species.airOrWater) continue
      if (Vector3(p.x - o.pos.x, 0f, p.z - o.pos.z).length() < (length + o.length) * 0.45f + 1f) return false
    }
    return true
  }

  /** p 点离水边不到 margin 米（或在水里） */
  private fun wet(a: WildArea, p: Vector3, margin: Float): Boolean {
    val w = a.water
    if (w != null) return w(p.x, p.z) < margin
    val lake = a.lake ?: return false
    return Vector3(p.x - lake.x, 0f, p.z - lake.z).length() < a.lakeR + margin
  }

  /** 浅水里湖底比岸低多少（米），和 tools/world/gen.mjs 的 groundH 大致一致 */
  private fun wadeSink(): Float {
    val a = area ?: return 0f
    if (!wader || !wild) return 0f
    val w = a.water?.invoke(pos.x, pos.z) ?: return 0f
    if (w >= 0.6f) return 0f
    val t = ((0.6f - w) / 3.1f).coerceIn(0f, 1f)
    return min(1.4f, 0.4f + max(0f, -w) * 0.35f) * t * t * (3f - 2f * t)
  }

  /** 会下浅水的（棘龙） */
  private val wader: Boolean get() = species.id == "spinosaurus"

  /** p 点周围 r 米内有石头、树干 */
  private fun solid(a: WildArea, p: Vector3, r: Float): Boolean = a.blocked?.invoke(p.x, p.z, r) == true

  /** 从 from 直线走到 to，一路都不下水（陆地恐龙不过河）、不穿过石头和树干 */
  private fun dryPath(a: WildArea, from: Vector3, to: Vector3): Boolean {
    val d = Vector3(to.x - from.x, 0f, to.z - from.z)
    val len = d.length()
    val n = (len / 0.5f).toInt()
    val body = halfWidth * 0.7f
    for (i in 1 until n) {
      val t = i.toFloat() / n
      val p = Vector3(from.x + d.x * t, 0f, from.z + d.z * t)
      if (i % 3 == 0 && (if (wader) (a.water?.invoke(p.x, p.z) ?: 1f) < -3.5f else wet(a, p, halfWidth * 0.5f))) return false
      // 起点附近已经挨着的东西不算（不然站在树旁边就永远走不了）
      if (len * t > halfWidth + 0.6f && solid(a, p, body)) return false
    }
    return true
  }

  /** 正前方（鼻子前面一点）有石头、树干挡着 */
  private fun solidAhead(a: WildArea): Boolean {
    val p = pos + forward() * (front * 0.9f + 0.4f)
    return solid(a, p, halfWidth * 0.5f) && !solid(a, pos, halfWidth * 0.5f)
  }

  /** 前面不远处有别的恐龙挡着 */
  private fun blockedByOther(): Boolean {
    // 平时靠 avoidance() 提前绕开；真的贴到一起、对方又正挡在前面时才停下换方向
    val f = forward()
    for (o in groundOthers()) {
      val d = Vector3(o.pos.x - pos.x, 0f, o.pos.z - pos.z)
      val dist = d.length()
      if (dist < 1e-3f) continue
      if (gapTo(o).first < 0.5f && f.dot(d * (1f / dist)) > 0.5f) return true
    }
    return false
  }

  /** 植食恐龙：大型掠食者（体长 6 米以上）走近 10 米以内就跑开 */
  private fun fleeFromPredator(a: WildArea): Boolean {
    if (species.carnivore || species.baby || fleeCooldown > 0f || length >= 20f) return false
    var threat: Dinosaur? = null
    var best = 10f
    for (o in others()) {
      if (o === this || !o.species.carnivore || o.species.airOrWater || o.length < 6f || o.state == State.GONE) continue
      val d = Vector3(o.pos.x - pos.x, 0f, o.pos.z - pos.z).length()
      if (d < best) {
        best = d
        threat = o
      }
    }
    val t = threat ?: return false
    val away = room.flat(pos - t.pos)
    for (deg in listOf(0f, 40f, -40f, 80f, -80f)) {
      val r = Math.toRadians(deg.toDouble()).toFloat()
      val dir = Vector3(away.x * cos(r) - away.z * sin(r), 0f, away.x * sin(r) + away.z * cos(r))
      var p = pos + dir * (8f + Random.nextFloat() * 4f)
      // 不跑出活动范围太远
      val fromC = Vector3(p.x - a.center.x, 0f, p.z - a.center.z)
      if (fromC.length() > a.rMax + 6f) continue
      if (wet(a, p, halfWidth + 0.5f) || !dryPath(a, pos, p)) continue
      p = Vector3(p.x, room.floorY, p.z)
      path.clear()
      path.add(p)
      state = State.FLEE
      stateTimer = 9f
      fleeCooldown = 6f
      eatTimer = 0f
      play(species.animRun)
      species.murmurs.randomOrNull()?.let { sounds.play(it.copy(pitch = it.pitch * 1.1f), headPos(), 1f, "mouth-" + species.id + "-" + entity.id) }
      return true
    }
    fleeCooldown = 2f
    return false
  }

  // ------------------------------------------------------------------ 翼龙

  /** 翼龙：绕着圈飞，转弯时身体倾斜；远古世界里飞得高、圈大，偶尔俯冲下来；客厅里在头顶上方小圈盘旋 */
  private fun tickFlyer(dt: Float, user: Vector3, frozen: Boolean) {
    val a = area
    val center = a?.center ?: Vector3(user.x, room.floorY, user.z)
    if (frozen && state != State.LEAVE) return
    flyT += dt
    stateTimer -= dt
    if (state == State.LEAVE) {
      // 飞高、飞远，然后消失
      flyHeightTarget += dt * 3f
      flyRadiusTarget += dt * 4f
      if (stateTimer < -6f) {
        destroy()
        return
      }
    } else if (a != null) {
      swoopTimer -= dt
      if (swoopTimer <= 0f) {
        // 俯冲：低低地掠过一圈，再飞回高处
        swoopTimer = 25f + Random.nextFloat() * 20f
        flyHeightTarget = 3.2f + Random.nextFloat() * 1.5f
        flyRadiusTarget = 7f + Random.nextFloat() * 5f
      } else if (swoopTimer < 18f && flyHeightTarget < 5f) {
        flyHeightTarget = 7f + Random.nextFloat() * 9f
        flyRadiusTarget = 10f + Random.nextFloat() * 14f
      }
    } else {
      // 客厅：在孩子头顶上方、天花板下面盘旋
      val ceil = room.ceilingY - room.floorY
      flyHeightTarget = (ceil - 0.45f).coerceIn(1.9f, 2.6f)
      flyRadiusTarget = 1.6f
    }
    flyHeight += (flyHeightTarget - flyHeight) * (1f - kotlin.math.exp(-0.5f * dt))
    flyRadius += (flyRadiusTarget - flyRadius) * (1f - kotlin.math.exp(-0.4f * dt))
    val speed = if (a != null) 7f * ratio.coerceAtLeast(0.4f) else 1.6f
    val angVel = flyDir * speed / max(0.5f, flyRadius)
    flyAngle += angVel * dt
    val bob = sin(flyT * 0.7f) * (if (a != null) 0.8f else 0.08f)
    pos = Vector3(center.x + sin(flyAngle) * flyRadius, room.floorY + flyHeight + bob, center.z + cos(flyAngle) * flyRadius)
    // 前进方向 = 圆的切线；转弯时朝圆心倾斜
    val tangent = Vector3(cos(flyAngle) * flyDir, 0f, -sin(flyAngle) * flyDir)
    yaw = atan2(tangent.x, tangent.z)
    val toCenter = Vector3(-sin(flyAngle), 0f, -cos(flyAngle))
    val bank = (speed * speed / max(0.5f, flyRadius) / 9.8f).coerceIn(0.15f, 0.6f)
    val up = (UP + toCenter * bank).normalize()
    val climb = (flyHeightTarget - flyHeight).coerceIn(-2f, 2f) * 0.08f
    flyRot = Quaternion.lookRotation((tangent + UP * climb).normalize(), up)
    play(species.animWalk)
    callTimer -= dt
    if (callTimer <= 0f) {
      callTimer = 14f + Random.nextFloat() * 16f
      species.murmurs.randomOrNull()?.let { sounds.play(it, headPos(), 1f, "mouth-" + species.id + "-" + entity.id) }
    }
    reactCooldown = max(0f, reactCooldown - dt)
    entity.setComponent(Transform(Pose(pos, flyRot)))
  }

  // ------------------------------------------------------------------ 游泳

  /** 远古世界里决定在哪儿游：小的（皮氏吐龙）一半在河里，大的（沧龙）在湖里 */
  private fun pickWater(a: WildArea) {
    val riv = riverInArea(a)
    riverPts = riv
    inRiver = species.lengthM < 6f && riv.size >= 2 && (a.lake == null || Random.nextBoolean())
    if (inRiver) {
      riverS = Random.nextFloat() * polyLen(riv)
      riverOffset = (Random.nextFloat() - 0.5f) * 2f
    } else {
      flyRadius = a.lakeR * (if (length > 8f) 0.42f else 0.3f + Random.nextFloat() * 0.35f)
      flyRadiusTarget = flyRadius
    }
  }

  /** 河道里离孩子 40 米以内的那一段（再远就看不清了） */
  private fun riverInArea(a: WildArea): List<Vector3> {
    val out = ArrayList<Vector3>()
    val r = a.river
    for (i in 0 until r.size - 1) {
      val n = (Vector3(r[i + 1].x - r[i].x, 0f, r[i + 1].z - r[i].z).length() / 2f).toInt().coerceAtLeast(1)
      for (k in 0 until n) {
        val t = k.toFloat() / n
        val p = Vector3(r[i].x + (r[i + 1].x - r[i].x) * t, 0f, r[i].z + (r[i + 1].z - r[i].z) * t)
        val dc = Vector3(p.x - a.center.x, 0f, p.z - a.center.z).length()
        // 进湖之前那一段（离湖心 lakeR + 4 米以内）不要：那里归沧龙
        val lake = a.lake
        val nearLake = lake != null && Vector3(p.x - lake.x, 0f, p.z - lake.z).length() < a.lakeR + 4f
        if (dc < 40f && !nearLake) out.add(p)
      }
    }
    return out
  }

  private fun polyLen(p: List<Vector3>): Float {
    var l = 0f
    for (i in 0 until p.size - 1) l += Vector3(p[i + 1].x - p[i].x, 0f, p[i + 1].z - p[i].z).length()
    return l
  }

  /** 折线上走过 s 米的位置和前进方向 */
  private fun polyAt(p: List<Vector3>, s0: Float): Pair<Vector3, Vector3> {
    var s = s0
    for (i in 0 until p.size - 1) {
      val d = Vector3(p[i + 1].x - p[i].x, 0f, p[i + 1].z - p[i].z)
      val l = d.length()
      if (s <= l || i == p.size - 2) {
        val t = (s / max(1e-4f, l)).coerceIn(0f, 1f)
        return Pair(Vector3(p[i].x + d.x * t, 0f, p[i].z + d.z * t), d * (1f / max(1e-4f, l)))
      }
      s -= l
    }
    return Pair(p.last(), Vector3(0f, 0f, 1f))
  }

  /**
   * 沧龙、皮氏吐龙：远古世界里在湖里绕圈或在河里来回游，背露出一点水面，时不时潜下去、
   * 浮上来换气；被摸到（或偶尔自己）浮出水面叫一声。客厅里没有水：缩小后在孩子身边的半空中慢慢游（像水族馆）。
   */
  private fun tickSwimmer(dt: Float, user: Vector3, frozen: Boolean) {
    val a = area
    if (frozen && state != State.LEAVE) return
    flyT += dt
    stateTimer -= dt
    if (a != null && flyRadius == 0f && !inRiver) pickWater(a)
    val speedBase = (if (a != null) species.walkSpeed * ratio.coerceAtLeast(0.35f) else 0.45f) * (if (surfaceT > 0f) 0.4f else 1f)
    var p: Vector3
    var dir: Vector3
    if (a != null && inRiver) {
      val riv = riverPts ?: riverInArea(a).also { riverPts = it }
      val len = polyLen(riv)
      riverS += riverDir * speedBase * dt
      if (riverS > len - 2f) riverDir = -1f
      if (riverS < 2f) riverDir = 1f
      val (q, d) = polyAt(riv, riverS.coerceIn(0f, len))
      val side = Vector3(-d.z, 0f, d.x)
      p = q + side * (riverOffset + sin(flyT * 0.3f) * 0.4f)
      dir = d * riverDir
    } else {
      val c = if (a != null) a.lake ?: a.center else Vector3(user.x, room.floorY, user.z)
      if (state == State.LEAVE) flyRadiusTarget += dt * 2f
      flyRadius += (flyRadiusTarget - flyRadius) * (1f - kotlin.math.exp(-0.3f * dt))
      if (a == null && state != State.LEAVE) flyRadiusTarget = 1.5f
      // 绕圈游的时候半径慢慢变化，看起来不那么机械
      val rr = flyRadius * (1f + 0.12f * sin(flyT * 0.13f))
      flyAngle += flyDir * speedBase / max(0.5f, rr) * dt
      p = Vector3(c.x + sin(flyAngle) * rr, 0f, c.z + cos(flyAngle) * rr)
      dir = Vector3(cos(flyAngle) * flyDir, 0f, -sin(flyAngle) * flyDir)
    }
    // 深度：平时背刚好露出水面；隔一会儿潜下去（透过水面还能看见）；浮出水面叫的时候头和背都露出来
    if (a != null) {
      diveTimer -= dt
      if (diveTimer <= 0f) {
        diveTimer = 18f + Random.nextFloat() * 20f
        swimDepthTarget = top * 2.2f
      } else if (diveTimer < 12f) swimDepthTarget = top * 0.75f
      if (surfaceT > 0f) swimDepthTarget = top * 0.4f
      if (state == State.LEAVE) swimDepthTarget = top * 4f
      if (state != State.LEAVE && surfaceT <= 0f && Random.nextFloat() < dt / 40f) {
        surfaceT = max(2.2f, roarClip * 1.5f)
        roar()
      }
    }
    val oldDepth = swimDepth
    swimDepth += (swimDepthTarget - swimDepth) * (1f - kotlin.math.exp(-0.6f * dt))
    val bob = sin(flyT * 0.9f) * (if (a != null) top * 0.06f else 0.05f)
    val y = if (a != null) room.floorY - swimDepth + bob else room.floorY + flyHeight + bob
    // 平滑转向
    if (flyT <= dt * 1.5f) yaw = atan2(dir.x, dir.z)
    turn(atan2(dir.x, dir.z), dt, 1.5f)
    pos = Vector3(p.x, y, p.z)
    val climb = if (dt > 0f) ((oldDepth - swimDepth) / dt / max(0.3f, speedBase)).coerceIn(-0.35f, 0.35f) else 0f
    val f = forward()
    val rot = Quaternion.lookRotation((f + UP * climb).normalize(), UP)
    if (surfaceT > 0f) {
      surfaceT -= dt
      play(species.animRoar)
    } else play(species.animWalk)
    if (state == State.LEAVE && stateTimer < -5f) {
      destroy()
      return
    }
    entity.setComponent(Transform(Pose(pos, rot)))
  }

  /** 沿着路径走。返回 true = 走到终点了。 */
  private fun walkPath(dt: Float, speed: Float, allowBackTurn: Boolean = false): Boolean {
    val target = path.firstOrNull() ?: return true
    val to = Vector3(target.x - pos.x, 0f, target.z - pos.z)
    val dist = to.length()
    val arrive = max(0.12f, length * 0.03f)
    if (dist < arrive) {
      path.removeFirst()
      return path.isEmpty()
    }
    // 前面快碰到别的恐龙：提前拐开、放慢
    val (side, slow) = avoidance()
    val steer = to * (1f / dist) + side
    val desired = atan2(steer.x, steer.z)
    val diff = turn(desired, dt, if (allowBackTurn) 1.6f else 1f)
    // 方向差太多时先原地转身（走得很慢）
    val align = cos(diff).coerceAtLeast(0f)
    val v = speed * (0.15f + 0.85f * align * align) * slow
    pos = pos + forward() * min(dist, v * dt)
    // 走路动画按实际速度加快/放慢，脚步和移动对上（不在地上"滑"）
    val natural = species.strideSpeed * scale
    playFast(species.animWalk, (v / natural).coerceIn(0.5f, if (species.baby) 7f else 3.5f), dt)
    // 脚步声：每半个走路周期一步（跑步时更快）
    if (species.heavySteps) {
      stepTimer -= dt * (if (state == State.LEAVE) 2f else if (state == State.CHARGE) 2.2f else 1f)
      if (stepTimer <= 0f) {
        stepTimer = walkCycle / 2f
        val weight = (0.35f + 0.65f * min(1f, length / 12f)) * ratio.coerceIn(0.3f, 1f)
        val pitch = (1.25f - min(1f, length / 20f) * 0.6f)
        sounds.footstep(pos, weight, pitch)
      }
    }
    return false
  }

  private fun turnTowards(target: Vector3?, dt: Float) {
    val t = target ?: return
    val to = Vector3(t.x - pos.x, 0f, t.z - pos.z)
    if (to.length() < 0.05f) return
    turn(atan2(to.x, to.z), dt, 0.6f)
  }

  /** 朝 desired 方向转一点。返回剩下的角度差（弧度，绝对值）。 */
  private fun turn(desired: Float, dt: Float, speedMul: Float): Float {
    var d = desired - yaw
    while (d > PI) d -= (2 * PI).toFloat()
    while (d < -PI) d += (2 * PI).toFloat()
    // 越大的恐龙转得越慢（度/秒）
    val rate = Math.toRadians((if (length < 3f) 140.0 else if (length < 10f) 60.0 else 35.0)).toFloat() * speedMul
    val step = d.coerceIn(-rate * dt, rate * dt)
    yaw += step
    return abs(d - step)
  }
}
