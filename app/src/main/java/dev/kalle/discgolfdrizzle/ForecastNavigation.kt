package dev.kalle.discgolfdrizzle

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

internal fun hourInterval(start: Long, end: Long, showWeekday: Boolean): String {
    val interval = "${timeLabel(start)}–${timeLabel(end)}"
    if (!showWeekday) return interval
    val day = Instant.ofEpochSecond(start).atZone(weatherZone).dayOfWeek
    return "${day.getDisplayName(java.time.format.TextStyle.SHORT, AppLanguage.locale)} $interval"
}

/** Match the local hour, retaining the offset on a repeated autumn hour if possible.
 * Spring's missing hour advances to the next valid time. The horizon can end mid-day. */
internal fun hourOnDate(day: ForecastBucket, reference: Long, through: Long): Long {
    val date = Instant.ofEpochSecond(day.start).atZone(weatherZone).toLocalDate()
    val local = Instant.ofEpochSecond(reference).atZone(weatherZone)
    return local.with(date).truncatedTo(ChronoUnit.HOURS).toEpochSecond()
        .coerceIn(day.start, minOf(day.end, through) - 3600)
}

/** Keep the same fractional left column, revealing an inspected column only if
 * it was visible before the resize. The scroll surface clamps the far edge. */
internal fun resizedOffset(left: Float, width: Int, viewport: Int, focus: Int?): Int {
    val offset = (left * width).roundToInt()
    return if (focus == null) offset else revealColumn(offset, width, viewport, focus)
}

internal fun revealColumn(offset: Int, width: Int, viewport: Int, index: Int): Int =
    offset.coerceIn(((index + 1) * width - viewport).coerceIn(0, index * width), index * width)

/** Shift ink within its own column only. A fragment could change a sign, digit or unit. */
internal fun labelCenter(center: Float, columnWidth: Int, inkWidth: Float, left: Int, viewport: Int): Float? {
    val first = maxOf(left.toFloat(), center - columnWidth / 2f) + inkWidth / 2
    val last = minOf((left + viewport).toFloat(), center + columnWidth / 2f) - inkWidth / 2
    return if (first > last) null else center.coerceIn(first, last)
}

internal class ForecastAxis(
    val first: Long, val daily: Boolean, val width: Int, offset: Int,
    selection: Long? = null, var revealAfterResize: Boolean = false
) {
    val scroll = ScrollState(offset)
    var selected by mutableStateOf(selection)

    fun labelX(center: Float, inkWidth: Float) =
        labelCenter(center, width, inkWidth, scroll.value, scroll.viewportSize)

    // Include a neighbor on each side so lines continue through the viewport edges.
    fun drawingIndices(count: Int) = maxOf(0, scroll.value / width - 1)..
        minOf(count - 1, (scroll.value + scroll.viewportSize) / width + 1)

    fun selectedIndex(): Int? = selected?.let { time ->
        if (daily) ChronoUnit.DAYS.between(Instant.ofEpochSecond(first).atZone(weatherZone).toLocalDate(),
            Instant.ofEpochSecond(time).atZone(weatherZone).toLocalDate()).toInt()
        else ((time - first) / 3600).toInt()
    }

    fun visibleSelection(): Long? = selected?.takeIf {
        val x = (selectedIndex() ?: return@takeIf false) * width
        x < scroll.value + scroll.viewportSize && x + width > scroll.value
    }

    fun referenceHour(): Long = visibleSelection() ?: (first + (scroll.value / width + 1) * 3600L)
}

@Composable
internal fun rememberForecastAxis(place: String, first: Long, opening: Long, width: Int, daily: Boolean): ForecastAxis {
    val initial = if (daily) 0 else hourlyOpeningOffset(opening, first, width)
    val saver = listSaver<ForecastAxis, Any>(
        save = { axis -> listOf(place, first, opening, axis.scroll.value.toFloat() / axis.width,
            axis.selected ?: -1L, axis.visibleSelection() != null || axis.revealAfterResize) },
        restore = { saved ->
            if (saved[0] != place || saved[1] != first || saved[2] != opening) null
            else ForecastAxis(first, daily, width, ((saved[3] as Float) * width).roundToInt(),
                (saved[4] as Long).takeUnless { it == -1L }, saved[5] as Boolean)
        }
    )
    return rememberSaveable(place, first, opening, saver = saver) { ForecastAxis(first, daily, width, initial) }
}
