# 客厅太阳系 / 恐龙博物馆（Quest 3 混合现实）

在 Meta Quest 3 的混合现实（透视）里，把真实客厅变成可以互动的太阳系和恐龙博物馆，给孩子玩，也适合全家一起玩、一起学。

- **太阳系模式**：缩小的太阳系铺在客厅地板上，行星绕太阳公转；用手"捡起"行星放大看，显示中英文名称和儿童小知识。
- **恐龙博物馆模式**（MVP 之后）：真实大小的恐龙从沙发或墙后面走出来，可以和恐龙比身高。
- **技术栈**：Android Studio + Kotlin + [Meta Spatial SDK](https://developers.meta.com/horizon/develop/spatial-sdk) 0.15（透视、MR Utility Kit 场景理解、Interaction SDK 手势抓取），只用手势，不需要手柄。不使用 Unity。

## 怎么打包安装（Windows）

1. 用 Android Studio 打开本仓库根目录（例如 `C:\Dev\quest3-living-room-mr`），等 Gradle 同步完成。
2. Quest 3 用 USB 线连电脑（已开开发者模式并允许 USB 调试），顶部设备列表里选中 Quest 3。
3. 点 ▶ Run。或者在命令行：`gradlew.bat installDebug`。
4. 如果 Gradle 报错只有一行 Java 版本号（例如 `25.0.4.1`），到 Settings → Build Tools → Gradle → Gradle JDK 选 JDK 21（jbr-21）。

## 玩法

- 太阳系跟随孩子，始终在正前方腰部高度；走动或转身后会慢慢跟过来。行星绕太阳逆时针公转、按真实倾角自转。
- 手靠近星球时，太阳系停止跟随，行星慢慢停下来，方便抓。
- 伸手捏住或握住行星（远处的星球也能抓，会自动飞到手上）：一闪而过的同色"恒星爆炸"（闪光、球壳冲击波、水平冲击环、飞溅火花），行星在手指上方弹出放大，头顶出现中英文名字、数据和 3 条小知识。抓着时星球停止自转，可以用另一只手在旁边拨动、或用手柄摇杆来转动它，表面大气照样流动；松手后飞回轨道。
- 动态效果：各纬度云带按真实风向流动（木星、土星、天王星、海王星、金星、太阳），木星大红斑逆时针旋转，地球云层生成消散并漂移、洋流（海面波光）流动，太阳表面米粒组织沸腾、黑子群慢慢变化，日珥和耀斑钉在太阳表面上随自转（和手里转动）一起转、转到边缘才升起发亮，偶尔有日珥爆发、光晕脉动；土星环连续公转、内圈比外圈快（开普勒定律），细腻明暗纹理流动，B 环有辐条；火星有漂移的沙尘暴，行星大气辉光。
- 每玩 15 分钟提醒休息 20 秒；累计 30 分钟后太阳系收起，提示今天就玩到这里。

## 开发计划

| 步骤 | 内容 | 状态 |
|---|---|---|
| 1 | 太阳系 MVP：找空地、公转自转、手势抓取、中英文卡片、休息提醒 | 代码完成，真机调试中 |
| 2 | 和孩子试玩，调整大小、速度、文字 | 待开始 |
| 3 | 恐龙模式、问答闯关与徽章、中英语音朗读 | MVP 之后 |

## 仓库结构

```
quest3-living-room-mr/
├── app/src/main/java/io/github/xperia888/livingroom/
│   ├── MainActivity.kt            # 入口：透视、权限、房间扫描、手势事件
│   ├── SolarSystemController.kt   # 太阳系玩法（公转、抓取、卡片、提示）
│   ├── SolarLayout.kt             # 按空地大小算行星大小和轨道
│   ├── RoomPlacement.kt           # 在房间里找空地、避开家具（暂未使用）
│   ├── BreakReminder.kt           # 休息提醒
│   ├── CelestialData.kt           # 太阳和行星的数据与中英文小知识
│   └── Textures.kt                # 用代码画出所有贴图和文字牌
├── app/src/main/AndroidManifest.xml
├── gradle/libs.versions.toml      # 依赖版本
└── CREDITS.md                     # 素材与数据来源、授权
```

## 关于儿童使用

根据 [Meta 家长须知](https://www.meta.com/quest/parent-info/)：Quest 3 需 10 岁以上使用，10 到 12 岁需使用家长管理的账号，10 岁以下不能使用。建议每次游玩时间短一些、经常休息（应用里已有休息提醒）。

## 素材授权

所有第三方素材的来源和授权见 [CREDITS.md](CREDITS.md)。
