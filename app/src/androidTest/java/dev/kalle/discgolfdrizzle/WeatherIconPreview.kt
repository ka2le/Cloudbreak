package dev.kalle.discgolfdrizzle

import android.app.Instrumentation
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import java.io.File

/** Explicit fixture preview of the same native drawing used by the chart; no app state changes. */
object WeatherIconPreview {
    fun render(instrumentation: Instrumentation) {
        val image=Bitmap.createBitmap(720,420,Bitmap.Config.ARGB_8888)
        val native=android.graphics.Canvas(image)
        native.drawColor(Color.rgb(11,17,21))
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.rgb(205,218,226); textSize=24f }
        native.drawText("TEST FIXTURE · rain / fog / freezing fog",34f,40f,paint)
        for ((index,code) in listOf(61,45,48).withIndex()) {
            for ((row,pixels) in listOf(60,144).withIndex()) {
                val icon=Bitmap.createBitmap(pixels,pixels,Bitmap.Config.ARGB_8888)
                CanvasDrawScope().draw(Density(2f),LayoutDirection.Ltr,Canvas(android.graphics.Canvas(icon)),Size(pixels.toFloat(),pixels.toFloat())) {
                    drawWeatherSymbol(code,true,precipitationType(code))
                }
                native.drawBitmap(icon,48f+index*230,80f+row*100,null)
                icon.recycle()
            }
            paint.textSize=21f
            native.drawText(weatherSymbolDescription(code),40f+index*230,365f,paint)
        }
        File(instrumentation.targetContext.cacheDir,"weather-icons-check.png").outputStream().use {
            image.compress(Bitmap.CompressFormat.PNG,100,it)
        }
        image.recycle()
    }
}
