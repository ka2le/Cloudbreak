package dev.kalle.discgolfdrizzle

import org.json.JSONObject
import org.json.JSONArray
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class ForecastDatum { TEMPERATURE, PRECIPITATION, RAIN_RISK, WIND, LOCATION, DATE, WEATHER, PERIODS }

data class DailyForecastSettings(
    val enabled: Boolean = false,
    val minuteOfDay: Int = 7 * 60,
    val data: Set<ForecastDatum> = setOf(ForecastDatum.PERIODS, ForecastDatum.PRECIPITATION, ForecastDatum.RAIN_RISK),
    val titleData: Set<ForecastDatum> = setOf(ForecastDatum.PERIODS, ForecastDatum.TEMPERATURE, ForecastDatum.WEATHER),
    val order: List<ForecastDatum> = ForecastDatum.entries.toList(),
    val periods: List<DayPart> = DayPart.defaults(),
    val catchRain: Boolean = true, val rainStart: Int = 6 * 60, val rainEnd: Int = 20 * 60,
    val layout: NotificationLayout? = null, val cues: NotificationCueRules = NotificationCueRules()
) {
    init {
        require(minuteOfDay in 0..1439 && data.isNotEmpty() && periods.size == 3)
        require(rainStart in 0..1439 && rainEnd in 1..1440 && rainStart < rainEnd)
        require(order.size == ForecastDatum.entries.size && order.toSet() == ForecastDatum.entries.toSet())
    }
    val time: String get() = String.format(Locale.US, "%02d:%02d", minuteOfDay / 60, minuteOfDay % 60)
    fun toggle(datum: ForecastDatum): DailyForecastSettings {
        val next = if (datum in data) data - datum else data + datum
        return if (next.isEmpty()) this else copy(data = next)
    }
    fun row(datum: ForecastDatum) = if (datum in titleData) ForecastRow.TITLE else ForecastRow.TEXT
    fun place(datum: ForecastDatum, row: ForecastRow?): DailyForecastSettings = when {
        row == null -> if (data.size == 1) this else copy(data = data - datum)
        else -> copy(data = data + datum, titleData = if (row == ForecastRow.TITLE) titleData + datum else titleData - datum)
    }
    fun move(datum: ForecastDatum, direction: Int): DailyForecastSettings {
        val visible = order.filter { it in data && row(it) == row(datum) }
        val index = visible.indexOf(datum)
        val other = visible.getOrNull(index + direction) ?: return this
        val next = order.toMutableList(); val a = next.indexOf(datum); val b = next.indexOf(other)
        next[a] = other; next[b] = datum
        return copy(order = next)
    }
    fun encode(): String = JSONObject().put("version", 4).put("enabled", enabled).put("minute", minuteOfDay)
        .put("data", data.sortedBy { it.ordinal }.joinToString(",") { it.name })
        .put("title", titleData.joinToString(",") { it.name }).put("order", order.joinToString(",") { it.name })
        .put("periods", JSONArray(periods.map { it.encode() })).put("catchRain", catchRain)
        .put("rainStart", rainStart).put("rainEnd", rainEnd)
        .put("layout", layout?.encode() ?: JSONObject.NULL).put("cues", cues.encode()).toString()
    companion object {
        fun decode(body: String?): DailyForecastSettings = runCatching {
            val json = JSONObject(body ?: error(uiText("No notification settings", "Inga aviseringsinställningar")))
            var data = json.getString("data").split(',').mapNotNull { name ->
                ForecastDatum.entries.find { it.name == name }
            }.toSet()
            val old = json.optInt("version", 1) < 3
            val defaultFields = setOf(ForecastDatum.TEMPERATURE, ForecastDatum.PRECIPITATION, ForecastDatum.RAIN_RISK)
            val legacyDefault = old && (data == defaultFields || data == defaultFields + ForecastDatum.WEATHER)
            if (legacyDefault) data = setOf(ForecastDatum.PERIODS, ForecastDatum.PRECIPITATION, ForecastDatum.RAIN_RISK)
            fun names(value: String) = value.split(',').mapNotNull { name -> ForecastDatum.entries.find { it.name == name } }
            val title = if (old) setOf(ForecastDatum.PERIODS, ForecastDatum.TEMPERATURE, ForecastDatum.WEATHER) else names(json.getString("title")).toSet()
            val order = if (old) ForecastDatum.entries.toList() else (names(json.getString("order")) + ForecastDatum.entries).distinct()
            val periods = if (old) DayPart.defaults() else json.getJSONArray("periods").let { array -> (0 until array.length()).map { DayPart.decode(array.getJSONObject(it)) } }
            DailyForecastSettings(json.getBoolean("enabled"), json.getInt("minute"), data, title, order, periods,
                json.optBoolean("catchRain", true), json.optInt("rainStart", 360), json.optInt("rainEnd", 1200),
                json.optJSONObject("layout")?.let { runCatching { NotificationLayout.decode(it) }.getOrNull() },
                runCatching { NotificationCueRules.decode(json.optJSONObject("cues")) }.getOrDefault(NotificationCueRules()))
        }.getOrDefault(DailyForecastSettings())
    }
}

/** One local occurrence per date. DST gaps shift forward; overlaps use the first occurrence. */
fun forecastTimeOn(day: LocalDate, minute: Int): Long =
    day.atTime(minute / 60, minute % 60).atZone(weatherZone).toEpochSecond()

fun nextForecastTime(now: Long, minute: Int): Long {
    val today = Instant.ofEpochSecond(now).atZone(weatherZone).toLocalDate()
    val time = forecastTimeOn(today, minute)
    return if (time > now) time else forecastTimeOn(today.plusDays(1), minute)
}

/** Never deliver yesterday's forecast, before the chosen time, or more than six hours late. */
fun forecastDeliveryDue(due: Long, now: Long): Boolean = now in due..(due + 6 * 3600) &&
    Instant.ofEpochSecond(due).atZone(weatherZone).toLocalDate() ==
    Instant.ofEpochSecond(now).atZone(weatherZone).toLocalDate()

data class DailyForecastText(val title: String, val body: String, val details: String,
                             val titlePieces: List<ForecastPiece> = emptyList(), val bodyPieces: List<ForecastPiece> = emptyList(),
                             val temperatureChange: String = "", val temperatureRange: String = "",
                             val slotValues: List<NotificationValue?> = emptyList(), val expandedValues: List<NotificationValue> = emptyList()) {
    val bodySummary: String get() = if (slotValues.size == 6) body else listOf(body, temperatureRange, temperatureChange).filter { it.isNotBlank() }.joinToString(" · ")
    val summary: String get() = listOf(title, bodySummary).filter { it.isNotBlank() }.joinToString(" · ")
}

/** Time-weighted mean between earliest/latest configured callouts, using adjacent hourly samples.
 * Partial endpoint hours interpolate linearly; missing interior samples never get bridged. */
fun temperatureWindowMean(forecast: Forecast?, day: LocalDate, periods: List<DayPart>): Double? {
    val samples = forecast?.hours.orEmpty().associateBy { it.end }
    val first = periods.minOf { it.minute }
    val last = periods.maxOf { it.minute }
        val start = forecastTimeOn(day, first)
        val end = forecastTimeOn(day, last)
        if (end < start) return null // A configured time shifted through a DST gap can reverse bounds.
        fun at(time: Long): Double? {
            samples[time]?.temperature?.takeIf { it.isFinite() }?.let { return it }
            if (time % 3600 == 0L) return null
            val left = time / 3600 * 3600
            val a = samples[left]?.temperature?.takeIf { it.isFinite() } ?: return null
            val b = samples[left + 3600]?.temperature?.takeIf { it.isFinite() } ?: return null
            return a + (b - a) * (time - left) / 3600.0
        }
        if (start == end) return at(start)
        val times = listOf(start) + generateSequence((start / 3600 + 1) * 3600) { it + 3600 }.takeWhile { it < end }.toList() + end
        var area = 0.0
        for ((a, b) in times.zipWithNext()) area += ((at(a) ?: return null) + (at(b) ?: return null)) / 2 * (b - a)
        return area / (end - start)
}

fun dailyTemperatureChange(forecast: Forecast?, day: LocalDate, periods: List<DayPart> = DayPart.defaults()): String {
    val today = temperatureWindowMean(forecast, day, periods) ?: return ""
    val yesterday = temperatureWindowMean(forecast, day.minusDays(1), periods) ?: return ""
    val difference = today - yesterday
    val rounded = abs(difference).roundToInt()
    return (if (rounded == 0) "±" else if (difference > 0) "+" else "−") + "$rounded°C"
}

/** Same actual local-noon WMO sample as the daily chart, not a claim that the whole day is dry/wet. */
fun forecastWeatherIcon(code: Int?, isDay: Boolean? = null, type: PrecipitationType? = null): String = type?.let(::precipitationIcon) ?: when (code) {
    0 -> if (isDay == false) "🌙" else "☀️"
    1 -> if (isDay == false) "🌙" else "🌤️"
    2 -> if (isDay == false) "☁️" else "⛅"
    3 -> "☁️"; 45 -> "🌫️"; 48 -> "🌫️❄️"
    51, 53, 55, 56, 57 -> "🌦️"
    61, 63, 65, 66, 67, 80, 81, 82 -> "🌧️"
    71, 73, 75, 77, 85, 86 -> "🌨️"
    95, 96, 99 -> "⛈️"
    else -> "—"
}

/** Reuse the chart's calendar-day semantics, including preceding-hour rain and partial coverage. */
fun dailyForecastText(forecast: Forecast?, settings: DailyForecastSettings, day: LocalDate,
                      now: Long, lastPhoneFix: Long? = null, pointName: String? = null, nowcast: Nowcast? = null): DailyForecastText {
    val end = day.plusDays(1).atStartOfDay(weatherZone).toEpochSecond()
    val bucket = dailyBuckets(forecast?.hours.orEmpty(), day, end, nowcast, now).single()
    val periods = dayPartValues(forecast, settings, day, nowcast = nowcast, now = now)
    fun value(v: Double?, digits: Int = 0): String = v?.let { String.format(AppLanguage.locale, "%.${digits}f", it) } ?: "—"
    fun mark(present: Boolean, complete: Boolean) = if (present && !complete) "*" else ""
    fun part(datum: ForecastDatum): String = when (datum) {
        ForecastDatum.TEMPERATURE -> (if (bucket.temperature == null) "— °C" else "${temperatureText(bucket.temperature)}–${temperatureText(bucket.temperatureMax)} °C") +
            mark(bucket.temperature != null, bucket.temperatureComplete)
        ForecastDatum.PRECIPITATION -> "${value(bucket.amount, 1)} mm" + mark(bucket.amount != null, bucket.amountCoverage >= 1.0)
        ForecastDatum.RAIN_RISK -> "${value(bucket.probability)}%" + mark(bucket.probability != null, bucket.probabilityComplete)
        ForecastDatum.WIND -> "${value(bucket.wind, 1)} m/s" + mark(bucket.wind != null, bucket.windComplete) +
            (if (AppLanguage.swedish) " · byvind ${value(bucket.gust, 1)}" else " · gust ${value(bucket.gust, 1)}") + mark(bucket.gust != null, bucket.gustComplete)
        ForecastDatum.LOCATION -> pointName ?: "—"
        ForecastDatum.DATE -> dateLabel(bucket.start)
        ForecastDatum.WEATHER -> forecastWeatherIcon(bucket.weatherCode, bucket.isDay, bucket.weatherType.precipitation)
        ForecastDatum.PERIODS -> periods.joinToString(" · ") { it.text }
    }
    val stale = forecast != null && now - forecast.fetched > 3 * 3600
    fun pieces(row: ForecastRow) = settings.order.filter { it in settings.data && settings.row(it) == row }
        .map { ForecastPiece(it, part(it), if (it == ForecastDatum.PERIODS) periods.map { value -> value.text } else emptyList(),
            if (it == ForecastDatum.PERIODS) periods.map { value -> value.detail } else emptyList()) }
    val titlePieces = pieces(ForecastRow.TITLE)
    val bodyPieces = pieces(ForecastRow.TEXT)
    val title = (if (stale) uiText("Saved · ", "Sparad · ") else "") + titlePieces.joinToString(" · ") { it.text }
    val body = bodyPieces.joinToString(" · ") { it.text }
    val callouts = settings.calloutParts()
    val temperatureChange = dailyTemperatureChange(forecast, day, callouts)
    val temperatureRange = if (bucket.temperature == null) "—°C" else
        "${temperatureText(bucket.temperature)}–${temperatureText(bucket.temperatureMax)}°C" + mark(true, bucket.temperatureComplete)
    val comparisonSpan = listOf(callouts.minOf { it.minute }, callouts.maxOf { it.minute })
        .joinToString("–") { String.format(Locale.US, "%02d:%02d", it / 60, it % 60) }
    val summary = listOf(title, body).filter { it.isNotBlank() }.joinToString("\n")
    val details = buildList {
        add(summary)
        add((if (AppLanguage.swedish) "$temperatureRange = lägsta och högsta timtemperatur under kalenderdygnet (00–24, Stockholmstid). * betyder ofullständigt underlag." else "$temperatureRange = full calendar-day minimum–maximum hourly temperature (00–24 Stockholm); * = partial coverage."))
        add(if (temperatureChange.isNotEmpty()) (if (AppLanguage.swedish) "$temperatureChange jämfört med i går: medeltemperaturen mellan valda tidpunkter $comparisonSpan i Stockholmstid för respektive dag, avrundad till hela °C. Tidsvägd linjär interpolering mellan intilliggande timvärden. Gårdagens värden är modelldata från Open-Meteo och kommer inte från mätstationer." else "$temperatureChange vs yesterday: mean temperature between configured callouts $comparisonSpan Stockholm on each date, rounded to whole °C. Time-weighted linear interpolation between adjacent hourly samples. Open-Meteo past-day model data; not station observations.")
            else (if (AppLanguage.swedish) "Jämförelse med i går saknas. Båda dagarna behöver fullständiga temperaturdata för $comparisonSpan i Stockholmstid." else "Yesterday comparison unavailable: complete temperatures required across $comparisonSpan Stockholm on both dates."))
        if (summary.contains('*')) add(uiText("* Partial day", "* Del av dygnet"))
        if (ForecastDatum.RAIN_RISK in settings.data) add(uiText("% = highest hourly precipitation chance", "% = högsta nederbördssannolikhet under en enskild timme"))
        if (ForecastDatum.WEATHER in settings.data) add(uiText("Weather icon = actual local-noon forecast symbol", "Vädersymbol = prognossymbolen för klockan 12 lokal tid"))
        if (ForecastDatum.PERIODS in settings.data) {
            addAll(periods.map { it.detail })
            val coverage = listOf(settings.rainStart, settings.rainEnd).joinToString("–") { String.format(Locale.US, "%02d:%02d", it / 60, it % 60) }
            add(if (settings.catchRain) (if (AppLanguage.swedish) "Nederbördssymbolerna täcker $coverage och visas vid närmaste synliga prognostid. Enbart sannolikheten ger aldrig en regnsymbol. Temperaturen använder den egna valda tiden eller perioden. ☂ = okänd nederbördstyp." else "Wet symbols cover $coverage, assigned to nearest visible weather slot; probability alone never creates a rain icon. Temperature uses its own selected time/window. ☂ = precipitation with unknown phase.")
                else uiText("Symbols use the sample nearest each selected time.", "Symbolerna använder värdet närmast varje vald tidpunkt."))
        }
        if (ForecastDatum.PRECIPITATION in settings.data) add(uiText("mm = precipitation, including snow", "mm = nederbörd, inklusive snö"))
        add("${dateLabel(bucket.start)} · 00–24 Stockholm")
        pointName?.let { add(it) }
        add(forecast?.let { "Open-Meteo · ${dateLabel(it.fetched)} ${timeLabel(it.fetched)}" } ?: uiText("Forecast unavailable", "Prognos saknas"))
        lastPhoneFix?.let { add((if (AppLanguage.swedish) "Telefonens position · ${dateLabel(it)} ${timeLabel(it)}" else "Phone fix · ${dateLabel(it)} ${timeLabel(it)}")) }
    }.joinToString("\n")
    return renderNotificationObjects(forecast, settings, day,
        DailyForecastText(title, body, details, titlePieces, bodyPieces, temperatureChange, temperatureRange), pointName, nowcast, now)
}
