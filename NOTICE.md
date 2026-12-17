# NOTICE — 修改声明（GPL-3.0）

本仓库 `ARCH-ICOM-macOS` 是 **ARCH-ICOM** 的修改版本（macOS 桌面移植版）。原项目信息：

- 名称：ARCH-ICOM（ARCH-705 高级版）
- 上游地址：https://github.com/bg2ga/ARCH-ICOM
- 原作者：BG2GA
- 上游版本：`advanced` 分支提交 `cdb3e3368f`（v3.2.10 / versionCode 74，2026-12-12）
- 许可证：GNU General Public License v3.0（`GPL-3.0-only`）

修改时间：**2026 年 12 月**。修改内容：

1. **Android → macOS 桌面移植（`desktop/`）**：使用 Compose Multiplatform Desktop 1.13.0 + Kotlin/JVM 17
   将原 Android 应用移植为 Apple Silicon (arm64) macOS 原生应用，复用上游 Icom LAN/UDP 协议与 CI-V 控制逻辑
   （`icom/`、`rig/`、`core/` 等）；音频 I/O 改用 JavaSound（`javax.sound.sampled`），密码存储改用
   macOS Keychain + AES-256-GCM，设置/日志改为 App 数据目录与 `.properties` 文件；裁剪 Android 专属能力
   （USB 串口 CI-V、悬浮 PTT、外部硬件 PTT、后台服务/通知、应用内更新等）。
2. **SDR 风格频谱/瀑布**：`ui/SpectrumStyle.kt`、`ui/WaterfallImage.kt`、`ui/IcomScopeView.kt` 实现平滑曲线、
   渐变填充、峰值保持、相对 dB 网格、对齐 MHz 频率刻度、4 套调色板与平滑/刷新率设置。
3. **语音记录**：`core/AudioChatCore.kt`、`core/AudioChat.kt`、`ui/AudioChatScreen.kt` 与 JavaSound 播放器实现
   电台接收音频自动录制、按语音/静音分段保存 16 kHz 单声道 WAV、索引、微信式聊天界面、左键播放/右键删除。
4. **桌面化界面布局**：`ui/AppShell.kt`（持久侧栏）、`ui/ModeFrame.kt`（桌面页头）、双栏连接页与控制台仪表盘、
   双栏设置、居中的语音记录/通信日志/使用说明；窗口默认 1360×880、最小 1100×700。
5. **高级版移植（2026-12-17，`advanced` 分支）**：合入上游 advanced 3.2.10 的数字模式与解码逻辑，新增
   FT8 / FT4 / FT2、WSPR、JS8Call、JTTY、RTTY、PSK31/63/125、Olivia、CW、SSTV、WEFAX、APRS / AX.25、FreeDATA、
   D-STAR / DV、FreeDV（RADE、700D、700E、1600）与业余卫星页面；将 `cpp/` 原生解码器用 CMake + Apple clang
   编译为 arm64 `libhamdigital.dylib` / `libhamrade.dylib` 并随 `.app` 打包；为 SSTV 编解码器提供最小 AWT 图形兼容层。
   Android 的 `Context`/权限/`AudioRecord`/`AudioTrack`/`BitmapFactory`/`Intent` 调用替换为桌面文件、JavaSound、
   AWT 图像与 JFileChooser；APRS/卫星定位使用 Maidenhead 网格中心。原 macOS 版 SDR 频谱/瀑布、语音记录、
   桌面布局与 Keychain 密码存储全部保留。
6. 新增单元测试、原生解码器冒烟测试、README/第三方声明/截图等文档。

本仓库最初作为跨平台仓库 `ARCH-ICOM-ports` 的 macOS 部分创建（2026-12-16），后于 2026-12-17 拆分为独立仓库
`ARCH-ICOM-macOS`；Android 部分见 https://github.com/BG5WDZ/ARCH-ICOM-Android 。

除上述修改外，上游代码的版权归原作者及其他权利人所有。所有修改后的文件及本衍生作品继续按
**GNU GPL v3.0（`GPL-3.0-only`）** 分发，完整许可证见 [LICENSE](LICENSE)。
如再分发本作品的二进制形式（`.app` 等），请按 GPL-3.0 第 6 条同时提供对应源代码（本仓库相应版本）
及本修改声明，并不得移除任何许可证、版权与第三方声明文件。

本仓库与 Icom Inc. 及其他设备厂商没有隶属、赞助、认证或授权关系。
