// 文件位置：app/src/main/java/io/github/xperia888/livingroom/Narrator.kt
// 作用：中英双语语音讲解。用 Android 自带的文字转语音（TextToSpeech），不需要下载音频文件。
//      捏一下"中/EN"按钮切换语言；拿起星球时朗读名字和一条小知识，问答时朗读题目。
//      如果头显上没有对应语言的语音引擎，isReady() 返回 false，界面上只显示文字。

package io.github.xperia888.livingroom

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

class Narrator(context: Context) {
  companion object {
    private const val TAG = "LivingRoomVoice"
  }

  enum class Lang { ZH, EN }

  var lang = Lang.ZH
    private set
  private var tts: TextToSpeech? = null
  @Volatile private var engineReady = false
  private val supported = HashMap<Lang, Boolean>()
  private var pending: Pair<String, String>? = null

  init {
    try {
      tts =
          TextToSpeech(context.applicationContext) { status ->
            engineReady = status == TextToSpeech.SUCCESS
            val t = tts
            if (engineReady && t != null) {
              try {
                Log.i(TAG, "TTS engine=${t.defaultEngine} engines=${t.engines.map { it.name }}")
                supported[Lang.ZH] = t.isLanguageAvailable(Locale.SIMPLIFIED_CHINESE) >= TextToSpeech.LANG_AVAILABLE
                supported[Lang.EN] = t.isLanguageAvailable(Locale.US) >= TextToSpeech.LANG_AVAILABLE
                Log.i(TAG, "TTS zh=${supported[Lang.ZH]} en=${supported[Lang.EN]}")
                applyLanguage()
                pending?.let { speak(it.first, it.second) }
                pending = null
              } catch (e: Throwable) {
                Log.w(TAG, "TTS setup failed", e)
              }
            } else {
              Log.w(TAG, "TTS not available on this device (status=$status)")
            }
          }
    } catch (t: Throwable) {
      Log.w(TAG, "TTS create failed", t)
    }
  }

  /** 当前语言能不能朗读 */
  fun isReady(): Boolean = engineReady && supported[lang] == true

  fun toggle(): Lang {
    lang = if (lang == Lang.ZH) Lang.EN else Lang.ZH
    applyLanguage()
    return lang
  }

  private fun applyLanguage() {
    try {
      tts?.language = if (lang == Lang.ZH) Locale.SIMPLIFIED_CHINESE else Locale.US
      // 给孩子听：稍慢一点
      tts?.setSpeechRate(if (lang == Lang.ZH) 0.95f else 0.9f)
    } catch (t: Throwable) {
      Log.w(TAG, "setLanguage failed", t)
    }
  }

  /** 按当前语言朗读（打断上一句） */
  fun speak(zh: String, en: String) {
    if (!engineReady) {
      pending = zh to en
      return
    }
    if (supported[lang] != true) return
    try {
      tts?.speak(if (lang == Lang.ZH) zh else en, TextToSpeech.QUEUE_FLUSH, null, "n${System.nanoTime()}")
    } catch (t: Throwable) {
      Log.w(TAG, "speak failed", t)
    }
  }

  fun stop() {
    try {
      tts?.stop()
    } catch (_: Throwable) {}
  }

  fun shutdown() {
    try {
      tts?.shutdown()
    } catch (_: Throwable) {}
  }
}
