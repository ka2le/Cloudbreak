package dev.kalle.discgolfdrizzle

import org.json.JSONObject
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.*

val weatherZone: ZoneId = ZoneId.of("Europe/Stockholm")
/** Keep a sub-freezing reading distinct even if it is too small to show to tenths. */
internal fun temperatureText(value: Double?): String = when {
    value == null -> "—"
    value == 0.0 -> "0"
    value < 0 && value > -0.05 -> "<0"
    value < 0 && value > -0.5 -> String.format(AppLanguage.locale, "%.1f", value)
    else -> String.format(AppLanguage.locale, "%.0f", value)
}
fun timeLabel(time: Long): String = DateTimeFormatter.ofPattern("HH:mm").withZone(weatherZone).format(Instant.ofEpochSecond(time))
fun dateLabel(time: Long): String = DateTimeFormatter.ofPattern("EEE d MMM", AppLanguage.locale).withZone(weatherZone).format(Instant.ofEpochSecond(time))
fun nextHalfHour(now: Long = Instant.now().epochSecond): Long = (now / 1800 + 1) * 1800
fun digest(text: String): String = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
data class Point(val name: String = "Uppsala", val lat: Double = 59.8586, val lon: Double = 17.6389) {
    init { require(lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0) }
    val key: String get() = java.lang.String.format(java.util.Locale.US, "%.4f_%.4f", lat, lon)
}
data class RoundWindow(val start: Long, val hours: Int = 2) {
    init { require(hours in 1..6) }
    val end: Long get() = start + hours * 3600
}
data class Hour(
    val end: Long, val amount: Double?, val probability: Double?, val rain: Double?, val snowCm: Double?,
    val temperature: Double?, val wind: Double?, val gust: Double?, val direction: Double?, val weatherCode: Int? = null,
    val isDay: Boolean? = null
) { val start: Long get() = end - 3600 }
data class SolarEvent(val time: Long, val sunrise: Boolean, val dusk: Boolean = false) {
    val description: String get() = if(dusk) uiText("Civil dusk", "Borgerlig skymning") else if(sunrise) uiText("Sunrise", "Soluppgång") else uiText("Sunset", "Solnedgång")
}
data class Forecast(val fetched: Long, val hours: List<Hour>, val hash: String, val solarEvents: List<SolarEvent> = emptyList())
data class Summary(val amount: Double?, val probability: Double?, val wind: Double?, val gust: Double?, val temperature: Double?,
    val covered: Double, val windCovered: Double, val gustComplete: Boolean, val probabilityComplete: Boolean, val frozen: Boolean)

fun summarize(hours: List<Hour>, window: RoundWindow): Summary {
    val selected = hours.map { it to (min(it.end, window.end) - max(it.start, window.start)).coerceAtLeast(0) }.filter { it.second > 0 }
    val span = (window.end - window.start).toDouble()
    val covered = selected.filter { it.first.amount != null }.sumOf { it.second }.toDouble() / span
    val windSeconds = selected.filter { it.first.wind != null }.sumOf { it.second }.toDouble()
    val probabilitySeconds = selected.filter { it.first.probability != null }.sumOf { it.second }.toDouble()
    return Summary(
        selected.mapNotNull { (h, s) -> h.amount?.times(s / 3600.0) }.takeIf { it.isNotEmpty() }?.sum(),
        selected.mapNotNull { it.first.probability }.maxOrNull(),
        if (windSeconds > 0) selected.sumOf { (h, s) -> (h.wind ?: 0.0) * s } / windSeconds else null,
        selected.mapNotNull { it.first.gust }.maxOrNull(), selected.mapNotNull { it.first.temperature }.takeIf { it.isNotEmpty() }?.average(),
        covered.coerceAtMost(1.0), windSeconds / span, selected.filter { it.first.gust!=null }.sumOf { it.second }.toDouble()==span, probabilitySeconds == span,
        selected.any { (it.first.snowCm ?: 0.0) > 0.0 }
    )
}

private fun JSONObject.number(key: String): Double? = if (isNull(key)) null else optDouble(key).takeIf { it.isFinite() }
object ForecastParser {
    fun parse(body: String, fetched: Long): Forecast {
        val root = JSONObject(body.removePrefix("\uFEFF"))
        val units = root.getJSONObject("hourly_units")
        require(units.getString("time") == "unixtime" && units.getString("precipitation") == "mm" &&
            units.getString("precipitation_probability") == "%" && units.getString("wind_speed_10m") == "m/s" &&
            units.getString("wind_gusts_10m") == "m/s" && units.getString("temperature_2m") == "°C" &&
            units.getString("snowfall") == "cm") { uiText("Unexpected forecast units", "Oväntade enheter i prognosen") }
        val data = root.getJSONObject("hourly")
        val times = data.getJSONArray("time")
        require(times.length() in 1..300) { uiText("Invalid forecast horizon", "Ogiltig prognosperiod") }
        fun value(key: String, i: Int): Double? {
            val array = data.optJSONArray(key) ?: return null
            require(array.length() == times.length()) { (if (AppLanguage.swedish) "Intervallen stämmer inte för $key" else "Mismatched $key intervals") }
            return if (array.isNull(i)) null else array.optDouble(i).takeIf { it.isFinite() }
        }
        val hours = (0 until times.length()).map { i ->
            val rain = value("rain", i); val showers = value("showers", i)
            Hour(times.getLong(i), value("precipitation", i)?.takeIf { it >= 0 },
                value("precipitation_probability", i)?.takeIf { it in 0.0..100.0 },
                if (rain != null && showers != null) rain + showers else null, value("snowfall", i),
                value("temperature_2m", i), value("wind_speed_10m", i)?.takeIf { it >= 0 },
                value("wind_gusts_10m", i)?.takeIf { it >= 0 }, value("wind_direction_10m", i), value("weather_code", i)?.toInt(),
                value("is_day", i)?.let { when(it) { 0.0 -> false; 1.0 -> true; else -> null } })
        }
        require(hours.zipWithNext().all { (a, b) -> b.end - a.end == 3600L }) { uiText("Non-hourly forecast", "Prognosen saknar timintervall") }
        val solar = root.optJSONObject("daily")?.let { daily ->
            val dayTimes = daily.getJSONArray("time")
            val dailyUnits = root.getJSONObject("daily_units")
            listOf("sunrise" to true, "sunset" to false).flatMap { (key, rise) ->
                val values = daily.optJSONArray(key) ?: return@flatMap emptyList()
                require(dailyUnits.getString(key) == "unixtime") { (if (AppLanguage.swedish) "Oväntade enheter för $key" else "Unexpected $key units") }
                require(values.length() == dayTimes.length()) { (if (AppLanguage.swedish) "Dagarna stämmer inte för $key" else "Mismatched $key days") }
                (0 until values.length()).mapNotNull { i ->
                    // Polar days/nights may have null or zero instead of an event.
                    if (values.isNull(i)) null else values.getLong(i).takeIf { it > 0 }?.let { SolarEvent(it, rise) }
                }
            }.sortedBy { it.time }
        } ?: emptyList()
        return Forecast(fetched, hours, digest(hours.joinToString("|")), solar)
    }
}
data class RateSample(val time: Long, val rate: Double?)
data class NowcastSymbol(val start: Long, val end: Long, val code: String)
data class Nowcast(val updated: Long, val fetched: Long, val coverage: String, val rates: List<RateSample>,
    val symbols: List<NowcastSymbol> = emptyList())
object NowcastParser {
    fun parse(body: String, fetched: Long): Nowcast {
        val p = JSONObject(body.removePrefix("\uFEFF")).getJSONObject("properties")
        val meta = p.getJSONObject("meta")
        require(meta.getJSONObject("units").getString("precipitation_rate") == "mm/h")
        val coverage = meta.optString("radar_coverage", "unknown")
        val series = p.getJSONArray("timeseries")
        val symbols = mutableListOf<NowcastSymbol>()
        val rates = (0 until series.length()).map { i ->
            val item = series.getJSONObject(i)
            val time = Instant.parse(item.getString("time")).epochSecond
            val data = item.getJSONObject("data")
            val symbol = data.optJSONObject("next_1_hours")?.optJSONObject("summary")?.optString("symbol_code")
            if (!symbol.isNullOrBlank()) symbols.add(NowcastSymbol(time, time + 3600, symbol))
            val rate = data.optJSONObject("instant")?.optJSONObject("details")?.number("precipitation_rate")
            RateSample(time, rate?.takeIf { coverage == "ok" && it >= 0 })
        }.sortedBy { it.time }
        return Nowcast(Instant.parse(meta.getString("updated_at")).epochSecond, fetched, coverage, rates, symbols.sortedBy { it.start })
    }
}
// Trapezoids only between supported rate samples no more than ten minutes apart.
fun integrateRates(samples: List<RateSample>, start: Long, end: Long): Double? {
    require(end > start)
    var total = 0.0; var seconds = 0L
    samples.zipWithNext().forEach { (a, b) ->
        val lo = max(start, a.time); val hi = min(end, b.time); val gap = b.time - a.time
        if (hi > lo && gap in 1..600 && a.rate != null && b.rate != null) {
            val lowRate = a.rate + (b.rate - a.rate) * (lo - a.time) / gap
            val highRate = a.rate + (b.rate - a.rate) * (hi - a.time) / gap
            total += (lowRate + highRate) / 2 * (hi - lo) / 3600
            seconds += hi - lo
        }
    }
    return total.takeIf { seconds == end - start }
}
data class ForecastChange(val end: Long, val previous: Hour, val latest: Hour)
fun changes(previous: Forecast?, latest: Forecast?): List<ForecastChange> {
    if (previous == null || latest == null) return emptyList()
    val old = previous.hours.associateBy { it.end }
    return latest.hours.mapNotNull { h -> old[h.end]?.takeIf { it != h }?.let { ForecastChange(h.end, it, h) } }
}

data class RadarLink(val time: Long, val url: String)
object RadarParser {
    const val base = "https://opendata-download-radar.smhi.se/api/version/latest/area/sweden/product/comp"
    fun links(body: String): List<RadarLink> {
        val root = JSONObject(body.removePrefix("\uFEFF"))
        require(root.getString("timeZone") == "UTC")
        val files = root.optJSONArray("files") ?: root.getJSONArray("lastFiles")
        return (0 until files.length()).mapNotNull { i ->
            val f = files.getJSONObject(i); val formats = f.getJSONArray("formats")
            val png = (0 until formats.length()).map { formats.getJSONObject(it) }.firstOrNull { it.getString("key") == "png" }
            val stamp = java.time.LocalDateTime.parse(f.getString("valid"), DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")).toEpochSecond(java.time.ZoneOffset.UTC)
            png?.getString("link")?.takeIf { it.startsWith("$base/") && !it.contains("/latest.") }?.let { RadarLink(stamp, it) }
        }.distinctBy { it.time }.sortedBy { it.time }
    }
}
