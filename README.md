# 客厅太阳系 / 恐龙博物馆（Quest 3 混合现实）

在 Meta Quest 3 的混合现实（透视）里，把真实客厅变成可以互动的太阳系和恐龙博物馆，给孩子玩，也适合全家一起玩、一起学。

- **太阳系模式**：缩小的太阳系铺在客厅地板上，行星绕太阳公转；用手"捡起"行星放大看，显示中英文名称和儿童小知识。
- **恐龙博物馆模式**（MVP 之后）：真实大小的恐龙从沙发或墙后面走出来，可以和恐龙比身高。
- **技术栈**：Unity 6.3 LTS + Meta XR All-in-One SDK（OpenXR、透视、MR Utility Kit 场景理解、Interaction SDK 手势交互），只用手势，不需要手柄。

## 开发计划（MVP：太阳系）

| 步骤 | 内容 | 文档 | 状态 |
|---|---|---|---|
| 1 | Windows 开发环境搭建（开发者模式、Unity、Meta 工具） | [docs/01-setup-windows.md](docs/01-setup-windows.md) | 待你完成 |
| 2–3 | 太阳系主体：MRUK 找空地避开家具，太阳 + 8 颗行星公转；手势抓起放大，中英文名称和小知识；休息提醒 | [docs/02-solar-system-setup.md](docs/02-solar-system-setup.md) | 代码已完成，待在 Unity 里搭建场景 |
| 4 | 打包上真机、和孩子试玩调整；整理素材授权清单 | — | 待开始 |

MVP 之后：恐龙模式、问答闯关与徽章、中英语音朗读。

## 仓库结构

```
quest3-living-room-mr/
├── docs/              # 每一步的图文指南
├── LivingRoomMR/      # Unity 项目
│   └── Assets/_Project/   # 我们自己写的场景、脚本、素材都放这里，和 SDK 文件分开
│       └── Scripts/SolarSystem/  # 太阳系模式的全部代码
├── CREDITS.md         # 3D 模型、贴图、音频的来源和授权
├── .gitignore         # 排除 Unity 自动生成的大文件夹
└── .gitattributes     # 模型 / 贴图 / 音频走 Git LFS
```

## 关于儿童使用

根据 [Meta 家长须知](https://www.meta.com/quest/parent-info/)：Quest 3 需 10 岁以上使用，10 到 12 岁需使用家长管理的账号，10 岁以下不能使用。建议每次游玩时间短一些、经常休息（应用里会加休息提醒）。

## 素材授权

所有第三方素材的来源和授权见 [CREDITS.md](CREDITS.md)。
