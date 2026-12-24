# 文竹 XR

> 戴着头显，喊一声「文竹」，它就替你操作电脑。

文竹 XR 是 PICO 头显里的常驻语音助手：画面里只有一颗悬浮的 3D 小球，没有面板、没有按钮、不用戳屏幕。唤醒词是「文竹文竹」，喊完停顿一下，说完的话就自动断句、送到电脑端识别并执行——开程序、截屏、按键、操作另一台电脑，都行。回答用语音回你，可以选择用你自己的音色。

电脑端（大脑 + 桌面控制台 + 受控端）在另一个仓库：[**文竹 PC**](https://github.com/wenzhu1201/wenzhu-pc)

**当前版本：1.4「竹影」**（versionCode 4，2026-12-24）：设备内唤醒、语音识别可切换、球体双唤醒、不录屏、不弹授权。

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
