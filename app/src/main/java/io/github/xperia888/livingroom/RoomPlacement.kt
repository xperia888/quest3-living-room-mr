// 文件位置：app/src/main/java/io/github/xperia888/livingroom/RoomPlacement.kt
// 作用（目前未使用，太阳系已改为跟随模式；恐龙模式可能会用到）：
//      读取 Quest 的房间扫描结果（MRUK），在地板上找一块"空地"放太阳系：
//      - 整个圆都要在房间里面；
//      - 避开沙发、桌子等家具（再留 15 cm 余量）；
//      - 尽量大、尽量在孩子面前、不要正好在脚下。
//      找不到房间数据时，就放在正前方。

package io.github.xperia888.livingroom

import com.meta.spatial.core.Pose
import com.meta.spatial.core.Vector3
import com.meta.spatial.mruk.MRUKRoom
import com.meta.spatial.mruk.MRUKVolume
import com.meta.spatial.toolkit.getAbsoluteTransform
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class Placement(
    /** 太阳系中心在地板上的位置（y = 地板高度） */
    val center: Vector3,
    /** 可用半径（米） */
    val radius: Float,
    /** true = 根据房间扫描找到的位置；false = 只是放在正前方 */
    val fromRoom: Boolean,
)

object RoomPlacement {
  private const val GRID = 0.25f
  private const val CLEARANCE = 0.15f

  private class Box(val minX: Float, val maxX: Float, val minZ: Float, val maxZ: Float)

  /** 没有房间数据时：放在头部正前方 R + 0.6 米处。 */
  fun inFront(head: Pose, floorY: Float, radius: Float = 1.2f): Placement {
    val f = flatForward(head)
    val c = head.t + f * (radius + 0.6f)
    return Placement(Vector3(c.x, floorY, c.z), radius, false)
  }

  fun findInRoom(room: MRUKRoom, head: Pose): Placement? {
    val floorY = floorHeight(room)
    val boxes = furniture(room)
    val bounds = room.roomBounds
    val fwd = flatForward(head)
    val headXZ = Vector3(head.t.x, 0f, head.t.z)

    var r = SolarLayout.MAX_RADIUS
    while (r >= SolarLayout.MIN_RADIUS - 1e-3f) {
      var best: Vector3? = null
      var bestScore = Float.MAX_VALUE
      var x = floor((bounds.min.x + r) / GRID) * GRID
      while (x <= bounds.max.x - r) {
        var z = floor((bounds.min.z + r) / GRID) * GRID
        while (z <= bounds.max.z - r) {
          if (fits(room, boxes, x, z, r, floorY)) {
            val toC = Vector3(x, 0f, z) - headXZ
            val dist = toC.length()
            var score = dist
            if (dist > 1e-3f && toC.dot(fwd) / dist < 0f) score += 2f // 在背后
            if (dist < r * 0.5f) score += 3f // 孩子正好站在太阳附近
            if (score < bestScore) {
              bestScore = score
              best = Vector3(x, floorY, z)
            }
          }
          z += GRID
        }
        x += GRID
      }
      if (best != null) return Placement(best, r, true)
      r -= 0.1f
    }
    return null
  }

  fun floorHeight(room: MRUKRoom): Float {
    val floor = room.floors.firstOrNull() ?: return 0f
    return getAbsoluteTransform(floor).t.y
  }

  private fun fits(room: MRUKRoom, boxes: List<Box>, cx: Float, cz: Float, r: Float, floorY: Float): Boolean {
    if (!pointOk(room, boxes, cx, cz, floorY)) return false
    for ((count, rr) in listOf(8 to r * 0.5f, 16 to r)) {
      for (i in 0 until count) {
        val a = (2 * PI * i / count).toFloat()
        if (!pointOk(room, boxes, cx + cos(a) * rr, cz + sin(a) * rr, floorY)) return false
      }
    }
    return true
  }

  private fun pointOk(room: MRUKRoom, boxes: List<Box>, x: Float, z: Float, floorY: Float): Boolean {
    if (!room.isPositionInRoom(Vector3(x, floorY + 0.3f, z), false)) return false
    for (b in boxes) {
      if (x > b.minX - CLEARANCE && x < b.maxX + CLEARANCE && z > b.minZ - CLEARANCE && z < b.maxZ + CLEARANCE) {
        return false
      }
    }
    return true
  }

  /** 房间里所有"立体"物体（沙发、桌子、柜子……）在地面上的投影矩形。 */
  private fun furniture(room: MRUKRoom): List<Box> {
    val result = mutableListOf<Box>()
    for (anchor in room.anchors) {
      if (!anchor.hasComponent<MRUKVolume>()) continue
      val vol = anchor.getComponent<MRUKVolume>()
      val pose = getAbsoluteTransform(anchor)
      var minX = Float.MAX_VALUE
      var maxX = -Float.MAX_VALUE
      var minZ = Float.MAX_VALUE
      var maxZ = -Float.MAX_VALUE
      for (i in 0 until 8) {
        val local =
            Vector3(
                if (i and 1 == 0) vol.min.x else vol.max.x,
                if (i and 2 == 0) vol.min.y else vol.max.y,
                if (i and 4 == 0) vol.min.z else vol.max.z,
            )
        val w = pose.times(local)
        minX = min(minX, w.x)
        maxX = max(maxX, w.x)
        minZ = min(minZ, w.z)
        maxZ = max(maxZ, w.z)
      }
      result += Box(minX, maxX, minZ, maxZ)
    }
    return result
  }

  fun flatForward(head: Pose): Vector3 {
    val f = head.forward()
    val len = sqrt(f.x * f.x + f.z * f.z)
    return if (len < 1e-3f) Vector3(0f, 0f, 1f) else Vector3(f.x / len, 0f, f.z / len)
  }
}
