// 文件位置：dino/src/main/java/io/github/xperia888/livingroom/dino/DinoSpecies.kt
// 模型：dino-pals 项目里的逼真恐龙（CC BY 4.0，见 CREDITS.md），单位米，朝 +Z，原点在脚下；
//   动画顺序 0 待机、1 吼叫、2 吃东西、3 走路（没有跑步动画，跑步也用走路）。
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
    /** 走路速度（米/秒，真实大小时）：和走路动画的步幅对上，脚才不会在地上"滑" */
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
    /** 模型本身（缩放 = 1 时）走路动画对应的前进速度（米/秒），来自 dino-pals 的 manifest */
    val strideSpeed: Float = 1f,
    /** 恐龙宝宝：跟着孩子走，摸头会开心 */
    val baby: Boolean = false,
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
          animIdle = 0,
          animWalk = 3,
          animRun = 3,
          animRoar = 1,
          modelLength = 12.00f,
          modelTop = 3.87f,
          modelHip = 2.96f,
          modelWidth = 2.85f,
          modelFront = 4.86f,
          modelBack = 7.14f,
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
          strideSpeed = 1.304f,
      )

  val TRICERATOPS =
      DinoSpecies(
          id = "triceratops",
          nameZh = "三角龙",
          nameEn = "Triceratops",
          scientific = "Triceratops horridus",
          model = "models/dinos/triceratops.glb",
          animIdle = 0,
          animWalk = 3,
          animRun = 3,
          animRoar = 1,
          modelLength = 8.50f,
          modelTop = 3.91f,
          modelHip = 2.21f,
          modelWidth = 2.84f,
          modelFront = 3.73f,
          modelBack = 4.77f,
          lengthM = 9f,
          lengthText = "约 8～9 米",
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
          walkSpeed = 1.26f,
          roars = listOf(DinoCall("trike_bellow1.wav", pitch = 0.8f)),
          murmurs = listOf(DinoCall("trike_snort1.wav", pitch = 0.85f, volume = 0.7f), DinoCall("breath.wav", pitch = 0.7f, volume = 0.6f)),
          heavySteps = true,
          stepsPerMeter = 0.8f,
          color = 0xFF6A5A7A.toInt(),
          strideSpeed = 1.193f,
      )

  val SAUROPOSEIDON =
      DinoSpecies(
          id = "sauroposeidon",
          nameZh = "波塞冬龙",
          nameEn = "Sauroposeidon",
          scientific = "Sauroposeidon proteles",
          model = "models/dinos/paluxysaurus.glb",
          animIdle = 0,
          animWalk = 3,
          animRun = 3,
          animRoar = 1,
          modelLength = 19.99f,
          modelTop = 10.24f,
          modelHip = 4.03f,
          modelWidth = 4.85f,
          modelFront = 9.79f,
          modelBack = 10.20f,
          lengthM = 27f,
          lengthText = "约 27 米",
          weightText = "约 40 吨",
          eraZh = "白垩纪早期，约 1 亿 1200 万～1 亿 1000 万年前",
          eraEn = "Early Cretaceous, about 112–110 million years ago",
          placeZh = "北美洲（美国）",
          dietZh = "吃植物",
          dietEn = "Plant-eater",
          factsZh =
              listOf(
                  "它是最高的恐龙之一，抬起头约 17 米高，差不多 6 层楼！客厅装不下，大半个身子在墙外面。",
                  "名字的意思是\"地震之神波塞冬的蜥蜴\"，因为它这么大，走起路来好像地都在震。",
                  "它脖子上的一节骨头就有 1 米多长，比很多小朋友还高。",
              ),
          factsEn =
              listOf(
                  "One of the tallest dinosaurs: about 17 m with its head up – 6 floors! Most of it is outside your wall.",
                  "Its name means \"earthquake-god lizard\" – the ground seemed to shake when it walked.",
                  "A single bone of its neck was over 1 m long – taller than many kids!",
              ),
          walkSpeed = 1.42f,
          roars = listOf(DinoCall("grazer_call1.wav", pitch = 0.5f), DinoCall("grazer_call2.wav", pitch = 0.45f)),
          murmurs = listOf(DinoCall("breath.wav", pitch = 0.5f, volume = 0.7f)),
          heavySteps = true,
          stepsPerMeter = 0.4f,
          color = 0xFF5C5A3A.toInt(),
          strideSpeed = 1.055f,
      )

  val STEGOSAURUS =
      DinoSpecies(
          id = "stegosaurus",
          nameZh = "剑龙",
          nameEn = "Stegosaurus",
          scientific = "Stegosaurus stenops",
          model = "models/dinos/stegosaurus.glb",
          animIdle = 0,
          animWalk = 3,
          animRun = 3,
          animRoar = 1,
          modelLength = 8.00f,
          modelTop = 3.48f,
          modelHip = 1.76f,
          modelWidth = 1.75f,
          modelFront = 3.47f,
          modelBack = 4.53f,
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
          walkSpeed = 1.0f,
          roars = listOf(DinoCall("grazer_call2.wav", pitch = 0.7f)),
          murmurs = listOf(DinoCall("trike_snort1.wav", pitch = 1.0f, volume = 0.6f)),
          heavySteps = true,
          stepsPerMeter = 0.9f,
          color = 0xFF7A5A2E.toInt(),
          strideSpeed = 0.901f,
      )

  val SAUROPELTA =
      DinoSpecies(
          id = "sauropelta",
          nameZh = "蜥结龙",
          nameEn = "Sauropelta",
          scientific = "Sauropelta edwardsorum",
          model = "models/dinos/sauropelta.glb",
          animIdle = 0,
          animWalk = 3,
          animRun = 3,
          animRoar = 1,
          modelLength = 5.50f,
          modelTop = 1.47f,
          modelHip = 1.02f,
          modelWidth = 1.77f,
          modelFront = 1.91f,
          modelBack = 3.59f,
          lengthM = 5.5f,
          lengthText = "约 5～6 米",
          weightText = "约 1.5 吨",
          eraZh = "白垩纪早期，约 1 亿 1500 万～1 亿 1000 万年前",
          eraEn = "Early Cretaceous, about 115–110 million years ago",
          placeZh = "北美洲（美国）",
          dietZh = "吃植物",
          dietEn = "Plant-eater",
          factsZh =
              listOf(
                  "名字的意思是\"蜥蜴盾牌\"：背上长满骨板，像披着一身盔甲。",
                  "脖子和肩膀两边有一排长长的尖刺，用来保护自己。",
                  "它是甲龙的亲戚，但尾巴上没有骨锤；尾巴很长，差不多占身体的一半。",
              ),
          factsEn =
              listOf(
                  "Its name means \"lizard shield\": bony plates cover its back like armour.",
                  "Long spikes along its neck and shoulders kept it safe.",
                  "A cousin of Ankylosaurus, but with no tail club – its tail is about half its length.",
              ),
          walkSpeed = 0.8f,
          roars = listOf(DinoCall("grazer_call1.wav", pitch = 0.75f)),
          murmurs = listOf(DinoCall("trike_snort1.wav", pitch = 1.0f, volume = 0.6f), DinoCall("breath.wav", pitch = 0.9f, volume = 0.6f)),
          heavySteps = true,
          stepsPerMeter = 1.1f,
          color = 0xFF4E6B4A.toInt(),
          strideSpeed = 0.797f,
      )

  val VELOCIRAPTOR =
      DinoSpecies(
          id = "velociraptor",
          nameZh = "伶盗龙",
          nameEn = "Velociraptor",
          scientific = "Velociraptor mongoliensis",
          model = "models/dinos/velociraptor.glb",
          animIdle = 0,
          animWalk = 3,
          animRun = 3,
          animRoar = 1,
          modelLength = 2.60f,
          modelTop = 1.36f,
          modelHip = 0.68f,
          modelWidth = 0.66f,
          modelFront = 0.87f,
          modelBack = 1.73f,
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
          walkSpeed = 0.9f,
          roars = listOf(DinoCall("raptor_call1.wav")),
          murmurs = listOf(DinoCall("raptor_call1.wav", pitch = 1.2f, volume = 0.5f)),
          heavySteps = false,
          stepsPerMeter = 2.5f,
          miniLength = 0.16f,
          color = 0xFF6B4A3A.toInt(),
          strideSpeed = 1.178f,
      )

  // ---- 恐龙宝宝（同一个模型缩小；真正的宝宝头和眼睛比例会更大一些）----
  val TREX_BABY =
      TREX.copy(
          id = "trex_baby",
          nameZh = "霸王龙宝宝",
          nameEn = "Baby T. rex",
          lengthM = 1.0f,
          lengthText = "约 1 米（刚孵出来）",
          weightText = "几公斤",
          factsZh =
              listOf(
                  "刚孵出来的霸王龙宝宝大约 1 米长，像一只大火鸡。",
                  "长到十几岁时长得飞快，一年能长几百公斤！",
                  "摸摸它的头，它会开心地蹦起来。",
              ),
          factsEn =
              listOf(
                  "A newly hatched T. rex was about 1 m long – like a big turkey.",
                  "As a teenager it grew super fast: hundreds of kilograms a year!",
                  "Pat its head and it hops with joy.",
              ),
          walkSpeed = 0.45f,
          roars = listOf(DinoCall("raptor_call1.wav", pitch = 1.5f, volume = 0.8f), DinoCall("grazer_call1.wav", pitch = 1.9f, volume = 0.7f)),
          murmurs = listOf(DinoCall("breath.wav", pitch = 1.8f, volume = 0.4f)),
          heavySteps = false,
          baby = true,
          color = 0xFFB0703A.toInt(),
      )

  val TRICERATOPS_BABY =
      TRICERATOPS.copy(
          id = "triceratops_baby",
          nameZh = "三角龙宝宝",
          nameEn = "Baby Triceratops",
          lengthM = 1.0f,
          lengthText = "约 1 米（小宝宝）",
          weightText = "十几公斤",
          factsZh =
              listOf(
                  "小三角龙额头上的角一开始是往后弯的，长大后才慢慢朝前。",
                  "宝宝头盾边上有一圈小三角形的骨刺，长大后会变平。",
                  "摸摸它的头，它会开心地蹦起来。",
              ),
          factsEn =
              listOf(
                  "A young Triceratops' brow horns curved backwards, then turned forward as it grew.",
                  "Babies had little pointy bumps around the frill that flattened with age.",
                  "Pat its head and it hops with joy.",
              ),
          walkSpeed = 0.45f,
          roars = listOf(DinoCall("trike_snort1.wav", pitch = 1.8f, volume = 0.8f), DinoCall("grazer_call2.wav", pitch = 1.9f, volume = 0.7f)),
          murmurs = listOf(DinoCall("breath.wav", pitch = 1.9f, volume = 0.4f)),
          heavySteps = false,
          baby = true,
          color = 0xFF8A6AA0.toInt(),
      )

  /** 展台上从左到右的顺序（后两只宝宝在前排） */
  val ALL = listOf(TREX, TRICERATOPS, SAUROPOSEIDON, STEGOSAURUS, SAUROPELTA, VELOCIRAPTOR, TREX_BABY, TRICERATOPS_BABY)
}
