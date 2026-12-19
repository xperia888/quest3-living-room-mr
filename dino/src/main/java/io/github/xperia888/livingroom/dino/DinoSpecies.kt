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
    /** 吃肉的大型掠食者：生态模式里植食恐龙会躲着它 */
    val carnivore: Boolean = false,
    /** 会飞（翼龙）：在天上盘旋，animWalk = 飞行动画 */
    val flyer: Boolean = false,
    /** 会游泳（沧龙、皮氏吐龙）：在湖里、河里游，animWalk = 游泳动画；模型原点在身体中间（不是脚下），modelTop = 背到原点的高度 */
    val swimmer: Boolean = false,
    /** 吃东西的动画编号（生态模式里植食恐龙低头吃植物）；-1 = 没有 */
    val animEat: Int = 2,
    /** 动画时长（秒）：走路一个循环、吼叫一次（从模型文件读出来的） */
    val walkClip: Float = 2.2f,
    val roarClip: Float = 2.23f,
) {
  /** 不带骨骼动画的静态模型（展台上的小恐龙用），在 assets/models/dinos/static/ 下 */
  val staticModel: String
    get() = model.replace("models/dinos/", "models/dinos/static/")

  /** 不在地上走的（飞的、游的）：不和陆地恐龙互相避让，不显示比例尺 */
  val airOrWater: Boolean
    get() = flyer || swimmer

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
          walkSpeed = 1.1f,
          roars = listOf(DinoCall("rex_roar1.wav"), DinoCall("rex_roar2.wav")),
          murmurs = listOf(DinoCall("rex_huff1.wav", volume = 0.7f), DinoCall("rex_growl1.wav", volume = 0.6f)),
          heavySteps = true,
          stepsPerMeter = 0.55f,
          color = 0xFF8A4B22.toInt(),
          strideSpeed = 0.76f,
          carnivore = true,
          walkClip = 2.97f,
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
          walkClip = 2.30f,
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
          walkClip = 3.23f,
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
          walkClip = 2.33f,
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
          walkClip = 2.03f,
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
          carnivore = true,
          walkClip = 1.23f,
      )


  // ---- 第二批史前生物（同样来自 dino-pals，CC BY 4.0，见 CREDITS.md）----
  val IGUANODON =
      DinoSpecies(
          id = "iguanodon",
          nameZh = "禽龙",
          nameEn = "Iguanodon",
          scientific = "Iguanodon bernissartensis",
          model = "models/dinos/iguanodon.glb",
          animIdle = 0,
          animWalk = 3,
          animRun = 3,
          animRoar = 1,
          modelLength = 9.00f,
          modelTop = 3.20f,
          modelHip = 1.76f,
          modelWidth = 1.57f,
          modelFront = 3.11f,
          modelBack = 5.89f,
          lengthM = 10f,
          lengthText = "约 10 米",
          weightText = "约 3～4 吨",
          eraZh = "白垩纪早期，约 1 亿 2600 万～1 亿 2200 万年前",
          eraEn = "Early Cretaceous, about 126–122 million years ago",
          placeZh = "欧洲（比利时、英国等）",
          dietZh = "吃植物",
          dietEn = "Plant-eater",
          factsZh =
              listOf(
                  "大拇指上长着一根尖尖的骨钉，像一把小匕首。",
                  "它是人类第二种起了名字的恐龙（1825 年），名字的意思是\"鬣蜥的牙齿\"。",
                  "它既能用两条腿走路，也能四条腿着地慢慢走。",
              ),
          factsEn =
              listOf(
                  "It had a sharp spike on each thumb, like a little dagger.",
                  "The second dinosaur ever named (1825) – its name means \"iguana tooth\".",
                  "It could walk on two legs or on all four.",
              ),
          walkSpeed = 1.0f,
          roars = listOf(DinoCall("grazer_call1.wav", pitch = 0.85f), DinoCall("trike_bellow1.wav", pitch = 1.0f)),
          murmurs = listOf(DinoCall("trike_snort1.wav", pitch = 0.95f, volume = 0.6f), DinoCall("breath.wav", pitch = 0.8f, volume = 0.6f)),
          heavySteps = true,
          stepsPerMeter = 0.8f,
          color = 0xFF4E7A3A.toInt(),
          strideSpeed = 0.999f,
          walkClip = 2.67f,
      )

  val SPINOSAURUS =
      DinoSpecies(
          id = "spinosaurus",
          nameZh = "棘龙",
          nameEn = "Spinosaurus",
          scientific = "Spinosaurus aegyptiacus",
          model = "models/dinos/spinosaurus.glb",
          animIdle = 0,
          animWalk = 3,
          animRun = 3,
          animRoar = 1,
          modelLength = 14.00f,
          modelTop = 6.75f,
          modelHip = 2.82f,
          modelWidth = 2.60f,
          modelFront = 10.28f,
          modelBack = 3.72f,
          lengthM = 14f,
          lengthText = "约 14 米",
          weightText = "约 7 吨",
          eraZh = "白垩纪晚期，约 9900 万～9300 万年前",
          eraEn = "Late Cretaceous, about 99–93 million years ago",
          placeZh = "北非（埃及、摩洛哥）",
          dietZh = "主要吃鱼",
          dietEn = "Mostly fish",
          factsZh =
              listOf(
                  "背上有一面大\"帆\"，撑着帆的骨头最长约 1.6 米。",
                  "嘴巴又长又窄，像鳄鱼的嘴，最适合抓滑溜溜的鱼。",
                  "它是已知第一种很会在水里生活的恐龙，尾巴像一支大船桨。",
              ),
          factsEn =
              listOf(
                  "A big \"sail\" on its back, held up by bones up to about 1.6 m long.",
                  "A long, narrow, crocodile-like snout – perfect for slippery fish.",
                  "The first dinosaur known to be at home in water; its tail worked like a paddle.",
              ),
          walkSpeed = 1.2f,
          roars = listOf(DinoCall("rex_roar2.wav", pitch = 0.95f), DinoCall("rex_growl1.wav", pitch = 0.9f)),
          murmurs = listOf(DinoCall("rex_huff1.wav", pitch = 1.05f, volume = 0.6f)),
          heavySteps = true,
          stepsPerMeter = 0.5f,
          color = 0xFF5A6A3A.toInt(),
          strideSpeed = 1.316f,
          carnivore = true,
          walkClip = 3.23f,
      )

  val CARNOTAURUS =
      DinoSpecies(
          id = "carnotaurus",
          nameZh = "食肉牛龙",
          nameEn = "Carnotaurus",
          scientific = "Carnotaurus sastrei",
          model = "models/dinos/carnotaurus.glb",
          animIdle = 0,
          animWalk = 3,
          animRun = 3,
          animRoar = 1,
          modelLength = 8.00f,
          modelTop = 3.41f,
          modelHip = 2.01f,
          modelWidth = 1.98f,
          modelFront = 3.45f,
          modelBack = 4.55f,
          lengthM = 8f,
          lengthText = "约 8 米",
          weightText = "约 1.5 吨",
          eraZh = "白垩纪晚期，约 7200 万～6900 万年前",
          eraEn = "Late Cretaceous, about 72–69 million years ago",
          placeZh = "南美洲（阿根廷）",
          dietZh = "吃肉",
          dietEn = "Meat-eater",
          factsZh =
              listOf(
                  "眼睛上面有两只短角，名字的意思就是\"吃肉的公牛\"。",
                  "它的小手臂比霸王龙的还要短，几乎没有前臂。",
                  "科学家找到过它的皮肤化石，知道它身上长着一排排小鳞片。",
              ),
          factsEn =
              listOf(
                  "Two short horns above its eyes – its name means \"meat-eating bull\".",
                  "Its arms were even shorter than T. rex's, with almost no forearm.",
                  "Fossil skin shows it was covered in rows of small scales.",
              ),
          walkSpeed = 1.3f,
          roars = listOf(DinoCall("rex_roar1.wav", pitch = 1.15f), DinoCall("rex_growl1.wav", pitch = 1.2f)),
          murmurs = listOf(DinoCall("rex_huff1.wav", pitch = 1.2f, volume = 0.6f)),
          heavySteps = true,
          stepsPerMeter = 0.7f,
          color = 0xFF8A3A2E.toInt(),
          strideSpeed = 1.401f,
          carnivore = true,
          walkClip = 2.13f,
      )

  val PACHYCEPHALOSAURUS =
      DinoSpecies(
          id = "pachycephalosaurus",
          nameZh = "肿头龙",
          nameEn = "Pachycephalosaurus",
          scientific = "Pachycephalosaurus wyomingensis",
          model = "models/dinos/pachycephalosaurus.glb",
          animIdle = 0,
          animWalk = 3,
          animRun = 3,
          animRoar = 1,
          modelLength = 4.51f,
          modelTop = 2.20f,
          modelHip = 1.10f,
          modelWidth = 1.07f,
          modelFront = 1.60f,
          modelBack = 2.91f,
          lengthM = 4.5f,
          lengthText = "约 4.5 米",
          weightText = "约 400 公斤",
          eraZh = "白垩纪晚期，约 7000 万～6600 万年前",
          eraEn = "Late Cretaceous, about 70–66 million years ago",
          placeZh = "北美洲",
          dietZh = "主要吃植物",
          dietEn = "Mostly plants",
          factsZh =
              listOf(
                  "头顶是一个圆圆的骨头\"头盔\"，最厚的地方约 25 厘米！",
                  "头盔周围还长着一圈小骨疙瘩和小尖刺。",
                  "它们会不会用头互相顶？科学家到现在还在争论。",
              ),
          factsEn =
              listOf(
                  "A round bony dome on its head – up to about 25 cm thick!",
                  "Little bony knobs and spikes ringed the dome.",
                  "Did they butt heads? Scientists are still debating!",
              ),
          walkSpeed = 1.1f,
          roars = listOf(DinoCall("trike_snort1.wav", pitch = 1.3f), DinoCall("grazer_call2.wav", pitch = 1.3f)),
          murmurs = listOf(DinoCall("breath.wav", pitch = 1.2f, volume = 0.5f)),
          heavySteps = false,
          stepsPerMeter = 1.3f,
          color = 0xFF9A7A52.toInt(),
          strideSpeed = 1.205f,
          walkClip = 2.00f,
      )

  /** 翼龙：不是恐龙，是和恐龙同时代、会飞的爬行动物 */
  val ORNITHOCHEIRUS =
      DinoSpecies(
          id = "ornithocheirus",
          nameZh = "鸟掌翼龙",
          nameEn = "Ornithocheirus",
          scientific = "Ornithocheirus simus",
          model = "models/dinos/ornithocheirus.glb",
          animIdle = 0,
          animWalk = 1,
          animRun = 1,
          animRoar = 2,
          modelLength = 2.72f,
          modelTop = 0.65f,
          modelHip = 0.40f,
          modelWidth = 5.00f,
          modelFront = 1.36f,
          modelBack = 1.36f,
          // 模型翼展 5 米，缩到真实的约 4.5 米
          lengthM = 2.45f,
          lengthText = "翼展约 4.5 米",
          weightText = "约 20 公斤（骨头是空心的）",
          eraZh = "白垩纪早期，约 1 亿 1000 万～1 亿年前",
          eraEn = "Early Cretaceous, about 110–100 million years ago",
          placeZh = "欧洲（英国）",
          dietZh = "吃鱼",
          dietEn = "Fish-eater",
          factsZh =
              listOf(
                  "翼龙不是恐龙！它是和恐龙同一时代、会飞的爬行动物。",
                  "翅膀是一层皮膜，撑在一根特别长的第四根手指上。",
                  "它在海面上低低地滑翔，用长长的嘴巴叼鱼吃。",
              ),
          factsEn =
              listOf(
                  "Pterosaurs are not dinosaurs! They were flying reptiles of the same age.",
                  "Its wing was skin stretched along one super-long fourth finger.",
                  "It glided low over the sea and snatched fish with its long beak.",
              ),
          walkSpeed = 6f,
          roars = listOf(DinoCall("raptor_call1.wav", pitch = 1.35f, volume = 0.8f)),
          murmurs = listOf(DinoCall("raptor_call1.wav", pitch = 1.6f, volume = 0.5f)),
          heavySteps = false,
          stepsPerMeter = 0f,
          color = 0xFF6A3A3A.toInt(),
          strideSpeed = 6f,
          flyer = true,
          animEat = -1,
          walkClip = 1.03f,
          roarClip = 2.03f,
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

  // ---- 水里的史前爬行动物（远古世界里在湖里、河里游）----
  val MOSASAURUS =
      DinoSpecies(
          id = "mosasaurus",
          nameZh = "沧龙",
          nameEn = "Mosasaurus",
          scientific = "Mosasaurus hoffmannii",
          model = "models/dinos/mosasaurus.glb",
          animIdle = 0,
          animWalk = 1,
          animRun = 1,
          animRoar = 2,
          // 模型原点在身体中间：长 13 米，背比原点高约 1 米
          modelLength = 13.0f,
          modelTop = 0.99f,
          modelHip = 0f,
          modelWidth = 4.04f,
          modelFront = 6.50f,
          modelBack = 6.50f,
          lengthM = 13f,
          lengthText = "约 12～13 米",
          weightText = "约 10 吨以上",
          eraZh = "白垩纪晚期，约 8200 万～6600 万年前",
          eraEn = "Late Cretaceous, about 82–66 million years ago",
          placeZh = "欧洲、北美洲等地的海洋",
          dietZh = "吃肉（鱼、乌贼、海龟，甚至别的海洋爬行动物）",
          dietEn = "Carnivore (fish, squid, turtles, even other sea reptiles)",
          factsZh =
              listOf(
                  "沧龙不是恐龙！它是生活在大海里的爬行动物，和蜥蜴、蛇是远亲。",
                  "它的嘴巴上面还长着一排额外的牙齿，能把猎物一点点往喉咙里送。",
                  "沧龙宝宝是直接生出来的，不是从蛋里孵出来的。（这里为了让你看清楚，让它在湖里游，其实它住在海里。）",
              ),
          factsEn =
              listOf(
                  "Mosasaurus was not a dinosaur! It was a sea reptile, related to lizards and snakes.",
                  "It had an extra row of teeth on the roof of its mouth to pull prey down its throat.",
                  "Baby mosasaurs were born live, not hatched from eggs. (It really lived in the sea, not a lake.)",
              ),
          walkSpeed = 1.8f,
          roars = listOf(DinoCall("rex_growl1.wav", pitch = 0.7f, volume = 0.9f)),
          murmurs = listOf(DinoCall("breath.wav", pitch = 0.6f, volume = 0.6f)),
          heavySteps = false,
          stepsPerMeter = 0f,
          color = 0xFF2F4F5F.toInt(),
          strideSpeed = 1.8f,
          carnivore = true,
          swimmer = true,
          animEat = -1,
          walkClip = 2.03f,
          roarClip = 2.03f,
      )

  val PISTOSAURUS =
      DinoSpecies(
          id = "pistosaurus",
          nameZh = "皮氏吐龙",
          nameEn = "Pistosaurus",
          scientific = "Pistosaurus longaevus",
          model = "models/dinos/pistosaurus.glb",
          animIdle = 0,
          animWalk = 1,
          animRun = 1,
          animRoar = 2,
          modelLength = 3.50f,
          modelTop = 0.33f,
          modelHip = 0f,
          modelWidth = 1.69f,
          modelFront = 1.75f,
          modelBack = 1.75f,
          lengthM = 3f,
          lengthText = "约 3 米",
          weightText = "约 100 公斤",
          eraZh = "三叠纪中期，约 2 亿 4000 万年前",
          eraEn = "Middle Triassic, about 240 million years ago",
          placeZh = "欧洲（德国、法国）",
          dietZh = "吃鱼",
          dietEn = "Fish-eater",
          factsZh =
              listOf(
                  "皮氏吐龙也不是恐龙，它是会游泳的爬行动物，比霸王龙早了 1 亿 7000 万年。",
                  "它用四只像船桨一样的鳍划水，长长的脖子一伸就能叼住小鱼。",
                  "后来那些脖子超长的蛇颈龙，就是它的亲戚。",
              ),
          factsEn =
              listOf(
                  "Pistosaurus was a swimming reptile, not a dinosaur, 170 million years before T. rex.",
                  "It paddled with four flippers and snapped up fish with its long neck.",
                  "The famous long-necked plesiosaurs were its relatives.",
              ),
          walkSpeed = 1.3f,
          roars = listOf(DinoCall("raptor_call1.wav", pitch = 0.8f, volume = 0.7f)),
          murmurs = listOf(DinoCall("breath.wav", pitch = 1.1f, volume = 0.5f)),
          heavySteps = false,
          stepsPerMeter = 0f,
          color = 0xFF3A5F6A.toInt(),
          strideSpeed = 1.5f,
          swimmer = true,
          animEat = -1,
          walkClip = 2.03f,
          roarClip = 2.03f,
      )

  /** 展台第一排：明星恐龙 + 两种水里的爬行动物 */
  val ROW1 = listOf(TREX, TRICERATOPS, SAUROPOSEIDON, STEGOSAURUS, SAUROPELTA, VELOCIRAPTOR, MOSASAURUS, PISTOSAURUS)
  /** 展台第二排：新加的史前生物 + 两只宝宝 */
  val ROW2 = listOf(SPINOSAURUS, IGUANODON, CARNOTAURUS, PACHYCEPHALOSAURUS, ORNITHOCHEIRUS, TREX_BABY, TRICERATOPS_BABY)
  val ALL = ROW1 + ROW2
}
