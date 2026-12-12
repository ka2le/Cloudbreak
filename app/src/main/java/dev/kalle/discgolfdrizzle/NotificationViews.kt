package dev.kalle.discgolfdrizzle

import android.content.Context
import android.view.View
import android.widget.RemoteViews

/** Six independent positions, plus a list present only in the expanded RemoteViews. */
object NotificationViews {
    fun build(context: Context, text: DailyForecastText, expanded: Boolean): RemoteViews {
        val root = RemoteViews(context.packageName, R.layout.forecast_notification)
        val values = text.slotValues.takeIf { it.size == 6 } ?: run {
            val cells = text.titlePieces.firstOrNull { it.cells.size == 3 }?.cells
            (0..2).map { i -> (cells?.getOrNull(i) ?: if (i == 0) text.title else "").takeIf { it.isNotBlank() }?.let { NotificationValue(it) } } +
                listOf(NotificationValue(text.body), NotificationValue(text.temperatureRange), NotificationValue(text.temperatureChange))
        }
        fun row(container: Int, cells: List<NotificationValue?>, title: Boolean) {
            root.removeAllViews(container)
            root.setViewVisibility(container, if (cells.all { it == null || it.text.isBlank() }) View.GONE else View.VISIBLE)
            val resource = if (expanded) R.layout.notification_slots_expanded else if (title) R.layout.notification_slots_title else R.layout.notification_slots_text
            root.addView(container, RemoteViews(context.packageName, resource).apply {
                listOf(R.id.forecast_left, R.id.forecast_center, R.id.forecast_right).forEachIndexed { i, id ->
                    val value = cells[i]
                    val label = if (expanded) value?.text.orEmpty() else value?.compact.orEmpty()
                    setTextViewText(id, if (title && i == 0 && text.title.startsWith(uiText("Saved · ", "Sparad · "))) (if (AppLanguage.swedish) "Sparad · $label" else "Saved · $label") else label)
                    setContentDescription(id, value?.description.orEmpty())
                }
            })
        }
        row(R.id.forecast_title_row, values.take(3), true)
        row(R.id.forecast_text_row, values.drop(3), false)
        root.removeAllViews(R.id.forecast_expanded_row)
        root.setViewVisibility(R.id.forecast_expanded_row, if (expanded && text.expandedValues.isNotEmpty()) View.VISIBLE else View.GONE)
        if (expanded) text.expandedValues.forEach { value ->
            root.addView(R.id.forecast_expanded_row, RemoteViews(context.packageName, R.layout.notification_extra_line).apply {
                setTextViewText(R.id.forecast_line, "• ${value.text}")
                setContentDescription(R.id.forecast_line, value.description)
            })
        }
        return root
    }
}
