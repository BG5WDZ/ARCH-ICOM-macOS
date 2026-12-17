package uk.hamdigital.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.hamdigital.MainViewModel
import uk.hamdigital.Screen
import uk.hamdigital.audio.VoiceTx
import uk.hamdigital.audio.Transmitter
import uk.hamdigital.core.HamlibRotator
import uk.hamdigital.core.Locator
import uk.hamdigital.core.PrefsStore
import uk.hamdigital.core.SatelliteCatalog
import uk.hamdigital.core.SatelliteInfo
import uk.hamdigital.rig.Ic705
import uk.hamdigital.rig.SatellitePttGuard
import uk.hamdigital.rig.RigState
import uk.me.g4dpz.satellite.GroundStationPosition
import uk.me.g4dpz.satellite.PassPredictor
import uk.me.g4dpz.satellite.TLE
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Date
import kotlin.math.cos
import kotlin.math.sin

private data class SatLive(val az: Double, val el: Double, val range: Double, val rate: Double, val down: Long, val up: Long, val lat: Double, val lon: Double)
private data class SatPass(val start: Long, val end: Long, val maxEl: Double, val aos: Int, val los: Int)
internal data class SatPassWindow(val startMs: Long, val endMs: Long, val maxEl: Double)
internal enum class SatelliteSort { DEFAULT, REMAINING }
private val SAT_T = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss").withZone(ZoneOffset.UTC)

private fun computePassWindows(catalog: List<uk.hamdigital.core.SatelliteInfo>, lat: Double, lon: Double, nowMs: Long): Map<String, SatPassWindow?> {
    val ground = GroundStationPosition(lat, lon, 0.0)
    val now = Date(nowMs)
    return catalog.associate { sat ->
        sat.catalogNumber to runCatching {
            val tle = TLE(arrayOf(sat.name, sat.line1, sat.line2))
            val predictor = PassPredictor(tle, ground)
            val first = predictor.nextSatPass(now, true)
            val pass = if (first != null && !first.endTime.before(now)) first else predictor.nextSatPass(now, false)
            pass?.let { SatPassWindow(it.startTime.time, it.endTime.time, it.maxEl) }
        }.getOrNull()
    }
}

private fun formatRemaining(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    val h = total / 3600L
    val m = total % 3600L / 60L
    val s = total % 60L
    return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

/** Remaining-time order: in-pass first (ending soonest first), then upcoming passes by AOS delay, then no-pass items. */
internal fun orderSatellitesForPicker(
    catalog: List<SatelliteInfo>,
    sortMode: SatelliteSort,
    passInfo: Map<String, SatPassWindow?>,
    nowMs: Long,
): List<SatelliteInfo> {
    if (sortMode == SatelliteSort.DEFAULT || passInfo.isEmpty()) return catalog
    val defaultOrder = catalog.withIndex().associate { it.value.catalogNumber to it.index }
    return catalog.sortedWith(
        compareBy<SatelliteInfo> { sat ->
            val window = passInfo[sat.catalogNumber]
            when {
                window == null -> 2
                nowMs in window.startMs..window.endMs -> 0
                nowMs < window.startMs -> 1
                else -> 2
            }
        }.thenBy { sat ->
            val window = passInfo[sat.catalogNumber] ?: return@thenBy Long.MAX_VALUE
            when {
                nowMs in window.startMs..window.endMs -> window.endMs - nowMs
                nowMs < window.startMs -> window.startMs - nowMs
                else -> Long.MAX_VALUE
            }
        }.thenBy { defaultOrder[it.catalogNumber] ?: Int.MAX_VALUE }
    )
}

@Composable
fun SatelliteScreen(vm: MainViewModel) {
    val settings by vm.settings.collectAsState()
    val rig by Ic705.state.collectAsState()
    val model by Ic705.model.collectAsState()
    val scope = rememberCoroutineScope()
    val supportsUv = model.satelliteCapable
    val fullDuplex = model.satelliteFullDuplex
    var catalog by remember { mutableStateOf(SatelliteCatalog.load()) }
    val selectableCatalog = remember(catalog) { catalog.filter { it.hasFrequencies } }
    var selectedId by rememberSaveable { mutableStateOf(catalog.first().catalogNumber) }
    val selected = selectableCatalog.firstOrNull { it.catalogNumber == selectedId } ?: selectableCatalog.firstOrNull() ?: catalog.first()
    val hasFrequency = selected.hasFrequencies
    var picker by remember { mutableStateOf(false) }
    var pickerQuery by remember { mutableStateOf("") }
    val pickerListState = rememberLazyListState()
    var sortMode by remember { mutableStateOf(SatelliteSort.DEFAULT) }
    var passInfo by remember { mutableStateOf<Map<String, SatPassWindow?>>(emptyMap()) }
    var passInfoLoading by remember { mutableStateOf(false) }
    var passInfoError by remember { mutableStateOf("") }
    var passComputedFor by remember { mutableStateOf("") }
    var passRefreshTick by remember { mutableIntStateOf(0) }
    var pickerNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var tleUpdated by remember { mutableStateOf(SatelliteCatalog.lastUpdated()) }
    var refreshing by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var frequencyLookupRunning by remember { mutableStateOf(false) }
    var frequencyLookupNote by remember { mutableStateOf("") }
    // Doppler tracking is deliberately page-local: leaving for Control stops automatic retuning,
    // and coming back must not silently restore tracking and move the radio again.
    var tracking by remember { mutableStateOf(false) }
    var live by remember { mutableStateOf<SatLive?>(null) }
    val txActive by VoiceTx.active.collectAsState()
    val txActiveNow by rememberUpdatedState(txActive)
    var passes by remember { mutableStateOf(emptyList<SatPass>()) }
    var pass by remember { mutableStateOf<SatPass?>(null) }
    var showMap by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val rotPrefs = remember { PrefsStore.get("satellite_rotator") }
    var rotHost by rememberSaveable { mutableStateOf(rotPrefs.getString("host", "127.0.0.1") ?: "127.0.0.1") }
    var rotPort by rememberSaveable { mutableStateOf((rotPrefs.getInt("port", 4533)).toString()) }
    var rotStatus by remember { mutableStateOf("云台：rotctld 未连接") }
    val trackingNow by rememberUpdatedState(tracking)
    val rigNow by rememberUpdatedState(rig)
    val selectedNow by rememberUpdatedState(selected)
    val supportsUvNow by rememberUpdatedState(supportsUv)
    val liveNow by rememberUpdatedState(live)
    val fullDuplexNow by rememberUpdatedState(fullDuplex)
    val hasFrequencyNow by rememberUpdatedState(hasFrequency)
    val locator = remember(settings.locator) { Locator.toLatLon(settings.locator) }
    val lat = locator?.first
    val lon = locator?.second
    val hasLoc = lat != null && lon != null
    val locStatus = if (locator != null) "使用设置网格 ${settings.locator}" else "请在设置中填写有效网格（例如 PM01）"

    val tle = remember(selected.line1, selected.line2) { runCatching { TLE(arrayOf(selected.name, selected.line1, selected.line2)) }.getOrNull() }
    val predictor = remember(tle, lat, lon) { if (!hasLoc || tle == null) null else runCatching { PassPredictor(tle, GroundStationPosition(lat, lon, 0.0)) }.getOrNull() }
    val canTrack = hasFrequency && predictor != null
    val predictorProblem = when {
        !hasLoc -> "请在设置中填写有效 Maidenhead 网格"
        tle == null -> "该卫星星历数据无法解析"
        predictor == null -> "轨道计算初始化失败"
        else -> null
    }
    val trackProblem = when {
        !hasFrequency -> "该卫星暂无频率资料"
        predictor == null -> predictorProblem ?: "无法计算轨道"
        else -> null
    }

    LaunchedEffect(selected.catalogNumber, tleUpdated) {
        val targetId = selected.catalogNumber
        frequencyLookupNote = ""
        if (selected.hasFrequencies) {
            frequencyLookupRunning = false
            return@LaunchedEffect
        }
        frequencyLookupRunning = true
        try {
            val found = SatelliteCatalog.lookupFrequency(targetId)
            if (selectedId == targetId) {
                if (found) {
                    catalog = SatelliteCatalog.load()
                    val updated = catalog.firstOrNull { it.catalogNumber == targetId }
                    frequencyLookupNote = if (updated?.hasFrequencies == true) "已从 SatNOGS DB 补充收发频率" else "SatNOGS DB 未找到可用收发频率"
                } else {
                    frequencyLookupNote = "SatNOGS DB 未收录可用收发频率"
                }
            }
        } catch (error: Exception) {
            if (selectedId == targetId) frequencyLookupNote = "频率资料查询失败：${error.message ?: "网络不可用"}"
        } finally {
            if (selectedId == targetId) frequencyLookupRunning = false
        }
    }

    val catalogOrbitVersion = remember(selectableCatalog) {
        selectableCatalog.joinToString("|") { "${it.catalogNumber}:${it.line1}:${it.line2}" }.hashCode()
    }
    val passComputeKey = "${settings.locator}|$tleUpdated|$catalogOrbitVersion"

    LaunchedEffect(picker, sortMode) {
        while (picker && sortMode == SatelliteSort.REMAINING) {
            pickerNow = System.currentTimeMillis()
            delay(500)
        }
    }

    LaunchedEffect(picker, sortMode, passComputeKey, passRefreshTick) {
        if (!picker || sortMode != SatelliteSort.REMAINING) return@LaunchedEffect
        val location = Locator.toLatLon(settings.locator)
        if (location == null) {
            passInfo = emptyMap(); passComputedFor = ""; passInfoLoading = false
            passInfoError = "按剩余时间排序需要先在设置中填写有效 Maidenhead 网格"
            return@LaunchedEffect
        }
        val now = System.currentTimeMillis()
        val expired = passInfo.values.any { it != null && now >= it.endMs }
        if (passComputedFor == passComputeKey && !expired) {
            passInfoError = ""
            return@LaunchedEffect
        }
        if (passComputedFor != passComputeKey) passInfo = emptyMap()
        passInfoLoading = true
        passInfoError = ""
        val snapshot = selectableCatalog
        val computed = withContext(Dispatchers.Default) { computePassWindows(snapshot, location.first, location.second, now) }
        passInfo = computed
        passComputedFor = passComputeKey
        passInfoLoading = false
        pickerNow = System.currentTimeMillis()
    }

    LaunchedEffect(pickerNow, picker, sortMode, passInfoLoading) {
        if (!picker || sortMode != SatelliteSort.REMAINING || passInfoLoading) return@LaunchedEffect
        if (passInfo.values.any { it != null && pickerNow >= it.endMs }) passRefreshTick++
    }

    fun satelliteMode(): Int = if (selectedNow.linearTransponder) 0x01 else 0x05

    fun prepareSatelliteTx(): Boolean {
        if (!trackingNow || !supportsUvNow || !hasFrequencyNow) return false
        val l = liveNow ?: return false
        if (l.up <= 0L) return false
        repeat(2) {
            if (Ic705.setFrequencyForSatelliteAndAwait(fullDuplexNow, transmit = true, hz = l.up, mode = satelliteMode())) {
                if (selectedNow.uplinkToneTenths > 0) {
                    Ic705.setToneFrequency(selectedNow.uplinkToneTenths)
                    Ic705.setToneMode(1)
                }
                return true
            }
            try { Thread.sleep(100L) } catch (_: InterruptedException) { Thread.currentThread().interrupt(); return false }
        }
        return false
    }

    fun restoreSatelliteRx() {
        if (!hasFrequencyNow) return
        val l = liveNow ?: return
        Ic705.setFrequencyForSatelliteAndAwait(fullDuplexNow, transmit = false, hz = l.down, mode = satelliteMode())
        if (selectedNow.uplinkToneTenths > 0) Ic705.setToneMode(0)
    }

    LaunchedEffect(predictor, selected) {
        live = null; pass = null; passes = emptyList()
        if (predictor == null) return@LaunchedEffect
        passes = withContext(Dispatchers.IO) {
            buildList {
                var cursor = Date()
                repeat(4) {
                    val p = runCatching { predictor.nextSatPass(cursor) }.getOrNull() ?: return@repeat
                    add(SatPass(p.startTime.time, p.endTime.time, p.maxEl, p.aosAzimuth, p.losAzimuth))
                    cursor = Date(p.endTime.time + 60_000L)
                }
            }
        }
        pass = passes.firstOrNull()
        while (true) {
            val now = Date()
            live = withContext(Dispatchers.IO) { runCatching {
                val p = predictor.getPositions(now, 1, 0, 1).first()
                val down = if (selected.downlinkHz > 0L) predictor.getDownlinkFreq(selected.downlinkHz, now) else 0L
                val up = if (selected.uplinkHz > 0L) predictor.getUplinkFreq(selected.uplinkHz, now) else 0L
                SatLive(Math.toDegrees(p.azimuth), Math.toDegrees(p.elevation), p.range, p.rangeRate,
                    down, up,
                    Math.toDegrees(p.latitude), Math.toDegrees(p.longitude))
            }.getOrNull() }
            val l = live
            if (trackingNow && supportsUvNow && hasFrequencyNow && l != null && l.down > 0L && l.up > 0L && rigNow.link == RigState.Link.CONNECTED) {
                val mode = satelliteMode()
                if (txActiveNow) {
                    Ic705.setFrequencyForSatellite(fullDuplexNow, transmit = true, hz = l.up, mode = mode)
                } else if (!busyTransmitting()) {
                    Ic705.setFrequencyForSatellite(fullDuplexNow, transmit = false, hz = l.down, mode = mode)
                }
            }
            delay(if (txActiveNow) 250 else 1000)
        }
    }

    LaunchedEffect(selected.catalogNumber) {
        if (!hasFrequency) tracking = false
    }
    LaunchedEffect(tracking, predictor, model.hasSatelliteMode, hasFrequency) {
        if (model.hasSatelliteMode) Ic705.setSatelliteMode(tracking && predictor != null && hasFrequency)
    }
    DisposableEffect(supportsUv) {
        if (supportsUv) SatellitePttGuard.install(::prepareSatelliteTx, ::restoreSatelliteRx)
        onDispose {
            SatellitePttGuard.clear()
            if (model.hasSatelliteMode) Ic705.setSatelliteMode(false)
        }
    }

    fun updateTle() {
        if (refreshing) return
        refreshing = true; error = ""; note = ""
        scope.launch {
            runCatching { SatelliteCatalog.refresh() }.onSuccess { count ->
                catalog = SatelliteCatalog.load(); tleUpdated = SatelliteCatalog.lastUpdated()
                if (catalog.none { s -> s.catalogNumber == selectedId && s.hasFrequencies }) {
                    selectedId = catalog.firstOrNull { it.hasFrequencies }?.catalogNumber ?: catalog.first().catalogNumber
                }
                note = "星历更新成功：共 $count 颗卫星"
            }.onFailure { error = "星历更新失败：${it.message ?: "网络不可用"}" }
            refreshing = false
        }
    }

    fun openControlSpectrum() {
        tracking = false
        runCatching { VoiceTx.stop() }
        runCatching { Transmitter.halt() }
        vm.show(Screen.Control)
    }

    ModeFrame("业余卫星", { vm.back() }, actions = {
        ArchNavAction("控制台看频谱", ::openControlSpectrum)
        ArchNavAction(if (refreshing) "更新中…" else "更新星历", ::updateTle)
    }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            ArchCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            uk.hamdigital.ui.Text(selected.name, color = Pal.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            uk.hamdigital.ui.Text(
                                when {
                                    hasFrequency -> "U/V 业余卫星 · SGP4/SDP4 · 只调谐，不自动发射"
                                    frequencyLookupRunning -> "仅星历 · 正在查询 SatNOGS 频率资料…"
                                    else -> "仅星历 · SGP4/SDP4 · 未收录收发频率"
                                },
                                color = if (hasFrequency) Pal.Muted else Pal.Amber,
                                fontSize = 10.sp,
                            )
                        }
                        TextButton({ pickerQuery = ""; picker = true }) { uk.hamdigital.ui.Text("选择", color = Pal.Cyan) }
                    }
                    uk.hamdigital.ui.Text("${catalog.size} 颗卫星 · " + if (tleUpdated > 0L) "星历 ${SAT_T.format(Instant.ofEpochMilli(tleUpdated))} UTC" else "内置星历，建议联网更新", color = Pal.Muted, fontSize = 10.sp)
                    if (note.isNotBlank()) uk.hamdigital.ui.Text(note, color = Pal.Green, fontSize = 10.sp)
                    if (frequencyLookupNote.isNotBlank()) uk.hamdigital.ui.Text(frequencyLookupNote, color = if (hasFrequency) Pal.Green else Pal.Amber, fontSize = 10.sp)
                }
            }
            if (!supportsUv) {
                ArchCard(Modifier.fillMaxWidth()) { uk.hamdigital.ui.Text("当前机型 ${model.displayName} 不支持 2m/70cm 卫星收发。", color = Pal.Amber, fontSize = 12.sp) }
            } else {
                ArchCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                uk.hamdigital.ui.Text("链路状态 · ${model.displayName}", color = Pal.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                uk.hamdigital.ui.Text(if (fullDuplex) "双接收/双工策略：下行持续跟踪，上行仅在发射时跟踪" else "单工策略：接收跟踪下行，PTT 前切到上行，松手切回下行", color = Pal.Muted, fontSize = 10.sp, maxLines = 2)
                            }
                            SmallChip(if (txActive) "发射" else "接收", txActive) { }
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            uk.hamdigital.ui.Text(if (hasLoc) "位置 %.5f, %.5f".format(lat, lon) else "位置未设置", color = if (hasLoc) Pal.Text else Pal.Amber, fontSize = 11.sp, modifier = Modifier.weight(1f))
                        }
                        uk.hamdigital.ui.Text(locStatus, color = Pal.Muted, fontSize = 10.sp, maxLines = 2)
                    }
                }
                ArchCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            uk.hamdigital.ui.Text("下一次过境", color = Pal.Text2, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            SmallChip(when { trackProblem != null -> "不可跟踪"; tracking -> "跟踪中"; else -> "未跟踪" }, tracking) { if (canTrack) tracking = !tracking }
                        }
                        if (predictorProblem != null) uk.hamdigital.ui.Text("无法计算过境：$predictorProblem", color = Pal.Amber, fontSize = 11.sp)
                        else if (passes.isEmpty()) uk.hamdigital.ui.Text("正在计算过境…", color = Pal.Muted, fontSize = 11.sp)
                        else passes.take(4).forEachIndexed { index, p ->
                            val now = System.currentTimeMillis()
                            val state = when {
                                now in p.start..p.end -> "正在过境"
                                now < p.start -> "剩余 " + countdown(p.start - now)
                                else -> "已结束"
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                uk.hamdigital.ui.Text("${index + 1}. ${SAT_T.format(Instant.ofEpochMilli(p.start))} UTC", color = if (index == 0) Pal.Cyan else Pal.Text2, fontSize = 10.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                                uk.hamdigital.ui.Text("最大 %.1f° · %s".format(p.maxEl, state), color = Pal.Muted, fontSize = 10.sp)
                            }
                            if (index == 0) uk.hamdigital.ui.Text("AOS ${SAT_T.format(Instant.ofEpochMilli(p.start))} · LOS ${SAT_T.format(Instant.ofEpochMilli(p.end))} UTC", color = Pal.Muted, fontSize = 9.sp)
                        }
                    }
                }
                ArchCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            uk.hamdigital.ui.Text("多普勒与过境", color = Pal.Text2, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            SmallChip(when { trackProblem != null -> "不可跟踪"; tracking -> "停止跟踪"; else -> "开始跟踪" }, tracking) { if (canTrack) tracking = !tracking }
                        }
                        if (live == null) uk.hamdigital.ui.Text(if (predictorProblem != null) "无法计算位置：$predictorProblem" else "等待轨道和位置计算…", color = if (predictorProblem != null) Pal.Amber else Pal.Muted, fontSize = 11.sp)
                        else {
                            val l = live!!
                            if (hasFrequency) {
                                uk.hamdigital.ui.Text("下行 ${formatHz(selected.downlinkHz)} → ${formatHz(l.down)}  ${signedHz(l.down - selected.downlinkHz)}", color = Pal.Green, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                uk.hamdigital.ui.Text("上行 ${formatHz(selected.uplinkHz)} → ${formatHz(l.up)}  ${signedHz(l.up - selected.uplinkHz)}", color = Pal.Cyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            } else {
                                val lookup = when {
                                    frequencyLookupRunning -> "正在查询 SatNOGS DB…"
                                    frequencyLookupNote.isNotBlank() -> "$frequencyLookupNote。"
                                    else -> ""
                                }
                                uk.hamdigital.ui.Text("该卫星暂无内置收发频率。$lookup 仅提供星历、过境与位置；自动多普勒和卫星预置调谐已禁用。", color = Pal.Amber, fontSize = 10.sp, lineHeight = 14.sp)
                            }
                            uk.hamdigital.ui.Text("方位 %.1f° · 仰角 %.1f° · 距离 %.0f km · 径向速度 %.2f km/s".format(l.az, l.el, l.range, l.rate), color = Pal.Muted, fontSize = 10.sp)
                        }
                        TextButton({ if (canTrack) tracking = !tracking }, enabled = canTrack) { uk.hamdigital.ui.Text(when { trackProblem != null -> "$trackProblem，无法自动多普勒"; tracking -> "停止自动多普勒"; else -> "应用并持续跟踪" }, color = if (!canTrack) Pal.Dim else if (tracking) Pal.Amber else Pal.Green) }
                    }
                }
                ArchCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SkyView(live?.az, live?.el)
                        GroundTrackView(live?.lat, live?.lon)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton({ showMap = true }, enabled = hasLoc) { uk.hamdigital.ui.Text("打开卫星世界地图", color = Pal.Cyan) }
                            TextButton({ if (canTrack) tracking = !tracking }, enabled = canTrack) { uk.hamdigital.ui.Text(when { trackProblem != null -> trackProblem; tracking -> "暂停跟踪"; else -> "开始跟踪" }, color = if (!canTrack) Pal.Dim else if (tracking) Pal.Amber else Pal.Green) }
                        }
                    }
                }
                ArchCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        uk.hamdigital.ui.Text("云台控制（Hamlib rotctld）", color = Pal.Text2, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        uk.hamdigital.ui.Text("支持网络 rotctld；蓝牙串口云台请先接入 rotctld/蓝牙转串口桥。", color = Pal.Muted, fontSize = 9.sp)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CompactField(rotHost, { rotHost = it }, "云台地址", Modifier.weight(1f))
                            CompactField(rotPort, { rotPort = it.filter(Char::isDigit).take(5) }, "端口", Modifier.width(90.dp))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton({ if (live == null) rotStatus = "还没有卫星角度" else scope.launch {
                                rotPrefs.edit().putString("host", rotHost).putInt("port", rotPort.toIntOrNull() ?: 4533).apply()
                                rotStatus = HamlibRotator.point(rotHost, rotPort.toIntOrNull() ?: 4533, live!!.az, live!!.el).fold({ "云台指向已发送" }, { "云台失败：${it.message ?: "连接失败"}" })
                            } }) { uk.hamdigital.ui.Text("指向当前卫星", color = Pal.Cyan) }
                            TextButton({ scope.launch { rotStatus = HamlibRotator.stop(rotHost, rotPort.toIntOrNull() ?: 4533).fold({ "云台已停止" }, { "云台停止失败" }) } }) { uk.hamdigital.ui.Text("停止", color = Pal.Amber) }
                        }
                        uk.hamdigital.ui.Text(rotStatus, color = Pal.Muted, fontSize = 10.sp)
                    }
                }
                InlinePttButton(vm, height = 54.dp)
                uk.hamdigital.ui.Text("切到控制台会停止自动多普勒跟踪，但保留当前电台频率，可直接在控制台查看该频率的频谱。返回本页不会自动恢复跟踪。", color = Pal.Muted, fontSize = 10.sp, lineHeight = 14.sp)
                uk.hamdigital.ui.Text("PTT 已接入卫星预置保护：单工机型先切上行再发射；双工机型使用 MAIN 下行、SUB 上行。软件不会自动发射，必须按住 PTT。", color = Pal.Muted, fontSize = 10.sp, lineHeight = 14.sp)
            }
            if (error.isNotBlank()) uk.hamdigital.ui.Text(error, color = Pal.Red, fontSize = 11.sp, maxLines = 3)
        }
    }
    if (showMap && lat != null && lon != null) {
        MapDialog(
            title = "卫星地面位置 · " + selected.name,
            points = listOf(MapPoint(live?.lat ?: lat, live?.lon ?: lon, selected.name, "卫星星下点", Pal.Cyan)),
            home = lat to lon,
            onClose = { showMap = false },
            note = "白点为你的位置；蓝点为卫星星下点。",
        )
    }
    if (picker) {
        val ordered = if (sortMode == SatelliteSort.REMAINING && passInfoError.isBlank()) {
            orderSatellitesForPicker(selectableCatalog, sortMode, passInfo, pickerNow)
        } else selectableCatalog
        val shown = ordered.filter {
            pickerQuery.isBlank() || it.name.contains(pickerQuery.trim(), ignoreCase = true) || it.catalogNumber.contains(pickerQuery.trim(), true)
        }
        LaunchedEffect(picker, sortMode, passInfo, shown.size) {
            if (picker && shown.isNotEmpty()) pickerListState.animateScrollToItem(0)
        }
        AlertDialog(onDismissRequest = { picker = false }, title = { uk.hamdigital.ui.Text("选择业余卫星") }, text = {
            Column(Modifier.widthIn(min = 440.dp, max = 580.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                uk.hamdigital.ui.Text("共 ${selectableCatalog.size} 颗有收发频率资料的卫星", color = Pal.Muted, fontSize = 11.sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    uk.hamdigital.ui.Text("排序", color = Pal.Muted, fontSize = 11.sp)
                    SmallChip("默认", sortMode == SatelliteSort.DEFAULT) {
                        sortMode = SatelliteSort.DEFAULT
                        scope.launch { if (shown.isNotEmpty()) pickerListState.animateScrollToItem(0) }
                    }
                    SmallChip("按剩余时间", sortMode == SatelliteSort.REMAINING) {
                        sortMode = SatelliteSort.REMAINING
                        scope.launch { if (shown.isNotEmpty()) pickerListState.animateScrollToItem(0) }
                    }
                    if (sortMode == SatelliteSort.REMAINING && passInfoLoading) uk.hamdigital.ui.Text("正在计算过境时间…", color = Pal.Amber, fontSize = 10.sp)
                }
                if (sortMode == SatelliteSort.REMAINING) {
                    uk.hamdigital.ui.Text(
                        passInfoError.ifBlank { "过境中（已在境内）优先，其后按距下一次过境的剩余时间由近到远排列" },
                        color = if (passInfoError.isNotBlank()) Pal.Amber else Pal.Muted,
                        fontSize = 10.sp,
                    )
                }
                CompactField(pickerQuery, { pickerQuery = it.take(32) }, "搜索卫星名称或 NORAD 编号", Modifier.fillMaxWidth())
                LazyColumn(state = pickerListState, modifier = Modifier.fillMaxWidth().heightIn(max = 390.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(shown, key = { it.catalogNumber }) { sat ->
                        val badge = when {
                            sat.linearTransponder -> "线性" to Pal.Cyan
                            sat.transponderMode.startsWith("FM") || sat.transponderMode.isBlank() -> "FM" to Pal.Green
                            else -> sat.transponderMode to Pal.Amber
                        }
                        val window = passInfo[sat.catalogNumber]
                        val passLabel: Pair<String, Color>? = if (sortMode == SatelliteSort.REMAINING) {
                            when {
                                passInfoError.isNotBlank() -> "无法计算过境" to Pal.Dim
                                passInfoLoading && passInfo.isEmpty() -> "正在计算…" to Pal.Dim
                                window == null -> "无过境数据" to Pal.Dim
                                pickerNow in window.startMs..window.endMs -> "过境中 · 余 ${formatRemaining(window.endMs - pickerNow)} · 最高 %.0f°".format(window.maxEl) to Pal.Green
                                pickerNow < window.startMs -> "剩余 ${formatRemaining(window.startMs - pickerNow)} · 最高 %.0f°".format(window.maxEl) to Pal.Cyan
                                else -> "正在更新过境…" to Pal.Dim
                            }
                        } else null
                        ArchPressable({ selectedId = sat.catalogNumber; picker = false }, Modifier.fillMaxWidth().height(if (passLabel != null) 54.dp else 44.dp), contentAlignment = Alignment.CenterStart) {
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (sat.catalogNumber == selectedId) Pal.IcomBlue.copy(alpha = 0.3f) else Pal.Surface2).border(1.dp, if (sat.catalogNumber == selectedId) Pal.IcomBlueBright else Pal.Border, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 7.dp)) {
                                Column(Modifier.weight(1f)) {
                                    uk.hamdigital.ui.Text(sat.name, color = Pal.Text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (passLabel != null) uk.hamdigital.ui.Text(passLabel.first, color = passLabel.second, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                uk.hamdigital.ui.Text(badge.first, color = badge.second, fontSize = 10.sp, modifier = Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                    if (shown.isEmpty()) item { uk.hamdigital.ui.Text("没有匹配的卫星", color = Pal.Dim, fontSize = 12.sp, modifier = Modifier.padding(12.dp)) }
                }
            }
        }, confirmButton = { TextButton({ picker = false }) { uk.hamdigital.ui.Text("关闭") } })
    }
}

@Composable
private fun SkyView(az: Double?, el: Double?) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            uk.hamdigital.ui.Text("天空视图", color = Pal.Text2, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (az != null && el != null) uk.hamdigital.ui.Text("AZ %.1f° / EL %.1f°".format(az, el), color = Pal.Cyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        }
        Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF0A111C)).border(1.dp, Pal.Separator, RoundedCornerShape(12.dp))) {
            Canvas(Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val r = minOf(size.width, size.height) * 0.40f
                drawCircle(Color.White.copy(alpha = 0.20f), r, c, style = Stroke(1.2f))
                drawCircle(Color.White.copy(alpha = 0.12f), r * 0.66f, c, style = Stroke(1f))
                drawCircle(Color.White.copy(alpha = 0.08f), r * 0.33f, c, style = Stroke(1f))
                drawLine(Color.White.copy(alpha = 0.12f), Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1f)
                drawLine(Color.White.copy(alpha = 0.12f), Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1f)
                if (az != null && el != null) {
                    val a = Math.toRadians(az)
                    val rr = r * (1.0 - el.coerceIn(0.0, 90.0) / 90.0).toFloat()
                    val p = Offset(c.x + sin(a).toFloat() * rr, c.y - cos(a).toFloat() * rr)
                    drawLine(Color(0xFF6EDBFF), c, p, 1.8f)
                    drawCircle(Color(0xFF6EDBFF), 7f, p)
                    drawCircle(Color.White.copy(alpha = 0.35f), 12f, p, style = Stroke(1f))
                }
            }
            uk.hamdigital.ui.Text("北", color = Pal.Muted, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = 5.dp))
            uk.hamdigital.ui.Text("南", color = Pal.Muted, fontSize = 9.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp))
            uk.hamdigital.ui.Text("西", color = Pal.Muted, fontSize = 9.sp, modifier = Modifier.align(Alignment.CenterStart).padding(start = 7.dp))
            uk.hamdigital.ui.Text("东", color = Pal.Muted, fontSize = 9.sp, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 7.dp))
        }
    }
}

@Composable
private fun GroundTrackView(lat: Double?, lon: Double?) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        uk.hamdigital.ui.Text("卫星地面位置", color = Pal.Text2, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Canvas(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF0A111C)).border(1.dp, Pal.Separator, RoundedCornerShape(12.dp))) {
            val left = size.width * 0.04f; val top = size.height * 0.08f
            val right = size.width * 0.96f; val bottom = size.height * 0.92f
            val w = right - left; val h = bottom - top
            drawRect(Color.White.copy(alpha = 0.12f), Offset(left, top), androidx.compose.ui.geometry.Size(w, h), style = Stroke(1f))
            drawLine(Color.White.copy(alpha = 0.12f), Offset(left, top + h / 2), Offset(right, top + h / 2), 1f)
            drawLine(Color.White.copy(alpha = 0.12f), Offset(left + w / 4, top), Offset(left + w / 4, bottom), 1f)
            drawLine(Color.White.copy(alpha = 0.12f), Offset(left + w / 2, top), Offset(left + w / 2, bottom), 1f)
            drawLine(Color.White.copy(alpha = 0.12f), Offset(left + w * 3 / 4, top), Offset(left + w * 3 / 4, bottom), 1f)
            if (lat != null && lon != null) {
                val x = left + ((lon.coerceIn(-180.0, 180.0) + 180.0) / 360.0).toFloat() * w
                val y = top + ((90.0 - lat.coerceIn(-90.0, 90.0)) / 180.0).toFloat() * h
                drawCircle(Color(0xFF6EDBFF), 6f, Offset(x, y))
                drawLine(Color(0xFF6EDBFF).copy(alpha = 0.7f), Offset(x, top), Offset(x, bottom), 1f)
            }
        }
    }
}

private fun countdown(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    return "%02d:%02d:%02d".format(total / 3600L, total % 3600L / 60L, total % 60L)
}

private fun formatHz(hz: Long) = "%.6f MHz".format(hz / 1_000_000.0)
private fun signedHz(hz: Long) = (if (hz >= 0) "+" else "") + "%.2f kHz".format(hz / 1000.0)
