# 素材来源与授权清单

本项目使用的所有第三方 3D 模型、贴图、音频、字体，都必须在这里登记来源和授权。

## 授权选用原则

| 授权 | 能否使用 | 说明 |
|---|---|---|
| CC0 / 公有领域 | ✅ | 可自由使用，建议仍然注明来源 |
| CC BY 4.0 | ✅ | 可商用，**必须署名**（作者、链接、授权、是否修改） |
| NASA 图像与 3D 资源 | ✅ | 一般不受版权保护，可以使用；但**不能使用 NASA 标志**，也不能暗示 NASA 认可本应用。以单个资源页面的说明为准 |
| CC BY-SA | ⚠️ | 可商用，但修改后的素材须以相同授权发布，用前先确认 |
| CC BY-NC（非商业） | ❌ | 以后若上架商店就不能用，尽量避免 |
| 来源或授权不明 | ❌ | 不使用 |

## 素材清单

| 素材 | 用在哪里 | 作者 / 来源 | 链接 | 授权 | 修改说明 |
|---|---|---|---|---|---|
| 太阳、八大行星、地球云层、土星环贴图（app/src/main/assets/textures/2k_*.jpg/png） | 太阳系 | Solar System Scope（INOVE），基于 NASA 资料 | https://www.solarsystemscope.com/textures/ | CC BY 4.0 | 运行时缩小（小行星 1024 宽）；云图亮度转为透明度；土星环色带绘制成圆环 |
| 光晕、冲击波、轨道线、名牌、知识卡片，以及缺少贴图时的备用星球表面 | 太阳系 | 本项目代码程序化生成（Textures.kt、PlanetTextures.kt） | — | 自有 | 无第三方素材 |
| 中文字体 | 所有文字 | Quest 系统自带字体（不打包进应用） | — | 系统字体 | — |

<!-- 示例：
| 木星贴图 | 太阳系 / 木星 | 作者名 / 网站名 | https://... | CC BY 4.0 | 缩小到 2048×1024 |
-->

## 科学数据

| 内容 | 来源 |
|---|---|
| 行星半径、轨道距离、公转/自转周期、自转轴倾角 | [NASA Planetary Fact Sheet](https://nssdc.gsfc.nasa.gov/planetary/factsheet/) |

## 恐龙博物馆素材

| 素材 | 用在哪里 | 作者 / 来源 | 链接 | 授权 | 修改说明 |
|---|---|---|---|---|---|
| 霸王龙 3D 模型（dino/src/main/assets/models/dinos/trex.glb 和 static/trex.glb） | 恐龙博物馆 | Arion Digital（Sketchfab） | https://sketchfab.com/3d-models/a3384b114989470fb60f0500aeaae903 | CC BY 4.0 | 见下方"恐龙模型的修改" |
| 三角龙 3D 模型（triceratops.glb） | 恐龙博物馆 | IagoMendez（Sketchfab） | https://sketchfab.com/3d-models/cb7bad2c70dc4748a9c58ef9db5fce5e | CC BY 4.0 | 同上 |
| 剑龙 3D 模型（stegosaurus.glb） | 恐龙博物馆 | PAndras（Sketchfab） | https://sketchfab.com/3d-models/b2545ed6031e49939b823b1c8435989e | CC BY 4.0 | 同上 |
| 伶盗龙 3D 模型（velociraptor.glb） | 恐龙博物馆 | Tomas Ibar（Sketchfab） | https://sketchfab.com/3d-models/b227da6c817043ab9a249dbbd127db67 | CC BY 4.0 | 同上 |
| 长脖子蜥脚类恐龙 3D 模型（原名 Paluxysaurus，现归入波塞冬龙 Sauroposeidon）（paluxysaurus.glb） | 恐龙博物馆 | Julian Johnson-Mortimer（Sketchfab） | https://sketchfab.com/3d-models/afb6b5c7221b4f43a40762cdd9cdf90c | CC BY 4.0 | 同上；运行时放大到约 27 米 |
| 蜥结龙 3D 模型（sauropelta.glb） | 恐龙博物馆 | Julian Johnson-Mortimer（Sketchfab） | https://sketchfab.com/3d-models/da2bc6ed57404f9f8ed56a975d674b2a | CC BY 4.0 | 同上 |
| 棘龙 3D 模型（spinosaurus.glb） | 恐龙博物馆 | Julian Johnson-Mortimer，"Spinosaurus"（Sketchfab） | https://sketchfab.com/3d-models/4f2332ee93874d59a55fb60ed2873ec2 | CC BY 4.0 | 同上 |
| 禽龙 3D 模型（iguanodon.glb） | 恐龙博物馆 | Digital3dWorld，"Iguanodon"（Sketchfab） | https://sketchfab.com/3d-models/2dae61d169e346829b85998526091107 | CC BY 4.0 | 同上 |
| 食肉牛龙 3D 模型（carnotaurus.glb） | 恐龙博物馆 | Cenker Turhan，"CARNOTAURUS"（Sketchfab） | https://sketchfab.com/3d-models/ab2350d7cd7e4727ad6052edfceb35c9 | CC BY 4.0 | 同上 |
| 肿头龙 3D 模型（pachycephalosaurus.glb） | 恐龙博物馆 | seirogan，"Pachycephalosaurus_animation"（Sketchfab） | https://sketchfab.com/3d-models/740349873ae244ef8a19155b525d9193 | CC BY 4.0 | 同上 |
| 鸟掌翼龙 3D 模型（ornithocheirus.glb，带飞行动画） | 恐龙博物馆 | Digital3dWorld，"Ornithocheirus"（Sketchfab） | https://sketchfab.com/3d-models/02d6ca0e98db474fa307b877ad2db90b | CC BY 4.0 | 同上（翼龙没有改下巴动画）；运行时翼展缩到约 4.5 米 |
| 沧龙 3D 模型（mosasaurus.glb，带游泳动画） | 恐龙博物馆 | Epic_devolepment，"mosasaurus"（Sketchfab），经 dino-pals 项目整理绑定 | https://sketchfab.com/3d-models/6c343575d0df414aba162c69ac1f0105 | CC BY 4.0 | 去掉 Draco/KTX2 压缩、哑光；下巴张开 20°、分开上下颌并加深色口腔 |
| 皮氏吐龙 3D 模型（pistosaurus.glb，带游泳动画） | 恐龙博物馆 | ricksticky，"Pistosaur Animated"（Sketchfab），经 dino-pals 项目整理绑定 | https://sketchfab.com/3d-models/773667575a264c7baa4ec404115a044b | CC BY 4.0 | 去掉 Draco/KTX2 压缩、哑光；下巴张开 18° |
| 远古世界场景（models/world/prehistoric.glb）：地形、河、湖、水面、岸边、远山、火山、苏铁和树蕨 | 恐龙博物馆 | 本项目程序化生成（tools/world/gen.mjs） | — | 自有 | 无第三方素材 |
| 远古世界里的实景植物和石头：fern_02、island_tree_01/02/03、rock_moss_set_01/02、boulder_01、dead_tree_trunk、tree_stump_01、grass_medium_01/02、shrub_03/04 | 恐龙博物馆 | Poly Haven（作者 Rob Tuytel、Rico Cilliers、Kless Gyzen 等，逐个见 tools/world/polyhaven/manifest.txt） | https://polyhaven.com/models | CC0 | 减面（tools/world/phprep.mjs）、贴图缩到 512；树叶换成用原树叶渲染的插片（tools/world/cards/），放大摆放到场景里 |
| 远古世界地面照片贴图：rocky_terrain_02、brown_mud_leaves_01、coast_sand_rocks_02 | 恐龙博物馆 | Poly Haven | https://polyhaven.com/textures | CC0 | 三种混合烘成 12 米平铺的地面贴图和法线贴图 |
| 远古世界天空（textures/sky_prehistoric.jpg）：kloofendal_48d_partly_cloudy_puresky | 恐龙博物馆 | Poly Haven（Greg Zaal、Jarod Guest） | https://polyhaven.com/a/kloofendal_48d_partly_cloudy_puresky | CC0 | 用官方色调映射 JPG，缩到 4096×2048 |
| 恐龙宝宝（霸王龙宝宝、三角龙宝宝） | 恐龙博物馆 | 同上面霸王龙、三角龙模型，运行时缩小到约 1 米 | 同上 | CC BY 4.0 | 只是缩小，没有改外形 |
| 上面 11 个模型的骨骼绑定和待机/吼叫/吃东西/走路（翼龙是飞行）动画 | 恐龙博物馆 | Vincent Serpico，dino-pals 项目（程序化 Blender 绑定流程） | https://github.com/VincentAZ/dino-pals （文件在 web/public/assets/dinos/） | 代码 MIT；模型仍按各自作者的 CC BY 4.0 | 同上 |
| 声音都在 dino/src/main/assets/audio/dino/。霸王龙吼叫、喘气、低吼（rex_roar1/2、rex_huff1、rex_growl1.wav） | 恐龙博物馆 | CaveboyTup，"T-rex Calls"（经上面镜像剪辑） | https://opengameart.org/content/t-rex-calls | CC0 1.0 | 由 OGG 转为 WAV（单声道 44.1 kHz） |
| 伶盗龙叫声（raptor_call1.wav） | 恐龙博物馆 | CaveboyTup，"Small Dino Raspy Calls" | https://opengameart.org/content/small-dino-raspy-calls | CC0 1.0 | 由 OGG 转为 WAV |
| 三角龙吼叫/哼声、植食恐龙叫声、呼吸声（trike_bellow1、trike_snort1、grazer_call1/2、breath.wav） | 恐龙博物馆 | rubberduck，"80 CC0 creature SFX #2" | https://opengameart.org/content/80-cc0-creture-sfx-2 | CC0 1.0 | 由 OGG 转为 WAV；运行时调低音调 |
| 脚步声（stomp1.wav） | 恐龙博物馆 | hc（Benjamin Pickhardt），"Mech Stomp / Step Sound" | https://opengameart.org/content/mech-stomp-step-sound | CC0 1.0 | 由 OGG 转为 WAV |
| 脚步声（stomp2.wav） | 恐龙博物馆 | rubberduck，"80 CC0 creature SFX #2" | https://opengameart.org/content/80-cc0-creture-sfx-2 | CC0 1.0 | 由 OGG 转为 WAV |
| 资料卡、名牌、按钮、尺子、提示牌 | 恐龙博物馆 | 本项目代码程序化生成（dino 模块 DinoVisuals.kt） | — | 自有 | 无第三方素材 |

恐龙模型的修改：从 dino-pals 下载的 GLB 去掉了低精度（LOD1）网格，解开 Draco 网格压缩，把 KTX2 贴图转成 JPEG/PNG，重新归一化蒙皮权重，并把接缝处同一位置的顶点统一成相同的骨骼权重（否则动起来皮肤会裂开）；逐帧调整根骨骼高度，让待机、吼叫、走路时脚掌都踩在地面上；吼叫时的下巴动作是本项目重新做的（先微张、快速张开、张着时轻微颤动、再慢慢合上，张开角度按物种：霸王龙 28°、伶盗龙 32°、其他植食恐龙 12–14°），嘴角附近头部和下颌的蒙皮权重分得更干净，霸王龙和伶盗龙把横跨嘴线的皮肤剪下来做成深色口腔内壁（张嘴时不再拉出一片变形的贴图）；霸王龙每颗牙齿整体跟着牙龈动、不再被拉变形；第二批模型的下巴张开角度：棘龙 22°、食肉牛龙 24°、肿头龙 14°、禽龙 12°，棘龙也做了深色口腔内壁、每颗牙齿整体跟着牙床动；霸王龙走路时两条腿的动作是本项目重新生成的（脚掌踩地往后、抬腿往前，用两段骨骼 IK 算膝盖），原动画会"垫步"；三角龙左后腿的小腿和脚掌不跟着转（原模型这只脚的形状和骨骼对不上，转起来会扭成一片），材质金属度改 0；皮肤粗糙度统一改成 0.93、去掉粗糙度贴图（原来太亮，像塑料）；另存一份只用低精度网格、贴图缩到 256 像素、不带骨骼动画的静态版（static/，展台上的小恐龙用）。外形和动画没有改动，运行时按真实体长缩放。

恐龙的体长、体重、年代、产地取常见科普数值（不同研究估计有出入，所以写"约"），参考：
- 美国自然历史博物馆、伦敦自然历史博物馆的恐龙介绍页（Natural History Museum "Dino Directory"）
- 维基百科对应条目（Tyrannosaurus、Triceratops、Sauroposeidon、Stegosaurus、Sauropelta、Velociraptor、Spinosaurus、Iguanodon、Carnotaurus、Pachycephalosaurus、Ornithocheirus、Mosasaurus、Pistosaurus）及其引用的研究

## 软件与 SDK

| 名称 | 授权 |
|---|---|
| Meta Spatial SDK 0.15.0（Maven Central：com.meta.spatial） | Meta Platforms Technologies SDK License Agreement |
| Kotlin、kotlinx.coroutines | Apache License 2.0 |
| Android Gradle Plugin / Android SDK | Android Software Development Kit License |

## 恐龙博物馆语音讲解

- dino/src/main/assets/voice/：用 Kokoro-82M（hexgrad，Apache-2.0）经 sherpa-onnx（k2-fsa，Apache-2.0）离线合成，
  中文声音 zf_xiaoxiao、英文声音 af_heart；讲解词见 DinoNarration.kt，生成脚本 tools/voice/gen_voice_dino.py。
