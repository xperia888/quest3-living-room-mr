// 文件位置：app/src/main/java/io/github/xperia888/livingroom/Narrator.kt
// 作用：中英双语语音讲解。
//   Quest 头显的系统朗读引擎被 Meta 关掉了（日志：TTS disabled by MobileConfig），所以讲解改成
//   播放提前录好的语音文件：app/src/main/assets/voice/zh/<编号>.m4a 和 voice/en/<编号>.m4a（也认 .wav）。
//   编号 = 这句话文字的 SHA-1 前 12 位，录音清单在 assets/voice/lines.tsv（用 scripts/extract_voice_lines.py 生成），
//   录音用 scripts/gen-voice.ps1 在 Windows 电脑上生成。
//   找不到录音时，如果系统朗读引擎能用，就用系统朗读；都不行就只显示文字。

package io.github.xperia888.livingroom

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.util.Log
import java.security.MessageDigest
import java.util.Locale

class Narrator(context: Context) {
  companion object {
    private const val TAG = "LivingRoomVoice"

    /** 一句话的录音编号（Python 生成清单时用同样的算法） */
    fun key(lang: String, text: String): String {
      val d = MessageDigest.getInstance("SHA-1").digest("$lang|$text".toByteArray(Charsets.UTF_8))
      return d.joinToString("") { "%02x".format(it) }.substring(0, 12)
    }
  }

  enum class Lang(val code: String) { ZH("zh"), EN("en") }

  private val app = context.applicationContext
  var lang = Lang.ZH
    private set

  /** assets/voice/zh、voice/en 里有哪些录音：编号 → 文件名（.m4a 或 .wav） */
  private val clips = HashMap<Lang, Map<String, String>>()
  private var player: MediaPlayer? = null
  private val queue = ArrayDeque<String>()

  private var tts: TextToSpeech? = null
  @Volatile private var ttsReady = false
  private val ttsLang = HashMap<Lang, Boolean>()

  init {
    for (l in Lang.values()) {
      clips[l] =
          try {
            (app.assets.list("voice/${l.code}") ?: emptyArray()).associateBy { it.substringBefore('.') }
          } catch (t: Throwable) {
            emptyMap()
          }
    }
    Log.i(TAG, "voice clips zh=${clips[Lang.ZH]?.size} en=${clips[Lang.EN]?.size}")
    // 系统朗读只是备用（Quest 上目前被关掉了）
    try {
      tts =
          TextToSpeech(app) { status ->
            val t = tts
            if (status == TextToSpeech.SUCCESS && t != null) {
              try {
                ttsLang[Lang.ZH] = t.isLanguageAvailable(Locale.SIMPLIFIED_CHINESE) >= TextToSpeech.LANG_AVAILABLE
                ttsLang[Lang.EN] = t.isLanguageAvailable(Locale.US) >= TextToSpeech.LANG_AVAILABLE
                ttsReady = true
                Log.i(TAG, "TTS engine=${t.defaultEngine} zh=${ttsLang[Lang.ZH]} en=${ttsLang[Lang.EN]}")
              } catch (e: Throwable) {
                Log.w(TAG, "TTS setup failed", e)
              }
            }
          }
    } catch (t: Throwable) {
      Log.w(TAG, "TTS create failed", t)
    }
  }

  /** 当前语言能不能出声（有录音或系统朗读可用） */
  fun isReady(): Boolean = clips[lang]?.isNotEmpty() == true || (ttsReady && ttsLang[lang] == true)

  /** 还在说话吗（录音还没放完） */
  fun isBusy(): Boolean = player != null || queue.isNotEmpty() || (try { tts?.isSpeaking == true } catch (t: Throwable) { false })

  fun toggle(): Lang {
    lang = if (lang == Lang.ZH) Lang.EN else Lang.ZH
    return lang
  }

  fun speak(zh: String, en: String) = say(listOf(zh to en))

  /** 正在讲的这段属于谁（比如某颗星球）；同一个东西重复触发时不从头再讲 */
  private var currentTag: String? = null

  /**
   * tag：这段讲解属于谁，正在讲同一个 tag 时忽略（抓取状态抖动、重复抓同一颗星球不会把讲解打断重来）；
   * queue = true：正在讲别的就排在后面，不打断。
   */
  fun say(parts: List<Pair<String, String>>, tag: String? = null, queue: Boolean = false) {
    if (tag != null && tag == currentTag && isBusy()) return
    if (queue && isBusy()) {
      val texts = parts.map { if (lang == Lang.ZH) it.first else it.second }.filter { it.isNotBlank() }
      val have = clips[lang]?.keys ?: emptySet()
      texts.map { key(lang.code, it) }.filter { it in have }.forEach { this.queue.addLast(it) }
      return
    }
    currentTag = tag
    sayNow(parts)
  }

  /**
   * 连着读几段（每段是一对中英文）。某一种语言写空字符串就表示这种语言不读这一段，
   * 例如 ("你站在", "You're standing on"), ("火星", "Mars"), ("上！", "")。
   */
  private fun sayNow(parts: List<Pair<String, String>>) {
    val texts = parts.map { if (lang == Lang.ZH) it.first else it.second }.filter { it.isNotBlank() }
    if (texts.isEmpty()) return
    val have = clips[lang]?.keys ?: emptySet()
    val keys = texts.map { key(lang.code, it) }
    stop()
    if (keys.all { it in have }) {
      queue.addAll(keys)
      playNext()
      return
    }
    val missing = texts.filterIndexed { i, _ -> keys[i] !in have }
    Log.w(TAG, "missing voice clips (${lang.code}): $missing")
    if (ttsReady && ttsLang[lang] == true) {
      try {
        tts?.language = if (lang == Lang.ZH) Locale.SIMPLIFIED_CHINESE else Locale.US
        tts?.speak(texts.joinToString(" "), TextToSpeech.QUEUE_FLUSH, null, "n${System.nanoTime()}")
      } catch (t: Throwable) {
        Log.w(TAG, "speak failed", t)
      }
    } else {
      // 有录音的部分照样读
      queue.addAll(keys.filter { it in have })
      playNext()
    }
  }

  private fun playNext() {
    val k = queue.removeFirstOrNull() ?: return
    try {
      val file = clips[lang]?.get(k) ?: return playNext()
      val afd = app.assets.openFd("voice/${lang.code}/$file")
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
      playNext()
    }
  }

  fun stop() {
    queue.clear()
    try {
      player?.let {
        it.stop()
        it.release()
      }
    } catch (_: Throwable) {}
    player = null
    try {
      tts?.stop()
    } catch (_: Throwable) {}
  }

  fun shutdown() {
    stop()
    try {
      tts?.shutdown()
    } catch (_: Throwable) {}
  }
}
