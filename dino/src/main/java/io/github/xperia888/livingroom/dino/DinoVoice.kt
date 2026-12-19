// 文件位置：dino/src/main/java/io/github/xperia888/livingroom/dino/DinoVoice.kt
// 作用：恐龙的语音讲解（中文 / 英文 / 关）。
//   Quest 的系统朗读被 Meta 关掉了，所以播放提前录好的 Kokoro 神经网络语音：
//   dino/src/main/assets/voice/zh/<编号>.ogg、voice/en/<编号>.ogg，编号 = SHA-1("语言|文字") 的前 12 位
//   （清单 voice/lines.tsv，生成方法见 DinoNarration.kt 开头）。

package io.github.xperia888.livingroom.dino

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import java.security.MessageDigest

class DinoVoice(context: Context) {
  companion object {
    private const val TAG = "DinoVoice"

    fun key(lang: String, text: String): String {
      val d = MessageDigest.getInstance("SHA-1").digest("$lang|$text".toByteArray(Charsets.UTF_8))
      return d.joinToString("") { "%02x".format(it) }.substring(0, 12)
    }
  }

  enum class Mode { ZH, EN, OFF }

  private val app = context.applicationContext
  var mode = Mode.ZH
    private set

  private val clips = HashMap<String, Map<String, String>>()
  private var player: MediaPlayer? = null
  private val queue = ArrayDeque<String>()
  private var queueLang = "zh"
  private var currentTag: String? = null

  init {
    for (l in listOf("zh", "en")) {
      clips[l] =
          try {
            (app.assets.list("voice/$l") ?: emptyArray()).associateBy { it.substringBefore('.') }
          } catch (t: Throwable) {
            emptyMap()
          }
    }
    Log.i(TAG, "voice clips zh=${clips["zh"]?.size} en=${clips["en"]?.size}")
  }

  fun isBusy(): Boolean = player != null || queue.isNotEmpty()

  /** 中文 → 英文 → 关 → 中文 */
  fun cycle(): Mode {
    mode = Mode.values()[(mode.ordinal + 1) % Mode.values().size]
    stop()
    return mode
  }

  /** 讲一段（每句是 中文 to 英文）；tag 相同且正在讲时不从头再讲 */
  fun say(parts: List<Pair<String, String>>, tag: String? = null) {
    if (mode == Mode.OFF) return
    if (tag != null && tag == currentTag && isBusy()) return
    val lang = if (mode == Mode.ZH) "zh" else "en"
    val have = clips[lang] ?: emptyMap()
    val keys = parts.map { if (lang == "zh") it.first else it.second }.filter { it.isNotBlank() }.map { key(lang, it) }
    val missing = keys.count { it !in have }
    if (missing > 0) Log.w(TAG, "missing $missing voice clips ($lang) for $tag")
    stop()
    currentTag = tag
    queueLang = lang
    queue.addAll(keys.filter { it in have })
    playNext()
  }

  private fun playNext() {
    val k = queue.removeFirstOrNull() ?: return
    try {
      val file = clips[queueLang]?.get(k) ?: return playNext()
      val afd = app.assets.openFd("voice/$queueLang/$file")
      val mp = MediaPlayer()
      mp.setAudioAttributes(
          AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
      )
      mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
      afd.close()
      mp.setOnCompletionListener {
        it.release()
        if (player === it) player = null
        playNext()
      }
      mp.setOnErrorListener { p, what, extra ->
        Log.w(TAG, "clip $k error $what/$extra")
        p.release()
        if (player === p) player = null
        playNext()
        true
      }
      mp.prepare()
      mp.start()
      player = mp
    } catch (t: Throwable) {
      Log.w(TAG, "play $k failed", t)
      player = null
      playNext()
    }
  }

  fun stop() {
    queue.clear()
    currentTag = null
    try {
      player?.let {
        it.stop()
        it.release()
      }
    } catch (_: Throwable) {}
    player = null
  }
}
