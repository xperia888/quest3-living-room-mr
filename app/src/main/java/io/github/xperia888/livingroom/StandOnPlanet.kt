// 文件位置：app/src/main/java/io/github/xperia888/livingroom/StandOnPlanet.kt
// 作用："站上星球"体验。
//   - 捏一下"站上去"按钮，再抓起一颗星球：脚下的地板变成这颗星球的地面（中间清楚、边缘慢慢淡出，还看得到客厅），
//     整个房间罩上这颗星球的天空颜色（火星是黄褐色，月球和水星是黑色），天上挂着从那里看到的太阳（离得越远越小）；
//   - 面前的牌子告诉你：在这里你的体重是地球上的百分之几、能跳多高、温度多少；
//   - 木星、土星、天王星、海王星没有可以站的地面：脚下是翻滚的云海；太阳脚下是发光翻滚的气体，牌子会解释。
// 数据来源：NASA Planetary Fact Sheet（表面重力、平均温度）。

package io.github.xperia888.livingroom

import android.graphics.Bitmap
import android.graphics.Color
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Pose
import com.meta.spatial.core.Quaternion
import com.meta.spatial.core.Vector3
import com.meta.spatial.runtime.SceneMesh
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

class StandOnPlanet(
    private val kit: SceneKit,
    /** 两只手的位置，以及是否正在捏合（或按着扳机） */
    private val hands: () -> List<Pair<Vector3, Boolean>>,
    private val speak: (String, String) -> Unit,
    private val say: (List<Pair<String, String>>) -> Unit,
) {

  private class World(
      val gravity: Float,
      val solid: Boolean,
      /** 天空颜色和不透明度 */
      val sky: Int,
      val zh: String,
      val en: String,
      /** 地面自己发光（太阳） */
      val glow: Boolean = false,
  )

  private val worlds =
      mapOf(
          "sun" to World(27.9f, false, Color.argb(110, 255, 150, 40),
              "其实太阳没有坚硬的地面，全是 5,500°C 的发光气体，在脚下翻滚。真实世界里，没有人能靠近太阳。", "The Sun has no solid ground. It's all glowing gas at 5,500°C, boiling under your feet. In real life, nobody could get close to the Sun.", glow = true),
          "mercury" to World(0.38f, true, Color.argb(120, 0, 0, 0),
              "水星没有空气，天空是黑色的，白天 430°C，晚上 −180°C。", "Mercury has no air, so the sky is black. Days are 430°C and nights are −180°C."),
          "venus" to World(0.90f, true, Color.argb(110, 210, 160, 60),
              "金星的空气又厚又热，有 465°C，气压是地球的 90 倍，天空是昏黄色的。", "Venus has thick, hot air: 465°C and 90 times Earth's air pressure. The sky is murky yellow."),
          "earth" to World(1.0f, true, Color.argb(0, 0, 0, 0),
              "这就是我们的家！空气、水和合适的温度，让地球充满生命。", "This is home! Air, water and just the right temperature make Earth full of life."),
          "moon" to World(0.165f, true, Color.argb(130, 0, 0, 0),
              "月球没有空气，天空是黑的，脚印可以保存几百万年。宇航员在这里一跳一跳地走路。", "The Moon has no air and a black sky. Footprints can last millions of years. Astronauts hop around here."),
          "mars" to World(0.38f, true, Color.argb(90, 200, 140, 80),
              "火星的天空是黄褐色的，日落却是蓝色的！平均温度 −65°C，空气很稀薄。", "Mars has a butterscotch sky but blue sunsets! It averages −65°C and the air is very thin."),
          "jupiter" to World(2.53f, false, Color.argb(80, 200, 160, 120),
              "木星没有可以站的地面！你会一直往下沉，掉进越来越热、越来越挤的气体里。", "Jupiter has no ground to stand on! You would sink deeper into hotter, denser gas."),
          "saturn" to World(1.07f, false, Color.argb(80, 220, 190, 130),
              "土星也没有地面，全是气体。它的密度比水还小，放进大浴缸能浮起来！", "Saturn has no ground either. It's less dense than water. It could float in a giant bathtub!"),
          "uranus" to World(0.89f, false, Color.argb(80, 140, 210, 220),
              "天王星没有地面，是冰冷的气体和冰组成的，大约 −195°C。", "Uranus has no ground. It is made of icy gas, about −195°C."),
          "neptune" to World(1.14f, false, Color.argb(90, 60, 100, 220),
              "海王星没有地面，风速每小时 2,000 千米，是太阳系里风最大的地方。", "Neptune has no ground. Its winds blow 2,000 km/h, the fastest in the Solar System."),
          "pluto" to World(0.063f, true, Color.argb(140, 0, 0, 10),
              "冥王星离太阳很远，太阳看起来只是一颗特别亮的星星，温度 −230°C。", "Pluto is so far that the Sun looks like a very bright star. It's −230°C here."),
      )

  /** 各星球离太阳的距离（AU），用来算天上太阳的大小 */
  private val au = mapOf("mercury" to 0.387f, "venus" to 0.723f, "earth" to 1f, "moon" to 1f, "mars" to 1.524f,
      "jupiter" to 5.2f, "saturn" to 9.58f, "uranus" to 19.2f, "neptune" to 30.05f, "pluto" to 39.5f)

  companion object {
    /** 地面大球的半径（米）：越小越能看出是圆的 */
    private const val GROUND_R = 3.5f
  }

  var selecting = false
    private set
  var standingOn: String? = null
    private set
  val active: Boolean
    get() = selecting || standingOn != null

  private var ground: Entity? = null
  private var groundRot = Quaternion()
  /** 拨动后的惯性：绕哪根轴、每秒转几度 */
  private var velAxis = Vector3(1f, 0f, 0f)
  private var velDeg = 0f
  private val lastHand = HashMap<Int, Vector3>()
  private var hint: SceneKit.TextBoard? = null
  private var sky: Entity? = null
  private var skyTex: FadeTexture? = null
  private var sunDisc: Entity? = null
  private var board: SceneKit.TextBoard? = null
  private var weight: SceneKit.TextBoard? = null
  private var feet = Vector3(0f)
  private var fade = 0f
  private var boardPos: Vector3? = null
  private var groundY = 0f
  private var version = 0

  fun canStand(id: String): Boolean = worlds.containsKey(id)

  /** 按钮：开始选星球 / 回到太空 */
  fun toggle(): Boolean {
    if (standingOn != null || selecting) {
      exit()
      return false
    }
    selecting = true
    val b = ensureBoard()
    b.message("抓起一颗星球，就能站到它上面去！", "Grab a planet to stand on it!")
    speak("抓起一颗星球，就能站到它上面去！", "Grab a planet to stand on it!")
    return true
  }

  private fun ensureBoard(): SceneKit.TextBoard =
      board ?: kit.TextBoard("stand/board", 0.62f, 0.62f * 400f / 1024f).also { board = it }

  /** 选好了星球。返回 false 表示不能站（太阳、系外行星） */
  fun enter(id: String, nameZh: String, nameEn: String, surface: Bitmap, head: Pose): Boolean {
    selecting = false
    val w = worlds[id]
    if (w == null) {
      val zh = "这颗星球太远了，我们还不知道它的地面是什么样。换一颗太阳系的星球试试！"
      val en = "This world is too far away to know its ground. Try a planet in our Solar System!"
      ensureBoard().message(zh, en)
      speak(zh, en)
      selecting = true
      return false
    }
    standingOn = id
    feet = Vector3(head.t.x, 0f, head.t.z)
    // 地面顶部比地板略低一点：Quest 的地板高度可能有几厘米误差，宁低勿高，免得脚被"埋"起来
    groundY = if (w.solid) -0.08f else -0.3f
    fade = 0f
    buildGround(surface, w)
    val zh = "你站在${nameZh}上！${w.zh}"
    val en = "You're standing on $nameEn! ${w.en}"
    ensureBoard().message(zh, en)
    say(listOf("你站在" to "You're standing on", nameZh to nameEn, "上！" to "", w.zh to w.en,
        "捏住手指往前后左右拨，地面就会转，好像你在星球上走路。" to "Pinch and swipe to turn the ground, like walking on the planet."))
    val pct = (w.gravity * 100f + 0.5f).toInt()
    val kg = 30f * w.gravity
    val jump = 1f / w.gravity
    val jumpZh = if (jump < 0.5f) "跳起来只有地球上的 1/${(w.gravity + 0.5f).toInt()} 高" else "能跳 ${fmt(jump)} 倍高"
    val jumpEn = if (jump < 0.5f) "jump only 1/${(w.gravity + 0.5f).toInt()} as high" else "jump ${fmt(jump)}× as high"
    val wzh = "体重：地球上的 $pct%（30 公斤的小朋友在这里是 ${fmt(kg)} 公斤）· $jumpZh"
    val wen = "Weight: $pct% of Earth (a 30 kg kid weighs ${fmt(kg)} kg here) · $jumpEn"
    val wb = weight ?: kit.TextBoard("stand/weight", 0.62f, 0.62f * 140f / 768f).also { weight = it }
    wb.set("$id") { Textures.noteTag(wzh, wen, width = 1536, height = 200) }
    val hb = hint ?: kit.TextBoard("stand/hint", 0.62f, 0.62f * 140f / 768f).also { hint = it }
    hb.set("hint") { Textures.noteTag("捏住手指往前后左右拨，地面就会转，好像你在星球上走路", "Pinch and swipe to turn the ground, like walking on the planet", width = 1536, height = 200) }
    return true
  }

  fun exit() {
    selecting = false
    standingOn = null
    for (e in listOfNotNull(ground, sky, sunDisc, board?.entity, weight?.entity, hint?.entity)) kit.setVisible(e, false)
  }

  private fun fmt(v: Float): String = if (v >= 10f) v.toInt().toString() else String.format(java.util.Locale.US, "%.1f", v)

  private fun buildGround(surface: Bitmap, w: World) {
    version++
    // 地面是一个半径 GROUND_R 米的大球（整颗星球的贴图），顶部刚好在脚下：
    // 往远处看地面是弯的，像站在一颗小星球上；捏住手指拨动，球就跟着转，好像自己在星球上走
    val g = ground ?: kit.plainEntity("mesh://kit/empty").also { ground = it }
    val uri = "mesh://stand/ground/$version"
    kit.activity.registerMeshCreator(uri) { _: Entity ->
      val tex = com.meta.spatial.runtime.SceneTexture(surface)
      val mat =
          if (w.glow) com.meta.spatial.runtime.SceneMaterial(tex, com.meta.spatial.runtime.AlphaMode.OPAQUE, com.meta.spatial.runtime.SceneMaterial.UNLIT_SHADER)
          else com.meta.spatial.runtime.SceneMaterial(tex, com.meta.spatial.runtime.AlphaMode.OPAQUE)
      mat.setRoughness(0.95f)
      SceneMesh.sphere(0.5f, mat)
    }
    g.setComponent(com.meta.spatial.toolkit.Mesh(android.net.Uri.parse(uri), com.meta.spatial.toolkit.MeshCollision.NoCollision))
    // 一开始让赤道朝上（贴图的两极在球的上下）
    groundRot = Quaternion(90f, 0f, 0f)
    velAxis = Vector3(1f, 0f, 0f)
    velDeg = 0f
    lastHand.clear()

    // 天空：罩住整个房间的半透明大球
    val skyColor = w.sky
    val st = FadeTexture.fromBitmap(Bitmap.createBitmap(16, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(skyColor) })
    val suri = "mesh://stand/sky/$version"
    kit.activity.registerMeshCreator(suri) { _: Entity -> SceneMesh.sphere(0.5f, kit.unlitMaterial(st.create())) }
    val s = sky ?: kit.plainEntity("mesh://kit/empty").also { sky = it }
    s.setComponent(com.meta.spatial.toolkit.Mesh(android.net.Uri.parse(suri), com.meta.spatial.toolkit.MeshCollision.NoCollision))
    skyTex = st

    if (sunDisc == null) {
      sunDisc =
          kit.fadeQuad(
              "stand/sun",
              FadeTexture(128, 1f) { x, y ->
                val r = sqrt(x * x + y * y)
                val core = if (r < 0.18f) 1f else exp(-(r - 0.18f) * 9f)
                Color.argb((core.coerceIn(0f, 1f) * 255).toInt(), 255, 248, 225)
              },
          )
    }
  }

  private fun bilinear(px: IntArray, w: Int, h: Int, x: Float, y: Float): Int {
    val x0 = x.toInt().coerceIn(0, w - 1)
    val y0 = y.toInt().coerceIn(0, h - 1)
    val x1 = min(w - 1, x0 + 1)
    val y1 = min(h - 1, y0 + 1)
    val fx = x - x0
    val fy = y - y0
    fun ch(c: Int, s: Int) = (c shr s) and 0xFF
    fun mix(s: Int): Int {
      val a = ch(px[y0 * w + x0], s) * (1 - fx) + ch(px[y0 * w + x1], s) * fx
      val b = ch(px[y1 * w + x0], s) * (1 - fx) + ch(px[y1 * w + x1], s) * fx
      return (a * (1 - fy) + b * fy).toInt()
    }
    return Color.rgb(mix(16), mix(8), mix(0))
  }

  /**
   * 捏住手指（或按扳机）前后左右拨：地面跟着手转（像用手拨地球仪），松手后带一点惯性慢慢停下。
   * 气态行星没有地面：云海自己慢慢流动。
   */
  private fun updateDrag(dt: Float, id: String) {
    var dragging = false
    val hs = hands()
    for ((i, h) in hs.withIndex()) {
      val (pos, pinch) = h
      if (!pinch || pos.y > 1.6f) {
        lastHand.remove(i)
        continue
      }
      val prev = lastHand[i]
      lastHand[i] = pos
      if (prev == null || dt <= 0f) continue
      val d = Vector3(pos.x - prev.x, 0f, pos.z - prev.z)
      val len = d.length()
      if (len < 1e-5f || len > 0.3f) continue
      // 手移动 10 cm，地面在脚下滑过约 30 cm
      val deg = len * 3f / GROUND_R * 57.3f
      val axis = SceneKit.UP.cross(d * (1f / len)).normalize()
      groundRot = (Quaternion.fromAxisAngle(axis, deg) * groundRot).normalize()
      velAxis = axis
      velDeg = deg / dt
      dragging = true
    }
    if (!dragging) {
      if (worlds[id]?.solid == false) {
        // 云海慢慢流动
        velAxis = Vector3(0f, 0f, 1f)
        velDeg = max(velDeg * exp(-1.5f * dt), 1.2f)
      } else {
        velDeg *= exp(-1.8f * dt)
      }
      if (abs(velDeg) > 0.01f) groundRot = (Quaternion.fromAxisAngle(velAxis, velDeg.coerceIn(-90f, 90f) * dt) * groundRot).normalize()
    }
  }

  fun tick(dt: Float, head: Pose, elapsed: Float) {
    val b = board
    if (!active || b == null) return
    // 牌子飘在视线前方偏下，慢慢跟随
    val fwd = RoomPlacement.flatForward(head)
    val target = head.t + fwd * 0.85f + SceneKit.UP * -0.05f
    val cur = boardPos?.lerp(target, 1f - exp(-2.5f * dt)) ?: target
    boardPos = cur
    kit.setVisible(b.entity, true)
    kit.place(b.entity, cur, kit.facing(cur, head))
    val id = standingOn ?: run {
      weight?.let { kit.setVisible(it.entity, false) }
      return
    }
    fade = min(1f, fade + dt / 1.2f)
    skyTex?.setFade(fade)
    val g = ground ?: return
    kit.setVisible(g, true)
    updateDrag(dt, id)
    val center = Vector3(feet.x, groundY - GROUND_R, feet.z)
    // 出现时从脚下慢慢升上来
    val rise = (1f - fade) * 0.6f
    kit.place(g, center + SceneKit.UP * -rise, groundRot, GROUND_R * 2f)
    sky?.let {
      kit.setVisible(it, true)
      kit.place(it, Vector3(head.t.x, head.t.y, head.t.z), Quaternion(), 14f)
    }
    hint?.let {
      kit.setVisible(it.entity, true)
      val hp = cur + SceneKit.UP * -0.235f
      kit.place(it.entity, hp, kit.facing(hp, head))
    }
    weight?.let {
      kit.setVisible(it.entity, true)
      val wp = cur + SceneKit.UP * -0.17f
      kit.place(it.entity, wp, kit.facing(wp, head))
    }
    sunDisc?.let {
      kit.setVisible(it, id != "sun")
      // 天上的太阳：在地球上看约 0.5°，离太阳越远越小（最小也画成一个亮点）
      val dist = 6f
      val ang = 0.0093f / (au[id] ?: 1f)
      val d = max(0.03f, dist * ang * 6f)
      val dir = Vector3(cos(0.6f) * 0.7f, sin(0.6f), -cos(0.6f) * 0.7f).normalize()
      val p = head.t + dir * dist
      kit.place(it, p, kit.billboard(p, head), d)
    }
  }
}
