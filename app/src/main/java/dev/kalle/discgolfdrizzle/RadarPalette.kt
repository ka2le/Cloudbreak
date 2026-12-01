package dev.kalle.discgolfdrizzle

import kotlin.math.roundToInt

/** Display-only recolouring. Original downloaded PNG bytes, alpha and unknown/grey pixels are retained.
 * Ordering was checked against codes in the timestamp-matched 202610230850 PNG/GeoTIFF pair.
 * These ranks are qualitative echoes, never numerical mm/h or a coverage mask. */
object RadarPalette {
    val stops = listOf(0xFF9BC8AD.toInt(),0xFFACDDF0.toInt(),0xFF529FD7.toInt(),0xFF2868B1.toInt(),0xFF244E91.toInt())
    private val source = listOf(
        0x0032FF,0x0046FF,0x005AFF,0x006EFF,0x0082FF,0x0096FF,0x00AAFF,
        0x008000,0x008A00,0x009400,0x009E00,0x00A300,0x00A800,0x00AD00,0x00B200,
        0x0AD00A,0x0ADA0A,0x0AE40A,0x0AEE0A,0x0AF80A,
        0xFFFF0F,0xFFF60F,0xFFEE0F,0xFFE50F,0xFFDC0F,
        0xFFC800,0xFFB400,0xFFA000,0xFF8C00,0xFF7800,
        0xFF2323,0xFF0F0F,0xFF0000,0xEB0000,0xD70000,0xC30000,0xAF0000,0x9B0000,0x870000,0x730000,
        0xAF00AF,0xB800B8,0xC100C1,0xCA00CA
    )
    fun colour(fraction: Double): Int {
        val position=fraction.coerceIn(0.0,1.0)*(stops.size-1)
        val i=position.toInt().coerceAtMost(stops.lastIndex-1); val f=position-i
        fun channel(shift: Int): Int {
            val a=(stops[i] ushr shift) and 255; val b=(stops[i+1] ushr shift) and 255
            return (a+(b-a)*f).roundToInt()
        }
        return (255 shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }
    private val replacement=source.mapIndexed { i,rgb -> rgb to colour(i.toDouble()/source.lastIndex) }.toMap()
    fun recolour(pixel: Int): Int {
        if(pixel ushr 24!=255) return pixel
        return replacement[pixel and 0xFFFFFF] ?: pixel
    }
    fun recolour(pixels: IntArray) { for(i in pixels.indices) pixels[i]=recolour(pixels[i]) }
}
