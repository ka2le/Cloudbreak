package dev.kalle.discgolfdrizzle

/** Describe the rendered symbol, including a provider-comparison precipitation override. */
fun weatherSymbolDescription(code: Int?, type: PrecipitationType? = null): String {
    if (code in listOf(95, 96, 97, 99) && type != null) return "Thunderstorms with ${type.label.lowercase()}"
    if (type != null && type != precipitationType(code)) return type.label
    return when (code) {
        0 -> "Clear"
        1 -> "Mostly clear"
        2 -> "Partly cloudy"
        3 -> "Overcast"
        45 -> "Fog"
        48 -> "Freezing fog"
        51, 53, 55 -> "Drizzle"
        56, 57 -> "Freezing drizzle"
        61, 63, 65 -> "Rain"
        66, 67 -> "Freezing rain"
        80, 81, 82 -> "Rain showers"
        71, 73, 75, 77 -> "Snow"
        85, 86 -> "Snow showers"
        95, 96, 97, 99 -> "Thunderstorms"
        else -> "Weather unavailable"
    }
}
