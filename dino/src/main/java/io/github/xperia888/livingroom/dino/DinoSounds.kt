// 文件位置：dino/src/main/java/io/github/xperia888/livingroom/dino/DinoSounds.kt
// 作用：恐龙的叫声和脚步声（立体声：声音从恐龙所在的位置传过来）。
//   - 音频在 app/src/main/assets/audio/dino/ 下（WAV，来源见 CREDITS.md，都是 CC0）；
//   - 同一个声音可以用不同音调播放：例如迷惑龙用很低的音调，听起来更庞大。

package io.github.xperia888.livingroom.dino

import android.util.Log
import com.meta.spatial.core.Vector3
import com.meta.spatial.runtime.Scene
import com.meta.spatial.runtime.SceneAudioAsset
import com.meta.spatial.runtime.SceneAudioPlayer

class DinoSounds(private val scene: Scene) {
  companion object {
    private const val TAG = "DinoSounds"
    private const val DIR = "audio/dino/"
    /** 整体音量（孩子用，不要太吓人） */
    const val MASTER = 0.8f
  }

  private val assets = HashMap<String, SceneAudioAsset?>()
  private val players = HashMap<String, SceneAudioPlayer>()

  private fun asset(file: String): SceneAudioAsset? =
      assets.getOrPut(file) {
        try {
          SceneAudioAsset.loadLocalFile(DIR + file)
        } catch (t: Throwable) {
          Log.e(TAG, "load $file failed", t)
          null
        }
      }

  /** 预先加载，避免第一次叫的时候卡一下 */
  fun preload(species: List<DinoSpecies>) {
    for (s in species) for (c in s.roars + s.murmurs) asset(c.file)
    asset("stomp1.wav")
    asset("stomp2.wav")
  }

  /**
   * 播放一个声音。
   * @param channel 同一个 channel 同时只播一个（新的会打断旧的），例如每只恐龙的"嘴巴"一个 channel。
   */
  fun play(call: DinoCall, pos: Vector3, volume: Float = 1f, channel: String = call.file) {
    val a = asset(call.file) ?: return
    try {
      val key = channel + "|" + call.file
      val p = players.getOrPut(key) { SceneAudioPlayer(scene, a) }
      p.stop()
      p.setPitch(call.pitch)
      p.play(pos, (call.volume * volume * MASTER).coerceIn(0f, 1f), false)
    } catch (t: Throwable) {
      Log.e(TAG, "play ${call.file} failed", t)
    }
  }

  private var stepToggle = false

  fun footstep(pos: Vector3, weight: Float, pitch: Float) {
    stepToggle = !stepToggle
    val call = DinoCall(if (stepToggle) "stomp1.wav" else "stomp2.wav", pitch = pitch)
    play(call, pos, weight, "step" + (if (stepToggle) 1 else 2))
  }

  fun stopAll() {
    for (p in players.values) {
      try {
        p.stop()
      } catch (_: Throwable) {}
    }
  }
}
