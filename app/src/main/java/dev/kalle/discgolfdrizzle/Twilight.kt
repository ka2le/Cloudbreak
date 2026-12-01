package dev.kalle.discgolfdrizzle

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.*

/** Geometric solar elevation, NOAA/Meeus equations. No refraction at civil dusk.
 * https://gml.noaa.gov/grad/solcalc/calcdetails.html
 * https://gml.noaa.gov/grad/solcalc/solareqns.PDF
 */
internal fun solarElevation(time: Long, point: Point): Double {
    val t = (time / 86400.0 + 2440587.5 - 2451545.0) / 36525.0
    fun rad(degrees: Double) = Math.toRadians(degrees)
    val longitude = (280.46646 + t * (36000.76983 + t * .0003032)) % 360
    val anomaly = 357.52911 + t * (35999.05029 - .0001537 * t)
    val eccentricity = .016708634 - t * (.000042037 + .0000001267 * t)
    val center = sin(rad(anomaly)) * (1.914602 - t * (.004817 + .000014 * t)) +
        sin(rad(2 * anomaly)) * (.019993 - .000101 * t) + sin(rad(3 * anomaly)) * .000289
    val omega = 125.04 - 1934.136 * t
    val apparent = longitude + center - .00569 - .00478 * sin(rad(omega))
    val obliquity = 23 + (26 + (21.448 - t * (46.815 + t * (.00059 - t * .001813))) / 60) / 60 +
        .00256 * cos(rad(omega))
    val declination = asin(sin(rad(obliquity)) * sin(rad(apparent)))
    val y = tan(rad(obliquity) / 2).pow(2)
    val equationMinutes = 4 * Math.toDegrees(y * sin(2 * rad(longitude)) -
        2 * eccentricity * sin(rad(anomaly)) + 4 * eccentricity * y * sin(rad(anomaly)) * cos(2 * rad(longitude)) -
        .5 * y * y * sin(4 * rad(longitude)) - 1.25 * eccentricity * eccentricity * sin(2 * rad(anomaly)))
    val utc = Instant.ofEpochSecond(time).atZone(ZoneOffset.UTC).toLocalTime().toSecondOfDay() / 60.0
    val solarMinutes = ((utc + equationMinutes + 4 * point.lon) % 1440 + 1440) % 1440
    val hourAngle = rad(solarMinutes / 4 - 180)
    val latitude = rad(point.lat)
    return Math.toDegrees(asin((sin(latitude) * sin(declination) +
        cos(latitude) * cos(declination) * cos(hourAngle)).coerceIn(-1.0, 1.0)))
}

/** Evening descending crossing of -6°, in the actual local calendar day.
 * No crossing (e.g. Sundsvall midsummer) means no marker, never a midnight fallback.
 * This is a daylight guide, not a promise of visibility through cloud/trees.
 */
fun civilDusk(day: LocalDate, point: Point): Long? {
    val start = day.atStartOfDay(weatherZone).toEpochSecond()
    val end = day.plusDays(1).atStartOfDay(weatherZone).toEpochSecond()
    var previous = start
    var previousElevation = solarElevation(previous, point)
    while (previous < end) {
        val next = min(previous + 600, end)
        val elevation = solarElevation(next, point)
        if (previousElevation > -6 && elevation <= -6) {
            var low = previous
            var high = next
            while (high - low > 1) {
                val middle = (low + high) / 2
                if (solarElevation(middle, point) > -6) low = middle else high = middle
            }
            return high.takeIf { it < end }
        }
        previous = next
        previousElevation = elevation
    }
    return null
}

/** Called on the repository dispatcher for network and old cached forecasts alike. */
fun Forecast.withCivilDusk(point: Point): Forecast {
    val days = hours.map { Instant.ofEpochSecond(it.end).atZone(weatherZone).toLocalDate() }.distinct()
    val dusk = days.mapNotNull { day -> civilDusk(day, point)?.let { SolarEvent(it, false, dusk = true) } }
    return copy(solarEvents = (solarEvents.filterNot { it.dusk } + dusk).sortedBy { it.time })
}
