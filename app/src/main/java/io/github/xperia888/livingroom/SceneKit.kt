// 文件位置：app/src/main/java/io/github/xperia888/livingroom/SceneKit.kt
// 作用：新功能模块（卫星、小行星带、彗星、日月食、探测器、问答、站上星球）共用的小工具：
//      创建平面 / 球体实体、显示隐藏（带缓存）、可以随时换文字的牌子、正对人的朝向等。

package io.github.xperia888.livingroom

import android.graphics.Bitmap
import android.net.Uri
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Pose
import com.meta.spatial.core.Quaternion
import com.meta.spatial.core.Vector3
import com.meta.spatial.runtime.AlphaMode
import com.meta.spatial.runtime.MaterialSidedness
import com.meta.spatial.runtime.SceneMaterial
import com.meta.spatial.runtime.SceneMesh
import com.meta.spatial.runtime.SceneTexture
import com.meta.spatial.toolkit.AppSystemActivity
import com.meta.spatial.toolkit.Mesh
import com.meta.spatial.toolkit.MeshCollision
import com.meta.spatial.toolkit.Scale
import com.meta.spatial.toolkit.Transform
import com.meta.spatial.toolkit.Visible

class SceneKit(val activity: AppSystemActivity) {
  companion object {
    val UP = Vector3(0f, 1f, 0f)
    val HIDDEN = Vector3(0f, -10f, 0f)
  }

  private val visibleState = HashMap<Long, Boolean>()
  private var counter = 0

  init {
    activity.registerMeshCreator("mesh://kit/empty") { _: Entity ->
      val bmp = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
      SceneMesh.quad(Vector3(-0.001f, -0.001f, 0f), Vector3(0.001f, 0.001f, 0f), unlitMaterial(SceneTexture(bmp)))
    }
  }

  fun setVisible(e: Entity, v: Boolean) {
    if (visibleState[e.id] == v) return
    visibleState[e.id] = v
    e.setComponent(Visible(v))
  }

  fun place(e: Entity, pos: Vector3, rot: Quaternion = Quaternion(), scale: Float = 1f) {
    e.setComponent(Transform(Pose(pos, rot)))
    e.setComponent(Scale(Vector3(scale)))
  }

  fun plainEntity(uri: String): Entity =
      Entity.create(listOf(Mesh(Uri.parse(uri), MeshCollision.NoCollision), Transform(Pose(HIDDEN)), Scale(Vector3(1f))))

  fun unlitMaterial(tex: SceneTexture): SceneMaterial =
      SceneMaterial(tex, AlphaMode.TRANSLUCENT, SceneMaterial.UNLIT_SHADER).apply {
        setSidedness(MaterialSidedness.DOUBLE_SIDED)
      }

  /** 宽 w、高 h 的平面（中心在原点），贴图来自 bitmap() */
  fun quad(name: String, w: Float, h: Float, bitmap: () -> Bitmap): Entity {
    val uri = "mesh://kit/$name/${counter++}"
    activity.registerMeshCreator(uri) { _: Entity ->
      SceneMesh.quad(Vector3(-w / 2f, -h / 2f, 0f), Vector3(w / 2f, h / 2f, 0f), unlitMaterial(SceneTexture(bitmap())))
    }
    return plainEntity(uri)
  }

  /** 1 × 1 的平面，用可调透明度的贴图（边缘已经淡出，看不到方框）；bottomAnchored = 底边在原点 */
  fun fadeQuad(name: String, tex: FadeTexture, bottomAnchored: Boolean = false): Entity {
    val uri = "mesh://kit/$name/${counter++}"
    activity.registerMeshCreator(uri) { _: Entity ->
      val y0 = if (bottomAnchored) 0f else -0.5f
      SceneMesh.quad(Vector3(-0.5f, y0, 0f), Vector3(0.5f, y0 + 1f, 0f), unlitMaterial(tex.create()))
    }
    return plainEntity(uri)
  }

  /** 直径 1 的球；lit = 受场景灯光照亮（有白天黑夜），否则自发光 */
  fun sphere(name: String, bmp: Bitmap, lit: Boolean = true, translucent: Boolean = false): Entity {
    val uri = "mesh://kit/$name/${counter++}"
    activity.registerMeshCreator(uri) { _: Entity ->
      val alpha = if (translucent) AlphaMode.TRANSLUCENT else AlphaMode.OPAQUE
      val mat = if (lit) SceneMaterial(SceneTexture(bmp), alpha) else SceneMaterial(SceneTexture(bmp), alpha, SceneMaterial.UNLIT_SHADER)
      if (lit) mat.setRoughness(0.95f)
      SceneMesh.sphere(0.5f, mat)
    }
    return plainEntity(uri)
  }

  /** 正对头部、只绕竖直轴转（文字不会歪） */
  fun facing(pos: Vector3, head: Pose): Quaternion = Quaternion.lookRotationAroundY(pos - head.t)

  /** 完全正对头部（光点、光晕用） */
  fun billboard(pos: Vector3, head: Pose): Quaternion {
    val d = pos - head.t
    return if (d.length() < 1e-4f) Quaternion() else Quaternion.lookRotation(d, UP)
  }

  /**
   * 沿 axis 方向的长条平面（彗尾、影子、尾迹），绕 axis 转到尽量正对眼睛。
   * 平面的本地 +Y 指向 axis。
   */
  fun alongAxis(pos: Vector3, axis: Vector3, head: Pose): Quaternion {
    val a = if (axis.length() < 1e-5f) UP else axis.normalize()
    val toEye = head.t - pos
    var n = toEye - a * toEye.dot(a)
    if (n.length() < 1e-4f) n = a.cross(Vector3(1f, 0f, 0f)).let { if (it.length() < 1e-3f) a.cross(Vector3(0f, 0f, 1f)) else it }
    // lookRotation(forward, up)：forward = 平面法线的反方向（和 facing 的约定一致：平面朝 -forward 那一侧可见，双面材质两侧都行）
    return Quaternion.lookRotation(n.normalize() * -1f, a)
  }

  /** 一块可以换文字的牌子：每次 set() 重新画一张图（文字变化不频繁时用） */
  inner class TextBoard(private val name: String, private val w: Float, private val h: Float) {
    val entity: Entity = plainEntity("mesh://kit/empty")
    private var key: String? = null

    fun set(key: String, bitmap: () -> Bitmap) {
      if (this.key == key) return
      this.key = key
      val uri = "mesh://kit/$name/${counter++}"
      activity.registerMeshCreator(uri) { _: Entity ->
        SceneMesh.quad(Vector3(-w / 2f, -h / 2f, 0f), Vector3(w / 2f, h / 2f, 0f), unlitMaterial(SceneTexture(bitmap())))
      }
      entity.setComponent(Mesh(Uri.parse(uri), MeshCollision.NoCollision))
    }

    fun message(zh: String, en: String) = set("$zh|$en") { Textures.messageCard(zh, en) }

    fun tag(zh: String, en: String) = set("tag|$zh|$en") { Textures.nameTag(zh, en) }
  }
}
