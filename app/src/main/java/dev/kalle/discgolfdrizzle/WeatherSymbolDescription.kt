package dev.kalle.discgolfdrizzle

/** Describe the rendered symbol, including a provider-comparison precipitation override. */
fun weatherSymbolDescription(code: Int?, type: PrecipitationType? = null): String {
    if (code in listOf(95, 96, 97, 99) && type != null) return (if (AppLanguage.swedish) "Åska med ${type.label.lowercase()}" else "Thunderstorms with ${type.label.lowercase()}")
    if (type != null && type != precipitationType(code)) return type.label
    return weatherCodeDescription(code) ?: uiText("Weather unavailable", "Väderuppgifter saknas")
}

/** The provider's own condition, before comparing it with any other source. */
internal fun weatherCodeDescription(code: Int?): String? = when (code) {
    0 -> uiText("Clear", "Klart")
    1 -> uiText("Mostly clear", "Mestadels klart")
    2 -> uiText("Partly cloudy", "Halvklart")
    3 -> uiText("Overcast", "Mulet")
    45 -> uiText("Fog", "Dimma")
    48 -> uiText("Freezing fog", "Underkyld dimma")
    51, 53, 55 -> uiText("Drizzle", "Duggregn")
    56, 57 -> uiText("Freezing drizzle", "Underkylt duggregn")
    61, 63, 65 -> uiText("Rain", "Regn")
    66, 67 -> uiText("Freezing rain", "Underkylt regn")
    80, 81, 82 -> uiText("Rain showers", "Regnskurar")
    71, 73, 75, 77 -> uiText("Snow", "Snö")
    85, 86 -> uiText("Snow showers", "Snöbyar")
    95, 96, 97, 99 -> uiText("Thunderstorms", "Åska")
    else -> null
}
