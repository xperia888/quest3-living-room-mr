// 文件位置：dino/src/main/java/io/github/xperia888/livingroom/dino/DinoSpecies.kt
// 作用：恐龙博物馆里每种恐龙的资料：
//   - 模型文件、动画编号、模型本身的尺寸（用来换算成真实大小）；
//   - 真实的体长、体重、年代、产地、食性；
//   - 给孩子看的 3 条小知识（中英文）；
//   - 叫声、走路速度。
//
// 数据来源见仓库根目录 CREDITS.md 的"科学数据"部分。体长、体重取常见的科普数值，
// 不同研究的估计会有出入，所以写成"约"。

package io.github.xperia888.livingroom.dino

/** 一条叫声：音频文件（assets/audio/dino/ 下）+ 音调（1 = 原声，<1 更低沉） */
data class DinoCall(val file: String, val pitch: Float = 1f, val volume: Float = 1f)

data class DinoSpecies(
    val id: String,
    val nameZh: String,
    val nameEn: String,
    /** 学名（拉丁文） */
    val scientific: String,
    /** assets 里的模型路径 */
    val model: String,
    // ---- 模型里的动画编号（glb 文件里 animations 数组的顺序）----
    val animIdle: Int,
    val animWalk: Int,
    val animRun: Int,
    val animRoar: Int,
    // ---- 模型尺寸（模型自身单位，用 Blender 导出时的大小）----
    /** 模型从尾巴尖到鼻子尖的长度 */
    val modelLength: Float,
    /** 模型最高点（站立姿势） */
    val modelTop: Float,
    /** 模型臀部（髋关节）高度 */
    val modelHip: Float,
    /** 模型左右宽度 */
    val modelWidth: Float,
    /** 模型原点到鼻子尖的距离（模型朝 +Z 方向） */
    val modelFront: Float,
    /** 模型原点到尾巴尖的距离 */
    val modelBack: Float,
    // ---- 真实数据 ----
    /** 真实体长（米），按这个换算缩放比例 */
    val lengthM: Float,
    val lengthText: String,
    val weightText: String,
    val eraZh: String,
    val eraEn: String,
    val placeZh: String,
    val dietZh: String,
    val dietEn: String,
    val factsZh: List<String>,
    val factsEn: List<String>,
    // ---- 行为 ----
    /** 走路速度（米/秒，真实大小时） */
    val walkSpeed: Float,
    val roars: List<DinoCall>,
    /** 平时偶尔发出的小声音（喘气、哼哼） */
    val murmurs: List<DinoCall>,
    /** 是否有沉重的脚步声 */
    val heavySteps: Boolean,
    /** 每走一米大约几步（用于脚步声） */
    val stepsPerMeter: Float,
    /** 迷你模型（展台上的小恐龙）的长度（米） */
    val miniLength: Float = 0.16f,
    /** 名牌底色 */
    val color: Int,
) {
  /** 不带骨骼动画的静态模型（展台上的小恐龙用），在 assets/models/dinos/static/ 下 */
  val staticModel: String
    get() = model.replace("models/dinos/", "models/dinos/static/")

  /** 真实大小时的缩放比例 */
  val realScale: Float
    get() = lengthM / modelLength
}

object DinoCatalog {
  val TREX =
      DinoSpecies(
          id = "trex",
          nameZh = "霸王龙",
          nameEn = "Tyrannosaurus rex",
          scientific = "Tyrannosaurus rex",
          model = "models/dinos/trex.glb",
          animIdle = 2,
          animWalk = 5,
          animRun = 4,
          animRoar = 0,
          modelLength = 31.03f,
          modelTop = 15.22f,
          modelHip = 9.44f,
          modelWidth = 7.96f,
          modelFront = 14.43f,
          modelBack = 16.6f,
          lengthM = 12f,
          lengthText = "约 12 米",
          weightText = "约 8 吨",
          eraZh = "白垩纪晚期，约 6800 万～6600 万年前",
          eraEn = "Late Cretaceous, 68–66 million years ago",
          placeZh = "北美洲",
          dietZh = "吃肉",
          dietEn = "Meat-eater",
          factsZh =
              listOf(
                  "最大的牙齿连牙根约 30 厘米长，像一根大香蕉！",
                  "它的咬合力是陆地动物里最强的之一，能咬碎骨头。",
                  "小手臂只有约 1 米长，但肌肉很有力气。",
              ),
          factsEn =
              listOf(
                  "Its biggest teeth, with roots, were about 30 cm long – like a banana!",
                  "One of the strongest bites of any land animal ever.",
                  "Its short arms were only about 1 m long, but very strong.",
              ),
          walkSpeed = 1.3f,
          roars = listOf(DinoCall("rex_roar1.wav"), DinoCall("rex_roar2.wav")),
          murmurs = listOf(DinoCall("rex_huff1.wav", volume = 0.7f), DinoCall("rex_growl1.wav", volume = 0.6f)),
          heavySteps = true,
          stepsPerMeter = 0.55f,
          color = 0xFF8A4B22.toInt(),
      )

  val TRICERATOPS =
      DinoSpecies(
          id = "triceratops",
          nameZh = "三角龙",
          nameEn = "Triceratops",
          scientific = "Triceratops horridus",
          model = "models/dinos/triceratops.glb",
          animIdle = 2,
          animWalk = 5,
          animRun = 4,
          animRoar = 0,
          modelLength = 20.34f,
          modelTop = 9.34f,
          modelHip = 6.1f,
          modelWidth = 5.84f,
          modelFront = 9.01f,
          modelBack = 11.33f,
          lengthM = 9f,
          lengthText = "约 9 米",
          weightText = "约 6～12 吨",
          eraZh = "白垩纪晚期，约 6800 万～6600 万年前",
          eraEn = "Late Cretaceous, 68–66 million years ago",
          placeZh = "北美洲",
          dietZh = "吃植物",
          dietEn = "Plant-eater",
          factsZh =
              listOf(
                  "头上有三只角，额头上的两只角能长到约 1 米长。",
                  "它和霸王龙生活在同一个时代、同一个地方。",
                  "嘴巴像鹦鹉的嘴，能咬断很硬的植物。",
              ),
          factsEn =
              listOf(
                  "Three horns! The two above its eyes grew up to about 1 m long.",
                  "It lived at the same time and place as T. rex.",
                  "Its beak, like a parrot's, could snip tough plants.",
              ),
          walkSpeed = 1.0f,
          roars = listOf(DinoCall("trike_bellow1.wav", pitch = 0.8f)),
          murmurs = listOf(DinoCall("trike_snort1.wav", pitch = 0.85f, volume = 0.7f), DinoCall("breath.wav", pitch = 0.7f, volume = 0.6f)),
          heavySteps = true,
          stepsPerMeter = 0.8f,
          color = 0xFF6A5A7A.toInt(),
      )

  val APATOSAURUS =
      DinoSpecies(
          id = "apatosaurus",
          nameZh = "迷惑龙",
          nameEn = "Apatosaurus",
          scientific = "Apatosaurus ajax",
          model = "models/dinos/apatosaurus.glb",
          animIdle = 1,
          animWalk = 4,
          animRun = 3,
          animRoar = 0,
          modelLength = 49.74f,
          modelTop = 11.6f,
          modelHip = 9.03f,
          modelWidth = 5.62f,
          modelFront = 23.16f,
          modelBack = 26.58f,
          lengthM = 22f,
          lengthText = "约 21～23 米",
          weightText = "约 20 吨",
          eraZh = "侏罗纪晚期，约 1 亿 5200 万～1 亿 5100 万年前",
          eraEn = "Late Jurassic, about 152–151 million years ago",
          placeZh = "北美洲",
          dietZh = "吃植物",
          dietEn = "Plant-eater",
          factsZh =
              listOf(
                  "它差不多有两辆公交车那么长，客厅根本装不下，身体有一部分在墙外面！",
                  "名字的意思是\"迷惑人的蜥蜴\"，因为它的一些骨头很像另一种动物，把科学家都骗了。",
                  "它吃树叶时几乎不嚼，直接整口吞下去。",
              ),
          factsEn =
              listOf(
                  "As long as two buses – too big for your room, part of it is outside the wall!",
                  "Its name means \"deceptive lizard\": some of its bones fooled scientists.",
                  "It swallowed leaves almost without chewing.",
              ),
          walkSpeed = 1.0f,
          roars = listOf(DinoCall("grazer_call1.wav", pitch = 0.55f), DinoCall("grazer_call2.wav", pitch = 0.5f)),
          murmurs = listOf(DinoCall("breath.wav", pitch = 0.5f, volume = 0.7f)),
          heavySteps = true,
          stepsPerMeter = 0.45f,
          color = 0xFF5C5A3A.toInt(),
      )

  val STEGOSAURUS =
      DinoSpecies(
          id = "stegosaurus",
          nameZh = "剑龙",
          nameEn = "Stegosaurus",
          scientific = "Stegosaurus stenops",
          model = "models/dinos/stegosaurus.glb",
          animIdle = 2,
          animWalk = 5,
          animRun = 4,
          animRoar = 0,
          modelLength = 23.06f,
          modelTop = 10.51f,
          modelHip = 6.44f,
          modelWidth = 4.7f,
          modelFront = 7.68f,
          modelBack = 15.38f,
          lengthM = 9f,
          lengthText = "约 9 米",
          weightText = "约 5 吨",
          eraZh = "侏罗纪晚期，约 1 亿 5500 万～1 亿 4500 万年前",
          eraEn = "Late Jurassic, 155–145 million years ago",
          placeZh = "北美洲、欧洲",
          dietZh = "吃植物",
          dietEn = "Plant-eater",
          factsZh =
              listOf(
                  "背上有两排大骨板，最大的约 60 厘米高。",
                  "尾巴上有 4 根尖刺，用来保护自己。",
                  "剑龙离霸王龙的年代，比霸王龙离我们还要远！",
              ),
          factsEn =
              listOf(
                  "Two rows of big plates on its back – the largest about 60 cm tall.",
                  "Four sharp spikes on its tail kept it safe.",
                  "Stegosaurus lived longer before T. rex than T. rex lived before us!",
              ),
          walkSpeed = 0.8f,
          roars = listOf(DinoCall("grazer_call2.wav", pitch = 0.7f)),
          murmurs = listOf(DinoCall("trike_snort1.wav", pitch = 1.0f, volume = 0.6f)),
          heavySteps = true,
          stepsPerMeter = 0.9f,
          color = 0xFF7A5A2E.toInt(),
      )

  val PARASAUROLOPHUS =
      DinoSpecies(
          id = "parasaurolophus",
          nameZh = "副栉龙",
          nameEn = "Parasaurolophus",
          scientific = "Parasaurolophus walkeri",
          model = "models/dinos/parasaurolophus.glb",
          animIdle = 2,
          animWalk = 5,
          animRun = 4,
          animRoar = 0,
          modelLength = 12.49f,
          modelTop = 5.97f,
          modelHip = 3.0f,
          modelWidth = 1.96f,
          modelFront = 4.7f,
          modelBack = 7.79f,
          lengthM = 9.5f,
          lengthText = "约 9.5 米",
          weightText = "约 2.5 吨",
          eraZh = "白垩纪晚期，约 7600 万～7300 万年前",
          eraEn = "Late Cretaceous, 76–73 million years ago",
          placeZh = "北美洲",
          dietZh = "吃植物",
          dietEn = "Plant-eater",
          factsZh =
              listOf(
                  "头上长长的冠是空心的，像个喇叭，能发出低沉的叫声。",
                  "嘴巴扁扁的像鸭子嘴，属于\"鸭嘴龙\"家族。",
                  "它可以两条腿走路，也可以四条腿一起走。",
              ),
          factsEn =
              listOf(
                  "Its long crest was hollow, like a trumpet, for deep calls.",
                  "A flat, duck-like bill: it's a \"duck-billed\" dinosaur.",
                  "It could walk on two legs or on all four.",
              ),
          walkSpeed = 1.2f,
          roars = listOf(DinoCall("grazer_call1.wav", pitch = 0.75f)),
          murmurs = listOf(DinoCall("breath.wav", pitch = 0.9f, volume = 0.6f)),
          heavySteps = true,
          stepsPerMeter = 0.8f,
          color = 0xFF4E6B4A.toInt(),
      )

  val VELOCIRAPTOR =
      DinoSpecies(
          id = "velociraptor",
          nameZh = "伶盗龙",
          nameEn = "Velociraptor",
          scientific = "Velociraptor mongoliensis",
          model = "models/dinos/velociraptor.glb",
          animIdle = 2,
          animWalk = 5,
          animRun = 4,
          animRoar = 0,
          modelLength = 13.27f,
          modelTop = 5.46f,
          modelHip = 3.0f,
          modelWidth = 2.64f,
          modelFront = 5.16f,
          modelBack = 8.11f,
          lengthM = 2f,
          lengthText = "约 2 米（大半是尾巴）",
          weightText = "约 15 公斤",
          eraZh = "白垩纪晚期，约 7500 万～7100 万年前",
          eraEn = "Late Cretaceous, 75–71 million years ago",
          placeZh = "蒙古、中国内蒙古",
          dietZh = "吃肉",
          dietEn = "Meat-eater",
          factsZh =
              listOf(
                  "真正的伶盗龙身上长着羽毛，有点像一只大火鸡（这个模型没有画出羽毛）。",
                  "后脚上有一只弯弯的大爪子，约 6.5 厘米长。",
                  "电影里的\"迅猛龙\"比真的大多了，真的伶盗龙只有约半米高。",
              ),
          factsEn =
              listOf(
                  "Real Velociraptors had feathers, a bit like a big turkey (this model has none).",
                  "A curved claw on each foot, about 6.5 cm long.",
                  "Much smaller than in movies: only about half a metre tall at the hips.",
              ),
          walkSpeed = 1.0f,
          roars = listOf(DinoCall("raptor_call1.wav")),
          murmurs = listOf(DinoCall("raptor_call1.wav", pitch = 1.2f, volume = 0.5f)),
          heavySteps = false,
          stepsPerMeter = 2.5f,
          miniLength = 0.16f,
          color = 0xFF6B4A3A.toInt(),
      )

  /** 展台上从左到右的顺序 */
  val ALL = listOf(TREX, TRICERATOPS, APATOSAURUS, STEGOSAURUS, PARASAUROLOPHUS, VELOCIRAPTOR)
}
