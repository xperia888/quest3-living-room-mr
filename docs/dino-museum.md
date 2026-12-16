# 恐龙博物馆模式

真实大小的恐龙出现在客厅里：从沙发后面或墙里走出来，会走动、会叫，可以和自己比大小。
只用手势，不需要手柄。

## 怎么打开

恐龙博物馆是一个**单独的应用**（包名 `io.github.xperia888.livingroom.dino`），
在 Quest 应用库里叫「客厅恐龙博物馆」（在"未知来源"分类里），和「客厅太阳系」是两个图标。

打包和安装（Windows PowerShell，在仓库根目录，用 JDK 21）：

```powershell
$env:JAVA_HOME = "C:\Users\diamo\.jdks\jbr-21.0.11"
.\gradlew.bat :dino:assembleDebug
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r dino\build\outputs\apk\debug\dino-debug.apk
```

第一次打开会请求"空间数据"权限，请点允许（用来读取墙、沙发的位置）。
如果还没扫描过房间：Quest 设置 → 物理空间 → 空间设置 → 设置房间。

## 怎么玩

1. 腰部前方有个小展台，站着 6 只逼真的小恐龙模型：霸王龙、三角龙、波塞冬龙（长脖子）、剑龙、甲龙、伶盗龙。
2. 把手伸到小恐龙上（换另一只时，原来那只马上消失，不会叠在一起）（手靠近时它会变大一点），停一下，真实大小的那只恐龙就会在展台正前方出现。
   下面的"真实大小/房间大小""再见"按钮要多停一会儿（约 0.35 秒）才会触发，防止拿小恐龙时误碰：
   - 小恐龙（伶盗龙）从沙发、柜子后面绕出来；
   - 大恐龙从你正前方的墙里走出来。客厅装不下的大恐龙（比如 27 米长的波塞冬龙），身体一部分会留在墙外面，
     头伸进客厅里。墙和家具遮挡目前默认关闭（它会把整只恐龙挡掉，待修），可用
     `adb shell setprop debug.dino.occlusion 1` 打开试验。
3. 恐龙走到你面前约 1.8 米处停下，吼一声，左前方出现资料卡（中英文名字、体长、体重、年代、3 条小知识）。
4. 比大小：按展台下面中间的"比大小"按钮（默认关），恐龙旁边立起一把尺子，标出"你有多高"和"恐龙的臀部有多高、是你的几倍"。把手举高，会显示"你的手"能够到多高。
5. 可以走过去绕着恐龙看（应用是"无边界"的，走出原地边界小圈也不会弹提示；全程透视，注意脚下）：你走动或站得很近时，恐龙站着不动；展台留在原地，回到展台旁边它才会继续跟着你（找不到展台超过 10 秒，它也会自己飞回你面前）。
6. 用手摸一摸恐龙，它会转过来叫一声。
6. 展台下面的按钮：
   - "真实大小 / 房间大小"：房间大小会把恐龙缩小到最高约 1.6 米、最长约 3.5 米；
   - "再见"：恐龙转身跑回去。
7. 每玩 15 分钟提醒休息 20 秒，玩满 30 分钟自动收起。

## 代码在哪里

都在 `dino/` 模块里（`dino/src/main/java/io/github/xperia888/livingroom/dino/`），不改动太阳系的代码：

| 文件 | 作用 |
|---|---|
| DinoActivity.kt | 入口：透视、空间数据权限、读取房间扫描 |
| DinoMuseum.kt | 总管：展台、触摸、召唤/离开、资料卡、尺子、休息提醒 |
| Dinosaur.kt | 一只恐龙：出场、走动、转身、吼叫、被摸时的反应、离开 |
| DinoRoom.kt | 房间：墙/家具遮挡、出场位置、避开家具 |
| DinoSpecies.kt | 6 种恐龙的资料、小知识、模型尺寸、叫声 |
| DinoSounds.kt | 立体声叫声和脚步声 |
| DinoVisuals.kt | 文字牌、按钮、尺子的图片 |
| BreakReminder.kt | 休息提醒（和太阳系同样的规则） |

素材：`dino/src/main/assets/models/dinos/`（模型）、`dino/src/main/assets/audio/dino/`（声音），来源和授权见 CREDITS.md。

## 可以调的开关

| 位置 | 开关 | 说明 |
|---|---|---|
| Dinosaur.kt | `MODEL_FACES_BACKWARD` | 恐龙倒着走（尾巴在前）就改成 true |
| DinoMuseum.kt | `FLIP_TEXT_FACING` | 文字是镜像的就改成 true |
| DinoRoom.kt | `USE_OCCLUSION` | 墙和家具挡住恐龙的效果（还要 `debug.dino.occlusion 1` 才生效，默认关） |
| DinoSounds.kt | `MASTER` | 整体音量 |
| DinoSpecies.kt | `walkSpeed` | 每种恐龙的走路速度（脚在地上"滑"就调小/调大） |

## 关于"腕龙"

免费、可商用、又逼真又带走路动画的腕龙模型没找到，先用同样是长脖子蜥脚类的**波塞冬龙**
（Sauroposeidon，模型作者把它标为 Paluxysaurus，这个名字后来被归入波塞冬龙）。
模型来源和授权（CC BY 4.0）见 CREDITS.md。动画只有待机、吼叫、吃东西、走路四种，"跑"也用走路动画。
