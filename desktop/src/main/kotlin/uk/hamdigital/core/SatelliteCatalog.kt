package uk.hamdigital.core

import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.SocketTimeoutException
import java.net.URL
import javax.net.ssl.SSLException

/** A satellite entry with a current TLE and the usual amateur transponder frequencies. */
data class SatelliteInfo(
    val name: String,
    val catalogNumber: String,
    val line1: String,
    val line2: String,
    val downlinkHz: Long,
    val uplinkHz: Long,
    val linearTransponder: Boolean = false,
    val uplinkToneTenths: Int = 0,
    val transponderMode: String = "",
) {
    /** Whether transponder frequencies are known for automatic Doppler tuning. */
    val hasFrequencies: Boolean get() = downlinkHz > 0L && uplinkHz > 0L
}

/** Curated amateur-satellite catalogue, with CelesTrak fallback TLEs bundled in the app. */
object SatelliteCatalog {
    private const val PREFS = "satellite_catalog"
    private const val KEY_TLE = "tle_text"
    private const val KEY_UPDATED = "updated_at"
    private const val KEY_FREQ_CACHE = "frequency_cache_v1"
    private const val FREQ_CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000
    private const val CELESTRAK = "https://celestrak.org/NORAD/elements/gp.php?GROUP=amateur&FORMAT=tle"
    private const val SATNOGS = "https://db.satnogs.org/api/transmitters/?satellite__norad_cat_id="

    val defaults = listOf(
        SatelliteInfo(
            "ISS (ZARYA)", "25544",
            "1 25544U 98067A   26336.03855818  .00005736  00000+0  10958-3 0  9994",
            "2 25544  51.6312 189.4115 0007380  86.5380 273.6453 15.49681516597778",
            145_800_000L, 145_990_000L, transponderMode = "FM",
        ),
        SatelliteInfo(
            "SO-50", "27607",
            "1 27607U 02058C   26335.70700217  .00000580  00000+0  86273-4 0  9992",
            "2 27607  64.5525 330.5621 0066510 231.4343 128.0793 14.83374709289307",
            436_795_000L, 145_850_000L, uplinkToneTenths = 670, transponderMode = "FM",
        ),
        SatelliteInfo(
            "AO-91 (FOX-1B)", "43017",
            "1 43017U 17073E   26336.09976297  .00005578  00000+0  23107-3 0  9992",
            "2 43017  97.4436 199.8841 0145669 107.3258 254.3969 15.15049073490799",
            145_960_000L, 435_250_000L, uplinkToneTenths = 670, transponderMode = "FM",
        ),
        SatelliteInfo(
            "FO-29 (JAS-2)", "24278",
            "1 24278U 96046B   26335.77119033  .00000015  00000+0  50294-4 0  9997",
            "2 24278  98.5093 161.6202 0350229  21.6419 339.9117 13.53281626495830",
            435_800_000L, 145_900_000L, linearTransponder = true, transponderMode = "USB",
        ),
        SatelliteInfo(
            "RS-44", "44909",
            "1 44909U 19096E   26335.46690300  .00000019  00000+0  24686-4 0  9997",
            "2 44909  82.5221 228.5385 0218411 113.1334 249.2945 12.79750294323744",
            435_610_000L, 145_935_000L, linearTransponder = true, transponderMode = "USB",
        ),
        SatelliteInfo(
            "AO-7", "07530",
            "1 07530U 74089B   26336.27754841 -.00000039  00000+0  46971-4 0  9994",
            "2 07530 101.9859 351.2481 0012300 169.6389 255.7151 12.53700807381586",
            145_950_000L, 432_125_000L, linearTransponder = true, transponderMode = "USB",
        ),
        SatelliteInfo(
            "AO-27", "22825",
            "1 22825U 93061C   26335.60524136  .00000034  00000+0  29960-4 0  9990",
            "2 22825  98.6697  42.7874 0007796 336.0514  24.0305 14.30978208730948",
            436_795_000L, 145_850_000L, uplinkToneTenths = 670, transponderMode = "FM",
        ),
        SatelliteInfo(
            "ASRTU-1 (AO-123)", "61781",
            "1 61781U 24199AY  26350.92329684  .00006158  00000+0  16486-3 0  9994",
            "2 61781  97.2712 217.9438 0013679  18.8485 341.3264 15.38299215161991",
            435_400_000L, 145_850_000L, uplinkToneTenths = 670, transponderMode = "FM",
        ),
    )

    private fun prefs() = PrefsStore.get(PREFS)
    private val defaultOrder: Map<String, Int> = defaults.withIndex().associate { it.value.catalogNumber to it.index }
    private data class BundledFrequency(val downlink: Long, val uplink: Long, val linear: Boolean, val mode: String)

    private val bundledFrequencies: Map<String, BundledFrequency> by lazy {
        runCatching {
            val text = AppEnv.asset("satellite_frequencies.json")?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: "{}"
            val array = JSONObject(text).optJSONObject("satellites") ?: JSONObject()
            val map = LinkedHashMap<String, BundledFrequency>()
            val keys = array.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val item = array.optJSONObject(id) ?: continue
                val down = item.optLong("downlink", 0L)
                val up = item.optLong("uplink", 0L)
                if (down > 0L && up > 0L) map[id] = BundledFrequency(down, up, item.optBoolean("linear", false), item.optString("mode"))
            }
            map
        }.getOrDefault(emptyMap())
    }

    fun load(): List<SatelliteInfo> {
        val p = prefs()
        val raw = p.getString(KEY_TLE, "").orEmpty()
        val parsed = parse(raw)
        if (parsed.isEmpty()) return defaults
        val freqCache = frequencyCache()

        val refreshed = parsed.mapNotNull { (id, tle) ->
            val base = defaults.firstOrNull { it.catalogNumber == id }
            val name = tle.first.ifBlank { base?.name.orEmpty() }
            if (name.isBlank()) return@mapNotNull null
            val info = if (base != null) {
                base.copy(name = name, line1 = tle.second, line2 = tle.third)
            } else if (bundledFrequencies[id] != null) {
                val f = bundledFrequencies.getValue(id)
                SatelliteInfo(name, id, tle.second, tle.third, f.downlink, f.uplink, f.linear, transponderMode = f.mode)
            } else {
                SatelliteInfo(name, id, tle.second, tle.third, 0L, 0L)
            }
            info.withCachedFrequency(freqCache)
        }
        // Keep the curated defaults as a fallback if CelesTrak's amateur group does not currently list one.
        val missingDefaults = defaults.filter { it.catalogNumber !in parsed.keys }.map { it.withCachedFrequency(freqCache) }
        return (refreshed + missingDefaults).sortedWith(
            compareBy<SatelliteInfo> { defaultOrder[it.catalogNumber] ?: Int.MAX_VALUE }
                .thenBy { it.name.lowercase() }
        )
    }

    fun lastUpdated(): Long = prefs().getLong(KEY_UPDATED, 0L)

    suspend fun refresh(): Int = withContext(Dispatchers.IO) {
        try {
            // CelesTrak can take 15–20 s on slow international links; allow up to 45 s for the download.
            val raw = fetchWithFallback(CELESTRAK, 10_000, 45_000)
            val count = save(raw)
            if (count == 0) error("星历格式无有效卫星")
            count
        } catch (error: Throwable) {
            throw IllegalStateException(networkReason(error, "CelesTrak"), error)
        }
    }

    /** Online frequency lookup from SatNOGS DB for satellites without built-in transponder data. */
    suspend fun lookupFrequency(norad: String, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        val cache = frequencyCache()
        if (!force) {
            val entry = cache.optJSONObject(norad)
            if (entry != null && System.currentTimeMillis() - entry.optLong("updated", 0L) < FREQ_CACHE_TTL_MS) {
                return@withContext entry.optLong("downlink", 0L) > 0L && entry.optLong("uplink", 0L) > 0L
            }
        }
        val raw = try {
            fetchWithFallback("$SATNOGS$norad&format=json", 6_000, 15_000)
        } catch (error: Throwable) {
            throw IllegalStateException(networkReason(error, "SatNOGS"), error)
        }
        val transponder = chooseTransponder(JSONArray(raw))
        val entry = JSONObject().apply {
            put("updated", System.currentTimeMillis())
            put("downlink", transponder?.downlink ?: 0L)
            put("uplink", transponder?.uplink ?: 0L)
            put("linear", transponder?.linear ?: false)
            put("mode", transponder?.mode ?: "")
        }
        cache.put(norad, entry)
        prefs().edit().putString(KEY_FREQ_CACHE, cache.toString()).apply()
        transponder != null
    }

    private data class Transponder(val downlink: Long, val uplink: Long, val linear: Boolean, val mode: String)

    private fun chooseTransponder(array: JSONArray): Transponder? {
        var best: Transponder? = null
        var bestScore = Int.MIN_VALUE
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            if (!o.optBoolean("alive", false) || !o.optString("status").equals("active", true)) continue
            if (o.optBoolean("frequency_violation", false) || o.optBoolean("unconfirmed", false)) continue
            val uplink = o.optLong("uplink_low", 0L)
            val downlink = o.optLong("downlink_low", 0L)
            if (uplink <= 0L || downlink <= 0L) continue
            val type = o.optString("type")
            val mode = o.optString("mode").uppercase()
            val service = o.optString("service")
            val coordination = o.optString("iaru_coordination")
            var score = 10
            if (type.equals("Transceiver", true) || type.equals("Transponder", true)) score += 100
            if (service.equals("Amateur", true)) score += 40
            if (coordination.contains("Coordinated", true)) score += 20
            score += if (mode.startsWith("FM")) 30 else if (mode in setOf("USB", "LSB", "SSB", "CW")) 20 else 0
            if (score > bestScore) {
                bestScore = score
                best = Transponder(downlink, uplink, linear = !mode.startsWith("FM"), mode = mode)
            }
        }
        return best
    }

    private fun frequencyCache(): JSONObject =
        runCatching { JSONObject(prefs().getString(KEY_FREQ_CACHE, "{}").orEmpty().ifBlank { "{}" }) }.getOrDefault(JSONObject())

    private fun SatelliteInfo.withCachedFrequency(cache: JSONObject): SatelliteInfo {
        if (hasFrequencies) return this
        val entry = cache.optJSONObject(catalogNumber) ?: return this
        if (System.currentTimeMillis() - entry.optLong("updated", 0L) >= FREQ_CACHE_TTL_MS) return this
        val down = entry.optLong("downlink", 0L)
        val up = entry.optLong("uplink", 0L)
        if (down <= 0L || up <= 0L) return this
        return copy(downlinkHz = down, uplinkHz = up, linearTransponder = entry.optBoolean("linear", false), transponderMode = entry.optString("mode", ""))
    }

    private fun networkReason(error: Throwable?, source: String): String = when (error) {
        is SocketTimeoutException -> "连接 $source 超时"
        is SSLException -> "TLS 握手失败"
        else -> error?.message ?: "网络不可用"
    }

    private fun fetchWithFallback(url: String, connectMs: Int, readMs: Int): String {
        var lastError: Throwable? = null
        // macOS system proxies can break Java's TLS handshake (observed with Clash). Try direct first,
        // then fall back to the JVM system-proxy route for networks that require a proxy.
        for ((direct, ct, rt) in listOf(Triple(true, connectMs, readMs), Triple(false, minOf(connectMs, 5_000), minOf(readMs, 20_000)))) {
            try {
                return fetch(url, direct, ct, rt)
            } catch (error: Throwable) {
                lastError = error
            }
        }
        throw lastError ?: IllegalStateException("网络不可用")
    }

    private fun fetch(url: String, direct: Boolean, connectTimeoutMs: Int, readTimeoutMs: Int): String {
        val target = URL(url)
        val connection = (if (direct) target.openConnection(Proxy.NO_PROXY) else target.openConnection()) as HttpURLConnection
        try {
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.instanceFollowRedirects = true
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", "ARCH-ICOM-macOS satellite catalogue")
            connection.setRequestProperty("Accept", "text/plain, */*")
            val code = connection.responseCode
            if (code !in 200..299) error("HTTP $code")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    fun save(raw: String): Int {
        val parsed = parse(raw)
        if (parsed.isEmpty()) return 0
        prefs().edit().putString(KEY_TLE, raw).putLong(KEY_UPDATED, System.currentTimeMillis()).apply()
        return parsed.size
    }

    private fun parse(raw: String): Map<String, Triple<String, String, String>> {
        val lines = raw.lines()
        val out = linkedMapOf<String, Triple<String, String, String>>()
        var i = 0
        while (i + 2 < lines.size) {
            val name = lines[i].trim()
            val l1 = lines[i + 1].trimEnd()
            val l2 = lines[i + 2].trimEnd()
            if (name.isNotBlank() && l1.startsWith("1 ") && l2.startsWith("2 ") && l1.length >= 7) {
                out[l1.substring(2, 7).trim()] = Triple(name, l1, l2)
                i += 3
            } else {
                i++
            }
        }
        return out
    }
}
