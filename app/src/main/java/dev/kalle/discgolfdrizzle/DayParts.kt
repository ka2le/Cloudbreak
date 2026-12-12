package dev.kalle.discgolfdrizzle

import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

enum class TemperatureMode(private val labelEn: String) {
    AT_TIME("At time"), LOWEST("Lowest"), AVERAGE("Average"), RANGE("Min–max");
    val label: String get() = enumText(labelEn)
}
enum class ForecastRow(private val labelEn: String) {
    TITLE("Title row"), TEXT("Text row");
    val label: String get() = enumText(labelEn)
}

data class DayPart(
    val name: String, val minute: Int, val mode: TemperatureMode, val radius: Int = 120,
    val temperature: Boolean = true, val weather: Boolean = true
) {
    init { require(name.isNotBlank() && name.length <= 30 && minute in 0..1439 && radius in 30..240 && (temperature || weather)) }
    val time: String get() = String.format(Locale.US, "%02d:%02d", minute / 60, minute % 60)
    val description: String get() = mode.label + if (mode == TemperatureMode.AT_TIME) "" else " ±${radius / 60.0}".replace(".0", "") + "h"
    fun encode() = JSONObject().put("name", name).put("minute", minute).put("mode", mode.name).put("radius", radius)
        .put("temperature", temperature).put("weather", weather)
    companion object {
        fun defaults() = listOf(DayPart("Morning", 8 * 60, TemperatureMode.LOWEST),
            DayPart("Midday", 12 * 60, TemperatureMode.AVERAGE), DayPart("Afternoon", 16 * 60, TemperatureMode.AT_TIME))
        fun decode(json: JSONObject) = DayPart(json.getString("name"), json.getInt("minute"),
            TemperatureMode.valueOf(json.getString("mode")), json.getInt("radius"), json.getBoolean("temperature"), json.getBoolean("weather"))
    }
}

data class ForecastPiece(val datum: ForecastDatum, val text: String, val cells: List<String> = emptyList(), val cellDetails: List<String> = emptyList())
data class DayPartValue(val text: String, val detail: String)
private data class WetEvent(val time: Long, val icon: String, val rank: Int, val amount: Double,
    val type: PrecipitationType? = null, val detail: String = "")

/** Hourly values retain UTC identity, including duplicated/missing wall-clock hours at DST. */
fun dayPartValues(forecast: Forecast?, settings: DailyForecastSettings, day: LocalDate, parts: List<DayPart> = settings.periods,
    nowcast: Nowcast? = null, now: Long = forecast?.fetched ?: 0): List<DayPartValue> {
    val start = day.atStartOfDay(weatherZone).toEpochSecond()
    val end = day.plusDays(1).atStartOfDay(weatherZone).toEpochSecond()
    val hours = forecast?.hours.orEmpty().sortedBy { it.end }
    val targets = parts.map { forecastTimeOn(day, it.minute) }
    val coverageStart = forecastTimeOn(day, settings.rainStart)
    val coverageEnd = if (settings.rainEnd == 1440) end else forecastTimeOn(day, settings.rainEnd)
    val events = buildList {
        hours.forEach { h ->
            if (h.start < coverageEnd && h.end > coverageStart) {
                val type = intervalPrecipitationType(h)
                val wet = when {
                    type != null -> precipitationIcon(type) to 4
                    (h.amount ?: 0.0) > 0 -> "☂️" to 1 // Precipitation with unverified phase.
                    else -> null
                }
                wet?.let { add(WetEvent(((maxOf(h.start, coverageStart) + minOf(h.end, coverageEnd)) / 2), it.first, it.second, h.amount ?: 0.0,
                    type, (if (AppLanguage.swedish) "Delvärden från Open-Meteo ${timeLabel(h.start)}–${timeLabel(h.end)}: ${type?.label ?: "okänd nederbördstyp"}" else "Open-Meteo components ${timeLabel(h.start)}–${timeLabel(h.end)}: ${type?.label ?: "unknown phase"}"))) }
            }
            if (h.end >= coverageStart && h.end < coverageEnd) {
                val rank = when (h.weatherCode) {
                    95, 96, 99 -> 5; 61, 63, 65, 66, 67, 80, 81, 82 -> 4
                    51, 53, 55, 56, 57 -> 3; 71, 73, 75, 77, 85, 86 -> 2; else -> 0
                }
                if (rank > 0) {
                    val type = weatherType(precipitationType(h.weatherCode), h.weatherCode, h.end, nowcast, now)
                    add(WetEvent(h.end, forecastWeatherIcon(h.weatherCode, h.isDay, type.precipitation), rank, 0.0, type.precipitation, type.detail))
                }
            }
        }
        // MET may start partway through the current hour; do not extend that symbol into earlier hours.
        nowcast?.symbols.orEmpty().forEach { symbol ->
            val time = maxOf(symbol.start, coverageStart, now)
            if (time < minOf(symbol.end, coverageEnd) && nowcast?.usableSymbol(time, now) == symbol) {
                val primary = hours.lastOrNull { it.end <= time && time - it.end < 3600 }
                val type = weatherType(precipitationType(primary?.weatherCode), primary?.weatherCode, time, nowcast, now)
                if (metPrecipitationType(symbol.code) != null && type.precipitation != null)
                    add(WetEvent(time, precipitationIcon(type.precipitation), 4, 0.0, type.precipitation, type.detail))
            }
        }
    }
    // Every wet event belongs to a nearest slot, even when it falls between temperature windows.
    val iconSlots = targets.indices.filter { parts[it].weather }.ifEmpty { targets.indices.toList() }
    fun nearest(time: Long) = iconSlots.minWith(compareBy<Int> { abs(targets[it] - time) }
        .thenBy { targets[it] }.thenBy { parts[it].name })
    val assigned = events.groupBy { event -> nearest(event.time) }
    val byStart = hours.associateBy { it.start }
    val incomplete = generateSequence(coverageStart / 3600 * 3600) { it + 3600 }
        .takeWhile { it < coverageEnd }.filter { byStart[it]?.amount == null }
        .map { nearest((maxOf(it, coverageStart) + minOf(it + 3600, coverageEnd)) / 2) }.toSet()
    return parts.mapIndexed { index, part ->
        val target = targets[index]
        val from = maxOf(start, target - part.radius * 60L)
        val until = minOf(end - 1, target + part.radius * 60L)
        val samples = hours.filter { it.end in from..until }
        val known = samples.mapNotNull { it.temperature }
        val expected = (floor(until / 3600.0) - ceil(from / 3600.0) + 1).toInt().coerceAtLeast(0)
        val at = hours.find { it.end == target }?.temperature ?: run {
            val left = hours.lastOrNull { it.end < target }
            val right = hours.firstOrNull { it.end > target }
            if (left?.temperature != null && right?.temperature != null && right.end - left.end == 3600L)
                left.temperature + (right.temperature - left.temperature) * (target - left.end) / 3600.0 else null
        }
        fun number(v: Double?) = v?.let { String.format(AppLanguage.locale, "%.0f", it) } ?: "—"
        val partial = part.mode != TemperatureMode.AT_TIME && known.isNotEmpty() && known.size < expected
        val temperature = when (part.mode) {
            TemperatureMode.AT_TIME -> number(at)
            TemperatureMode.LOWEST -> number(known.minOrNull())
            TemperatureMode.AVERAGE -> number(known.takeIf { it.isNotEmpty() }?.average())
            TemperatureMode.RANGE -> if (known.isEmpty()) "—" else "${number(known.minOrNull())}–${number(known.maxOrNull())}"
        } + "°C" + if (partial) "*" else ""
        val sample = hours.minByOrNull { abs(it.end - target) }?.takeIf { abs(it.end - target) <= 1800 }
        val wet = if (settings.catchRain) assigned[index]?.maxWithOrNull(compareBy<WetEvent> { it.rank }.thenBy { it.amount }) else null
        val wetType = if (wet == null) null else assigned[index].orEmpty().fold<WetEvent, PrecipitationType?>(null) { type, event -> combinedType(type, event.type) }
        val pointType = weatherType(precipitationType(sample?.weatherCode), sample?.weatherCode, target, nowcast, now)
        val icon = (if (wet != null) {
            if (wet.rank == 5) wet.icon else wetType?.let(::precipitationIcon) ?: wet.icon
        } else forecastWeatherIcon(sample?.weatherCode, sample?.isDay, pointType.precipitation)) +
            if (settings.catchRain && index in incomplete) "*" else ""
        val text = listOfNotNull(temperature.takeIf { part.temperature }, icon.takeIf { part.weather }).joinToString(" ")
        val detail = buildString {
            append("${part.displayName} · ${part.time} · ${part.description}: $text")
            if (part.time != timeLabel(target)) append((if (AppLanguage.swedish) " · faktisk tid ${timeLabel(target)} efter tidsomställning" else " · actual ${timeLabel(target)} after clock change"))
            if (part.mode != TemperatureMode.AT_TIME) append(" · ${timeLabel(from)}–${timeLabel(until)}")
            else if (at != null && hours.none { it.end == target }) append(uiText(" · interpolated adjacent hourly samples", " · interpolerat mellan intilliggande timvärden"))
            if (part.weather && wet != null) append((if (AppLanguage.swedish) " · nederbörd i prognosen nära ${timeLabel(wet.time)}" else " · wet forecast near ${timeLabel(wet.time)}"))
            else if (part.weather) append((if (AppLanguage.swedish) " · symbol för ${sample?.let { timeLabel(it.end) } ?: "—"}" else " · symbol at ${sample?.let { timeLabel(it.end) } ?: "—"}"))
            if (part.weather) {
                if (wet != null) append(" · " + assigned[index].orEmpty().map { it.detail }.filter { it.isNotBlank() }.distinct().joinToString("; "))
                else append(" · ${pointType.detail}")
                if (wetType == PrecipitationType.MIXED) append(uiText(" · mixed rain/snow evidence in this callout's coverage; not a claim of observed sleet", " · tecken på både regn och snö under perioden, inte en observation av snöblandat regn"))
            }
        }
        DayPartValue(text, detail)
    }
}
