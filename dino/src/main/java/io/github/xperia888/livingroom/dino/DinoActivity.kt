// 文件位置：dino/src/main/java/io/github/xperia888/livingroom/dino/DinoActivity.kt
// 作用：恐龙博物馆的入口（单独的应用，在 Quest 应用库里显示为"客厅恐龙博物馆"，和"客厅太阳系"是两个图标）。
//   - 打开透视（看到真实客厅），只用手势，不需要手柄；
//   - 请求"空间数据"权限，读取房间扫描（墙、地板、沙发等），让恐龙从沙发后面、墙里面走出来；
//   - 每一帧交给 DinoMuseum。

package io.github.xperia888.livingroom.dino

import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import com.meta.spatial.core.SpatialFeature
import com.meta.spatial.core.Vector3
import com.meta.spatial.mruk.MRUKFeature
import com.meta.spatial.mruk.MRUKLoadDeviceResult
import com.meta.spatial.runtime.ReferenceSpace
import com.meta.spatial.toolkit.AppSystemActivity
import com.meta.spatial.vr.LocomotionSystem
import com.meta.spatial.vr.VRFeature

class DinoActivity : AppSystemActivity() {
  companion object {
    private const val TAG = "DinoMuseum"
    private const val SCENE_PERMISSION = "com.oculus.permission.USE_SCENE"
    private const val REQUEST_SCENE = 7001
  }

  private lateinit var mruk: MRUKFeature
  private lateinit var museum: DinoMuseum
  private var sceneReady = false
  private var roomRequested = false
  /** 0 = 还没结果，1 = 读到了，2 = 失败 */
  @Volatile private var roomResult = 0

  override fun registerFeatures(): List<SpatialFeature> {
    mruk = MRUKFeature(this, systemManager)
    return listOf(VRFeature(this), mruk)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    scene.enablePassthrough(true)
    systemManager.findSystem<LocomotionSystem>().enableLocomotion(false)

    museum = DinoMuseum(this)
    museum.create()

    if (checkSelfPermission(SCENE_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
      requestPermissions(arrayOf(SCENE_PERMISSION), REQUEST_SCENE)
    }
  }

  override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    if (requestCode != REQUEST_SCENE) return
    if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
      loadRoom()
    } else {
      Log.w(TAG, "scene permission denied")
      museum.onRoomUnavailable()
    }
  }

  override fun onSceneReady() {
    super.onSceneReady()
    scene.setReferenceSpace(ReferenceSpace.LOCAL_FLOOR)
    scene.setLightingEnvironment(
        ambientColor = Vector3(0.7f),
        sunColor = Vector3(2.4f, 2.3f, 2.2f),
        sunDirection = -Vector3(1.0f, 3.0f, -2.0f),
        environmentIntensity = 0.4f,
    )
    sceneReady = true
    if (checkSelfPermission(SCENE_PERMISSION) == PackageManager.PERMISSION_GRANTED) loadRoom()
  }

  /** 读取 Quest 里保存的房间扫描 */
  private fun loadRoom() {
    if (!sceneReady || roomRequested) return
    roomRequested = true
    // 世界锁定会移动整个场景坐标去对齐房间锚点；我们的内容跟着头走，不需要它，默认关掉
    try {
      mruk.setWorldLockingEnabled(DinoDebug.worldLock)
      Log.i(TAG, "worldLocking=${mruk.isWorldLockingEnabled()}")
    } catch (t: Throwable) {
      Log.w(TAG, "setWorldLockingEnabled failed", t)
    }
    if (DinoDebug.noRoom) {
      Log.i(TAG, "debug.dino.noroom=1: skip room scan")
      roomResult = 2
      return
    }
    try {
      mruk.loadSceneFromDevice().whenComplete { result, err ->
        // 结果在别的线程回来；交给下一帧在场景线程里处理
        if (err != null || result != MRUKLoadDeviceResult.SUCCESS) {
          Log.w(TAG, "loadSceneFromDevice: $result", err)
          roomResult = 2
        } else {
          roomResult = 1
        }
      }
    } catch (t: Throwable) {
      Log.e(TAG, "loadSceneFromDevice failed", t)
      museum.onRoomUnavailable()
    }
  }

  override fun onSceneTick() {
    super.onSceneTick()
    try {
      val r = roomResult
      if (r != 0) {
        roomResult = 0
        if (r == 1) museum.onRoomLoaded(mruk.getCurrentRoom() ?: mruk.rooms.firstOrNull()) else museum.onRoomUnavailable()
      }
      museum.tick()
    } catch (t: Throwable) {
      Log.e(TAG, "tick failed", t)
    }
  }

  override fun onPause() {
    super.onPause()
    if (::museum.isInitialized) museum.onPause()
  }

  override fun onResume() {
    super.onResume()
    if (::museum.isInitialized) museum.onResume()
  }
}
