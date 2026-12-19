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

## 软件与 SDK

| 名称 | 授权 |
|---|---|
| Meta Spatial SDK 0.15.0（Maven Central：com.meta.spatial） | Meta Platforms Technologies SDK License Agreement |
| Kotlin、kotlinx.coroutines | Apache License 2.0 |
| Android Gradle Plugin / Android SDK | Android Software Development Kit License |

## 语音

| 名称 | 授权 |
|---|---|
| Kokoro-82M 语音模型（hexgrad，经 sherpa-onnx 运行），用于生成 assets/voice 里的讲解录音 | Apache License 2.0 |
| sherpa-onnx（k2-fsa） | Apache License 2.0 |
