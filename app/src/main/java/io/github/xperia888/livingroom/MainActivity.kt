// 文件位置：app/src/main/java/io/github/xperia888/livingroom/MainActivity.kt
// 作用：应用入口。打开透视（看到真实客厅）、只用手势，
//      然后把每一帧交给 SolarSystemController。

package io.github.xperia888.livingroom

import android.os.Bundle
import android.util.Log
import com.meta.spatial.core.Entity
import com.meta.spatial.core.SpatialFeature
import com.meta.spatial.core.Vector2
import com.meta.spatial.core.Vector3
import com.meta.spatial.isdk.IsdkInputListenerSystem
import com.meta.spatial.runtime.HitInfo
import com.meta.spatial.runtime.InputListener
import com.meta.spatial.runtime.PointerEventType
import com.meta.spatial.runtime.ReferenceSpace
import com.meta.spatial.runtime.SceneObject
import com.meta.spatial.runtime.SemanticType
import com.meta.spatial.toolkit.AppSystemActivity
import com.meta.spatial.vr.LocomotionSystem
import com.meta.spatial.vr.VRFeature

class MainActivity : AppSystemActivity() {

  companion object {
    private const val TAG = "LivingRoomMR"
  }

  private lateinit var solar: SolarSystemController

  override fun registerFeatures(): List<SpatialFeature> {
    return listOf(VRFeature(this))
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    // 透视：看到真实的房间；不需要摇杆移动
    scene.enablePassthrough(true)
    systemManager.findSystem<LocomotionSystem>().enableLocomotion(false)

    solar = SolarSystemController(this)
    solar.create()
    listenForGrabs()

  }

  /** 监听"抓取"事件（捏住或握拳），告诉 SolarSystemController 哪颗星被抓着。 */
  private fun listenForGrabs() {
    systemManager
        .tryFindSystem<IsdkInputListenerSystem>()
        ?.setInputListener(
            object : InputListener {
              override fun onPointerEvent(
                  receiver: SceneObject,
                  hitInfo: HitInfo,
                  type: Int,
                  sourceOfInput: Entity,
                  scrollInfo: Vector2,
                  semanticType: Int,
              ) {
                val ent = receiver.entity ?: return
                if (type == PointerEventType.Select.id || type == PointerEventType.Unselect.id) {
                  Log.i(TAG, "pointer type=$type semantic=$semanticType entity=${ent.id} source=${sourceOfInput.id}")
                }
                if (semanticType != SemanticType.Grab.id) return
                when (type) {
                  PointerEventType.Select.id -> solar.onGrabEvent(ent, true, sourceOfInput)
                  PointerEventType.Unselect.id -> solar.onGrabEvent(ent, false, sourceOfInput)
                  PointerEventType.Hover.id -> solar.onHoverEvent(ent, true)
                  PointerEventType.Unhover.id -> solar.onHoverEvent(ent, false)
                }
              }
            }
        )
  }

  override fun onSceneReady() {
    super.onSceneReady()
    scene.setReferenceSpace(ReferenceSpace.LOCAL_FLOOR)
    scene.setLightingEnvironment(
        ambientColor = Vector3(0.55f),
        sunColor = Vector3(2.2f, 2.1f, 2.0f),
        sunDirection = -Vector3(1.0f, 3.0f, -2.0f),
        environmentIntensity = 0.3f,
    )
  }

  override fun onSceneTick() {
    super.onSceneTick()
    try {
      solar.tick()
    } catch (t: Throwable) {
      Log.e(TAG, "tick failed", t)
    }
  }

  override fun onPause() {
    super.onPause()
    if (::solar.isInitialized) solar.onPause()
  }

  override fun onResume() {
    super.onResume()
    if (::solar.isInitialized) solar.onResume()
  }
}
