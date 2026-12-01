package dev.kalle.discgolfdrizzle

import org.junit.Assert.*
import org.junit.Test

class RadarPaletteTest {
    @Test fun clearCoverageGrayscaleAndUnknownColoursRemainUnmodified() {
        val pixels=intArrayOf(0x00000000,0x0F000000,0xFFB5B5B5.toInt(),0x800032FF.toInt(),0xFF123456.toInt())
        val original=pixels.copyOf(); RadarPalette.recolour(pixels)
        assertArrayEquals(original,pixels)
    }
    @Test fun verifiedEchoExtremesFollowGreenToDarkBlueOrdering() {
        // Source colours are the weakest/strongest chromatic codes observed in the paired GeoTIFF fixture.
        assertEquals(RadarPalette.stops.first(),RadarPalette.recolour(0xFF0032FF.toInt()))
        assertEquals(RadarPalette.stops.last(),RadarPalette.recolour(0xFFCA00CA.toInt()))
        assertNotEquals(0xFFFF0000.toInt(),RadarPalette.recolour(0xFFFF0000.toInt()))
        assertEquals(255,RadarPalette.recolour(0xFF00A800.toInt()) ushr 24)
    }
}
