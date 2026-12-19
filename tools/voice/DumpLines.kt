// 生成恐龙讲解录音清单：kotlinc -include-runtime -d dump.jar tools/voice/DumpLines.kt dino/.../DinoSpecies.kt dino/.../DinoNarration.kt
// java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -jar dump.jar > dino/src/main/assets/voice/lines.tsv
import io.github.xperia888.livingroom.dino.DinoNarration
import java.security.MessageDigest
fun main() {
  for ((l, t) in DinoNarration.allLines()) {
    val d = MessageDigest.getInstance("SHA-1").digest("$l|$t".toByteArray(Charsets.UTF_8))
    println(l + "\t" + d.joinToString("") { "%02x".format(it) }.substring(0, 12) + "\t" + t)
  }
}
