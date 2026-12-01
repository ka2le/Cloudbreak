package dev.kalle.discgolfdrizzle

/** App interpretation, separate from provider WMO codes and precipitation quantities. */
enum class PrecipitationType(val label: String) { RAIN("Rain"), SNOW("Snow"), MIXED("Mixed rain and snow") }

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

data class WeatherType(val precipitation: PrecipitationType?, val detail: String)

fun Nowcast.usableSymbol(time: Long, now: Long): NowcastSymbol? =
    if (coverage != "ok" || now - updated !in 0..900 || now - fetched !in 0..900) null
    else symbols.lastOrNull { time >= it.start && time < it.end }

/** Compare at a covered valid time. A disagreement is not a claim of observed sleet. */
fun weatherType(primary: PrecipitationType?, code: Int?, time: Long, nowcast: Nowcast?, now: Long): WeatherType {
    val symbol = nowcast?.usableSymbol(time, now)
    val secondary = symbol?.let { metPrecipitationType(it.code) }
    val result = combinedType(primary, secondary)
    val detail = buildString {
        append("Open-Meteo: ${primary?.label ?: "weather code ${code ?: "unavailable"}"}")
        if (symbol != null) {
            append("; MET Norway: ${symbol.code}, ${timeLabel(symbol.start)}–${timeLabel(symbol.end)}")
            append(" (updated ${timeLabel(nowcast.updated)}, fetched ${timeLabel(nowcast.fetched)})")
        } else append("; MET type unavailable for this time")
        when {
            primary != null && secondary != null && primary != secondary -> append("; mixed symbol: sources disagree on rain/snow or include sleet")
            result == PrecipitationType.MIXED -> append("; mixed rain/snow forecast")
            primary != null && primary == secondary -> append("; precipitation types agree")
        }
    }
    return WeatherType(result, detail)
}

fun precipitationIcon(type: PrecipitationType): String = when (type) {
    PrecipitationType.RAIN -> "🌧️"
    PrecipitationType.SNOW -> "🌨️"
    PrecipitationType.MIXED -> "🌧️❄️"
}
