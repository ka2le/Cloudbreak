package dev.kalle.discgolfdrizzle

import java.time.Instant
import java.time.LocalDate
import kotlin.math.*

data class ForecastBucket(
    val start: Long, val end: Long,
    val amount: Double?, val probability: Double?, val amountCoverage: Double, val probabilityComplete: Boolean,
    val temperature: Double?, val temperatureMax: Double?, val temperatureComplete: Boolean,
    val wind: Double?, val gust: Double?, val direction: Double?, val windComplete: Boolean, val gustComplete: Boolean,
    val weatherCode: Int?, val isDay: Boolean?, val weatherType: WeatherType = WeatherType(null, "")
)

internal val ForecastBucket.partial: Boolean
    get() = amountCoverage < 1 || !probabilityComplete || !temperatureComplete || !windComplete || !gustComplete

/** The bar describes the accumulated intervals. A noon symbol or MET point
 * comparison cannot establish the phase of a whole day's Open-Meteo amount. */
internal fun ForecastBucket.amountType(hours: List<Hour>, through: Long): PrecipitationType? {
    val samples = hours.associateBy { it.end }
    return hours.asSequence().filter { it.start >= start && it.end <= minOf(end, through) && (it.amount ?: 0.0) > 0 }
        .map { intervalPrecipitationType(it) ?: precipitationType(samples[it.start]?.weatherCode) }
        .fold(null as PrecipitationType?, ::combinedType)
}

/** Label follows visible snowfall intervals or instantaneous snow symbols, never temperature.
 * An unknown type defaults the wording to Rain; amounts remain nullable.
 */
fun hasForecastSnow(hours: List<Hour>, start: Long, end: Long): Boolean =
    hours.any {
        (it.start < end && it.end > start && (it.snowCm ?: 0.0) > 0.0) ||
            (it.end >= start && it.end < end && it.weatherCode in listOf(71,73,75,77,85,86))
    }

/** One context hour to the left; use UTC interval identity across midnight/DST. */
fun hourlyOpeningOffset(now: Long, first: Long, columnPixels: Int): Int =
    (((now/3600*3600-first)/3600-1).coerceAtLeast(0)*columnPixels).toInt()

data class HourlyDayLabel(val day: LocalDate, val offsetPixels: Int)

/** Pin the leftmost hour's local day; the next midnight pushes its label out. */
fun hourlyDayLabel(buckets: List<ForecastBucket>, scrollPixels: Int, columnPixels: Int): HourlyDayLabel? {
    if (buckets.isEmpty() || columnPixels <= 0) return null
    val scroll = scrollPixels.coerceAtLeast(0)
    val left = (scroll / columnPixels).coerceAtMost(buckets.lastIndex)
    fun dayAt(index: Int) = Instant.ofEpochSecond(buckets[index].start).atZone(weatherZone).toLocalDate()
    val day = dayAt(left)
    val nextDay = (left + 1..buckets.lastIndex).firstOrNull { dayAt(it) != day }
    val offset = nextDay?.let { minOf(0, it * columnPixels - scroll - columnPixels) } ?: 0
    return HourlyDayLabel(day, offset)
}

/** Fractional column position; actual day lengths also keep DST solar markers aligned. */
fun solarChartPosition(time: Long, buckets: List<ForecastBucket>): Double? {
    val index = buckets.indexOfFirst { time >= it.start && time < it.end }
    if(index < 0) return null
    val bucket = buckets[index]
    return index + (time - bucket.start).toDouble() / (bucket.end - bucket.start)
}

fun hourlyBuckets(hours: List<Hour>, first: Long, through: Long, nowcast: Nowcast? = null, now: Long = 0): List<ForecastBucket> {
    val samples=hours.associateBy { it.end }
    return generateSequence(first) { it+3600 }.takeWhile { it<through }.map { start ->
        val sample=samples[start]; val period=samples[start+3600]
        ForecastBucket(start,start+3600,period?.amount,period?.probability,if(period?.amount!=null) 1.0 else 0.0,
            period?.probability!=null,sample?.temperature,null,sample?.temperature!=null,
            sample?.wind,period?.gust,sample?.direction,sample?.wind!=null,period?.gust!=null,sample?.weatherCode,sample?.isDay,
            weatherType(samplePrecipitationType(sample,period), sample?.weatherCode,
                if (now in start until start + 3600) now else start, nowcast, now))
    }.toList()
}

/** Calendar days use Stockholm's actual 23/24/25-hour spans. Percent stays max hourly chance. */
fun dailyBuckets(hours: List<Hour>, firstDay: LocalDate, through: Long, nowcast: Nowcast? = null, now: Long = 0): List<ForecastBucket> =
    generateSequence(firstDay) { it.plusDays(1) }.takeWhile { it.atStartOfDay(weatherZone).toEpochSecond()<through }.map { day ->
        val start=day.atStartOfDay(weatherZone).toEpochSecond()
        val end=day.plusDays(1).atStartOfDay(weatherZone).toEpochSecond()
        val span=(end-start).toDouble()
        val periods=hours.filter { it.start>=start && it.end<=end && it.end<=through }
        val samples=hours.filter { it.end>=start && it.end<end && it.end<through }
        val amounts=periods.mapNotNull { it.amount }
        val chances=periods.mapNotNull { it.probability }
        val temperatures=samples.mapNotNull { it.temperature }
        val winds=samples.mapNotNull { it.wind }
        val gusts=periods.mapNotNull { it.gust }
        val noon=hours.find { it.end==day.atTime(12,0).atZone(weatherZone).toEpochSecond() && it.end<through }
        val vectors=samples.filter { it.wind!=null && it.direction!=null }
        val east=vectors.sumOf { sin(Math.toRadians(it.direction!!))*it.wind!! }
        val north=vectors.sumOf { cos(Math.toRadians(it.direction!!))*it.wind!! }
        val weight=vectors.sumOf { it.wind!! }
        val direction=if(weight>0 && hypot(east,north)/weight>.25) (Math.toDegrees(atan2(east,north))+360)%360 else null
        ForecastBucket(start,end,amounts.takeIf { it.isNotEmpty() }?.sum(),chances.maxOrNull(),amounts.size*3600/span,chances.size*3600L==end-start,
            temperatures.minOrNull(),temperatures.maxOrNull(),temperatures.size*3600L==end-start,
            winds.takeIf { it.isNotEmpty() }?.average(),gusts.maxOrNull(),direction,winds.size*3600L==end-start,gusts.size*3600L==end-start,
            noon?.weatherCode,noon?.isDay,
            weatherType(samplePrecipitationType(noon,hours.find { noon != null && it.start == noon.end }), noon?.weatherCode,
                day.atTime(12,0).atZone(weatherZone).toEpochSecond(), nowcast, now))
    }.toList()
