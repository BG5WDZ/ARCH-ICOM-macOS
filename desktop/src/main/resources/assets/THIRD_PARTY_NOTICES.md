# ARCH-ICOM macOS 高级版 第三方声明

本仓库基于 [bg2ga/ARCH-ICOM](https://github.com/bg2ga/ARCH-ICOM)（作者 BG2GA，GPL-3.0）的 `advanced` 分支
（v3.2.10）修改，并保留 macOS 基础移植版的 SDR 频谱/瀑布、语音记录与桌面化界面。各第三方源码目录内保留了
原始许可证与修改记录（如 `desktop/src/main/cpp/*/LICENSE`、`ANDROID_CHANGES.txt`、`desktop/src/main/java/om/sstvencoder/LICENSE`、
`desktop/src/main/java/xdsopl/robot36/LICENSE` 等）。

## 上游与基础项目

| 组件 | 用途 | 许可证 | 来源 |
| --- | --- | --- | --- |
| ARCH-ICOM / ARCH-705 | 原始 Android 应用、数字模式、UI、Icom 直连协议与控制逻辑 | GPL-3.0 | https://github.com/bg2ga/ARCH-ICOM （BG2GA） |
| hamdigital-android | Android UI、数字模式与本地音频框架基础 | GPL-3.0 | https://github.com/Mark9099/hamdigital-android |
| FT8CN Icom Wi-Fi 协议实现 | IC-705 LAN/UDP 协议参考与适配（`desktop/src/main/java/uk/hamdigital/icom/`） | MIT | BGY70Z / FT8CN |
| kappanhang / rsba1-core | Icom RS-BA1 协议研究参考 | MIT | 上游项目 |

## 高级版原生解码器与数据（`desktop/src/main/cpp/`）

| 组件 | 用途 | 许可证 | 来源 |
| --- | --- | --- | --- |
| ft8_lib | FT8 / FT4 / FT2 编解码 | MIT | Kārlis Goba |
| WSJT-X wsprd | WSPR 编解码 | GPL-3.0 | https://wsjt.sourceforge.io/ |
| JS8Call | JS8 解码、打包与消息 | GPL-3.0 | https://github.com/js8call/js8call |
| fldigi | RTTY、PSK31/63/125、Olivia、WEFAX | GPL-3.0 | https://github.com/w1hkj/fldigi |
| JTTY | JTTY 数字模式 | GPL-3.0 | WSJT-X Improved 3.2.1 |
| Robot36 | SSTV 解码 | 0BSD | xdsopl/robot36 |
| SSTV Encoder 2 | SSTV 编码 | Apache-2.0 | Olga Miller / om.sstvencoder |
| codec2 / FreeDV | FreeDV、DATAC13/14、语音编码 | LGPL-2.1 | https://github.com/drowe67/codec2 |
| Dire Wolf | APRS / AX.25 | GPL-2.0-or-later | https://github.com/wb2osz/direwolf |
| rade_c / Opus FARGAN | RADE V1 语音与神经网络声码器 | BSD-2 / BSD-3 | RADE / Opus 上游项目 |

## macOS 端运行与构建依赖

| 组件 | 用途 | 许可证 |
| --- | --- | --- |
| Kotlin 2.4 / kotlinx-coroutines（含 -swing） | 语言与协程 | Apache-2.0 |
| Compose Multiplatform / Compose Desktop（含 Skiko、Material3、Material Icons Extended） | macOS 桌面 UI 与渲染 | Apache-2.0 |
| org.json | JSON 解析（电台档案） | JSON License |
| predict4java | SGP4/SDP4 轨道、过境与多普勒计算 | MIT |
| JUnit 4 | 单元测试（仅测试） | EPL-1.0 |
| OpenJDK (Amazon Corretto 17) | 构建与打包时裁剪的运行库 | GPL-2.0 with Classpath Exception |
| Orbitron 字体（`orbitron.ttf`） | 界面标题字体 | SIL OFL 1.1（见 `licenses/Orbitron-OFL.txt`） |

## 数据与兼容层

- `desktop/src/main/resources/assets/world.bin`：由 Natural Earth（公共领域）生成的世界陆地/国界轮廓数据。
- 业余卫星默认 TLE：上游内置示例，可在应用内通过 CelesTrak 更新（公共轨道数据）。
- `desktop/src/main/java/android/graphics/`：本移植新增的最小 AWT 图形兼容层，仅用于承载上游 SSTV 编解码器的
  `Bitmap`/`Canvas`/`Paint` 等 API；不是 Android 运行时，也不包含 Android 专有代码。

## 分发说明

- 本仓库整体按 **GNU GPL v3.0（`GPL-3.0-only`）** 分发，完整条款见 `LICENSE`。
- 不得移除本文件、`NOTICE.md` 及源码目录中的任何原始许可证/声明文件。
- 分发修改后的二进制（`.app` 等）时，请按 GPL-3.0 同时提供对应版本源码及修改声明。
- 本项目与 Icom Inc.、Yaesu、Motorola Solutions 或其他设备厂商无隶属、授权或认可关系；相关商标归各自权利人所有。
