# ARCH-ICOM macOS 版（Apple Silicon / arm64）

本仓库是 [bg2ga/ARCH-ICOM](https://github.com/bg2ga/ARCH-ICOM) **advanced 分支（高级版 v3.2.10）** 的 macOS 桌面移植版（修改声明见 [NOTICE.md](NOTICE.md)），同时保留 macOS 版已有的 SDR 风格频谱/瀑布与语音记录功能。
原项目是 Android（Kotlin + Jetpack Compose）应用；本移植使用 **Compose Multiplatform Desktop 1.13.0 + Kotlin/JVM 17**
复用原有 UI 与 Icom LAN/UDP 协议层，并在 Apple Silicon 上通过 CMake + Apple clang 编译高级版全部原生 C/C++ 解码器（arm64 dylib），在 macOS 上原生运行。

当前工作分支为 `advanced`；已包含 FT8 / FT4 / FT2、WSPR、JS8Call、JTTY、RTTY、PSK31 / 63 / 125、Olivia、CW、SSTV、WEFAX、APRS / AX.25、FreeDATA、D-STAR / DV、FreeDV（RADE、700D、700E、1600）与业余卫星跟踪。

## 运行

- 从源码运行（需要 JDK 17、CMake 3.22+ 与 Xcode Command Line Tools；Gradle 会自动编译原生解码器）：

  ```bash
  ./gradlew :desktop:run
  ```

- 打包 `.app`：

  ```bash
  ./scripts/package.sh
  # 输出: dist/ARCH-ICOM.app （脚本内部调用 :desktop:createDistributable 后复制）
  # 或直接: ./gradlew :desktop:createDistributable
  # 输出: desktop/build/compose/binaries/main/app/ARCH-ICOM.app
  ```

- 运行打包好的应用：

  ```bash
  open dist/ARCH-ICOM.app
  ```

  或把 `ARCH-ICOM.app` 拖进「应用程序」文件夹。

  应用内自带精简 Java 运行时（jlink），不依赖系统 JDK 即可运行。应用未做公证/签名，首次打开如被 Gatekeeper
  拦截，请右键 → 打开，或执行：

  ```bash
  xattr -dr com.apple.quarantine ARCH-ICOM.app
  ```

相关仓库：Android 版 [BG5WDZ/ARCH-ICOM-Android](https://github.com/BG5WDZ/ARCH-ICOM-Android)。

## 界面截图

![连接电台](docs/screenshots/macos-connect.png)

![控制台](docs/screenshots/macos-control.png)

![语音记录](docs/screenshots/macos-voice-records.png)

![设置](docs/screenshots/macos-settings.png)

## 桌面界面布局

- 持久 macOS 风格侧栏（`ui/AppShell.kt`）：Orbitron 字标、电台状态卡（连接状态/机型/延迟）、分组导航
  （控制台、语音记录 + 未听角标、通信日志、高级功能、卫星通信、设置、使用说明、连接电台）、呼号/网格/版本页脚。
- 每页统一桌面页头（`ui/ModeFrame.kt`）：标题、机器徽章、副标题与右侧状态/操作；不再显示手机式返回箭头。
- 连接页双栏：左栏为已保存电台列表、连接状态与安全连接提示；右栏为设备型号/网关 COM 与登录信息卡片。
- 控制台双栏仪表盘：左主栏为频谱瀑布主卡、VFO A/B 并排卡片、信号与电平、发射控制；
  右侧 360dp 控制轨为功能控制 4 列网格、波段预设与频率步进（4 列）和信道存储（2 列，左键切换 / 右键删除）。
- 设置双栏：左侧分类导航（电台连接/我的台站/音频与发射/高级模式与数据/显示与频谱/机型与固件/检查更新/关于与免责声明，
  以及通联日志快捷入口与退出登录）；右侧内容区最大 760dp 独立滚动。
- 高级功能页：`ui/AppScreens.kt` 中的 `FunctionsScreen` 以桌面网格列出全部数据通信、图像与语音模式；各模式页共用桌面 `ModeFrame`、`RigBar` 与 SDR 瀑布。
- 语音记录为居中 860dp 聊天列（顶部自动录制开关与统计卡片）；通信日志居中 1000dp（搜索/波段/模式筛选卡 + 列表卡）；
  使用说明居中 820dp 阅读栏。
- 默认窗口 1360×880，最小 1100×700；侧栏切页不会被连接轮询拉回，仅在登录/断开状态变化时自动切换页面。

## 已移植的功能

- 连接页：保存的电台档案、自动连接、机型选择（自动识别 / 16 个机型档案，含 RS-BA1 网关机型）、默认/自定义端口、
  用户名密码登录、软开机。
- 控制台：频率/VFO A/B（IC-9700 双接收）、模式/滤波、频谱与瀑布（`IcomScopeView`，SDR 风格：平滑曲线 + 渐变填充 + 峰值保持 + dB/频率网格 + 4 套配色）、S 表/功率/SWR/ALC/COMP/电压/电流表、
  波段预设、频道存储、PTT（按住/点按）、RF 增益、SQL、功率、AGC、NB/NR、ATT/PRE、ATU、中继频差/哑音、卫星模式等全部 CI-V 控制。
- 音频：**通过电台网络协议的 WiFi/网络音频收发**（Icom UDP，原样保留 `IcomNet`/`IcomAudioUdp` 逻辑）；
  本机播放接收音频、本机麦克风采集用于语音发射（`VoiceTx`/`Transmitter`）已改用 JavaSound（`javax.sound.sampled`）实现。
- 设置：电台连接、我的台站、音频与发射（PTT 方式、发射电平、发射许可确认）、显示与频谱、机型与固件、关于/免责声明。
- 高级模式（自上游 advanced 3.2.10 移植）：
  - 数据通信：FT8 / FT4 / FT2（ft8_lib，自动通联与日志）、WSPR（wsprd、信标、WSPRnet 上传）、JS8Call、JTTY、RTTY / PSK31 / 63 / 125 / Olivia（fldigi）、CW 解码与电台键控、APRS / AX.25（Dire Wolf）、FreeDATA。
  - 图像与语音：SSTV 收发（Robot36 / SSTV Encoder 2）、WEFAX 天气传真（fldigi）、D-STAR / DV 数字语音、FreeDV（codec2 700D/700E/1600 与 RADE V1 + Opus FARGAN 神经声码器）。
  - 卫星：刷新后星历包含 CelesTrak amateur 组全部卫星（当前约 94 颗）；选择页只显示有可用收发频率资料的卫星（内置 8 颗 + SatNOGS DB 频率快照，去重后约 34 颗），无频率资料的不再出现。内置 ISS、SO-50、AO-91、FO-29、RS-44、AO-7、AO-27、AO-123（ASRTU-1，145.850 MHz 上行 67 Hz 亚音 / 435.400 MHz 下行 FM）等；频率快照位于 `desktop/src/main/resources/assets/satellite_frequencies.json`，选中仍未内置的卫星时也会尝试在线查询 SatNOGS DB 并本地缓存 7 天。支持过境预测、多普勒上下行频率计算与 rotctld 云台控制（`predict4java`）。
  - 卫星选择页支持“默认 / 按剩余时间”两种排序：切换排序时自动滚到第一颗；按剩余时间时过境中（已在境内）优先，其后按距下一次过境的剩余时间由近到远排列，显示倒计时和最高仰角，无过境数据排最后。
  - 卫星页与“控制台看频谱”之间切换会保留同一颗卫星和跟踪状态：已开启跟踪时，切到控制台仍继续多普勒跟踪，控制台频谱跟随当前下联频率；切回卫星页继续显示该卫星并保持跟踪。未开启跟踪时不会改写当前电台频率。
  - 多普勒跟踪使用轻量频率更新：首次跟踪只完成一次接收机/VFO/模式配置，稳定后仅在 Doppler 变化达到 10 Hz 时发送频率调谐命令；不会每秒重复切换 MAIN/SUB、VFO 或重设模式，避免频谱持续抖动和接收音频中断。
  - 高级版设置项：FT8 中文国家名、APRS SSID、WSPRnet 上传与报告功率。
- 通信日志：ADIF 记录查看/新增/编辑/删除；导出与导入改为 macOS 文件选择框（`JFileChooser`）。
- 使用指南页、PTT 锁定与发射安全看门狗（与原版一致）。
- 信道存储：左键点击切换已保存信道，**右键点击可删除**（带确认对话框）；macOS 版新增。
- 多电台档案与密码加密存储：原版 Android Keystore 改为 **macOS Keychain**（`security` CLI 保存 AES-256 密钥）+
  AES-GCM；Keychain 不可用时回退到数据目录下 0600 权限的 `.secret.key` 文件。
- 呼号 → DXCC 国家：启动时自动下载 `cty.dat`（与原版一致）。

## 麦克风 / 语音发射（macOS）

- **本机麦克风只用于语音发射**（按住/点按 PTT 说话，`VoiceTx` → 网络 TX 音频）；控制台显示的接收音频/频谱来自电台的
  Icom 网络音频流，不是 Mac 麦克风。未连接电台时按 PTT 不会启动采集。
- 设置 → **音频与发射** 中可：
  - 选择输入设备：`系统默认输入`（跟随 macOS「声音 → 输入」，例如蓝牙耳机）或列表中任一 JavaSound 输入设备
    （实测本机可见：`Default Audio Device`、蓝牙 `HUAWEI FreeClip 2`、`BlackHole 2ch` 等）；
  - 点 **测试麦克风输入** 查看实时电平（dB + 进度条），首次使用会触发 macOS 麦克风授权弹窗。
- `Info.plist` 已包含 `NSMicrophoneUsageDescription`，且 `entitlements.plist` 已加入 `com.apple.security.device.audio-input`
  （jpackage 默认启用 Hardened Runtime，缺这个 entitlement 时 macOS 会静默拒绝麦克风且不会在隐私设置中显示应用）；若之前拒绝过授权，请到
  **系统设置 → 隐私与安全性 → 麦克风** 中允许 `ARCH-ICOM`。
- 蓝牙耳机作为麦克风使用时，macOS 会自动把耳机切到通话（HFP）模式，音质下降且采样率 16 kHz 属正常现象。
- 选择的输入设备保存在 `~/Library/Application Support/ARCH-ICOM/prefs/arch_desktop_audio.properties`。

## 数据位置

- 设置与档案：`~/Library/Application Support/ARCH-ICOM/`
  - `settings.properties`（设置，等价于 Android DataStore）
  - `prefs/*.properties`（电台档案列表、会话恢复、哑音记忆等，等价于 SharedPreferences）
  - `log.adi`（通联日志，ADIF）
  - `cty.dat`（国家/前缀数据缓存）
- 缓存：`~/Library/Caches/ARCH-ICOM/`
- 密钥：macOS Keychain 服务 `uk.hamdigital.archicom.passwords`（账户 `arch705-profile-passwords-v1`）

## 与 Android 版的差异 / 已裁剪的 Android 专属能力

| Android 原功能 | macOS 版处理 |
| --- | --- |
| IC-705 USB 串口 CI-V（usb-serial-for-android） | **移除**；仅保留 LAN/UDP 网络直连（`IcomNet`）。IC-705/IC-7300MK2/IC-9700 等内置 LAN 机型不受影响 |
| 后台常驻前台服务、通知、WakeLock/WiFi 锁 | **移除**；桌面窗口打开期间连接保持，关闭窗口时会先发 PTT off / 退出登录 |
| 系统悬浮 PTT 窗、无障碍服务、外部硬件 PTT 按键/广播 | **移除**；控制台内嵌 PTT 按钮及语音发射保留 |
| 运行时权限（麦克风等） | **移除**；由 macOS 系统隐私设置管理音频输入 |
| 应用内在线升级（Updater） | **移除**；更新请替换 `.app` |
| 分享 Intent / FileProvider / 系统拍照 | 改为复制/保存文件（导出日志使用保存对话框） |
| Android 触觉反馈、相机/相册选择 | 移除 |
| 本地 USB 声卡发送路径（Transmitter 的 AudioTrack 分支） | 简化为仅网络路径（网络直连时与原版 `sendNet` 完全一致） |

## 实现说明（移植层）

- `desktop/src/main/kotlin/uk/hamdigital/core/Platform.kt`：`AppEnv`（数据/缓存目录、资源）、`DesktopPreferences`
  与 `PrefsStore`（`.properties` 文件版 SharedPreferences）、`Log`（替代 `android.util.Log`）。
- `SettingsStore.kt`：去掉 Android DataStore，保留 `Settings` 数据结构与 `flow/save/update/legacy*` 接口。
- `SecretStore.kt`：AES-256-GCM + macOS Keychain 密钥。
- `rig/IcomNet.kt`、`rig/Ic705.kt`、`rig/IcomSessionRecovery.kt`、`icom/*.java`：协议与状态机完整保留；
  删除了 `ConnectivityManager` 网络回调/绑定和 USB 串口代码（`Network` 参数改为占位 `Object`，不绑定网卡，走系统默认路由）。
- `audio/DesktopAudio.kt`、`AudioIn.kt`、`AudioOut.kt`、`TxMic.kt`、`VoiceTx.kt`、`Transmitter.kt`：
  JavaSound `TargetDataLine`/`SourceDataLine` 实现，采样率转换逻辑沿用原版；接收/发射的网络协议路径不变。
- `ui/WaterfallImage.kt`：用 Skia `Bitmap` + Compose `ImageBitmap` 替代 `android.graphics.Bitmap` 绘制瀑布。
- `ui/InlinePtt.kt`：从原 `FloatingPttButton.kt` 提取内嵌 PTT 按钮并去掉 Android 专属依赖。
- `ui/Theme.kt`：`Orbitron` 字体改为从打包资源 `font/orbitron.ttf` 加载（Compose Desktop `LoadedFont`）。
- `desktop/src/main/cpp/`：高级版全套原生 C/C++ 解码器与 JNI 桥；`desktop/build.gradle.kts` 的 `buildNativeMac` 任务用 CMake 生成 `libhamdigital.dylib` 与 `libhamrade.dylib` 并打入 JAR，`engine/NativeLib.kt` 在启动时解包加载。
- `java/om/sstvencoder/`、`java/xdsopl/robot36/`：SSTV 编解码器；`java/android/graphics/` 是仅覆盖这些编解码器所需 API 的 AWT 兼容层（不是完整 Android 实现）。
- 高级模式核心：`core/Modes.kt`、`core/SlotAudio.kt`、`core/SlotDecoder.kt`、`core/FtQso.kt`、`core/Wspr*.kt`、`core/Js8*.kt`、`core/Jtty.kt`、`core/Aprs.kt`、`core/FreeDv.kt`、`core/FreeData.kt`、`core/SstvRx.kt`、`core/SstvTx.kt`、`core/Wefax.kt`、`core/SatelliteCatalog.kt`、`rig/DigitalVoice.kt`。
- 桌面适配：去掉了 Android `Context`/权限/`AudioRecord`/`AudioTrack`/`Bitmap`/`Intent` 调用；APRS 与卫星定位使用设置中的 Maidenhead 网格中心，文件选择改用 `JFileChooser`，FreeDV/D-STAR 语音改用 JavaSound。
- `Main.kt` / `MainViewModel.kt`：桌面入口（`application { Window(...) }`）与纯 Kotlin `MainViewModel`。

## 开发调试

- 启动时可通过环境变量指定初始页面（仅用于本机验证）：

  ```bash
  ARCH_ICOM_START=settings ./gradlew :desktop:run   # 也可 control / functions / ft8 / wspr / js8 / cw / sstv / wefax / aprs / freedv / satellite / log / guide / audiochat
  ```

- 单元测试：

  ```bash
  ./gradlew :desktop:test
  ```

  已移植原项目与高级版的测试并新增 `PlatformPersistenceTest`、`DesktopAudioTest`、`NativeDecodersSmokeTest`，
  共 **131** 个常规测试全部通过（另有 2 个可选联网星历/频率测试默认跳过，可用 `ARCH_ICOM_NETWORK_TEST=1` 启用；覆盖 CI-V 编解码、协议包解析、频谱装配、网关音频装配、网络路由/保活判定、
  日志、设置/档案/加密存储持久化、DXCC 中文化、APRS、卫星预测、音频聊天以及两套 arm64 原生解码库的实际加载与编解码冒烟测试等）。

## 频谱样式（macOS 版新增）

- 参考 SDR++ / SDR# / OpenWebRX 的显示风格：去掉原来的拖影，改为平滑轨迹 + 渐变填充，瀑布使用 SDR 调色板。
- 设置 → 显示与频谱 可调：配色（经典 / Turbo / 绿色 / 紫色）、峰值保持开关、平滑（关/低/中/高）、刷新率（5–30 FPS）。
- 开发预览（无需电台，仅用于调试）：

  ```bash
  ARCH_ICOM_START=control ARCH_ICOM_SCOPE_DEMO=1 ./gradlew :desktop:run
  ```

## 语音记录（macOS 版新增，与 Android 同步）

- 电台接收音频（`AudioIn.netAudio`）自动分段录音：自适应底噪 VAD，静音约 1.2 秒切段，每段 0.8–30 秒，
  保存为 16 kHz 单声道 16-bit WAV（`~/Library/Application Support/ARCH-ICOM/audio_chat/clips/`），索引 `index.tsv`，
  保留最多 300 条 / 300 MB。
- 界面：控制台顶部「语音」按钮（有未听录音时带红点）→ 微信聊天式「语音记录」页：
  日期分隔、左侧头像 + 元数据（频率 · 模式 · 时间）+ 时长自适应宽度的语音气泡、播放/暂停与进度条、未听红点。
  **左键点击播放/停止；右键点击打开菜单，可“复制文件”（将 WAV 文件复制到 macOS 系统剪贴板，可在访达中粘贴）或“删除文件”**（删除带确认框）；顶部可开关「自动录制电台语音」。
- 播放用 JavaSound（16 kHz WAV 自动转换到输出设备采样率），与 Android 端 `AudioChatCore.kt` 共用同一套分段/WAV/索引逻辑。
- 开发预览（合成录音，使用独立数据目录，不污染真实数据）：

  ```bash
  ARCH_ICOM_DATA_DIR=/tmp/archicom-chat-demo ARCH_ICOM_START=audiochat ARCH_ICOM_AUDIOCHAT_DEMO=1 ./gradlew :desktop:run
  ```

## 性能说明

- 语音发射时若蓝牙耳机在 A2DP/HFP 之间切换，JavaSound 采集偶尔会连续返回 0 字节；已加入退避（约 20 ms 后返回）并在
  `VoiceTx`/`MicMonitor` 中检查会话状态，不会产生忙等线程，也不会累积 CPU 占用。
- 频谱瀑布的 5 条拖影改为每条一个 `Path` 绘制，瀑布位图改为整块内存拷贝；实测空闲约 0.1–1% CPU。
  如连接电台后仍觉得 CPU 偏高，可在 设置 → 显示与频谱 把刷新率从 30 FPS 降到 5–15 FPS。

## 已验证与未验证

**已验证**

- `./gradlew :desktop:test`：131 个常规测试全部通过（可选联网星历/频率测试默认跳过）。
- `ARCH_ICOM_NETWORK_TEST=1 ./gradlew :desktop:test --tests "uk.hamdigital.core.SatelliteCatalogTest"`：实测直连 CelesTrak 更新星历成功。
- 联网星历/频率测试同时验证星历返回完整列表，以及未内置频率的 AO-73 可通过 SatNOGS DB 自动补充收发频率。
- `NativeDecodersSmokeTest` 在 macOS arm64 上实际加载 `libhamdigital.dylib` 与 `libhamrade.dylib`，完成 FT8 编码→解码往返、WSPR/JS8/JTTY/RTTY/APRS 合成、codec2 FreeDV、FreeDATA、RADE 与 WEFAX 调用。
- `./gradlew :desktop:run` 启动：连接页、设置页、控制台（未连接状态）均正常渲染，无异常日志；JavaSound 打开输出设备
  （48000 Hz）成功；关闭窗口能正常退出。
- `ARCH-ICOM.app`（arm64）打包成功并可独立启动（字体、资源、运行库齐全）。
- 数据持久化：设置/电台档案/加密密码/日志写入 `~/Library/Application Support/ARCH-ICOM/` 并在重启后恢复。

**未验证（受环境限制）**

- 没有真实 IC-705 / IC-7300MK2 / IC-9700 / RS-BA1 网关，因此**未做与真实电台的联机收发**；
  网络协议、UI 控制命令编码和状态机沿用原版代码，仅做了单元测试与逻辑审查。
- 未在真实无线电台上验证网络音频收发与语音 PTT 的实际听感（音频链路代码路径与 Android 网络模式一致）。
- 高级解码器已完成原生库加载与基础编解码冒烟测试，但未在真实无线电信号下逐模式验收 FT8/WSPR/JS8/JTTY/RTTY/PSK/Olivia/CW/SSTV/WEFAX/APRS/FreeDATA/FreeDV/D-STAR 的通联效果。
- macOS 版使用 Maidenhead 网格中心作为 APRS/卫星位置，未集成 macOS CoreLocation 实时定位；未提供 Android 的 USB 串口 CI-V、后台常驻/悬浮 PTT 与外部硬件按键 PTT。
- 未验证与 IC-9700 双接收 / 卫星模式等机型的实机交互。

## 许可

GNU GPL v3.0（与本项目一致），见 `LICENSE` 与 `THIRD_PARTY_NOTICES.md`。
