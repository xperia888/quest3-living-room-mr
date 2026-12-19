// 文件位置：dino/src/main/java/io/github/xperia888/livingroom/dino/BreakReminder.kt
// 作用：保护眼睛的休息提醒（恐龙博物馆自己的一份，和太阳系的规则一样）。
//   - 每玩 15 分钟：恐龙停下来，显示 20 秒"休息一下"的提示；
//   - 一共玩满 30 分钟：展台和恐龙收起来，提示今天就玩到这里；
//   - 摘下头显超过 3 分钟再回来：15 分钟重新计时；超过 60 分钟：整个时长重新计算。

package io.github.xperia888.livingroom.dino

class BreakReminder(
    private val breakEverySec: Float = 15 * 60f,
    private val breakShowSec: Float = 20f,
    private val sessionLimitSec: Float = 30 * 60f,
) {
  enum class State {
    PLAYING,
    BREAK,
    SESSION_OVER,
  }

  var state = State.PLAYING
    private set

  private var sessionSec = 0f
  private var sinceBreakSec = 0f
  private var breakLeftSec = 0f
  private var pausedAtMs = 0L

  /** 每帧调用。返回 true 表示状态刚刚发生了变化。 */
  fun tick(dt: Float): Boolean {
    val before = state
    when (state) {
      State.PLAYING -> {
        sessionSec += dt
        sinceBreakSec += dt
        if (sessionSec >= sessionLimitSec) {
          state = State.SESSION_OVER
        } else if (sinceBreakSec >= breakEverySec) {
          state = State.BREAK
          breakLeftSec = breakShowSec
        }
      }
      State.BREAK -> {
        breakLeftSec -= dt
        if (breakLeftSec <= 0f) {
          sinceBreakSec = 0f
          state = State.PLAYING
        }
      }
      State.SESSION_OVER -> Unit
    }
    return state != before
  }

  fun onPause() {
    pausedAtMs = System.currentTimeMillis()
  }

  /** 返回 true 表示状态被重置了。 */
  fun onResume(): Boolean {
    if (pausedAtMs == 0L) return false
    val awayMin = (System.currentTimeMillis() - pausedAtMs) / 60000f
    pausedAtMs = 0L
    val before = state
    if (awayMin >= 60f) {
      sessionSec = 0f
      sinceBreakSec = 0f
      state = State.PLAYING
    } else if (awayMin >= 3f) {
      sinceBreakSec = 0f
      if (state == State.BREAK) state = State.PLAYING
    }
    return state != before
  }
}
