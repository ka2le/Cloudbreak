package dev.kalle.discgolfdrizzle

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import android.util.Base64
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*

fun epoch(): Long = Instant.now().epochSecond
private fun atomicWrite(file: File, bytes: ByteArray) {
    file.parentFile?.mkdirs()
    val a = AtomicFile(file); val stream = a.startWrite()
    try { stream.write(bytes); a.finishWrite(stream) } catch (e: Exception) { a.failWrite(stream); throw e }
}
data class Payload(val bytes: ByteArray, val fetched: Long, val warning: String? = null, val cached: Boolean = false) {
    val body: String get() = bytes.toString(Charsets.UTF_8)
}
class HttpStore(private val directory: File,
    private val connection: (String)->HttpURLConnection = { URL(it).openConnection() as HttpURLConnection },
    private val clock: ()->Long = ::epoch) {
    private val mutex = Mutex()
    suspend fun get(url: String, interval: Long, userAgent: String = "Cloudbreak/0.1", immutable: Boolean = false, validate: (ByteArray)->Unit = {}): Payload = mutex.withLock {
        withContext(Dispatchers.IO) {
            val file = File(directory, digest(url) + ".json")
            val saved = runCatching { JSONObject(AtomicFile(file).openRead().bufferedReader().use { it.readText() }) }.getOrNull()
            val old = saved?.let { runCatching { Base64.decode(it.getString("body"), Base64.NO_WRAP).also(validate) }.getOrNull() }
            val now = clock(); val fetched = saved?.optLong("fetched") ?: 0
            val next = saved?.optLong("next") ?: 0
            if (old != null && (immutable || now < next)) return@withContext Payload(old, fetched, saved.optString("error").takeIf { it.isNotBlank() },cached=true)
            if (old == null && now < next && !saved?.optString("error").isNullOrBlank()) error(saved!!.getString("error"))
            fun save(bytes: ByteArray, at: Long, nextTime: Long, modified: String, etag: String, error: String = "") {
                atomicWrite(file, JSONObject().put("body", Base64.encodeToString(bytes, Base64.NO_WRAP)).put("fetched",at)
                    .put("next",nextTime).put("modified",modified).put("etag",etag).put("error",error).toString().toByteArray())
            }
            var retryUntil = now + 60
            try {
                var attempt = 0
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val c = connection(url)
                    c.connectTimeout = 12000; c.readTimeout = 18000
                    c.setRequestProperty("User-Agent",userAgent)
                    saved?.optString("modified")?.takeIf { it.isNotBlank() }?.let { c.setRequestProperty("If-Modified-Since",it) }
                    saved?.optString("etag")?.takeIf { it.isNotBlank() }?.let { c.setRequestProperty("If-None-Match",it) }
                    try {
                        val code = c.responseCode
                        val expiry = c.getHeaderFieldDate("Expires",0) / 1000
                        val maxAge = Regex("max-age=(\\d+)").find(c.getHeaderField("Cache-Control") ?: "")?.groupValues?.get(1)?.toLongOrNull() ?: 0
                        val nextTime = maxOf(now + interval, expiry, now + maxAge)
                        val retry = c.getHeaderField("Retry-After")
                        retryUntil = retry?.toLongOrNull()?.let { now + it } ?: c.getHeaderFieldDate("Retry-After",0).div(1000).coerceAtLeast(now+60)
                        if (code == 304 && old != null) {
                            save(old,now,nextTime,saved.optString("modified"),saved.optString("etag"))
                            return@withContext Payload(old,now)
                        }
                        if (code in 500..599 && attempt++ == 0 && retry == null) { delay((900L..1600L).random()); continue }
                        check(code in 200..299) { "HTTP $code" }
                        val bytes = c.inputStream.use { input ->
                            val out = java.io.ByteArrayOutputStream(); val buffer = ByteArray(8192)
                            while (true) { val n = input.read(buffer); if (n < 0) break; out.write(buffer,0,n); check(out.size() < 6_000_000) { uiText("Response too large", "Svaret är för stort") }; currentCoroutineContext().ensureActive() }
                            out.toByteArray()
                        }
                        validate(bytes)
                        save(bytes,now,nextTime,c.getHeaderField("Last-Modified") ?: "",c.getHeaderField("ETag") ?: "")
                        return@withContext Payload(bytes,now)
                    } finally { c.disconnect() }
                }
                @Suppress("UNREACHABLE_CODE") error(uiText("Unreachable", "Kan inte nås"))
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (old != null) {
                    val reason = (if (AppLanguage.swedish) "Sparad · ${e.message ?: "anslutningen misslyckades"}" else "Cached · ${e.message ?: "connection failed"}")
                    save(old,fetched,retryUntil,saved.optString("modified"),saved.optString("etag"),reason)
                    Payload(old,fetched,reason,cached=true)
                } else {
                    atomicWrite(file,JSONObject().put("next",retryUntil).put("error",e.message ?: uiText("Connection failed", "Anslutningen misslyckades")).toString().toByteArray())
                    throw e
                }
            }
        }
    }
    fun prune() {
        val files = directory.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: return
        var size = 0L
        files.forEach { f -> size += f.length(); if (size > 50_000_000 || System.currentTimeMillis()-f.lastModified() > 7*86400000L) f.delete() }
    }
}
data class SourceInfo(val status: String = "Waiting", val fetched: Long? = null, val error: String? = null)
data class RadarFrame<T>(val time: Long, val fetched: Long, val bitmap: T, val left: Int, val top: Int, val url: String)
internal const val RADAR_FRESH_SECONDS = 15 * 60L
typealias RadarImage = RadarFrame<Bitmap>
data class ScreenState(
    val point: Point = Point(), val forecast: Forecast? = null,
    val previous: Forecast? = null, val nowcast: Nowcast? = null, val radar: List<RadarImage> = emptyList(),
    val forecastSource: SourceInfo = SourceInfo(), val metSource: SourceInfo = SourceInfo(), val radarSource: SourceInfo = SourceInfo(),
    val refreshing: Boolean = false, val clock: Long = epoch(),
    val motion: Motion = Motion(reason = "Legacy radar PNG coverage semantics are unverified; observation playback remains available.")
)
class WeatherRepository(private val app: Application, directoryName: String = "weather-v1") {
    private val directory = File(app.filesDir,directoryName).apply { mkdirs() }
    private val http = HttpStore(File(directory,"http"))
    private val geocoding = HttpStore(File(directory,"geocoding"))
    suspend fun pruneCache() = withContext(Dispatchers.IO) { http.prune() }
    suspend fun searchPlaces(query: String): List<PlaceResult> {
        val name=java.net.URLEncoder.encode(query.trim(),"UTF-8")
        val response=geocoding.get("https://geocoding-api.open-meteo.com/v1/search?name=$name&count=10&language=sv&format=json",86400,
            validate={PlaceParser.parse(it.toString(Charsets.UTF_8))})
        val results=PlaceParser.parse(response.body)
        withContext(Dispatchers.IO) {geocoding.prune()}
        return results
    }
    suspend fun forecast(point: Point): Pair<Forecast, SourceInfo> {
        // Extra history day covers local-midnight/DST boundaries in provider fixed-offset responses.
        val p = http.get("https://api.open-meteo.com/v1/forecast?latitude=${point.key.substringBefore('_')}&longitude=${point.key.substringAfter('_')}&hourly=temperature_2m,weather_code,is_day,precipitation_probability,precipitation,rain,showers,snowfall,wind_speed_10m,wind_gusts_10m,wind_direction_10m&daily=sunrise,sunset&forecast_days=4&past_days=2&wind_speed_unit=ms&timeformat=unixtime&timezone=Europe%2FStockholm",1800,
            validate={ ForecastParser.parse(it.toString(Charsets.UTF_8),epoch()) })
        val data = withContext(Dispatchers.Default) { ForecastParser.parse(p.body,p.fetched).withCivilDusk(point) }
        return data to SourceInfo(if(p.cached || epoch()-p.fetched > 10800) "Cached" else "Available",p.fetched,p.warning)
    }
    suspend fun met(point: Point): Pair<Nowcast,SourceInfo> {
        check(BuildConfig.MET_CONTACT.isNotBlank()) { "Contact not configured" }
        val p = http.get("https://api.met.no/weatherapi/nowcast/2.0/complete?lat=${point.key.substringBefore('_')}&lon=${point.key.substringAfter('_')}",300,"Cloudbreak/0.1 (${BuildConfig.MET_CONTACT})",
            validate={ NowcastParser.parse(it.toString(Charsets.UTF_8),epoch()) })
        val data = NowcastParser.parse(p.body,p.fetched)
        val status = when { epoch()-data.updated > 900 -> "Old update"; data.coverage != "ok" -> "Coverage ${data.coverage}"; p.cached -> "Cached"; else -> "Available" }
        return data to SourceInfo(status,p.fetched,p.warning)
    }
    suspend fun radar(point: Point, previous: List<RadarImage>, publish: (List<RadarImage>, SourceInfo) -> Unit) = withContext(Dispatchers.IO) {
        val now = epoch()
        val today = Instant.ofEpochSecond(now).atZone(ZoneOffset.UTC).toLocalDate()
        val formatter = DateTimeFormatter.ofPattern("yyyy/MM/dd",Locale.US)
        val dates = if (Instant.ofEpochSecond(now).atZone(ZoneOffset.UTC).hour < 2) listOf(today.minusDays(1),today) else listOf(today)
        var warning: String? = null
        val links = dates.flatMap { day ->
            val listing = http.get("${RadarParser.base}/${day.format(formatter)}.json",300,validate={ RadarParser.links(it.toString(Charsets.UTF_8)) })
            warning = listing.warning ?: warning
            RadarParser.links(listing.body)
        }.filter { it.time in now-5400..now+60 }.distinctBy { it.time }.takeLast(19)
        check(links.isNotEmpty()) { uiText("No recent radar observations published", "Inga nya radarobservationer har publicerats") }
        val pixel = Projection.pixel(Projection.project(point.lat,point.lon))
        check(pixel.first in 0.0..471.0 && pixel.second in 0.0..887.0) { uiText("Point outside Swedish radar image", "Platsen ligger utanför den svenska radarbilden") }
        val left = (pixel.first-75).roundToInt().coerceIn(0,321); val top = (pixel.second-75).roundToInt().coerceIn(0,737)
        refreshRadarFrames(links, previous, left, top, now, warning,
            valid = { !it.isRecycled && it.width == 150 && it.height == 150 },
            load = { link ->
                val p = http.get(link.url,86400,immutable=true,validate={ bytes ->
                    val options=BitmapFactory.Options().apply { inJustDecodeBounds=true }
                    BitmapFactory.decodeByteArray(bytes,0,bytes.size,options)
                    check(options.outWidth==471 && options.outHeight==887) { uiText("Radar geometry changed", "Radarbildens geometri har ändrats") }
                })
                val full = BitmapFactory.decodeByteArray(p.bytes,0,p.bytes.size) ?: error(uiText("Invalid PNG", "Ogiltig PNG-bild"))
                check(full.width == 471 && full.height == 887) { uiText("Radar geometry changed", "Radarbildens geometri har ändrats") }
                val pixels=IntArray(150*150)
                full.getPixels(pixels,0,150,left,top,150,150)
                full.recycle()
                RadarPalette.recolour(pixels)
                val crop=Bitmap.createBitmap(pixels,150,150,Bitmap.Config.ARGB_8888)
                RadarImage(link.time,p.fetched,crop,left,top,link.url)
            }, publish = publish)
        http.prune()
    }
}

// Only keep the two forecasts needed for display, for one point at a time.
internal class ForecastHistory(
    private val directory: File,
    private val clock: () -> Long = ::epoch,
    private val read: (File) -> String = { AtomicFile(it).openRead().bufferedReader().use { reader -> reader.readText() } },
    private val write: (File, ByteArray) -> Unit = ::atomicWrite,
    private val onSaved: (Point) -> Unit = {}
) {
    private val historyLock = Mutex()
    private val retention = 7 * 86400L
    private data class Recent(
        val point: Point, val readAt: Long, val expires: Long, val modified: Long, val length: Long,
        val pair: Pair<Forecast?, Forecast?>
    )
    private var recent: Recent? = null

    suspend fun history(point: Point, latest: Forecast? = null): Pair<Forecast?, Forecast?> = historyLock.withLock {
        withContext(Dispatchers.IO) {
            val file = File(directory,"history-${point.key}.json")
            val now = clock()
            val cached = recent
            if (cached != null && cached.point == point && now in cached.readAt until cached.expires &&
                (latest == null || latest == cached.pair.first) &&
                file.lastModified() == cached.modified && file.length() == cached.length
            ) return@withContext cached.pair

            val saved = runCatching { JSONArray(read(file)) }.getOrNull() ?: JSONArray()
            val entries = (0 until saved.length()).mapNotNull { i -> runCatching {
                val e = saved.getJSONObject(i)
                val hs = e.getJSONArray("hours")
                val hours = (0 until hs.length()).map { j ->
                    val h = hs.getJSONArray(j)
                    fun v(k: Int): Double? = if (h.isNull(k)) null else h.getDouble(k)
                    Hour(h.getLong(0),v(1),v(2),v(3),v(4),v(5),v(6),v(7),v(8),if(h.length()>9) v(9)?.toInt() else null,
                        if(h.length()>10 && !h.isNull(10)) h.getBoolean(10) else null)
                }
                val solar = e.optJSONArray("solar")
                val events = if(solar==null) emptyList() else (0 until solar.length()).map { j ->
                    val event=solar.getJSONArray(j)
                    SolarEvent(event.getLong(0),event.getBoolean(1),event.optBoolean(2,false))
                }
                Forecast(e.getLong("fetched"),hours,e.getString("hash"),events).withCivilDusk(point)
            }.getOrNull() }.filter { now - it.fetched < retention }.toMutableList()
            val needsCleanup = saved.length() != entries.size || entries.size > 64
            // Foreground and daily requests use independent HTTP caches and may finish out of order.
            if (latest != null && latest.fetched >= (entries.lastOrNull()?.fetched ?: Long.MIN_VALUE) &&
                (needsCleanup || latest != entries.lastOrNull())) {
                if (entries.lastOrNull()?.hash == latest.hash || (entries.isNotEmpty() && changes(entries.last(),latest).isEmpty())) {
                    if(entries.isNotEmpty()) entries.removeAt(entries.lastIndex)
                }
                entries.add(latest)
                while(entries.size > 64) entries.removeAt(0)
                val array = JSONArray()
                entries.forEach { f ->
                    val hours = JSONArray()
                    f.hours.forEach { h -> hours.put(JSONArray(listOf(h.end,h.amount,h.probability,h.rain,h.snowCm,h.temperature,h.wind,h.gust,h.direction,h.weatherCode,h.isDay))) }
                    val solar = JSONArray()
                    f.solarEvents.forEach { solar.put(JSONArray(listOf(it.time,it.sunrise,it.dusk))) }
                    array.put(JSONObject().put("fetched",f.fetched).put("hash",f.hash).put("hours",hours).put("solar",solar))
                }
                write(file,array.toString().toByteArray())
                onSaved(point)
            }
            val result = entries.lastOrNull() to entries.getOrNull(entries.lastIndex - 1)
            // A read that filtered expired or malformed rows still needs the next save to prune them.
            recent = if (entries.isEmpty() || (latest == null && needsCleanup)) null else Recent(
                point, now, entries.minOf { it.fetched } + retention, file.lastModified(), file.length(), result
            )
            result
        }
    }
}

// Only the screen's bounded set of immutable crops can be reused. The current listing
// determines membership, including when a frame ages out or its URL changes.
internal suspend fun <T> refreshRadarFrames(
    links: List<RadarLink>, previous: List<RadarFrame<T>>, left: Int, top: Int,
    now: Long, warning: String?, valid: (T) -> Boolean,
    load: suspend (RadarLink) -> RadarFrame<T>,
    publish: (List<RadarFrame<T>>, SourceInfo) -> Unit
) {
    val images = mutableListOf<RadarFrame<T>>()
    val missing = mutableListOf<RadarLink>()
    for (link in links) {
        val crop = previous.firstOrNull {
            it.time == link.time && it.url == link.url && it.left == left && it.top == top && valid(it.bitmap)
        }
        if (crop == null) missing.add(link) else images.add(crop)
    }
    fun report(error: String?) {
        val frames = images.sortedBy { it.time }
        val status = if (now - frames.last().time > RADAR_FRESH_SECONDS) "Old observations" else "Available"
        publish(frames, SourceInfo(status, frames.maxOf { it.fetched }, error))
    }
    var failures = 0
    // Load newest first, keeping all usable observations visible during partial refreshes.
    for (index in missing.indices.reversed()) {
        currentCoroutineContext().ensureActive()
        try {
            images.add(load(missing[index]))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failures++
            continue
        }
        currentCoroutineContext().ensureActive()
        if (index > 0) report(warning)
    }
    currentCoroutineContext().ensureActive()
    check(images.isNotEmpty()) { uiText("Radar PNG download/decoding failed", "Det gick inte att hämta eller läsa radarbilden") }
    report(if (failures > 0) uiText("$failures missing frames; gaps retained", "Antal saknade bilder: $failures. Luckorna finns kvar.") else warning)
}
