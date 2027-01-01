package dev.kalle.discgolfdrizzle

/** App interpretation, separate from provider WMO codes and precipitation quantities. */
enum class PrecipitationType(private val labelEn: String) {
    RAIN("Rain"), SNOW("Snow"), MIXED("Mixed rain and snow");
    val label: String get() = enumText(labelEn)
}

fun precipitationType(code: Int?): PrecipitationType? = when (code) {
    51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> PrecipitationType.RAIN
    71, 73, 75, 77, 85, 86 -> PrecipitationType.SNOW
    else -> null
}

fun combinedType(a: PrecipitationType?, b: PrecipitationType?): PrecipitationType? = when {
    a == null -> b
    b == null || a == b -> a
    else -> PrecipitationType.MIXED
}

/** Positive components share one accumulation interval. Missing values never imply dry. */
fun intervalPrecipitationType(hour: Hour): PrecipitationType? = combinedType(
    PrecipitationType.RAIN.takeIf { (hour.rain ?: 0.0) > 0 },
    PrecipitationType.SNOW.takeIf { (hour.snowCm ?: 0.0) > 0 })

fun samplePrecipitationType(sample: Hour?, period: Hour?): PrecipitationType? {
    val interval = period?.let(::intervalPrecipitationType)
    return if (interval == PrecipitationType.MIXED) interval else precipitationType(sample?.weatherCode)
        ?: interval.takeIf { sample?.weatherCode == null }
}

fun metPrecipitationType(symbol: String): PrecipitationType? {
    val name = symbol.substringBefore('_')
    // Includes MET's documented thunder/shower variants and legacy extra-s spellings.
    return when {
        name.matches(Regex("(?:light|heavy|lights)?sleet(?:showers)?(?:andthunder)?")) -> PrecipitationType.MIXED
        name.matches(Regex("(?:light|heavy|lights)?snow(?:showers)?(?:andthunder)?")) -> PrecipitationType.SNOW
        name.matches(Regex("(?:light|heavy)?rain(?:showers)?(?:andthunder)?")) -> PrecipitationType.RAIN
        else -> null
    }
}

data class WeatherType(val precipitation: PrecipitationType?, val detail: String, val sourceCondition: String? = null) {
    fun accessibleDescription(code: Int?): String {
        val symbol = weatherSymbolDescription(code, precipitation)
        return if (symbol == sourceCondition) detail else "$symbol. $detail"
    }
}

fun Nowcast.usableSymbol(time: Long, now: Long): NowcastSymbol? =
    if (coverage != "ok" || now - updated !in 0..900 || now - fetched !in 0..900) null
    else symbols.lastOrNull { time >= it.start && time < it.end }

/** Compare at a covered valid time. A disagreement is not a claim of observed sleet. */
fun weatherType(primary: PrecipitationType?, code: Int?, time: Long, nowcast: Nowcast?, now: Long): WeatherType {
    val symbol = nowcast?.usableSymbol(time, now)
    val secondary = symbol?.let { metPrecipitationType(it.code) }
    val result = combinedType(primary, secondary)
    // A mixed interval or a fallback from measured components has its own phase.
    // Never use the combined chart icon to describe Open-Meteo's weather code.
    val condition = if (primary != null && primary != precipitationType(code)) primary.label
        else weatherCodeDescription(code)
    val detail = buildString {
        append("Open-Meteo: ")
        when {
            condition == null -> append(uiText("weather code ${code ?: "unavailable"}", "väderkod ${code ?: "saknas"}"))
            code == null || primary == PrecipitationType.MIXED -> append(condition)
            else -> append("$condition ($code)")
        }
        if (symbol != null) {
            append((if (AppLanguage.swedish) ". MET Norway: ${symbol.code}, ${timeLabel(symbol.start)}–${timeLabel(symbol.end)}" else "; MET Norway: ${symbol.code}, ${timeLabel(symbol.start)}–${timeLabel(symbol.end)}"))
            append((if (AppLanguage.swedish) " (uppdaterad ${timeLabel(nowcast.updated)}, hämtad ${timeLabel(nowcast.fetched)})" else " (updated ${timeLabel(nowcast.updated)}, fetched ${timeLabel(nowcast.fetched)})"))
        } else append(uiText("; MET type unavailable for this time", ". Typ från MET saknas för den här tiden"))
        when {
            primary != null && secondary != null && primary != secondary -> append(uiText("; mixed symbol: sources disagree on rain/snow or include sleet", ". Blandad symbol: källorna anger olika nederbördstyper eller snöblandat regn"))
            result == PrecipitationType.MIXED -> append(uiText("; mixed rain/snow forecast", ". Prognos med både regn och snö"))
            primary != null && primary == secondary -> append(uiText("; precipitation types agree", ". Samstämmiga nederbördstyper"))
        }
    }
    return WeatherType(result, detail, condition)
}

fun precipitationIcon(type: PrecipitationType): String = when (type) {
    PrecipitationType.RAIN -> "🌧️"
    PrecipitationType.SNOW -> "🌨️"
    PrecipitationType.MIXED -> "🌧️❄️"
}
