# 第 1 步：Windows 开发环境搭建 + Hello MR

**目标**：戴上 Quest 3，透过透视看到自家客厅，面前悬浮着一个方块，可以直接用手把它抓起来、扔开。
做到这一步，说明 电脑 → Unity → Meta XR SDK → 头显 整条链路都通了，后面做太阳系就只是"往场景里加东西"。

> 版本信息核对于 2026-12-15。Meta 的 SDK 更新很快，如果你看到的菜单名称和这里略有不同，以 Meta 官方文档为准（文末有链接），或者截图发给我。

预计用时：第一次大约 2 到 3 小时，大部分时间在等下载和安装。

---

## 0. 准备清单

| 项目 | 要求 / 说明 |
|---|---|
| 电脑 | Windows 10 或 11，64 位；建议 16GB 内存以上，留出约 40GB 硬盘空间 |
| 显卡 | 用 Link 连线预览需要独立显卡（NVIDIA GTX 1070 / AMD RX 5700 或更好）。没有的话也能开发，只是只能打包 APK 到头显里测试 |
| 头显 | Meta Quest 3，电量充足 |
| 数据线 | **能传数据的** USB-C 线（只能充电的线不行）。官方推荐 Meta Horizon Link 线或 5Gbps 以上的 USB-C 线 |
| 手机 | 装好 **Meta Horizon** App，并且已经和这台 Quest 3 配对 |
| 账号 | Meta 开发者账号（需年满 18 岁并完成验证）、Unity ID、GitHub 账号 |

---

## 1. 开启 Quest 3 开发者模式

### 1.1 注册开发者组织（只需做一次）
1. 用你的 Meta 账号登录 [Meta Horizon 开发者网站](https://developers.meta.com/horizon/)。
2. 按提示创建一个"组织"（Organization），名字随便起，比如 `Joker Family Lab`。
3. 完成账号验证（一般是手机号验证或绑定银行卡验证，不会扣费）。

### 1.2 在手机上打开开发者模式
1. 打开手机上的 **Meta Horizon** App，用同一个账号登录。
2. 点底部工具栏的 **头显图标** → 点上方已配对的 Quest 3。
3. 点 **Headset Settings（头显设置）** → **Developer Mode（开发者模式）** → 打开开关。
4. 重启头显。

### 1.3 允许电脑调试头显
1. 用数据线把 Quest 3 连到电脑。
2. 戴上头显，会弹出 **"Allow USB debugging?（允许 USB 调试吗？）"**，勾选 **Always allow from this computer（始终允许这台电脑）**，再点允许。
3. 如果没弹窗：在头显里打开 **快捷设置 → 设置（齿轮）→ Developer（开发者）**，打开 **MTP Notification**，然后拔插一次数据线。

---

## 2. 在电脑上安装软件

按顺序装，装完一个再装下一个。

### 2.1 Git（含 Git LFS）
1. 下载并安装 [Git for Windows](https://git-scm.com/download/win)，全部用默认选项即可（默认已包含 Git LFS）。
2. 打开 **PowerShell**，运行一次：
   ```powershell
   git lfs install
   git config --global user.name "xperia888"
   ```
   > Git LFS 用来存放大文件（3D 模型、贴图、音频），避免仓库越来越臃肿。

### 2.2 把项目仓库克隆到电脑
**路径里不要有中文和空格**，否则 Unity 打包 Android 时容易报奇怪的错。推荐放在 `D:\Dev\`：

```powershell
mkdir D:\Dev
cd D:\Dev
git clone https://github.com/xperia888/quest3-living-room-mr.git
```

第一次克隆会要求登录 GitHub，按弹窗提示在浏览器里授权即可。完成后你会得到 `D:\Dev\quest3-living-room-mr\` 文件夹。

> 不习惯命令行的话，也可以装 [GitHub Desktop](https://desktop.github.com/)，用 File → Clone repository 克隆到同一个位置。

### 2.3 Meta Horizon Link（电脑端）
从 [Meta 官方下载链接](https://www.oculus.com/download_app/?id=1582076955407037) 下载安装 **Meta Horizon Link** 电脑应用并登录。它负责把头显当成电脑的显示器，让你在 Unity 里点"播放"就能直接在头显里看效果。

安装后打开 Link 应用，做三处设置：
1. **Settings → General**：在 **OpenXR Runtime** 旁边点 **Set Meta Horizon Link as active**。
2. **Settings → Developer**：打开 **Developer Runtime Features**。
3. 同一页面，打开 **Passthrough over Meta Horizon Link**，在弹窗里点 **Turn On**（这个选项要先打开第 2 项才会出现）。

（不打开透视开关的话，Link 预览时只会看到黑色背景，看不到客厅。如果 Unity 已经开着，改完要重启 Unity。）

### 2.4 Meta VR Developer Hub（MVDH）
从 Meta 开发者网站下载 **Meta VR Developer Hub**（旧名 Meta Quest Developer Hub）。它可以：
- 一键创建已经配好 Meta XR SDK 的 Unity 项目（下一节用到）
- 查看头显画面、装 APK、看日志

装好后用开发者账号登录，连上头显，它会显示你的 Quest 3 已连接。

### 2.5 Unity Hub + Unity 编辑器
1. 安装 [Unity Hub](https://unity.com/download)，用 Unity ID 登录，选择免费的 **Personal** 许可证。
2. 在 Unity Hub → **Installs（安装）→ Install Editor（安装编辑器）**，选择 **Unity 6.3 LTS**（版本号以 `6000.3.` 开头的最新一个）。
3. 在模块选择页面，**一定要勾选**：
   - ✅ **Android Build Support**
     - ✅ **OpenJDK**
     - ✅ **Android SDK & NDK Tools**
   - （可选）Visual Studio Community，用来看代码
4. 等待安装完成（大约 10GB）。

> **为什么选 6.3 LTS？** Meta 要求 Unity 6000.0.66f2 或更高。Unity 6.7 LTS 刚刚发布，但新版本往往要过一两个月插件兼容性才稳定。6.3 LTS 已经用了一年，最稳，适合新手。以后需要时可以再升级。

> 如果之前已经装过 Unity 但没装 Android 模块：在 Installs 里点该版本右边的 **齿轮 → Add Modules** 补上。

---

## 3. 创建 Unity 项目

### 推荐方式：用 MVDH 创建
1. 打开 MVDH → 左侧 **XR Projects** → **Create project**。
2. 填写：
   - **Name**：`LivingRoomMR`
   - **Version**：选刚装的 Unity 6.3 LTS
   - **Location**：`D:\Dev\quest3-living-room-mr`
3. **Configuration（配置）**：
   - **XR Plugin**：`OpenXR`（旧的 Oculus XR 插件已经停止更新，不要选）
   - **SDKs**：`All`（会装好 Meta XR All-in-One SDK，包含 Core、Interaction SDK 手势交互、MR Utility Kit 场景理解等全部包）
4. 点创建，等它生成完成，Unity 会自动打开项目。

完成后文件夹结构应该是：
```
D:\Dev\quest3-living-room-mr\
├── docs\
├── LivingRoomMR\        ← Unity 项目（MVDH 生成）
│   ├── Assets\
│   ├── Packages\
│   └── ProjectSettings\
├── .gitignore
├── .gitattributes
├── CREDITS.md
└── README.md
```

<details>
<summary>备选方式：MVDH 用不了时，用 Unity Hub 手动创建</summary>

1. Unity Hub → **New project** → 选 Unity 6.3 LTS → 模板选 **Universal 3D**（URP）。
2. Project name 填 `LivingRoomMR`，Location 填 `D:\Dev\quest3-living-room-mr`。
3. 项目打开后：**Window → Package Management → Package Manager**，左上角 **+ → Install package by name**，输入 `com.meta.xr.sdk.all` 安装（Meta XR All-in-One SDK）。如果找不到，就到 Unity Asset Store 搜索 "Meta XR All-in-One SDK"，添加到账号后在 Package Manager 的 **My Assets** 里安装。
4. **Edit → Project Settings → XR Plug-in Management**，在 **Android** 和 **Windows** 两个标签页里都勾选 **OpenXR**。
5. 继续第 4 节。
</details>

---

## 4. 项目基础设置

1. **切换到 Android 平台**：**File → Build Profiles** → 选 **Android** → **Switch Platform**（第一次要等几分钟）。
2. **运行 Meta 项目检查工具**：**Window → Meta → Tools → Project Setup Tool**
   - 在 **Android** 标签页：**Outstanding Issues** 区域点 **Fix All**，再看 **Recommended Items**，一般也点 **Apply All**。
   - 切到 **Windows / Standalone** 标签页，同样操作一遍（Link 预览用的是这一套设置）。
   - 有时修完会冒出新的问题，反复点到没有红色项为止。
3. **启用 Meta 的 OpenXR 功能**：**Edit → Project Settings → XR Plug-in Management → OpenXR**，在 **OpenXR Feature Groups** 里勾选 **Meta XR**（Android 和 Windows 两个标签页都要勾）。
4. **改应用名称**（可选）：**Edit → Project Settings → Player**
   - **Company Name**：随意，比如 `JokerFamilyLab`
   - **Product Name**：`客厅太阳系`（这是头显里显示的应用名，可以用中文）

---

## 5. 搭建 Hello MR 场景（不用写代码）

### 5.1 新建场景
1. 在 **Project** 窗口里，在 `Assets` 下新建文件夹 `_Project`，再在里面建 `Scenes`。
   > 以后我们自己的东西都放在 `Assets/_Project/` 下，和 SDK 自带的文件分开，方便查找。
2. **File → New Scene** → 选 **Basic (URP)** 或 **Standard** → 保存为 `Assets/_Project/Scenes/HelloMR.unity`。
3. 在 **Hierarchy** 窗口里，**删除 `Main Camera`**（Meta 的摄像机组件会替代它）。

### 5.2 用 Building Blocks（积木）添加功能
打开 **Window → Meta → Tools → Building Blocks**，在搜索框里依次搜索下面几个积木，点卡片右下角的 **+** 添加：

| 顺序 | 积木名称 | 作用 |
|---|---|---|
| 1 | **Passthrough** | 透视：看到真实的客厅。会自动加上 `[BuildingBlocks] Camera Rig`（头显摄像机） |
| 2 | **Hand Tracking** | 手势追踪：在头显里显示你的双手 |
| 3 | **Grab Interaction** | 抓取：会自动加一个可以用手抓的方块，并配好交互用的 Interactions Rig |

如果添加时弹出要选变体（variant）或问是否添加依赖项，选默认推荐项即可。

### 5.3 调整方块位置
1. 在 Hierarchy 里找到 Grab Interaction 积木生成的方块（名字里通常带 `Cube` 或 `Grabbable`），选中它。
2. 在 **Inspector** 里把 **Position** 改成 `X = 0, Y = 0.9, Z = 0.5`（你面前半米、大约腰的高度；给孩子玩可以改成 `Y = 0.7`）。
3. 想好看一点可以在 Project 窗口里 **右键 → Create → Material**，换个颜色拖到方块上。

### 5.4 打开手势设置
在 Hierarchy 里选中 `[BuildingBlocks] Camera Rig`，在 Inspector 的 **OVR Manager** 组件里：
- **Quest Features → General → Hand Tracking Support**：选 **Controllers and Hands**（手柄和手都能用；以后我们会改成只用手）
- **Passthrough Support**：确认是 **Supported** 或 **Required**（Passthrough 积木一般已经设好）

按 **Ctrl + S** 保存场景。

---

## 6. 在头显里测试

### 方式 A：Link 连线预览（推荐，改了马上能看）
1. 数据线连好头显，在头显里打开 **设置 → Quest Link** 并打开开关，再点 **Launch Quest Link（启动 Link）**，进入 Link 模式（会看到 Link 的主界面）。
2. 回到电脑上的 Unity，点上方的 **▶ Play**。
3. 戴上头显：应该能看到客厅、自己的双手，以及面前的方块。
4. 伸手捏住（大拇指和食指捏合）方块，就能拿起来、扔开。
5. 测完在 Unity 里再点一次 ▶ 停止。

> 注意：MR 透视在 Link 下画质会比打包到头显里差一些，这是正常的。

### 方式 B：打包 APK 装到头显（最终效果）
1. **File → Build Profiles** → 确认选的是 **Android**。
2. 点 **Open Scene List** → **Add Open Scenes**，确保 `HelloMR` 在列表里并且勾选。
3. **Run Device** 选择你的 Quest 3（看不到的话检查第 1.3 步的 USB 调试授权）。
4. 点 **Build and Run**，APK 保存位置选 `D:\Dev\quest3-living-room-mr\LivingRoomMR\Builds\`（这个文件夹不会上传到 GitHub）。
5. 打包完成后会自动在头显里启动。以后可以在头显的 **应用库 → 右上角筛选 → 未知来源** 里再次打开它。

### 没有头显时：Meta XR Simulator（可选）
**Window → Meta → Meta XR Simulator → Activate**，然后用菜单启动一个模拟客厅（Synthetic Environment，比如 LaunchGameRoom），按 Play 就能在电脑上用键盘鼠标模拟。

---

## 7. 把成果提交到 GitHub

在 PowerShell 里：

```powershell
cd D:\Dev\quest3-living-room-mr
git status
```

**先检查一下**：列表里应该能看到 `LivingRoomMR/Assets/`、`LivingRoomMR/Packages/`、`LivingRoomMR/ProjectSettings/`，**不应该**出现 `LivingRoomMR/Library/`、`Temp/`、`Logs/`、`Builds/`（这些已经被 `.gitignore` 排除了，它们体积很大，可以随时重新生成）。

没问题就提交：
```powershell
git add .
git commit -m "Step 1: Unity project + Hello MR scene"
git push
```

推送成功后告诉我一声，我就能看到你的项目，接下来的代码我会按你项目里的实际结构来写。

---

## 8. 完成标准

- [ ] 头显已开启开发者模式，连电脑时不再弹 USB 调试窗口
- [ ] Unity 6.3 LTS + Android 模块已安装
- [ ] `LivingRoomMR` 项目已创建，Project Setup Tool 没有红色问题
- [ ] 在头显里能看到客厅透视和自己的手
- [ ] 能用手抓起方块
- [ ] 项目已推送到 GitHub

---

## 9. 常见问题

| 现象 | 可能原因 / 解决办法 |
|---|---|
| Unity 里 Run Device 列表是空的 | 数据线只能充电；或头显里没点"允许 USB 调试"。换线、拔插、戴上头显看弹窗 |
| Link 预览时背景是黑的，看不到客厅 | Link 电脑应用 Settings → Developer 里没打开 Developer Runtime Features 和 Passthrough over Meta Horizon Link；改完要重启 Unity |
| 点 Play 后头显里没反应 | Link 电脑应用 Settings → General 里没把 Meta Horizon Link 设为 OpenXR Runtime；或 Project Settings → XR Plug-in Management 的 Windows 标签页没勾 OpenXR |
| 看不到手 / 手不能抓 | OVR Manager 的 Hand Tracking Support 没打开；或头显 设置 → 动作追踪（Movement tracking）里的手势追踪被关了 |
| 打包报 Gradle / JDK / SDK 错误 | 确认 Unity 安装时勾选了 OpenJDK 和 Android SDK & NDK Tools；项目路径不要有中文或空格 |
| `adb` 相关报错 | 电脑里装过别的 Android 工具导致 adb 冲突。PowerShell 运行 `where.exe adb` 截图给我 |
| Project Setup Tool 一直有问题修不掉 | 截图发给我 |

遇到任何报错，**截图 Unity 底部的 Console 窗口**（红色的那几行）发给我就行。

---

## 参考资料（Meta 官方文档）
- [Unity 开发环境要求](https://developers.meta.com/horizon/documentation/unity/unity-development-requirements/)
- [Unity 项目设置](https://developers.meta.com/horizon/documentation/unity/unity-project-setup/)
- [在 Unity 中使用 Link](https://developers.meta.com/horizon/documentation/unity/unity-link/)
- [开启开发者模式](https://developers.meta.com/horizon/documentation/android-apps/enable-developer-mode)
- [Building Blocks 总览](https://developers.meta.com/horizon/documentation/unity/unity-building-blocks-overview/)
- [用 Building Blocks 做透视](https://developers.meta.com/horizon/documentation/unity/unity-passthrough-tutorial-with-blocks/)
- [MR Utility Kit 入门](https://developers.meta.com/horizon/documentation/unity/unity-mr-utility-kit-gs/)（第 2 步会用到）
