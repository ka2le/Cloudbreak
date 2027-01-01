package dev.kalle.discgolfdrizzle

internal const val CALENDAR_PACKAGE = "dev.kalle.calendars"
private const val CALENDAR_CERT = "307EBD0409641E56B13FAF114B47CD14B446071A0460FD54CA9E97B3BCBA7BEA"

internal fun trustedCalendar(caller: String?, uid: Int, packageUid: Int?, owners: Array<String>?,
    signerSha256: String?): Boolean =
    caller == CALENDAR_PACKAGE && uid == packageUid && owners?.singleOrNull() == CALENDAR_PACKAGE &&
        CALENDAR_CERT.equals(signerSha256, ignoreCase = true)

internal val weatherColumns = listOf("id", "startMs", "endMs", "location", "tempC", "condition", "zone", "rainMm")

internal class CalendarWeather(val enabled: Boolean, val rows: List<Array<Any?>> = emptyList(),
    val fetchedAtMs: Long? = null)

internal fun calendarWeather(from: Long, to: Long, columns: List<String>, enabled: () -> Boolean,
    selection: () -> LocationBook, read: (Point) -> Forecast?): CalendarWeather {
    if (!enabled()) return CalendarWeather(false)
    if (from >= to) return CalendarWeather(true)
    val book = selection()
    val snapshot = read(book.point) ?: return CalendarWeather(enabled())
    val rows = calendarRows(book, snapshot, from, to, columns)
    // Drop the whole result if the user opted out or edited the selected place during the disk read.
    val current = selection()
    if (!enabled()) return CalendarWeather(false)
    if (book.selectedId != current.selectedId || book.point != current.point) return CalendarWeather(true)
    return CalendarWeather(true, rows, snapshot.fetched * 1000L)
}

internal fun calendarCondition(code: Int?): String = when (code) {
    0, 1 -> "clear"
    2 -> "partly"
    3 -> "cloud"
    45, 48 -> "fog"
    95, 96, 97, 99 -> "storm"
    else -> when (precipitationType(code)) {
        PrecipitationType.RAIN -> "rain"
        PrecipitationType.SNOW -> "snow"
        else -> "unknown"
    }
}

internal fun calendarRows(book: LocationBook, forecast: Forecast, from: Long, to: Long,
    columns: List<String>): List<Array<Any?>> {
    if (from >= to) return emptyList()
    val location = book.point.name
    val periods = forecast.hours.associateBy { it.start }
    return forecast.hours.mapNotNull { hour ->
        // Hour.end timestamps the instantaneous sample, as in hourlyBuckets. Only totals look back.
        val start = hour.end * 1000L
        val end = start + 3_600_000L
        val temperature = hour.temperature
        if (start >= to || end <= from || temperature == null || !temperature.isFinite()) return@mapNotNull null
        Array<Any?>(columns.size) { i ->
            when (columns[i]) {
                "id" -> "${book.selectedId}:$start"
                "startMs" -> start
                "endMs" -> end
                "location" -> location
                "tempC" -> temperature
                "condition" -> calendarCondition(hour.weatherCode)
                "zone" -> weatherZone.id
                "rainMm" -> periods[hour.end]?.rain?.takeIf { it.isFinite() && it >= 0.0 }
                else -> throw IllegalArgumentException("Unknown weather column")
            }
        }
    }
}
