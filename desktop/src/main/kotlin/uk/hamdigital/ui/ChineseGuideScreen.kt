// SPDX-License-Identifier: GPL-3.0-only
// ARCH-ICOM macOS port (modified from ARCH-ICOM by BG2GA, 2026-12); see LICENSE and NOTICE.md.
package uk.hamdigital.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Chinese operating guide and legal notice for ARCH-ICOM. */
@Composable
fun ChineseGuideScreen(onBack: () -> Unit) {
    ModeFrame(
        title = "使用说明",
        onBack = onBack,
        showBack = false,
        subtitle = "连接、频谱、高级解码、发射与免责声明",
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 820.dp).fillMaxWidth().fillMaxHeight().verticalScroll(rememberScrollState())
                    .padding(bottom = 28.dp),
            ) {
                ArchCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp)) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Section("连接")
                        Body("ARCH-ICOM 由 Mac 直接连接 ICOM 电台，不使用 wfweb、wfview 或任何中转服务器。\n\n" +
                            "1. 带 LAN/WiFi 的机型直接接入网络；无内置 LAN 的 USB 机型通过 RS-BA1 Server PC 或 ARCH 树莓派网关接入。\n" +
                            "2. 确认控制、串口、音频三个 UDP 端口。默认是 50001 / 50002 / 50003。\n" +
                            "3. 在登录页填写电台地址、用户名和密码。地址可以是 IP 或域名。\n" +
                            "4. 修改过端口时取消“使用默认端口”，填写实际端口后登录。")

                        Section("多台电台")
                        Body("设置页可以保存多台 ICOM 电台的名称、地址、账号和端口。选择“使用”后返回登录页，信息会自动填入。登录成功后地址、用户名和密码会保存在本机，升级或重新登录不会要求重复输入。")

                        Section("频谱和音频")
                        Body("连接成功后，音频和频谱来自当前电台的网络数据流。macOS 高级版保留 SDR 风格频谱/瀑布：平滑轨迹、渐变填充、峰值保持、相对 dB 网格、4 套配色与刷新率设置。\n\n" +
                            "点击或拖动频谱可以选择工作频率；频谱带宽、速度和刷新率可在主界面或设置中调整。接收音频可通过本机输出播放。")

                        Section("语音记录")
                        Body("保留桌面版语音记录功能：自动录制电台接收音频，按语音/静音分段保存为 16 kHz 单声道 WAV，并用类似微信语音的聊天界面展示；左键播放/停止，右键删除，顶部可关闭自动录制。录音只保存在本机数据目录。")

                        Section("高级模式（解码与数字语音）")
                        Body("侧栏「高级功能」或控制台右上角「功能」进入模式页：\n\n" +
                            "• 数据通信：FT8 / FT4 / FT2、WSPR、JS8Call、JTTY、RTTY、PSK31、Olivia、CW、APRS / AX.25、FreeDATA。\n" +
                            "• 图像与语音：SSTV 收发、WEFAX 天气传真、D-STAR / DV 与 FreeDV（RADE、700D、700E、1600）。\n" +
                            "• 卫星通信：支持卫星双频的上游机型可使用业余卫星页，按 TLE 预测过境并计算 2m/70cm 多普勒。\n\n" +
                            "高级模式使用随应用打包的原生解码器（ft8_lib、wsprd、fldigi、JS8Call、JTTY、codec2、Dire Wolf、RADE/Opus 等）。首次发射前仍需确认发射许可；FT8/WSPR/JS8 等时隙模式要求 Mac 系统时钟准确。APRS 信标使用设置中 Maidenhead 网格的中心位置，不读取 GPS。")

                        Section("发射")
                        Body("主界面与数字语音页提供按住/点按式 PTT；macOS 版不包含 Android 的悬浮 PTT、系统级外部硬件按键 PTT 与后台常驻服务。发射前必须确认天线或假负载、功率和 SWR，并保持电台本机可控。\n\n" +
                            "应用内置发射看门狗、断链保护和 PTT 锁，但不能替代电台侧的 TX Time-out Timer 与硬件保护。")

                        Section("标准控制范围")
                        Body("频率、模式、滤波器、增益、静噪、功率、前置放大、衰减、AGC、NB、NR、VFO A/B、频谱、音频、PTT、频道、日志和高级解码器均通过 ICOM 网络 / RS-BA1 与 CI-V 接口工作。\n\n" +
                            "macOS 版通过电台网络直连传输收发音频；Android 的 USB OTG 串口 CI-V 与系统级语音通话控制不在此版本中。")

                        Section("版本与来源")
                        Body("macOS 高级版基于上游 ARCH-ICOM advanced 分支（3.2.x）的解码与数字模式能力，并保留原 macOS 版的 SDR 频谱、语音记录、桌面布局与 GPL-3.0 合规文件。\n\n" +
                            "支持 16 个 ICOM 机型连接档案；无内置 LAN 的机型使用 RS-BA1 Server 网关。")

                        Section("在线更新")
                        Body("macOS 版当前通过 GitHub Releases 下载新的 .app 包进行更新；电台档案、呼号、日志与语音记录保存在 ~/Library/Application Support/ARCH-ICOM/，替换应用不会清除。")

                        Section("免责声明与责任限制")
                        Body("本软件按“现状”和“现有可用”状态提供，不附带任何明示或默示担保。作者、贡献者和分发者不保证软件、设备、网络、音频、频谱、PTT、更新或控制命令在任何情况下正常工作。\n\n" +
                            "使用者必须自行遵守全部适用法律、业余无线电执照、频率、功率、呼号、电磁兼容和射频暴露要求，并对实际发射及全部后果承担全部责任。远程控制可能发生断网、丢包、命令丢失、PTT 卡住、误调谐、设备过热、意外发射、干扰、数据损坏或人身财产损失。远程发射前必须开启实际电台自身的 TX Time-out Timer，使用假负载或确认天线与 SWR，并保持有人值守。\n\n" +
                            "在法律允许的最大范围内，作者、贡献者、分发者和维护者不对任何直接、间接、偶然、特殊、惩罚性或后果性损失承担责任，包括人身伤害、死亡、设备或财产损坏、数据丢失、通信中断、利润损失、行政或法律处罚及第三方索赔。安装、连接、发射或继续使用即表示接受本免责声明。")
                    }
                }
            }
        }
    }
}

@Composable private fun Section(t: String) {
    Row(Modifier.padding(top = 16.dp, bottom = 4.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Box(
            Modifier.size(3.dp, 14.dp).clip(RoundedCornerShape(2.dp)).background(Pal.Cyan),
        )
        uk.hamdigital.ui.Text(t, color = Pal.Cyan, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
    }
}
@Composable private fun Body(t: String) = uk.hamdigital.ui.Text(t, color = Pal.Text2, fontSize = 13.sp, lineHeight = 21.sp)
