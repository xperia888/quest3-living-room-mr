// 文件位置：dino/src/main/java/io/github/xperia888/livingroom/dino/DinoRoom.kt
// 作用：读取 Quest 3 的房间扫描结果（MRUK：地板、天花板、墙、沙发/桌子等家具），给恐龙模式用：
//   1. "遮挡体"：在真实的墙、天花板、地板、家具的位置放上看不见、但会挡住虚拟物体的方块。
//      这样恐龙走到沙发后面、或者身体一部分在墙外面时，被挡住的部分就看不到了，
//      看起来就像真的从沙发后面、从墙里走出来一样；
//   2. 出场位置："从沙发后面走出来"（小恐龙）或"从墙里走出来"（大恐龙）；
//   3. 选恐龙站的位置时避开家具。
// 没有房间数据（没扫描房间、或没给"空间数据"权限）时，恐龙从正前方远处走过来。

package io.github.xperia888.livingroom.dino

import android.net.Uri
import android.util.Log
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Pose
import com.meta.spatial.core.Vector3
import com.meta.spatial.mruk.MRUKAnchor
import com.meta.spatial.mruk.MRUKPlane
import com.meta.spatial.mruk.MRUKRoom
import com.meta.spatial.mruk.MRUKVolume
import com.meta.spatial.runtime.DepthTest
import com.meta.spatial.runtime.DepthWrite
import com.meta.spatial.runtime.MaterialSidedness
import com.meta.spatial.runtime.SceneMaterial
import com.meta.spatial.runtime.SceneMesh
import com.meta.spatial.runtime.SortOrder
import com.meta.spatial.toolkit.AppSystemActivity
import com.meta.spatial.toolkit.Mesh
import com.meta.spatial.toolkit.MeshCollision
import com.meta.spatial.toolkit.Scale
import com.meta.spatial.toolkit.Transform
import com.meta.spatial.toolkit.getAbsoluteTransform
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** 地面上的一个矩形（家具的投影），带高度 */
data class FloorBox(val minX: Float, val maxX: Float, val minZ: Float, val maxZ: Float, val top: Float, val label: String) {
  val cx: Float get() = (minX + maxX) / 2f
  val cz: Float get() = (minZ + maxZ) / 2f

  fun contains(x: Float, z: Float, margin: Float): Boolean =
      x > minX - margin && x < maxX + margin && z > minZ - margin && z < maxZ + margin
}

/** 一面墙：中心、朝向房间内的法线、宽度、高度 */
data class WallInfo(val center: Vector3, val inward: Vector3, val right: Vector3, val width: Float, val height: Float)

/** 恐龙的出场方式 */
data class Entrance(
    /** 恐龙出生点（被遮挡、看不见的地方） */
    val start: Vector3,
    /** 走出来后第一个落脚点 */
    val reveal: Vector3,
    val kindZh: String,
    /** 从墙里出来时：墙指向房间内的方向，以及孩子离这面墙的距离（米）。其他出场方式为 null / 0 */
    val inward: Vector3? = null,
    val wallDepth: Float = 0f,
)

class DinoRoom(private val activity: AppSystemActivity) {
  companion object {
    private const val TAG = "DinoRoom"
    /** true = 用真实的墙和家具挡住恐龙。也可以用 adb 关掉，见 DinoDebug.kt。 */
    const val USE_OCCLUSION = true
  }

  /** 远古世界（虚拟场景）开着 */
  var virtual = false

  var hasRoom = false
    private set
  var floorY = 0f
    private set
  var ceilingY = 2.6f
    private set
  val furniture = mutableListOf<FloorBox>()
  val walls = mutableListOf<WallInfo>()
  private var room: MRUKRoom? = null
  private val occluders = mutableListOf<Entity>()

  /** 读取房间。可以重复调用（重新扫描后）。 */
  /** 第一面墙锚点的位置（用来发现房间被校正） */
  private var wallAnchorRef: Vector3? = null

  fun load(r: MRUKRoom) {
    clear()
    room = r
    try {
      wallAnchorRef = r.walls.firstOrNull()?.let { getAbsoluteTransform(it).t }
      floorY = r.floors.firstOrNull()?.let { getAbsoluteTransform(it).t.y } ?: 0f
      ceilingY = r.ceilings.firstOrNull()?.let { getAbsoluteTransform(it).t.y } ?: (floorY + 2.6f)
      if (ceilingY - floorY < 1.8f) ceilingY = floorY + 2.6f
      readWalls(r)
      readFurniture(r)
      val occ = USE_OCCLUSION && DinoDebug.occlusion
      if (occ) buildOccluders(r)
      hasRoom = true
      val b = r.roomBounds
      Log.i(TAG, "room loaded: floor=$floorY ceiling=$ceilingY walls=${walls.size} furniture=${furniture.size} occlusion=$occ")
      Log.i(TAG, "room bounds min=${b.min} max=${b.max} roomAnchorPose=${try { getAbsoluteTransform(r.entity!!) } catch (t: Throwable) { "?" }}")
      for ((i, w) in walls.withIndex()) Log.i(TAG, "wall $i center=${w.center} inward=${w.inward} w=${w.width} h=${w.height}")
      for ((i, f) in furniture.withIndex()) Log.i(TAG, "furniture $i ${f.label} x=${f.minX}..${f.maxX} z=${f.minZ}..${f.maxZ} top=${f.top}")
    } catch (t: Throwable) {
      Log.e(TAG, "room load failed", t)
      hasRoom = false
    }
  }

  /**
   * 世界锁定 / 回正之后，房间锚点在世界里的位置会被校正。每秒检查一次：
   * 地面高度或墙的位置变了（超过 1.5 厘米），就重新读一遍房间。返回 true = 重新读了。
   */
  fun refreshIfMoved(): Boolean {
    val r = room ?: return false
    return try {
      val fy = r.floors.firstOrNull()?.let { getAbsoluteTransform(it).t.y } ?: floorY
      val w0 = wallAnchorRef
      val nowW0 = r.walls.firstOrNull()?.let { getAbsoluteTransform(it).t }
      val moved = abs(fy - floorY) > 0.015f || (w0 != null && nowW0 != null && Vector3(w0.x - nowW0.x, 0f, w0.z - nowW0.z).length() > 0.015f)
      if (moved) {
        Log.i(TAG, "room moved (world locking / recenter): floor $floorY -> $fy, reloading")
        load(r)
      }
      moved
    } catch (t: Throwable) {
      false
    }
  }

  fun clear() {
    for (e in occluders) e.destroy()
    occluders.clear()
    furniture.clear()
    walls.clear()
    hasRoom = false
  }

  private fun labelsOf(e: Entity): List<String> {
    if (!e.hasComponent<MRUKAnchor>()) return emptyList()
    val a = e.getComponent<MRUKAnchor>()
    val out = mutableListOf<String>()
    for (i in 0 until a.labelsCount) {
      try {
        a.labels.get(i)?.let { out += it.uppercase() }
      } catch (_: Throwable) {}
    }
    return out
  }

  private fun readWalls(r: MRUKRoom) {
    val bounds = r.roomBounds
    val roomCenter = Vector3((bounds.min.x + bounds.max.x) / 2f, floorY + 1f, (bounds.min.z + bounds.max.z) / 2f)
    for (w in r.walls) {
      if (!w.hasComponent<MRUKPlane>()) continue
      val plane = w.getComponent<MRUKPlane>()
      val pose = getAbsoluteTransform(w)
      val cLocal = Vector3((plane.min.x + plane.max.x) / 2f, (plane.min.y + plane.max.y) / 2f, 0f)
      val center = pose.times(cLocal)
      var n = pose.q.times(Vector3(0f, 0f, 1f))
      n = Vector3(n.x, 0f, n.z)
      if (n.length() < 1e-3f) continue
      n = n.normalize()
      // 法线要指向房间里面
      if ((roomCenter - center).dot(n) < 0f) n = -n
      val right = Vector3(-n.z, 0f, n.x)
      walls += WallInfo(center, n, right, plane.max.x - plane.min.x, plane.max.y - plane.min.y)
    }
  }

  private fun readFurniture(r: MRUKRoom) {
    for (anchor in r.anchors) {
      if (!anchor.hasComponent<MRUKVolume>()) continue
      val vol = anchor.getComponent<MRUKVolume>()
      val pose = getAbsoluteTransform(anchor)
      var minX = Float.MAX_VALUE
      var maxX = -Float.MAX_VALUE
      var minZ = Float.MAX_VALUE
      var maxZ = -Float.MAX_VALUE
      var top = -Float.MAX_VALUE
      for (i in 0 until 8) {
        val local =
            Vector3(
                if (i and 1 == 0) vol.min.x else vol.max.x,
                if (i and 2 == 0) vol.min.y else vol.max.y,
                if (i and 4 == 0) vol.min.z else vol.max.z,
            )
        val p = pose.times(local)
        minX = min(minX, p.x)
        maxX = max(maxX, p.x)
        minZ = min(minZ, p.z)
        maxZ = max(maxZ, p.z)
        top = max(top, p.y)
      }
      val label = labelsOf(anchor).firstOrNull() ?: "OTHER"
      furniture += FloorBox(minX, maxX, minZ, maxZ, top, label)
    }
  }

  // ------------------------------------------------------------------ 遮挡体

  private fun occluderMaterial(): SceneMaterial =
      SceneMaterial.depthOnly(false).apply {
        // 只写深度、不画颜色：这里显示的仍然是真实的房间（透视画面），
        // 但在它后面的恐龙部分会被挡住。
        setColorWrite(0)
        setDepthWrite(DepthWrite.ENABLE)
        setDepthTest(DepthTest.LESS_OR_EQUAL)
        setSortOrder(SortOrder.PREPROCESS)
        setSidedness(MaterialSidedness.DOUBLE_SIDED)
      }

  private var occluderCount = 0

  private fun addOccluder(pose: Pose, min: Vector3, max: Vector3) {
    val uri = "mesh://dino-occluder/${occluderCount++}"
    activity.registerMeshCreator(uri) { _: Entity -> SceneMesh.box(min, max, occluderMaterial()) }
    occluders +=
        Entity.create(listOf(Mesh(Uri.parse(uri), MeshCollision.NoCollision), Transform(pose), Scale(Vector3(1f))))
  }

  private fun buildOccluders(r: MRUKRoom) {
    // 墙：墙面往外 2 厘米～12 厘米厚的薄板，左右上下各多出 5 厘米，避免缝隙
    for (w in r.walls) {
      if (!w.hasComponent<MRUKPlane>()) continue
      val plane = w.getComponent<MRUKPlane>()
      val pose = getAbsoluteTransform(w)
      // 判断墙的本地 +Z 是朝里还是朝外，薄板放在墙外侧
      val n = pose.q.times(Vector3(0f, 0f, 1f))
      val bounds = r.roomBounds
      val rc = Vector3((bounds.min.x + bounds.max.x) / 2f, pose.t.y, (bounds.min.z + bounds.max.z) / 2f)
      val outwardSign = if ((rc - pose.t).dot(n) > 0f) -1f else 1f
      val z0 = 0.02f * outwardSign
      val z1 = 0.12f * outwardSign
      addOccluder(
          pose,
          Vector3(plane.min.x - 0.05f, plane.min.y - 0.05f, min(z0, z1)),
          Vector3(plane.max.x + 0.05f, plane.max.y + 0.05f, max(z0, z1)),
      )
    }
    // 地板和天花板：整块房间范围的薄板
    val b = r.roomBounds
    val ident = Pose(Vector3(0f))
    addOccluder(ident, Vector3(b.min.x - 0.5f, floorY - 0.12f, b.min.z - 0.5f), Vector3(b.max.x + 0.5f, floorY - 0.015f, b.max.z + 0.5f))
    addOccluder(ident, Vector3(b.min.x - 0.5f, ceilingY + 0.02f, b.min.z - 0.5f), Vector3(b.max.x + 0.5f, ceilingY + 0.12f, b.max.z + 0.5f))
    // 家具：按扫描出的立体框（稍微缩小 1 厘米，避免挡住站在旁边的恐龙脚）
    for (anchor in r.anchors) {
      if (!anchor.hasComponent<MRUKVolume>()) continue
      val vol = anchor.getComponent<MRUKVolume>()
      val pose = getAbsoluteTransform(anchor)
      val s = Vector3(0.01f)
      addOccluder(pose, vol.min + s, vol.max - s)
    }
  }

  // ------------------------------------------------------------------ 出场位置

  /** 点 (x, z) 是否在房间里（checkRoom = false 时不管）、并且离家具至少 margin 米 */
  fun isFree(x: Float, z: Float, margin: Float, checkRoom: Boolean = true): Boolean {
    // 远古世界里看不到真实房间：恐龙在虚拟的大地上走，不管墙和家具
    if (virtual) return true
    return isFreeReal(x, z, margin, checkRoom)
  }

  /** 远古世界开着时，孩子离真实的墙或家具是不是太近了（用来自动切回透视，防止撞到） */
  /**
   * 远古世界的安全检查：(x,z) 离真实的家具或墙不到 margin 米时，返回原因（哪个家具/墙、多远），否则 null。
   * ignore = 不算的家具（进远古世界时孩子就站在里面的框，肯定是扫描框画大了）；
   * walls = 是否检查墙（进远古世界时孩子自己的位置都被判成"在房间外"，说明房间边界不可靠，就不查墙）。
   */
  fun obstacleReason(x: Float, z: Float, margin: Float, ignore: Set<FloorBox> = emptySet(), walls: Boolean = true): String? {
    if (!hasRoom) return null
    for (b in furniture) {
      if (b in ignore || b.top < floorY + 0.25f) continue
      if (b.contains(x, z, margin)) return "furniture ${b.label} top=${"%.2f".format(b.top - floorY)}"
    }
    if (!walls) return null
    val r = room ?: return null
    for ((dx, dz) in listOf(margin to 0f, -margin to 0f, 0f to margin, 0f to -margin)) {
      try {
        if (!r.isPositionInRoom(Vector3(x + dx, floorY + 0.3f, z + dz), false)) return "wall dx=$dx dz=$dz"
      } catch (_: Throwable) {}
    }
    return null
  }

  fun nearObstacle(x: Float, z: Float, margin: Float): Boolean = obstacleReason(x, z, margin) != null

  /** 进远古世界时用：孩子身边 r 米以内的家具框（比如坐在桌边、或者扫描框画大了），开场时先不算 */
  fun boxesContaining(x: Float, z: Float, r: Float = 0.05f): Set<FloorBox> = furniture.filter { it.contains(x, z, r) }.toSet()

  /** 孩子现在的位置在房间边界里吗（边界读不到时当作在里面） */
  fun inRoom(x: Float, z: Float): Boolean {
    val r = room ?: return true
    return try {
      r.isPositionInRoom(Vector3(x, floorY + 0.3f, z), false)
    } catch (_: Throwable) {
      true
    }
  }

  private fun isFreeReal(x: Float, z: Float, margin: Float, checkRoom: Boolean): Boolean {
    val r = room
    if (checkRoom && hasRoom && r != null) {
      try {
        if (!r.isPositionInRoom(Vector3(x, floorY + 0.3f, z), false)) return false
      } catch (_: Throwable) {}
    }
    return furniture.none { it.contains(x, z, margin) }
  }

  /**
   * 选择出场方式。
   * @param user 孩子站的位置（地面上）
   * @param forward 孩子面朝的水平方向
   * @param hideHeight 恐龙要藏起来需要的遮挡高度（米）
   * @param halfLength 恐龙身长的一半（米）
   * @param front 恐龙原点到鼻子尖的距离（米）：出生点要让鼻子也藏在墙/沙发后面
   */
  /**
   * 恐龙从哪里出来。不管从哪里出来，最后都站在孩子**正前方**（[forward] 方向，也就是展台对着的方向），
   * 返回的 Entrance.inward = -forward、wallDepth = 孩子正前方到墙的距离。
   */
  fun chooseEntrance(user: Vector3, forward: Vector3, hideHeight: Float, halfLength: Float, front: Float, preferCouch: Boolean): Entrance {
    val u = Vector3(user.x, floorY, user.z)
    val back = Vector3(-forward.x, 0f, -forward.z)
    val ahead = if (hasRoom) distanceToWall(u, forward) else 8f
    if (hasRoom) {
      // 1) 正前方有能藏住恐龙的沙发/柜子：恐龙从它后面绕出来
      if (preferCouch) {
        val candidates =
            furniture
                .filter { it.top - floorY >= hideHeight * 0.9f }
                .filter {
                  val d = Vector3(it.cx, floorY, it.cz) - u
                  d.length() in 1.2f..6f && d.normalize().dot(forward) > 0.8f
                }
                .sortedBy { box ->
                  val d = Vector3(box.cx, floorY, box.cz) - u
                  val pref = if (box.label.contains("COUCH")) 0f else 1f
                  pref * 2f + d.length() - d.normalize().dot(forward) * 2f
                }
        for (box in candidates) {
          val toBox = Vector3(box.cx - u.x, 0f, box.cz - u.z).normalize()
          val depth = abs(toBox.x) * (box.maxX - box.minX) / 2f + abs(toBox.z) * (box.maxZ - box.minZ) / 2f
          val behind = Vector3(box.cx, floorY, box.cz) + toBox * (depth + halfLength + 0.25f)
          val side = Vector3(-toBox.z, 0f, toBox.x)
          val sideExtent = abs(side.x) * (box.maxX - box.minX) / 2f + abs(side.z) * (box.maxZ - box.minZ) / 2f
          for (sgn in listOf(1f, -1f)) {
            val out = Vector3(box.cx, floorY, box.cz) + side * (sgn * (sideExtent + halfLength * 0.6f + 0.3f)) - toBox * 0.3f
            if (isFree(out.x, out.z, 0.2f)) {
              return Entrance(behind, out, "从${labelZh(box.label)}后面走出来", back, ahead)
            }
          }
        }
      }
      // 2) 从正前方的墙里走出来
      if (ahead < 7.5f) {
        val start = u + forward * (ahead + front + 0.4f)
        val reveal = u + forward * max(ahead - 0.8f, 1.2f)
        return Entrance(start, reveal, "从前面的墙里走出来", back, ahead)
      }
    }
    // 3) 前面很空或没有房间数据：从正前方远处走过来
    val start = u + forward * (7f + halfLength)
    val reveal = u + forward * 4f
    return Entrance(start, reveal, "从远处走过来", back, ahead)
  }

  /** 从 p 沿 dir（水平）走多远会碰到墙；没碰到返回 8 米 */
  private fun distanceToWall(p: Vector3, dir: Vector3): Float {
    var best = 8f
    for (w in walls) {
      val denom = dir.dot(w.inward)
      if (denom > -0.05f) continue // 墙背对着我们，或者和视线平行
      val t = (w.center - p).dot(w.inward) / denom
      if (t <= 0f || t >= best) continue
      val hit = p + dir * t
      if (abs((hit - w.center).dot(w.right)) > w.width / 2f + 0.05f) continue
      best = t
    }
    return best
  }

  private fun labelZh(label: String): String =
      when {
        label.contains("COUCH") -> "沙发"
        label.contains("TABLE") -> "桌子"
        label.contains("STORAGE") -> "柜子"
        label.contains("BED") -> "床"
        else -> "家具"
      }

  fun flat(v: Vector3): Vector3 {
    val l = sqrt(v.x * v.x + v.z * v.z)
    return if (l < 1e-4f) Vector3(0f, 0f, 1f) else Vector3(v.x / l, 0f, v.z / l)
  }
}
