# 第 1 步：Windows 开发环境搭建

**目标**：把开发需要的账号、头显设置和电脑软件一次装好。装完后直接进入 [第 2 步：搭建太阳系场景](02-solar-system-setup.md)。

> 版本信息核对于 2026-12-15。Meta 的 SDK 更新很快，如果你看到的菜单名称和这里略有不同，以 Meta 官方文档为准（文末有链接），或者截图发给我。

预计用时：大约 1.5 到 2 小时，大部分时间在等下载和安装。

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
**路径里不要有中文和空格**，否则 Unity 打包 Android 时容易报奇怪的错。推荐放在 `C:\Dev\`：

```powershell
mkdir C:\Dev
cd C:\Dev
git clone https://github.com/xperia888/quest3-living-room-mr.git
```

第一次克隆会要求登录 GitHub，按弹窗提示在浏览器里授权即可。完成后你会得到 `C:\Dev\quest3-living-room-mr\` 文件夹。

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

---

## 下一步

软件都装好后，打开 [02-solar-system-setup.md](02-solar-system-setup.md)，创建 Unity 项目并搭建太阳系场景。

---

## 参考资料（Meta 官方文档）
- [Unity 开发环境要求](https://developers.meta.com/horizon/documentation/unity/unity-development-requirements/)
- [Unity 项目设置](https://developers.meta.com/horizon/documentation/unity/unity-project-setup/)
- [在 Unity 中使用 Link](https://developers.meta.com/horizon/documentation/unity/unity-link/)
- [开启开发者模式](https://developers.meta.com/horizon/documentation/android-apps/enable-developer-mode)
- [Building Blocks 总览](https://developers.meta.com/horizon/documentation/unity/unity-building-blocks-overview/)
- [用 Building Blocks 做透视](https://developers.meta.com/horizon/documentation/unity/unity-passthrough-tutorial-with-blocks/)
- [MR Utility Kit 入门](https://developers.meta.com/horizon/documentation/unity/unity-mr-utility-kit-gs/)（第 2 步会用到）
