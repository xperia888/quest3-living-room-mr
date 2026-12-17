// 文件位置：dino/src/main/java/io/github/xperia888/livingroom/dino/DinoWorld.kt
// 作用："远古世界"：把透视关掉，换成一亿年前的虚拟场景——
//   - 天空：assets/textures/sky_prehistoric.jpg（程序生成的天空、云、太阳光晕），贴在一个大球的内侧；
//   - 大地：assets/models/world/prehistoric.glb（程序生成：苔藓泥土地面、蕨类、苏铁、树蕨、南洋杉、木贼、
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

class DinoWorld(private val activity: AppSystemActivity) {
  companion object {
    private const val TAG = "DinoWorld"
    private const val SKY_URI = "mesh://dino/sky-prehistoric"
    /** 天空球半径（米）：比最远的山和火山（约 710 米）还远 */
    private const val SKY_R = 900f
    /** 湖在场景里的位置（和 tools/world/gen.mjs 里的 LAKE 一致） */
    private val LAKE_LOCAL = Vector3(-24f, 0f, 30f)
    const val LAKE_R = 11f
  }

  var on = false
    private set
  /** 暂时切回透视（孩子离墙/家具太近） */
  var peeking = false
    private set
  var center = Vector3(0f)
    private set
  private var rot = Quaternion()
  private var sky: Entity? = null
  private var land: Entity? = null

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
    land =
        Entity.create(
            listOf(
                Mesh(Uri.parse("apk:///models/world/prehistoric.glb"), MeshCollision.NoCollision),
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
    land?.setComponent(Transform(Pose(center, rot)))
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

  /** 孩子离墙/家具太近时暂时切回透视 */
  fun peek(p: Boolean) {
    if (!on || p == peeking) return
    peeking = p
    applyVisible()
  }

  private fun applyVisible() {
    val show = on && !peeking
    land?.setComponent(Visible(show))
    sky?.setComponent(Visible(show))
    activity.scene.enablePassthrough(!show)
  }

  /** 场景里的坐标 → 世界坐标 */
  fun toWorld(local: Vector3): Vector3 = center + rot.times(local)

  val lake: Vector3
    get() = toWorld(LAKE_LOCAL)
}
