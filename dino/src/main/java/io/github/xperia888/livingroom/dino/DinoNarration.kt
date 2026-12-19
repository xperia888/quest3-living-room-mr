// 文件位置：dino/src/main/java/io/github/xperia888/livingroom/dino/DinoNarration.kt
// 作用：每种恐龙的语音讲解词（中英文各一套，一句一段）。
//   录音清单 dino/src/main/assets/voice/lines.tsv 由 tools/voice/dump_lines.kts 按这里的文字生成，
//   录音用 tools/voice/gen_voice_dino.py（Kokoro 神经网络语音）录好放在 assets/voice/zh、voice/en。
//   改了这里或 DinoSpecies.kt 里的文字，就要重新生成清单并补录。

package io.github.xperia888.livingroom.dino

object DinoNarration {
  /** 英文里的"68–66"读成 "68 to 66"，别的长破折号当逗号 */
  private fun en(t: String): String = t.replace(Regex("(\\d)\\s*–\\s*(\\d)"), "$1 to $2").replace(" – ", ", ").replace("–", ", ")

  private fun fmtLen(m: Float): String = if (m >= 2f) "%.0f".format(m) else "%.1f".format(m).removeSuffix(".0")

  /** 讲解：每段是 (中文, 英文) */
  fun parts(s: DinoSpecies): List<Pair<String, String>> {
    val out = ArrayList<Pair<String, String>>()
    out += "这是${s.nameZh}。" to "This is ${s.nameEn}."
    out += "它生活在${s.eraZh}，化石发现于${s.placeZh}。" to en("It lived in the ${s.eraEn}.")
    val dietEn = s.dietEn.lowercase().let { if (it.startsWith("a") || it.startsWith("e") || it.startsWith("i") || it.startsWith("o")) "an $it" else "a $it" }
    out += "${if (s.flyer) "" else "体长"}${s.lengthText}，体重${s.weightText}，${s.dietZh}。" to
        (if (s.flyer) "It was $dietEn." else "It was about ${fmtLen(s.lengthM)} meter${if (fmtLen(s.lengthM) == "1") "" else "s"} long, and it was $dietEn.")
    for (i in s.factsZh.indices) out += s.factsZh[i] to en(s.factsEn.getOrElse(i) { "" })
    return out
  }

  /** 所有要录音的句子：(语言, 文字) */
  fun allLines(): List<Pair<String, String>> =
      DinoCatalog.ALL.flatMap { s -> parts(s).flatMap { listOf("zh" to it.first, "en" to it.second) } }.filter { it.second.isNotBlank() }.distinct()
}
