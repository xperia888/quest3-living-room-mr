// 文件位置：dino/src/main/java/io/github/xperia888/livingroom/dino/DinoDebug.kt
// 作用：调试开关。可以用 adb 在电脑上改，不用重新打包（改完要重启恐龙博物馆）：
//   打开"墙和家具挡住恐龙"（默认关；目前会把恐龙整只挡掉，待修）：adb shell setprop debug.dino.occlusion 1
//   关掉：                     adb shell setprop debug.dino.occlusion 0
//   不读房间扫描：           adb shell setprop debug.dino.noroom 1
//   大恐龙用静态模型（不带动画）：adb shell setprop debug.dino.static 1
//   关掉 MRUK 世界锁定：     adb shell setprop debug.dino.worldlock 0（默认开：让扫描的房间和真实房间对齐）

package io.github.xperia888.livingroom.dino

object DinoDebug {
  /** 读取 Android 系统属性（读不到就返回默认值） */
  fun prop(name: String, def: String): String =
      try {
        val c = Class.forName("android.os.SystemProperties")
        val v = c.getMethod("get", String::class.java, String::class.java).invoke(null, name, def) as String
        if (v.isEmpty()) def else v
      } catch (_: Throwable) {
        def
      }

  val occlusion: Boolean
    get() = prop("debug.dino.occlusion", "0") != "0"

  val worldLock: Boolean
    get() = prop("debug.dino.worldlock", "1") != "0"

  val staticDinos: Boolean
    get() = prop("debug.dino.static", "0") == "1"

  val noRoom: Boolean
    get() = prop("debug.dino.noroom", "0") == "1"
}
