package dev.kalle.discgolfdrizzle

import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class AppLanguageTest {
    @Test fun englishByDefaultAndLiveSwitchWithoutChangingContent() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("sv-SE"))
            AppLanguage.restore(null)
            assertFalse(AppLanguage.swedish)
            AppLanguage.restore("unsupported")
            assertFalse(AppLanguage.swedish)
            val first = DayPart.defaults().first()
            val key = Point().key
            val status = SourceInfo("Available")
            assertEquals("Morning",first.displayName)
            AppLanguage.restore("sv")
            assertEquals("Morgon",first.displayName)
            assertEquals("Morning",first.name)
            assertEquals("Klart",weatherSymbolDescription(0))
            assertEquals("Snö",PrecipitationType.SNOW.label)
            assertEquals("Timme",uiText("Hour", "Timme"))
            assertEquals("Tillgänglig",status.statusLabel)
            assertEquals(key,Point().key)
            AppLanguage.restore("en")
            assertEquals("Clear",weatherSymbolDescription(0))
            assertEquals("Available",status.statusLabel)
        } finally {
            AppLanguage.restore(null)
            Locale.setDefault(original)
        }
    }
}
