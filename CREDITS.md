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
| 霸王龙、三角龙、迷惑龙、剑龙、副栉龙、伶盗龙 3D 模型（带 Idle/Walk/Run/Attack 动画）（dino/src/main/assets/models/dinos/*.glb） | 恐龙博物馆 | Quaternius（Ultimate Animated Dinosaur Pack） | https://quaternius.com/ ；文件取自 CC0 镜像 https://github.com/shing1Sks/mimic/tree/main/games/dino/assets/dinos | CC0 1.0（公有领域） | 改名 raptor_velociraptor.glb → velociraptor.glb；把网格节点和 Armature 的旋转/缩放烘焙进顶点和骨骼（不改外形和动画）；材质金属度改 0、粗糙度 0.8；另存一份去掉骨骼动画的静态版（static/，展台用）；运行时按真实体长缩放 |
| 声音都在 dino/src/main/assets/audio/dino/。霸王龙吼叫、喘气、低吼（rex_roar1/2、rex_huff1、rex_growl1.wav） | 恐龙博物馆 | CaveboyTup，"T-rex Calls"（经上面镜像剪辑） | https://opengameart.org/content/t-rex-calls | CC0 1.0 | 由 OGG 转为 WAV（单声道 44.1 kHz） |
| 伶盗龙叫声（raptor_call1.wav） | 恐龙博物馆 | CaveboyTup，"Small Dino Raspy Calls" | https://opengameart.org/content/small-dino-raspy-calls | CC0 1.0 | 由 OGG 转为 WAV |
| 三角龙吼叫/哼声、植食恐龙叫声、呼吸声（trike_bellow1、trike_snort1、grazer_call1/2、breath.wav） | 恐龙博物馆 | rubberduck，"80 CC0 creature SFX #2" | https://opengameart.org/content/80-cc0-creture-sfx-2 | CC0 1.0 | 由 OGG 转为 WAV；运行时调低音调 |
| 脚步声（stomp1.wav） | 恐龙博物馆 | hc（Benjamin Pickhardt），"Mech Stomp / Step Sound" | https://opengameart.org/content/mech-stomp-step-sound | CC0 1.0 | 由 OGG 转为 WAV |
| 脚步声（stomp2.wav） | 恐龙博物馆 | rubberduck，"80 CC0 creature SFX #2" | https://opengameart.org/content/80-cc0-creture-sfx-2 | CC0 1.0 | 由 OGG 转为 WAV |
| 资料卡、名牌、按钮、尺子、提示牌 | 恐龙博物馆 | 本项目代码程序化生成（dino 模块 DinoVisuals.kt） | — | 自有 | 无第三方素材 |

恐龙的体长、体重、年代、产地取常见科普数值（不同研究估计有出入，所以写"约"），参考：
- 美国自然历史博物馆、伦敦自然历史博物馆的恐龙介绍页（Natural History Museum "Dino Directory"）
- 维基百科对应条目（Tyrannosaurus、Triceratops、Apatosaurus、Stegosaurus、Parasaurolophus、Velociraptor）及其引用的研究

## 软件与 SDK

| 名称 | 授权 |
|---|---|
| Meta Spatial SDK 0.15.0（Maven Central：com.meta.spatial） | Meta Platforms Technologies SDK License Agreement |
| Kotlin、kotlinx.coroutines | Apache License 2.0 |
| Android Gradle Plugin / Android SDK | Android Software Development Kit License |
