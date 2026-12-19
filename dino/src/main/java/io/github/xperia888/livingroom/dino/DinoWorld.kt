// 文件位置：dino/src/main/java/io/github/xperia888/livingroom/dino/DinoWorld.kt
// 作用："远古世界"：把透视关掉，换成一亿年前的虚拟场景——
//   - 天空：assets/textures/sky_prehistoric.jpg（程序生成的天空、云、太阳光晕），贴在一个大球的内侧；
//   - 大地：assets/models/world/prehistoric_v3.glb（程序生成：苔藓泥土地面、蕨类、苏铁、树蕨、南洋杉、木贼、
//     岩石、一个湖、远处一圈山和一座冒烟的火山）。孩子站的地方周围 4 米是空地；
//   - 安全：远古世界里看不到真实房间，孩子走到离墙或家具不到约 0.45 米时，自动切回透视（看得到真实房间），
//     离开后再切回远古世界。
// 场景的原点放在打开时孩子站的位置，+Z 朝孩子面对的方向。

package io.github.xperia888.livingroom.dino

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Pose
import com.meta.spatial.core.Quaternion
import com.meta.spatial.core.Vector3
import com.meta.spatial.runtime.AlphaMode
import com.meta.spatial.runtime.DepthWrite
import com.meta.spatial.runtime.SceneMaterial
import com.meta.spatial.runtime.SceneMesh
import com.meta.spatial.toolkit.AppSystemActivity
import com.meta.spatial.toolkit.Mesh
import com.meta.spatial.toolkit.MeshCollision
import com.meta.spatial.toolkit.Scale
import com.meta.spatial.toolkit.Transform
import com.meta.spatial.toolkit.Visible
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

class DinoWorld(private val activity: AppSystemActivity) {
  companion object {
    /** 把点 p 绕 pivot 水平转 ang 弧度（yaw 方向：0 = +Z） */
    fun rotY(p: Vector3, pivot: Vector3, ang: Float): Vector3 {
      val x = p.x - pivot.x
      val z = p.z - pivot.z
      return Vector3(pivot.x + x * cos(ang) + z * sin(ang), p.y, pivot.z - x * sin(ang) + z * cos(ang))
    }
    private const val OB_N = 320
    private const val OB_CELL = 0.5f
    private const val OB_O = -80f
    private const val TAG = "DinoWorld"
    private const val SKY_URI = "mesh://dino/sky-prehistoric"
    /** 天空球半径（米）：比最远的山和火山（约 710 米）还远 */
    private const val SKY_R = 900f
    /** 湖在场景里的位置和半径（和 tools/world/gen.mjs 里的 LAKE、LAKE_R 一致） */
    private val LAKE_LOCAL = Vector3(-20f, 0f, 26f)
    const val LAKE_R = 14f
    /** 河道中心线（场景坐标 x,z；从远处流进湖里），半宽 3.5 米；和 gen.mjs 里的 RIVER 一致 */
    private val RIVER_LOCAL =
        listOf(Vector3(52f, 0f, -64f), Vector3(32f, 0f, -36f), Vector3(19f, 0f, -12f), Vector3(13f, 0f, 8f), Vector3(3f, 0f, 18f), Vector3(-8f, 0f, 25f))
    const val RIVER_HW = 3.5f
    /** "走一走"能去的地方（场景坐标）：起点、湖边、河边；和 gen.mjs 的 SPOTS 一致（那里周围不放植物） */
    val SPOTS = listOf(Vector3(0f, 0f, 0f), Vector3(-20f, 0f, 8f), Vector3(22f, 0f, -2f))

    /** 湖岸不是正圆：和 gen.mjs 的 lakeEdge 一样稍微起伏 */
    fun lakeEdge(a: Float): Float = LAKE_R * (1f + sin(a * 3f) * 0.07f + cos(a * 5f) * 0.04f)
  }

  var on = false
    private set
  /** 暂时切回透视（孩子离墙/家具太近） */
  var peeking = false
    private set
  var center = Vector3(0f)
    private set
  private var rot = Quaternion()
  private var fwdW = Vector3(0f, 0f, 1f)
  private var rightW = Vector3(1f, 0f, 0f)
  private var sky: Entity? = null
  private var land: Entity? = null
  /** 湖和河的水面：单独一个模型（放在大地模型里时 Quest 上显示不出来） */
  private var water: Entity? = null

  private fun ensureCreated() {
    if (land != null) return
    try {
      val bmp = activity.assets.open("textures/sky_prehistoric.jpg").use { BitmapFactory.decodeStream(it) }
      val tex = DinoTex.upload(bmp)
      activity.registerMeshCreator(SKY_URI) { _: Entity ->
        SceneMesh.skybox(
            SKY_R,
            SceneMaterial(tex, AlphaMode.OPAQUE, SceneMaterial.UNLIT_SHADER).apply { setDepthWrite(DepthWrite.DISABLE) },
        )
      }
      sky = Entity.create(listOf(Mesh(Uri.parse(SKY_URI), MeshCollision.NoCollision), Transform(Pose(Vector3(0f))), Visible(false)))
    } catch (t: Throwable) {
      Log.e(TAG, "sky failed", t)
    }
    water =
        Entity.create(
            listOf(
                Mesh(Uri.parse("apk:///models/world/water.glb"), MeshCollision.NoCollision),
                Transform(Pose(Vector3(0f, -50f, 0f))),
                Scale(Vector3(1f)),
                Visible(false),
            )
        )
    land =
        Entity.create(
            listOf(
                Mesh(Uri.parse("apk:///models/world/prehistoric_v3.glb"), MeshCollision.NoCollision),
                Transform(Pose(Vector3(0f, -50f, 0f))),
                Scale(Vector3(1f)),
                Visible(false),
            )
        )
  }

  /** 打开远古世界：原点放在孩子脚下，+Z 朝 forward */
  fun enable(user: Vector3, floorY: Float, forward: Vector3) {
    ensureCreated()
    center = Vector3(user.x, floorY, user.z)
    rot = Quaternion.lookRotationAroundY(Vector3(forward.x, 0f, forward.z).normalize())
    fwdW = rot.times(Vector3(0f, 0f, 1f))
    rightW = rot.times(Vector3(1f, 0f, 0f))
    land?.setComponent(Transform(Pose(center, rot)))
    water?.setComponent(Transform(Pose(center, rot)))
    sky?.setComponent(Transform(Pose(center)))
    on = true
    peeking = false
    applyVisible()
    Log.i(TAG, "world on at $center")
  }

  fun disable() {
    on = false
    peeking = false
    applyVisible()
  }

  /** 整个远古世界平移 d（"走一走"：把要去的地方挪到孩子脚下） */
  fun shift(d: Vector3) {
    if (!on) return
    center = center + d
    land?.setComponent(Transform(Pose(center, rot)))
    water?.setComponent(Transform(Pose(center, rot)))
    sky?.setComponent(Transform(Pose(center)))
  }

  /** 整个远古世界绕 pivot 水平转 ang 弧度（"走一走"后让湖/河转到孩子面前） */
  fun rotateAbout(pivot: Vector3, ang: Float) {
    if (!on) return
    center = rotY(center, pivot, ang)
    val f = Vector3(fwdW.x * cos(ang) + fwdW.z * sin(ang), 0f, -fwdW.x * sin(ang) + fwdW.z * cos(ang))
    rot = Quaternion.lookRotationAroundY(f.normalize())
    fwdW = rot.times(Vector3(0f, 0f, 1f))
    rightW = rot.times(Vector3(1f, 0f, 0f))
    land?.setComponent(Transform(Pose(center, rot)))
    water?.setComponent(Transform(Pose(center, rot)))
    sky?.setComponent(Transform(Pose(center)))
  }

  /** 河道上离 p 最近的点（世界坐标） */
  fun nearestRiver(p: Vector3): Vector3 {
    var best = Float.MAX_VALUE
    var bp = toWorld(RIVER_LOCAL[0])
    val r = river
    for (i in 0 until r.size - 1) {
      val a = r[i]
      val b = r[i + 1]
      val ex = b.x - a.x
      val ez = b.z - a.z
      val t = (((p.x - a.x) * ex + (p.z - a.z) * ez) / (ex * ex + ez * ez)).coerceIn(0f, 1f)
      val q = Vector3(a.x + ex * t, a.y, a.z + ez * t)
      val d = (q.x - p.x) * (q.x - p.x) + (q.z - p.z) * (q.z - p.z)
      if (d < best) {
        best = d
        bp = q
      }
    }
    return bp
  }

  /** 孩子离墙/家具太近时暂时切回透视 */
  fun peek(p: Boolean) {
    if (!on || p == peeking) return
    peeking = p
    applyVisible()
  }

  private fun applyVisible() {
    val show = on && !peeking
    land?.setComponent(Visible(show))
    water?.setComponent(Visible(show))
    sky?.setComponent(Visible(show))
    activity.scene.enablePassthrough(!show)
  }

  /** 石头、树干、树桩的地图（tools/world/obstacles.mjs 生成）：320×320 格，每格 0.5 米，场景坐标 -80～+80 */
  private val obstacles: ByteArray? by lazy {
    try {
      activity.assets.open("models/world/obstacles.bin").use { it.readBytes() }.takeIf { it.size == OB_N * OB_N }
    } catch (t: Throwable) {
      Log.w(TAG, "no obstacle map", t)
      null
    }
  }

  /** 世界坐标 (x,z) 周围 r 米内有没有石头/树干（恐龙走不过去） */
  fun blocked(x: Float, z: Float, r: Float): Boolean {
    val g = obstacles ?: return false
    val l = toLocal(Vector3(x, 0f, z))
    val i0 = ((l.x - r - OB_O) / OB_CELL).toInt()
    val i1 = ((l.x + r - OB_O) / OB_CELL).toInt()
    val j0 = ((l.z - r - OB_O) / OB_CELL).toInt()
    val j1 = ((l.z + r - OB_O) / OB_CELL).toInt()
    for (j in j0..j1) {
      if (j < 0 || j >= OB_N) continue
      for (i in i0..i1) {
        if (i < 0 || i >= OB_N) continue
        if (g[j * OB_N + i].toInt() == 0) continue
        val cx = OB_O + (i + 0.5f) * OB_CELL - l.x
        val cz = OB_O + (j + 0.5f) * OB_CELL - l.z
        if (cx * cx + cz * cz <= (r + OB_CELL * 0.5f) * (r + OB_CELL * 0.5f)) return true
      }
    }
    return false
  }

  /** 场景里的坐标 → 世界坐标 */
  
  fun toWorld(local: Vector3): Vector3 = center + rot.times(local)

  /** 世界坐标 → 场景坐标（只算水平方向） */
  fun toLocal(w: Vector3): Vector3 {
    val dx = w.x - center.x
    val dz = w.z - center.z
    return Vector3(dx * rightW.x + dz * rightW.z, 0f, dx * fwdW.x + dz * fwdW.z)
  }

  val lake: Vector3
    get() = toWorld(LAKE_LOCAL)

  /** 河道中心线（世界坐标） */
  val river: List<Vector3>
    get() = RIVER_LOCAL.map { toWorld(it) }

  /** 到水边的距离（米，世界坐标 x,z）：<0 = 在水里（湖或河），>0 = 在岸上 */
  fun waterDist(x: Float, z: Float): Float {
    val l = toLocal(Vector3(x, 0f, z))
    val dx = l.x - LAKE_LOCAL.x
    val dz = l.z - LAKE_LOCAL.z
    val lakeD = sqrt(dx * dx + dz * dz) - lakeEdge(atan2(dx, dz))
    var best = 1e9f
    for (i in 0 until RIVER_LOCAL.size - 1) {
      val a = RIVER_LOCAL[i]
      val b = RIVER_LOCAL[i + 1]
      val ex = b.x - a.x
      val ez = b.z - a.z
      val t = (((l.x - a.x) * ex + (l.z - a.z) * ez) / (ex * ex + ez * ez)).coerceIn(0f, 1f)
      val px = a.x + ex * t - l.x
      val pz = a.z + ez * t - l.z
      best = min(best, sqrt(px * px + pz * pz))
    }
    val riverD = best - RIVER_HW * (1f + 0.15f * sin(l.x * 0.11f + l.z * 0.07f))
    return min(lakeD, riverD)
  }
}
