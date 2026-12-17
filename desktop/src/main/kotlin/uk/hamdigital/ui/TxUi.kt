// Transmit controls shared by the modes: the licence notice (shown once, before the first transmission; Settings can
// show it again), the TX indicator, and the FT8 / FT4 transmit panel (enable, Call CQ, Halt, 1st / 2nd slot, the six
// messages with the next one lit, the TX offset, and what is happening).
package uk.hamdigital.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.collectAsState
import uk.hamdigital.MainViewModel
import uk.hamdigital.audio.Transmitter
import uk.hamdigital.core.FtQso

/** A red "TX" banner while transmitting, with Halt. */
@Composable
fun TxBanner(onHalt: () -> Unit) {
    val on by Transmitter.on.collectAsState()
    if (on) Row(Modifier.fillMaxWidth().background(Pal.Red, RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        uk.hamdigital.ui.Text("正在发射", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Button(onHalt, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Pal.Red), contentPadding = PaddingValues(horizontal = 14.dp)) { uk.hamdigital.ui.Text("停止") }
    }
}

/** FT8 / FT4 transmit panel. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FtTxPanel(qso: FtQso, gate: TxGate) {
    val q by qso.state.collectAsState()  // the contact
    TxBanner { qso.halt() }
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SmallChip(if (q.enabled) "TX: on" else "TX: off", q.enabled) { if (q.enabled) qso.enable(false) else gate.ask { qso.enable(true) } }
        SmallChip("Call CQ", q.enabled && q.dx.isEmpty() && q.next == 6) { gate.ask { qso.callCq() } }
        SmallChip("Halt", false) { qso.halt() }
        SmallChip(if (q.secondSlot) "2nd slot" else "1st slot", false) { qso.setSlot(!q.secondSlot) }
        uk.hamdigital.ui.Text("TX ${q.txHz} Hz", color = Pal.Red, fontSize = 12.sp)
    }

    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        val columns = when {
            maxWidth >= 600.dp -> 6
            maxWidth >= 300.dp -> 3
            else -> 2
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            (1..6).chunked(columns).forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    group.forEach { n ->
                        val text = qso.text(n, q)
                        val ok = n == 6 || q.dx.isNotEmpty()
                        TxMessageChip(
                            text = "Tx$n ${if (ok) text else "-"}",
                            selected = n == q.next,
                            modifier = Modifier.weight(1f),
                        ) { if (ok) qso.setNext(n) }
                    }
                    repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }

    uk.hamdigital.ui.Text(
        listOfNotNull(
            q.dx.takeIf { it.isNotEmpty() }?.let { "DX $it ${q.dxGrid}" },
            q.rcvd.takeIf { it.isNotEmpty() }?.let { "rcvd $it" },
            q.status.ifEmpty { null },
            if (q.logged) "logged" else null,
        ).joinToString("  •  ").ifEmpty { if (qso.myCall.isBlank()) "请先在设置中填写呼号和网格" else "" },
        color = if (q.enabled) Pal.Amber else Pal.Muted,
        fontSize = 12.sp,
        fontFamily = FontFamily.Default,
        maxLines = 2,
    )
}

@Composable
private fun TxMessageChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        ArchPressable(onClick, modifier.heightIn(min = 32.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.fillMaxWidth()
                    .clip(CircleShape)
                    .background(if (selected) Pal.Accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.055f))
                    .padding(horizontal = 9.dp, vertical = 7.dp),
            ) {
                uk.hamdigital.ui.Text(
                    text,
                    Modifier.fillMaxWidth().basicMarquee(),
                    color = if (selected) Pal.Text else Pal.Text2,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                )
            }
        }
    }
}
/** Typing and sending for the keyboard modes: a text box, Send, and quick messages (CQ, 73) with your callsign. */
@Composable
fun SendBox(myCall: String, mode: String, onSend: (String) -> Unit, onLog: (() -> Unit)? = null, extra: @Composable RowScope.() -> Unit = {}) {
    var text by remember { mutableStateOf("") }       // being typed
    val call = myCall.ifBlank { "MYCALL" }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
        CompactField(text, { text = it.uppercase() }, "Type to send ($mode)", Modifier.weight(1f))
        Button({ if (text.isNotBlank()) { onSend(text.trim()); text = "" } }, contentPadding = PaddingValues(horizontal = 14.dp)) { uk.hamdigital.ui.Text("Send") }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        SmallChip("CQ", false) { onSend("CQ CQ CQ DE $call $call $call PSE K") }      // calling CQ
        SmallChip("73", false) { onSend("TNX FER QSO 73 DE $call SK") }               // ending a contact
        SmallChip("Callsign", false) { text = (text + " $call").trim() }              // your call into the box
        if (onLog != null) SmallChip("Log", false, onClick = onLog)                  // log the contact (the form)
        extra()
    }
}

