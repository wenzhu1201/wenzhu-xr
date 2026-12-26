# 文竹 XR

> 戴着头显，喊一声「文竹」，它就替你操作电脑。

![待机时就一颗球浮在场景里：捏住球上下拖，它就往你跟前或远处走，下面给出「近了 8 cm」这样的距离提示](docs/screenshots/xr1.jpeg)

![捏一下球弹出「文竹 · 设置」：最上面那条按住就能把面板拖到任何地方（左右、上下都行），「大模型」页里这台电脑有什么模型就列什么，点一下立刻切过去](docs/screenshots/xr2.jpeg)

![「语音识别」页：本机 faster-whisper（有显卡就走显卡，没有自动退 CPU）、千问 ASR 一档一档列出来，点哪个换哪个；面板开着的时候球缩成一个小球浮在上方，底部那排小按钮能一格一格挪面板、回中、刷新](docs/screenshots/xr3.jpeg)

电脑端控制台的截图也放在这里（`pc1`~`pc4`：本机/局域网模型、云端接口、语音识别、念白用的是你自己的声音），另有[发布页](https://github.com/wenzhu1201/wenzhu-xr/releases/tag/v1.4)可整套下载。

文竹 XR 是 PICO 头显里的常驻语音助手：画面里只有一颗悬浮的 3D 小球，没有面板、没有按钮、不用戳屏幕。唤醒词是「文竹文竹」，喊完停顿一下，说完的话就自动断句、送到电脑端识别并执行——开程序、截屏、按键、操作另一台电脑，都行。回答用语音回你，可以选择用你自己的音色。

电脑端（大脑 + 桌面控制台 + 受控端）在另一个仓库：[**文竹 PC**](https://github.com/wenzhu1201/wenzhu-pc)

**当前版本：1.4**（versionCode 5，2026-12-25）：新增「捏球出面板」——戴着头显、手边没手柄，也能直接换大模型和语音识别；设备内唤醒、球体双唤醒、不录屏、不弹授权。

## 为什么是「一颗球」

- **不打断你看东西**：AR 常驻，球只在需要时浮出来，其余时间待机呼吸
- **不用手**：全程语音，唤醒 → 说话 → 停顿断句，全自动
- **不弹授权**：不做录屏/截屏，所以不会每次启动都弹一次 MediaProjection 授权
- **设备内唤醒**：唤醒词在头显本地用 sherpa-onnx 关键词模型识别，不联网、不上传、不常开麦克风上云

## 交互流程

```
待机（球在角落里呼吸）
  ↓ 说「文竹文竹」
唤醒（球变大、转向你）
  ↓ 说话，停顿约 0.8 秒自动断句
上传 PCM → 电脑端大脑
  ↓ 语音识别 → 大模型决策 → 调工具执行
球变成「想」的状态
  ↓ 拿到回答
播语音（系统声或你自己的音色）+ 球回到待机
```

## 戴着头显换模型（捏球出面板）

平时窗口里只有一颗球。**捏一下球**（射线点在球上，或手指点在球上），右侧滑出一块面板：

面板只有 340dp 宽、整块高约 370dp——头显的窗口是 400dp 见方的盒子，装不下两组长列表，所以上面是**两个胶囊页签**，一次只放一组：

| 页签 | 里面是什么 |
|---|---|
| 大模型 | 电脑端装了几个 ollama 模型、别的机器上有几个，就显示几个。点一个立刻切，下次说话就用它 |
| 语音识别 | 电脑端真能用的几档（whisper / 千问 0.6B / 千问 1.7B / 自己挑的模型文件夹 / 已配好的云端），点一个就切 |

面板顶上还显示 `念白：你的声音（固定）` 和 `电脑：192.168.x.x:8770`。念白**只看不改**。

- 面板 20 秒没动、或者点「收起」，就自动收掉，只剩球
- 换模型是「只做切换」：扫模型、填云端 Key、指定 ASR 文件夹路径这些仍然在电脑端「文竹 PC」里做
- 别人电脑上的模型名不用跟着这份文档走——面板是问大脑实时读的，装什么就显示什么
- 面板顶上会写现在连的是哪台电脑（`电脑：192.168.x.x:8770`），排障时看一眼就知道连对没有

## 装到别人的机器上（不用问他要 IP）

电脑端每 3 秒在局域网里广播一声，头显这边在后台听着（UDP 8771）：

- 第一次装上、还没存过地址 → 自动发现，找到就存下来并连过去，全程不用填一个数字
- 已经存过（比如你自己这台） → 直接用存好的，发现到不同地址才改
- 6 秒没听见广播 → 退回用上次的地址，不影响已连着的

麦克风权限第一次会问一次（问完就再也不弹）；**就算拒了也不会崩**，球和设置面板照常能用，只是听不见。

## 编译

需要：

- JDK 17+，Android SDK（`compileSdk 35`）
- **PICO Spatial SDK**（`com.pico.spatial`，从 PICO 开发者后台下载）
- 头显：PICO 4 / PICO 4 Pro 等（`minSdk 35`，arm64-v8a）

步骤：

1. 新建 `local.properties`（参考 `local.properties.example`），填自己的 SDK 路径：
   ```
   sdk.dir=C\:\\Users\\<你>\\AppData\\Local\\Android\\Sdk
   spatial.tools.dir=C\:\\Users\\<你>\\AppData\\Local\\PICO\\sdk
   ```
2. 把 PICO Spatial SDK 里的 `jniLibs`（`libspatial*.so`、`libonnxruntime*.so` 等）拷到
   `app/src/main/jniLibs/arm64-v8a/`。
   > 这些是 PICO 的专有库，**不随本仓库分发**，需要自己从 SDK 里拷。
3. 编译：`build_apk.bat`，产物在 `app/build/outputs/apk/debug/app-debug.apk`
4. 装到头显：`adb install -r app\build\outputs\apk\debug\app-debug.apk`

## 连到电脑端

打开「文竹 XR」，在设置里填：

| 项 | 填什么 |
|---|---|
| 电脑 IP | 跑「文竹 PC」那台电脑的局域网 IP，例如 `192.168.1.10` |
| 端口 | `8770` |
| token | 和电脑端 `config.json` 里 `server.token` 一致 |

## 工程结构

```
app/src/main/
├── java/com/wenzhu/lanagent/
│   ├── ui/WenzhuOrb.kt        那颗 3D 小球（待机/听/想/说 四种状态，自发光）
│   ├── ui/WenzhuRoot.kt       球 + 捏出来的设置面板（20 秒自动收起）
│   ├── ui/SettingsPanel.kt    面板本体：换大模型、换耳朵
│   ├── net/Settings.kt        面板要的数据从电脑端哪些接口拿、怎么切
│   ├── voice/VoiceLoop.kt     麦克风采集 + 静音断句
│   ├── voice/Kws.kt           设备内唤醒词（sherpa-onnx）
│   ├── voice/Speaker.kt       回放电脑端传来的音频
│   ├── net/Brain.kt           和电脑端的 WebSocket 通道
│   ├── core/Session.kt        把上面几块串起来
│   ├── platform/MicService.kt 前台服务，球在后台也能听
│   └── Prefs.kt               保存 IP / 端口 / token
├── java/com/k2fsa/sherpa/onnx/  sherpa-onnx 的 Kotlin 绑定
├── assets/kws/                 唤醒词模型（encoder/decoder/joiner + keywords）
└── res/                        图标、主题、字符串
```

语音识别和大模型都在电脑端，头显只负责听和说，所以头显端很轻、不吃显存、不发热。

## 技术点

- **PICO Spatial SDK** 的 `SpatialApplication` + Compose for Spatial 做常驻空间 UI
- 小球是自绘的 3D 球体，带自发光，压在亮背景窗口前也能看清
- 唤醒词双说确认（`wake_repeat=2`），避免日常说话误唤醒
- 断句靠能量阈值 + 静音时长，说完停一下就发，不用点「发送」
- 全链路走局域网 WebSocket，语音不出本机网络
