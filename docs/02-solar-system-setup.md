# 第 2 步：创建 Unity 项目，搭建太阳系场景

**目标**：戴上 Quest 3，客厅地板上出现太阳和 8 颗行星，绕着太阳公转。走过去伸手捏住或握住一颗行星，它会变大，旁边弹出中英文名字和一条小知识；松手后行星自己飞回轨道。

代码已经全部写好，放在仓库的 `LivingRoomMR/Assets/_Project/Scripts/SolarSystem/` 里。你只需要在 Unity 里做一次性的搭建（大约 30 分钟），**不用写代码**。

> 前提：已经完成 [第 1 步](01-setup-windows.md) 的账号、开发者模式和软件安装。
> 版本信息核对于 2026-12-15（Unity 6.3 LTS，Meta XR SDK v210）。菜单名称和这里略有不同时，截图发给我。

---

## 1. 拉取最新代码

```powershell
cd C:\Dev\quest3-living-room-mr
git pull
```

现在 `LivingRoomMR\Assets\_Project\` 里已经有代码了，但还不是完整的 Unity 项目（缺少项目设置和 Meta SDK）。下一节把它补全。

---

## 2. 创建 Unity 项目（先建在临时位置，再合并进来）

因为仓库里的 `LivingRoomMR` 文件夹已经存在，MVDH 不能直接在那里建项目，所以先建在临时位置：

1. 打开 **MVDH** → 左侧 **XR Projects** → **Create project**。
2. 填写：
   - **Name**：`LivingRoomMR`
   - **Version**：Unity 6.3 LTS
   - **Location**：`C:\Dev\tmp`（随便一个空文件夹）
3. **Configuration**：
   - **XR Plugin**：`OpenXR`
   - **SDKs**：`All`
4. 点创建。等 Unity 自动打开项目后，**先关闭 Unity**。
5. 打开文件资源管理器，把 `C:\Dev\tmp\LivingRoomMR\` 里的**所有内容**（Assets、Packages、ProjectSettings 等文件夹）复制到 `C:\Dev\quest3-living-room-mr\LivingRoomMR\`。提示有同名文件夹时选**合并 / 替换**。
6. 打开 **Unity Hub** → **Projects** → 右上角 **Add → Add project from disk** → 选 `C:\Dev\quest3-living-room-mr\LivingRoomMR` → 打开它。
7. 确认 Project 窗口里能看到 `Assets/_Project/Scripts/SolarSystem/`，并且底部 Console 没有红色报错。之后 `C:\Dev\tmp` 可以删掉。

<details>
<summary>MVDH 用不了时：用 Unity Hub 手动配置</summary>

1. Unity Hub → **Add → Add project from disk** → 直接选 `C:\Dev\quest3-living-room-mr\LivingRoomMR`，用 Unity 6.3 LTS 打开（Unity 会自动补全项目文件）。
2. **Window → Package Management → Package Manager** → 左上角 **+ → Install package by name** → 输入 `com.meta.xr.sdk.all` → Install。
3. 安装 URP：Package Manager 里搜索 **Universal RP** 安装；然后 **Project 窗口右键 → Create → Rendering → URP Asset (with Universal Renderer)**，再到 **Edit → Project Settings → Graphics** 把它拖到 **Default Render Pipeline**。
4. **Edit → Project Settings → XR Plug-in Management**：Android 和 Windows 两个标签页都勾选 **OpenXR**。
5. Unity 会因为代码引用了 Meta SDK 而在安装前报错，SDK 装完后报错会自动消失。
</details>

---

## 3. 项目基础设置

1. **切换到 Android**：**File → Build Profiles** → 选 **Android** → **Switch Platform**。
2. **Meta 项目检查**：**Window → Meta → Tools → Project Setup Tool**，在 **Android** 和 **Windows** 两个标签页里都点 **Fix All**，再把 **Recommended Items** 也 **Apply All**，反复到没有红色项为止。
3. **启用 Meta OpenXR 功能**：**Edit → Project Settings → XR Plug-in Management → OpenXR**，两个标签页的 **OpenXR Feature Groups** 都勾选 **Meta XR**。
4. **应用名称**：**Edit → Project Settings → Player** → **Product Name** 填 `客厅太阳系`。
5. **导入 TextMeshPro 资源**：**Window → TextMeshPro → Import TMP Essential Resources**（如果弹窗说已经导入过，就跳过）。

---

## 4. 准备中文字体（中文显示必需）

Unity 默认字体没有中文字，会显示成方块，所以要加一个中文字体。我们用免费、可商用的 **Noto Sans SC（思源黑体）**，授权是 SIL Open Font License。

1. 打开 [Google Fonts 的 Noto Sans SC 页面](https://fonts.google.com/noto/specimen/Noto+Sans+SC)，点 **Get font → Download all**，解压。
2. 在 Unity 的 Project 窗口里，在 `Assets/_Project/` 下新建文件夹 `Fonts`。
3. 把解压出来的 `static/NotoSansSC-Regular.ttf` 拖进 `Assets/_Project/Fonts/`。
4. 在 Project 窗口里**右键点这个字体文件 → Create → TextMeshPro → Font Asset → SDF**，会生成 `NotoSansSC-Regular SDF`。
5. 选中生成的 `NotoSansSC-Regular SDF`，在 Inspector 里找到 **Generation Settings**，改成：
   - **Sampling Point Size**：`48`
   - **Padding**：`5`
   - **Atlas Width / Height**：`2048` / `2048`
   - 勾选 **Multi Atlas Textures**
   - **Atlas Population Mode** 保持 **Dynamic**（会自动只加入用到的字）
6. 点 **Apply**（如果有这个按钮）。

---

## 5. 搭建太阳系场景

### 5.1 新建场景
1. 在 `Assets/_Project/` 下新建文件夹 `Scenes`。
2. **File → New Scene** → 选 **Basic (URP)** 或 **Standard** → **Ctrl+S** 保存为 `Assets/_Project/Scenes/SolarSystem.unity`。
3. 在 Hierarchy 里**删除 `Main Camera`**。保留 `Directional Light`。

### 5.2 用 Building Blocks 添加 MR 功能
打开 **Window → Meta → Tools → Building Blocks**，搜索并依次点卡片右下角的 **+** 添加下面 3 个积木（弹窗询问依赖项时选默认/同意）：

| 积木名称 | 作用 |
|---|---|
| **Passthrough** | 透视：看到真实的客厅（会自动加上 `[BuildingBlocks] Camera Rig`） |
| **Interactions Rig** | 手势交互：显示双手，并能抓取物体 |
| **MR Utility Kit** | 场景识别：读取地板、墙、家具的位置，用来找空地 |

### 5.3 检查摄像机设置
在 Hierarchy 里选中 `[BuildingBlocks] Camera Rig`，在 Inspector 的 **OVR Manager** 组件里确认：

- **Tracking Origin Type**：`Floor Level`
- **Quest Features → General**：
  - **Hand Tracking Support**：`Hands Only`（只用手，不用手柄）
  - **Scene Support**：`Required`
  - **Passthrough Support**：`Required`
- **Permission Requests On Startup**：勾选 **Scene**

然后点菜单 **Meta → Tools → Update AndroidManifest.xml**（让应用能申请"空间数据"权限）。

### 5.4 添加太阳系
1. Hierarchy 空白处 **右键 → Create Empty**，改名为 `SolarSystem`，Position 设为 `0, 0, 0`。
2. 选中它，在 Inspector 点 **Add Component**，搜索并添加：
   - **Solar System App**
   - **Break Reminder**
3. 把第 4 节生成的 `NotoSansSC-Regular SDF` 拖到 Solar System App 的 **Chinese Font** 栏里。

### 5.5 太阳材质（推荐，1 分钟）
让太阳始终明亮，不受灯光影响：
1. 在 `Assets/_Project/` 下新建文件夹 `Materials`，在里面 **右键 → Create → Material**，命名为 `SunMat`。
2. 选中 `SunMat`，Inspector 顶部 **Shader** 选 **Universal Render Pipeline → Unlit**。
3. 把 `SunMat` 拖到 Solar System App 的 **Sun Material** 栏。

按 **Ctrl+S** 保存场景。

---

## 6. 在头显里运行

### 头显里先做一次"空间设置"
太阳系会自动避开家具，前提是头显已经扫描过你的客厅：
头显里 **设置 → 物理空间（Physical Space）→ 空间设置（Space Setup）**，按提示环顾房间，确认墙和家具的框。以后家具挪动了可以重新扫描。

### 打包安装（推荐，效果最好）
1. 数据线连好头显。
2. **File → Build Profiles** → **Android** → **Open Scene List**，确保列表里**只有** `SolarSystem` 并且勾选（有其他场景就取消勾选）。
3. **Run Device** 选你的 Quest 3 → **Build and Run**，APK 保存到 `LivingRoomMR\Builds\`。
4. 应用启动时会请求 **空间数据** 权限，选 **允许**。

### Link 连线预览（改参数时更快）
头显进入 Link 模式后，在 Unity 里点 **▶ Play**。Link 模式下透视画质会差一些。

### 你应该看到
1. 面前出现"正在识别你的房间…"
2. 几秒后，客厅空地上出现太阳系，提示"伸出手，捏住或抓住一颗行星"
3. 走过去，手靠近行星时它会稍微变大；捏住或握住就能拿起来，旁边弹出知识卡片
4. 每次重新抓起同一颗行星，会换一条小知识
5. 松手，行星飞回轨道
6. **抓住太阳拖动，可以把整个太阳系挪到别的地方**

---

## 7. 可以调的参数（选中 SolarSystem 物体，在 Inspector 里改）

| 参数 | 默认值 | 说明 |
|---|---|---|
| Max Radius / Min Radius | 1.8 / 0.8 米 | 太阳系最大、最小半径。客厅小就调小 Max Radius |
| Height Above Floor | 0.15 米 | 轨道离地面的高度，孩子够不着就调高 |
| Earth Orbit Seconds | 30 秒 | 地球转一圈的时间，越大转得越慢 |
| Show Name Tags | 开 | 行星头顶的中英文名牌 |
| Chinese First | 开 | 中文在上、英文在下 |
| Remind Every Minutes | 15 分钟 | 休息提醒间隔（Break Reminder 组件） |
| Session Limit Minutes | 30 分钟 | 单次最长游玩时间，到时间太阳系会收起来 |

---

## 8. 提交到 GitHub

```powershell
cd C:\Dev\quest3-living-room-mr
git status
```
确认没有出现 `LivingRoomMR/Library/`、`Temp/`、`Logs/`、`Builds/`，然后：
```powershell
git add .
git commit -m "Step 2: Unity project + solar system scene"
git push
```
推送后告诉我，我就能看到你的场景设置，后面可以帮你检查。

---

## 9. 常见问题

| 现象 | 解决办法 |
|---|---|
| 中文显示成方块 | Solar System App 的 Chinese Font 没填，或者填的不是第 4 节生成的 SDF 字体资源 |
| Console 报 `The type or namespace 'Oculus' / 'Meta' could not be found` | Meta XR SDK 没装好。Package Manager 里确认有 Meta XR All-in-One SDK |
| 行星是粉红色的 | 项目没有设置 URP。检查 Edit → Project Settings → Graphics 的 Default Render Pipeline |
| 太阳系出现在玩家正前方，没有避开家具 | 头显没做空间设置，或启动时没允许"空间数据"权限（可在头显 设置 → 应用 → 权限 里打开） |
| 太阳系悬在半空或陷进地板 | Camera Rig 的 Tracking Origin Type 不是 Floor Level；或重新做一次空间设置 |
| 看得到手，但抓不起行星 | 确认加了 Interactions Rig 积木；手要靠近到碰到行星再捏合 |
| 太阳是暗的 | 按第 5.5 节做一个 Unlit 的 SunMat |

遇到报错，截图 Unity 底部 Console 的红字发给我。

---

## 代码文件说明

都在 `LivingRoomMR/Assets/_Project/Scripts/SolarSystem/`：

| 文件 | 作用 |
|---|---|
| `SolarSystemApp.cs` | 总控制器：找空地、生成太阳系、管理卡片和提示 |
| `PlanetBody.cs` | 单颗行星：公转、自转、被抓起、飞回轨道 |
| `CelestialBodyData.cs` | 行星数据和中英文小知识（想改小知识就改这里） |
| `RoomPlacementFinder.cs` | 用 MR Utility Kit 在地板上找没有家具的空地 |
| `ProceduralTextures.cs` | 用代码画行星贴图（木星大红斑、地球海陆云、土星环） |
| `SolarSystemVisuals.cs` | 材质、土星环网格、轨道线 |
| `WorldUI.cs`、`NameTag.cs`、`InfoCard.cs`、`FloatingMessage.cs` | 3D 空间里的文字：名牌、知识卡片、提示 |
| `BreakReminder.cs` | 休息提醒和单次游玩时长限制 |
