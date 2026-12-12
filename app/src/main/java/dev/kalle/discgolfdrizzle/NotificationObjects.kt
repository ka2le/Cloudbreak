package dev.kalle.discgolfdrizzle

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale

enum class NotificationObjectType(private val labelEn: String) {
    DAY_PART("Timed forecast"), RAIN("Rain · mm/%"), RANGE("Min–max"),
    CHANGE("Yesterday Δ"), AMOUNT("Amount · mm"), CHANCE("Chance · %"),
    WIND("Wind / gust"), WEATHER("Weather icon"), LOCATION("Location"), DATE("Date"),
    EMOJI_VIBE("Emoji-vibe"), ADVICE("Short advice");

    val label: String get() = enumText(labelEn)
}

data class NotificationObject(
    val type: NotificationObjectType,
    val part: DayPart = DayPart.defaults().first(),
    val primary: Boolean = true, val secondary: Boolean = true,
    val units: Boolean = true, val limit: Int = 3
) {
    init { require(limit in 1..4 && (primary || secondary)) }
    val label: String get() = if (type != NotificationObjectType.DAY_PART) type.label else part.time + " · " +
        if (!part.temperature) uiText("Icon", "Symbol") else when (part.mode) {
            TemperatureMode.AT_TIME -> uiText("At time", "Vid tidpunkten"); TemperatureMode.LOWEST -> uiText("Low", "Lägst")
            TemperatureMode.AVERAGE -> uiText("Avg", "Medel"); TemperatureMode.RANGE -> "Min–max"
        }
    fun encode() = JSONObject().put("type", type.name).put("part", part.encode())
        .put("primary", primary).put("secondary", secondary).put("units", units).put("limit", limit)
    companion object {
        fun decode(json: JSONObject) = NotificationObject(NotificationObjectType.valueOf(json.getString("type")),
            DayPart.decode(json.getJSONObject("part")), json.optBoolean("primary", true), json.optBoolean("secondary", true),
            json.optBoolean("units", true), json.optInt("limit", 3))
    }
}

/** These are personal cue thresholds, not official warnings or clothing/safety guarantees. */
data class NotificationCueRules(val glovesBelow: Int = 10, val coatBelow: Int = 5,
    val wetMm: Int = 5, val gustMs: Int = 10, val changeDegrees: Int = 3) {
    init { require(glovesBelow in -20..30 && coatBelow in -20..30 && coatBelow <= glovesBelow &&
        wetMm in 1..30 && gustMs in 1..30 && changeDegrees in 1..15) }
    fun encode() = JSONObject().put("gloves", glovesBelow).put("coat", coatBelow).put("wet", wetMm)
        .put("gust", gustMs).put("change", changeDegrees)
    companion object {
        fun decode(json: JSONObject?) = if (json == null) NotificationCueRules() else NotificationCueRules(
            json.getInt("gloves"), json.getInt("coat"), json.getInt("wet"), json.getInt("gust"), json.getInt("change"))
    }
}

/** Editor history contains content only. Delivery opt-in, clock, generations, due dates
 * and send requests are deliberately outside this value; Undo uses the normal save path. */
data class NotificationContent(val layout: NotificationLayout, val cues: NotificationCueRules,
    val catchRain: Boolean, val rainStart: Int, val rainEnd: Int) {
    fun applyTo(current: DailyForecastSettings) = current.copy(layout=layout, cues=cues,
        catchRain=catchRain, rainStart=rainStart, rainEnd=rainEnd)
    companion object {
        fun of(settings: DailyForecastSettings) = NotificationContent(settings.notificationLayout(),
            settings.cues, settings.catchRain, settings.rainStart, settings.rainEnd)
    }
}

data class NotificationLayout(val slots: List<NotificationObject?>, val expanded: List<NotificationObject> = emptyList()) {
    init { require(slots.size == 6 && expanded.size <= 20) }
    val objects: List<NotificationObject> get() = slots.filterNotNull() + expanded
    fun set(index: Int, value: NotificationObject?) = copy(slots = slots.toMutableList().apply { this[index] = value })
    fun item(index: Int): NotificationObject? = if (index in 0..5) slots[index] else expanded.getOrNull(index - 6)
    /** The six fixed positions keep holes; expanded occurrences remain an ordered list. */
    fun edit(index: Int, value: NotificationObject?): NotificationLayout {
        require(index in 0..(6 + expanded.size))
        if (index < 6) return set(index, value)
        val items = expanded.toMutableList()
        val offset = index - 6
        if (offset < items.size) {
            if (value == null) items.removeAt(offset) else items[offset] = value
        } else if (value != null) items.add(value)
        return copy(expanded = items)
    }
    /** Move to an occupied position swaps, never discards its configured object.
     * Copies target empty slots or append to the list; each occurrence edits independently. */
    fun transfer(source: Int, target: Int, copyItem: Boolean): NotificationLayout {
        require(source in 0 until (6 + expanded.size))
        require(target in 0..(6 + expanded.size))
        val value = requireNotNull(item(source))
        if (source == target) return this
        val displaced = item(target)
        require(!copyItem || displaced == null) { uiText("Copy needs an empty position", "Kopiering kräver en tom plats") }
        if (copyItem) return edit(target, value.copy())
        // Appending an expanded occurrence is a reorder, including at the 20-item cap.
        if (source >= 6 && target == 6 + expanded.size) {
            return copy(expanded = expanded.toMutableList().apply { add(removeAt(source - 6)) })
        }
        if (source >= 6 && displaced == null && target < 6) return edit(source, null).set(target, value)
        return edit(target, value).edit(source, displaced)
    }
    fun encode() = JSONObject().put("slots", JSONArray(slots.map { it?.encode() ?: JSONObject.NULL }))
        .put("expanded", JSONArray(expanded.map { it.encode() }))
    companion object {
        fun defaults(parts: List<DayPart> = DayPart.defaults()) = NotificationLayout(
            parts.take(3).map { NotificationObject(NotificationObjectType.DAY_PART, it) } + listOf(
                NotificationObject(NotificationObjectType.RAIN), NotificationObject(NotificationObjectType.RANGE),
                NotificationObject(NotificationObjectType.CHANGE)))
        fun decode(json: JSONObject): NotificationLayout {
            val array = json.getJSONArray("slots")
            val extra = json.getJSONArray("expanded")
            return NotificationLayout((0 until array.length()).map { if (array.isNull(it)) null else runCatching { NotificationObject.decode(array.getJSONObject(it)) }.getOrNull() },
                (0 until extra.length()).mapNotNull { runCatching { NotificationObject.decode(extra.getJSONObject(it)) }.getOrNull() })
        }
        fun migrate(settings: DailyForecastSettings): NotificationLayout {
            if (settings.data == setOf(ForecastDatum.PERIODS, ForecastDatum.PRECIPITATION, ForecastDatum.RAIN_RISK) &&
                settings.row(ForecastDatum.PERIODS) == ForecastRow.TITLE &&
                settings.row(ForecastDatum.PRECIPITATION) == ForecastRow.TEXT && settings.row(ForecastDatum.RAIN_RISK) == ForecastRow.TEXT)
                return defaults(settings.periods)
            fun row(row: ForecastRow): List<NotificationObject> {
                val values = mutableListOf<NotificationObject>()
                val fields = settings.order.filter { it in settings.data && settings.row(it) == row }
                val combinedRain = ForecastDatum.PRECIPITATION in fields && ForecastDatum.RAIN_RISK in fields
                var rainAdded = false
                fields.forEach { field ->
                    if (combinedRain && field in setOf(ForecastDatum.PRECIPITATION, ForecastDatum.RAIN_RISK)) {
                        if (!rainAdded) values.add(NotificationObject(NotificationObjectType.RAIN))
                        rainAdded = true
                    } else if (field == ForecastDatum.PERIODS) values.addAll(settings.periods.map { NotificationObject(NotificationObjectType.DAY_PART, it) })
                    else values.add(NotificationObject(when (field) {
                        ForecastDatum.TEMPERATURE -> NotificationObjectType.RANGE
                        ForecastDatum.PRECIPITATION -> NotificationObjectType.AMOUNT
                        ForecastDatum.RAIN_RISK -> NotificationObjectType.CHANCE
                        ForecastDatum.WIND -> NotificationObjectType.WIND
                        ForecastDatum.LOCATION -> NotificationObjectType.LOCATION
                        ForecastDatum.DATE -> NotificationObjectType.DATE
                        else -> NotificationObjectType.WEATHER
                    }))
                }
                return values
            }
            val title = row(ForecastRow.TITLE)
            val text = row(ForecastRow.TEXT).toMutableList()
            if ((title + text).none { it.type == NotificationObjectType.RANGE }) text.add(NotificationObject(NotificationObjectType.RANGE))
            text.add(NotificationObject(NotificationObjectType.CHANGE))
            fun padded(values: List<NotificationObject>) = (0..2).map { values.getOrNull(it) }
            return NotificationLayout(padded(title) + padded(text), (title.drop(3) + text.drop(3)).take(20))
        }
    }
}

fun DailyForecastSettings.notificationLayout() = layout ?: NotificationLayout.migrate(this)
fun DailyForecastSettings.calloutParts(): List<DayPart> = notificationLayout().objects
    .filter { it.type == NotificationObjectType.DAY_PART }.map { it.part }.distinct().ifEmpty { periods }

data class NotificationValue(val text: String, val compact: String = text, val description: String = text)

data class NotificationNarrative(val emojis: List<Pair<String, String>>, val advice: List<Pair<String, String>>)

fun notificationNarrative(forecast: Forecast?, settings: DailyForecastSettings, day: LocalDate): NotificationNarrative {
    val rules = settings.cues
    val parts = settings.calloutParts()
    val start = forecastTimeOn(day, parts.minOf { it.minute })
    val end = forecastTimeOn(day, parts.maxOf { it.minute })
    val hours = forecast?.hours.orEmpty()
    val daytime = hours.filter { it.end in start..end }
    val expected = ((end / 3600) - ((start + 3599) / 3600) + 1).toInt().coerceAtLeast(0)
    val temperatures = daytime.mapNotNull { it.temperature }
    val low = temperatures.takeIf { it.size == expected && it.isNotEmpty() }?.minOrNull()
    val dayStart = day.atStartOfDay(weatherZone).toEpochSecond()
    val dayEnd = day.plusDays(1).atStartOfDay(weatherZone).toEpochSecond()
    val intervals = hours.filter { it.start >= dayStart && it.end <= dayEnd }
    val snow = intervals.any { (it.snowCm ?: 0.0) > 0 } || hours.any { it.end in dayStart until dayEnd && it.weatherCode in listOf(71,73,75,77,85,86) }
    val rain = intervals.mapNotNull { it.rain }.takeIf { it.isNotEmpty() }?.sum()
    val precipitation = intervals.mapNotNull { it.amount }.takeIf { it.isNotEmpty() }?.sum()
    val gust = hours.filter { it.start >= start && it.end <= end }.mapNotNull { it.gust }.maxOrNull()
    val change = temperatureWindowMean(forecast, day, parts)?.let { today ->
        temperatureWindowMean(forecast, day.minusDays(1), parts)?.let { today - it }
    }
    val emojis = buildList {
        if (snow) add("❄️" to uiText("Snow forecast", "Snö i prognosen"))
        if ((precipitation ?: 0.0) >= 1) add("☔" to uiText("At least 1 mm precipitation forecast (water equivalent)", "Minst 1 mm nederbörd i prognosen, omräknat till vatten"))
        if (low != null && low < rules.coatBelow) add("🧥" to (if (AppLanguage.swedish) "Lägsta temperatur under perioden under ${rules.coatBelow} °C: varmt ytterplagg" else "Callout-span low below ${rules.coatBelow}°C: warm outer layer cue"))
        else if (low != null && low < rules.glovesBelow) add("🧤" to (if (AppLanguage.swedish) "Lägsta temperatur under perioden under ${rules.glovesBelow} °C: handskar" else "Callout-span low below ${rules.glovesBelow}°C: gloves cue"))
        if (gust != null && gust >= rules.gustMs) add("🌬️" to (if (AppLanguage.swedish) "Vindbyar på minst ${rules.gustMs} m/s under perioden" else "Gusts at least ${rules.gustMs} m/s in the callout span"))
        if (isEmpty() && low != null) add("🌡️" to uiText("Temperature available; no emoji threshold triggered", "Temperatur finns men ingen gräns för emojier har nåtts"))
    }
    val advice = buildList {
        if (change != null && change <= -rules.changeDegrees) add(uiText("Much colder than yesterday · add a layer", "Mycket kallare än i går · ta på ett lager till") to uiText("Colder", "Kallare"))
        else if (change != null && change >= rules.changeDegrees) add(uiText("Much warmer than yesterday · use removable layers", "Mycket varmare än i går · välj lager du kan ta av") to uiText("Warmer", "Varmare"))
        if (snow) add(uiText("Snow forecast · pack waterproof footwear", "Snö i prognosen · ta med vattentäta skor") to uiText("Snow", "Snö"))
        if ((rain ?: 0.0) >= rules.wetMm) add(uiText("Wet day · pack waterproofs", "Blöt dag · ta med regnkläder") to uiText("Waterproofs", "Regnkläder"))
        else if (!snow && (precipitation ?: 0.0) >= rules.wetMm) add(uiText("Precipitation forecast · pack waterproofs", "Nederbörd i prognosen · ta med regnkläder") to uiText("Waterproofs", "Regnkläder"))
        if (gust != null && gust >= rules.gustMs) add(uiText("Windy · pack a windproof layer", "Blåsigt · ta med ett vindtätt plagg") to uiText("Windproof", "Vindtätt"))
        if (low != null && low < rules.coatBelow) add(uiText("Cold morning/daytime · pack a warm outer layer", "Kall morgon eller dag · ta med ett varmt ytterplagg") to uiText("Warm layer", "Varmt plagg"))
        else if (low != null && low < rules.glovesBelow) add(uiText("Cool morning/daytime · pack gloves", "Sval morgon eller dag · ta med handskar") to uiText("Gloves", "Handskar"))
    }
    return NotificationNarrative(emojis, advice)
}

/** Both native notification and editor consume these exact six positions and expanded-list values. */
fun renderNotificationObjects(forecast: Forecast?, settings: DailyForecastSettings, day: LocalDate,
    legacy: DailyForecastText, pointName: String?, nowcast: Nowcast? = null, now: Long = forecast?.fetched ?: 0): DailyForecastText {
    val layout = settings.notificationLayout()
    val parts = settings.calloutParts()
    val partValues = dayPartValues(forecast, settings, day, parts, nowcast, now)
    val bucket = dailyBuckets(forecast?.hours.orEmpty(), day, day.plusDays(1).atStartOfDay(weatherZone).toEpochSecond(), nowcast, now).single()
    val narrative = notificationNarrative(forecast, settings, day)
    fun clock(minute: Int) = String.format(Locale.US, "%02d:%02d", minute / 60, minute % 60)
    val span = listOf(parts.minOf { it.minute }, parts.maxOf { it.minute }).joinToString("–") { clock(it) }
    fun number(v: Double?, digits: Int = 0) = v?.let { String.format(AppLanguage.locale, "%.${digits}f", it) } ?: "—"
    fun partial(present: Boolean, complete: Boolean) = if (present && !complete) "*" else ""
    val amount = number(bucket.amount, 1) + " mm" + partial(bucket.amount != null, bucket.amountCoverage >= 1)
    val chance = number(bucket.probability) + "%" + partial(bucket.probability != null, bucket.probabilityComplete)
    fun value(obj: NotificationObject): NotificationValue {
        val result = when (obj.type) {
            NotificationObjectType.DAY_PART -> partValues[parts.indexOf(obj.part)].let { NotificationValue(it.text, description = it.detail) }
            NotificationObjectType.RAIN -> NotificationValue(listOfNotNull(amount.takeIf { obj.primary }, chance.takeIf { obj.secondary }).joinToString(" · "),
                description = (if (AppLanguage.swedish) "$amount nederbörd inklusive snö, $chance högsta sannolikhet per timme under kalenderdygnet" else "$amount precipitation (including snow), $chance highest hourly chance; full calendar day"))
            NotificationObjectType.RANGE -> NotificationValue(legacy.temperatureRange, description = (if (AppLanguage.swedish) "Lägsta och högsta timvärde under hela kalenderdygnet: ${legacy.temperatureRange}" else "Full calendar-day sampled minimum–maximum: ${legacy.temperatureRange}"))
            NotificationObjectType.CHANGE -> NotificationValue(legacy.temperatureChange.ifBlank { "—" }, description =
                (if (AppLanguage.swedish) "${legacy.temperatureChange.ifBlank { "Saknas" }} jämfört med i går under $span i Stockholmstid. Tidsvägt medelvärde med interpolering mellan intilliggande timvärden. Gårdagens värden är modelldata från Open-Meteo för samma plats, inte stationsobservationer." else "${legacy.temperatureChange.ifBlank { "Unavailable" }} vs yesterday during $span Stockholm; time-weighted mean using adjacent hourly interpolation; same-point Open-Meteo past-day model data, not station observations"))
            NotificationObjectType.AMOUNT -> NotificationValue(amount, description = (if (AppLanguage.swedish) "Nederbörd under hela dygnet inklusive snö: $amount" else "Full-day precipitation including snow: $amount"))
            NotificationObjectType.CHANCE -> NotificationValue(chance, description = (if (AppLanguage.swedish) "Högsta nederbördssannolikhet per timme, inte sammanlagd för dygnet: $chance" else "Highest hourly precipitation chance, not a combined day probability: $chance"))
            NotificationObjectType.WIND -> {
                val speed = number(bucket.wind, 1) + partial(bucket.wind != null, bucket.windComplete)
                val gust = number(bucket.gust, 1) + partial(bucket.gust != null, bucket.gustComplete)
                val text = listOfNotNull(speed.takeIf { obj.primary }, ((if (AppLanguage.swedish) "byvind $gust" else "gust $gust")).takeIf { obj.secondary }).joinToString(" · ") + " m/s"
                NotificationValue(text, listOfNotNull(speed.takeIf { obj.primary }, gust.takeIf { obj.secondary }).joinToString("/") + "m/s", text)
            }
            NotificationObjectType.WEATHER -> NotificationValue(forecastWeatherIcon(bucket.weatherCode, bucket.isDay, bucket.weatherType.precipitation), description = (if (AppLanguage.swedish) "Vädersymbol klockan 12 lokal tid. ${bucket.weatherType.detail}" else "Local-noon weather symbol. ${bucket.weatherType.detail}"))
            NotificationObjectType.LOCATION -> NotificationValue(pointName ?: "—")
            NotificationObjectType.DATE -> NotificationValue(dateLabel(bucket.start))
            NotificationObjectType.EMOJI_VIBE -> narrative.emojis.take(obj.limit).let { cues -> NotificationValue(cues.joinToString("") { it.first }.ifBlank { "—" }, description = cues.joinToString("; ") { it.second }.ifBlank { uiText("Not enough data for an emoji cue", "För lite data för en emoji") }) }
            NotificationObjectType.ADVICE -> narrative.advice.take(obj.limit.coerceAtMost(3)).let { cues -> NotificationValue(cues.joinToString(" · ") { it.first }.ifBlank { "—" }, cues.firstOrNull()?.second ?: "—",
                cues.joinToString("; ") { it.first }.ifBlank { uiText("No personal advice threshold triggered, or insufficient data", "Ingen gräns för personliga råd har nåtts eller underlaget är otillräckligt") }) }
        }
        return if (obj.units) result else result.copy(text = result.text.replace("°C", "").replace(" mm", "").replace("m/s", ""),
            compact = result.compact.replace("°C", "").replace(" mm", "").replace("m/s", ""))
    }
    val values = layout.slots.map { it?.let(::value) }
    val extra = layout.expanded.map(::value)
    val stale = legacy.title.startsWith(uiText("Saved · ", "Sparad · "))
    val title = (if (stale) uiText("Saved · ", "Sparad · ") else "") + values.take(3).filterNotNull().joinToString(" · ") { it.text }
    val body = values.drop(3).filterNotNull().joinToString(" · ") { it.text }
    val metadata = legacy.details.lines().filter { it.startsWith("Open-Meteo · ") || it.startsWith(uiText("Phone fix · ", "Telefonens position · ")) ||
        it == uiText("Forecast unavailable", "Prognos saknas") || it == pointName || it.endsWith("· 00–24 Stockholm") }
    val details = (listOf(title, body) + extra.map { it.text } + (values.filterNotNull() + extra).map { it.description } + metadata + listOf(
        uiText("* Partial day/coverage; — unavailable. % = highest hourly precipitation chance, not an aggregate probability. mm = precipitation, including snow as water equivalent.", "* Ofullständigt dygn eller underlag. — Uppgift saknas. % = högsta nederbördssannolikhet under en timme, inte sammanlagd sannolikhet. mm = nederbörd inklusive snö omräknad till vatten."),
        uiText("Mixed rain/snow symbol: either source reports sleet, rain and snow occur in the callout coverage, or Open-Meteo and fresh MET disagree on rain/snow. Agreement retains that type. MET next-hour symbols only apply within their valid periods, with usable coverage and update/fetch age at most 15 minutes. Otherwise Open-Meteo stands alone. No temperature cutoff or blended precipitation quantities.", "Blandad regn- och snösymbol visas när en källa anger snöblandat regn, perioden innehåller både regn och snö eller Open-Meteo och aktuella MET-data anger olika nederbördstyper. Vid enighet behålls typen. MET:s symboler för nästa timme gäller bara inom sina tidsintervall med användbar täckning och högst 15 minuter sedan både uppdatering och hämtning. Annars används endast Open-Meteo. Ingen temperaturgräns används och nederbördsmängder blandas inte."),
        if (settings.catchRain) (if (AppLanguage.swedish) "Nederbörd i prognosen ${clock(settings.rainStart)}–${clock(settings.rainEnd)} i Stockholmstid visas vid närmaste placerade prognostid, även mellan mätpunkterna. Enbart sannolikhet ger ingen nederbördssymbol. Paraply betyder okänd typ. Temperaturen behåller sin egen tid eller period." else "Wet forecast evidence in ${clock(settings.rainStart)}–${clock(settings.rainEnd)} Stockholm goes to the nearest placed weather callout, including between sample times. Chance alone creates no wet icon; unknown phase uses an umbrella. Temperature retains its own time/window.") else uiText("Symbols use the sample nearest each selected time.", "Symbolerna använder värdet närmast varje vald tidpunkt."),
        (if (AppLanguage.swedish) "Personliga regler: handskar under ${settings.cues.glovesBelow} °C, ytterplagg under ${settings.cues.coatBelow} °C, regnråd från ${settings.cues.wetMm} mm, paraply från 1 mm räknat i vatten, vindbyar från ${settings.cues.gustMs} m/s och varmare eller kallare vid ±${settings.cues.changeDegrees} °C jämfört med i går. Tipsen ger inga officiella varningar, upplevda temperaturer eller garantier för klädval. De jämför inte med ett medelvärde för de senaste dagarna. I kompakt läge visas det högst prioriterade rådet och i utfällt läge upp till tre." else "Personal cue rules: gloves below ${settings.cues.glovesBelow}°C; outer layer below ${settings.cues.coatBelow}°C; wet-day advice from ${settings.cues.wetMm} mm; umbrella from 1 mm water equivalent; gust cue from ${settings.cues.gustMs} m/s; warmer/colder advice from ±${settings.cues.changeDegrees}°C vs yesterday. Not official warnings, feels-like values or clothing guarantees. No recent-average claim is made. Compact advice shows its highest-priority cue; expanded shows up to three.")
    )).filter { it.isNotBlank() }.joinToString("\n")
    return legacy.copy(title = title, body = body, details = details, slotValues = values, expandedValues = extra)
}
