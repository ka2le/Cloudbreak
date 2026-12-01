package dev.kalle.discgolfdrizzle

import android.app.Instrumentation
import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import java.time.LocalDate

object NotificationLayoutChecks {
    fun run(instrumentation: Instrumentation): Int {
        var passed = 0
        var failure: Throwable? = null
        instrumentation.runOnMainSync {
            try {
                val base = instrumentation.targetContext
                fun verify(text: DailyForecastText, widthDp: Int, scale: Float, expanded: Boolean): View {
                    val context = base.createConfigurationContext(Configuration(base.resources.configuration).apply { fontScale = scale })
                    val view = NotificationViews.build(context, text, expanded).apply(context, null)
                    val width = (widthDp * context.resources.displayMetrics.density).toInt()
                    view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
                    view.layout(0,0,width,view.measuredHeight)
                    for (container in listOf(R.id.forecast_title_row, R.id.forecast_text_row)) {
                        val parent = view.findViewById<ViewGroup>(container)
                        if (parent.visibility != View.VISIBLE) continue
                        val row = parent.getChildAt(0) as ViewGroup
                        val labels = listOf(R.id.forecast_left, R.id.forecast_center, R.id.forecast_right).map { row.findViewById<TextView>(it) }
                        for (label in labels) if (label.text.isNotEmpty()) {
                            val layout = label.layout
                            check(layout != null && layout.getLineEnd(layout.lineCount-1) == label.text.length &&
                                (0 until layout.lineCount).all { layout.getEllipsisCount(it) == 0 && layout.getLineMax(it) <= label.width + 1 }) {
                                "Clipping width=$widthDp font=$scale expanded=$expanded text=${label.text}"
                            }
                        }
                        check(labels[0].right <= labels[1].left && labels[1].right <= labels[2].left && labels[2].right <= width)
                        check(kotlin.math.abs((labels[1].left + labels[1].right)/2f - width/2f) <= 1)
                    }
                    val extra = view.findViewById<ViewGroup>(R.id.forecast_expanded_row)
                    check(extra.visibility == if (expanded && text.expandedValues.isNotEmpty()) View.VISIBLE else View.GONE)
                    check(extra.childCount == if (expanded) text.expandedValues.size else 0)
                    passed++
                    return view
                }
                val sample = listOf("9°C 🌧️❄️", "10°C 🌧️❄️", "9°C 🌧️❄️", "12.3 mm · 100%", "-5–12°C", "−12°C").map { NotificationValue(it) }
                val text = DailyForecastText("fixture", "fixture", "fixture", slotValues = sample,
                    expandedValues = listOf(NotificationValue("Much colder than yesterday · add a layer"), NotificationValue("❄️☔🧥🌬️")))
                for (scale in listOf(1f,1.3f,1.5f)) for (width in listOf(200,240,300)) for (expanded in listOf(false,true)) verify(text,width,scale,expanded)
                // Rain in title centre; timed forecast in text left. Native positions are interchangeable.
                val swapped = sample.toMutableList().apply { this[1] = sample[3]; this[3] = sample[1] }
                val moved = text.copy(slotValues = swapped)
                verify(moved,240,1.5f,false); verify(moved,240,1.5f,true)
                val compact = verify(text,300,1f,false)
                val bitmap = android.graphics.Bitmap.createBitmap(compact.width,compact.height,android.graphics.Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(bitmap)
                val colour = compact.findViewById<TextView>(R.id.forecast_left).currentTextColor
                val lightText = android.graphics.Color.red(colour) + android.graphics.Color.green(colour) + android.graphics.Color.blue(colour) > 384
                canvas.drawColor(if(lightText) android.graphics.Color.rgb(22,38,45) else android.graphics.Color.rgb(237,241,245))
                compact.draw(canvas)
                java.io.File(base.cacheDir,"notification-slots-check.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
                bitmap.recycle()
                val empty = text.copy(slotValues = List(6) { null }, expandedValues = emptyList())
                verify(empty,240,1f,false)
            } catch (e: Throwable) { failure = e }
        }
        failure?.let { throw it }
        return passed
    }
}
