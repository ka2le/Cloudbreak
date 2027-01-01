package dev.kalle.discgolfdrizzle

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.util.Locale

/** A process-wide preference, independent of the phone language and content settings. */
internal object AppLanguage {
    private const val KEY = "language"
    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences("interface", Context.MODE_PRIVATE)

    var swedish by mutableStateOf(false)
        private set
    val locale: Locale get() = if (swedish) Locale.forLanguageTag("sv-SE") else Locale.ENGLISH

    fun load(context: Context) {
        restore(preferences(context).getString(KEY, null))
    }

    internal fun restore(code: String?) {
        swedish = code == "sv"
    }

    fun select(context: Context, useSwedish: Boolean) {
        preferences(context).edit().putString(KEY, if (useSwedish) "sv" else "en").apply()
        swedish = useSwedish
    }
}

internal fun uiText(english: String, svenska: String) =
    if (AppLanguage.swedish) svenska else english

@Composable
internal fun LanguageChoice(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val swedish = AppLanguage.swedish
    Box(modifier) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .clickable(role = Role.Button) { open = true },
            verticalAlignment = Alignment.CenterVertically) {
            Text(uiText("App language", "Appspråk"), Modifier.weight(1f).padding(end = 12.dp))
            Text(if (swedish) "Svenska" else "English", Modifier.padding(end=6.dp),
                style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.primary)
            Glyph("down",MaterialTheme.colorScheme.primary)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Column(Modifier.selectableGroup()) {
                listOf(false, true).forEach { sv ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .selectable(selected = swedish == sv, role = Role.RadioButton) {
                            AppLanguage.select(context, sv)
                            open = false
                        }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = swedish == sv, onClick = null)
                        Text(if (sv) "Svenska" else "English", Modifier.padding(start = 12.dp))
                    }
                }
            }
        }
    }
}

// Resolve enum captions on each read so a switch also updates existing objects.
internal fun enumText(english: String): String = if (!AppLanguage.swedish) english else when (english) {
    "At time" -> "Vid tidpunkten"
    "Lowest" -> "Lägst"
    "Average" -> "Medel"
    "Min–max" -> "Min–max"
    "Title row" -> "Rubrikrad"
    "Text row" -> "Textrad"
    "Location permission is off" -> "Platsbehörighet saknas"
    "Allow location" -> "Tillåt platsåtkomst"
    "Location permission blocked" -> "Platsbehörighet blockerad"
    "App permissions" -> "Appbehörigheter"
    "Phone location is turned off" -> "Platsfunktionen är avstängd"
    "Turn on location" -> "Aktivera plats"
    "Couldn’t get a location fix" -> "Kunde inte fastställa positionen"
    "Try again" -> "Försök igen"
    "No location provider is available" -> "Ingen platstjänst är tillgänglig"
    "Weather icon" -> "Vädersymbol"
    "Timed forecast" -> "Prognos vid vald tid"
    "Rain · mm/%" -> "Regn · mm/%"
    "Yesterday Δ" -> "I går Δ"
    "Amount · mm" -> "Mängd · mm"
    "Chance · %" -> "Sannolikhet · %"
    "Wind / gust" -> "Vind / byvind"
    "Location" -> "Plats"
    "Date" -> "Datum"
    "Emoji-vibe" -> "Väderemojier"
    "Short advice" -> "Korta råd"
    "Snow" -> "Snö"
    "Rain" -> "Regn"
    "Mixed rain and snow" -> "Blandat regn och snö"
    else -> english
}

class WeatherApplication : android.app.Application() {
    // Both fetchers and the Calendar provider must use the same history lock.
    internal val forecasts by lazy {
        ForecastHistory(java.io.File(filesDir, "weather-v1"), onSaved = { point ->
            if (CalendarSharing.enabled(this) && ForecastNotifications.location(this).point.key == point.key)
                CalendarSharing.notifyChanged(this)
        })
    }

    override fun onCreate() {
        super.onCreate()
        AppLanguage.load(this)
    }
}

internal fun Context.interfaceContext(): Context = createConfigurationContext(
    android.content.res.Configuration(resources.configuration).apply { setLocale(AppLanguage.locale) }
)

@Composable
internal fun LocalizedInterface(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val current = androidx.compose.ui.platform.LocalConfiguration.current
    val resources = remember(current, AppLanguage.swedish) { context.interfaceContext().resources }
    CompositionLocalProvider(
        androidx.compose.ui.platform.LocalConfiguration provides resources.configuration,
        androidx.compose.ui.platform.LocalResources provides resources,
        content = content
    )
}

internal val DayPart.displayName: String get() = when (name) {
    "Morning" -> uiText(name, "Morgon")
    "Midday" -> uiText(name, "Mitt på dagen")
    "Afternoon" -> uiText(name, "Eftermiddag")
    else -> name
}

internal val LocationBook.displayName: String
    get() = if (selectedId == CURRENT_LOCATION) uiText("Current location", "Aktuell plats") else point.name

internal val SourceInfo.statusLabel: String get() = sourceText(status)

internal fun sourceText(value: String): String = when (value) {
    "Unavailable" -> uiText(value, "Saknas")
    "Waiting" -> uiText(value, "Väntar")
    "Legacy radar PNG coverage semantics are unverified; observation playback remains available." -> uiText(value, "Täckningen i äldre radarbilder i PNG-format är inte verifierad. Observationerna kan fortfarande spelas upp.")
    "Cached" -> uiText(value, "Sparad")
    "Available" -> uiText(value, "Tillgänglig")
    "Contact not configured" -> uiText(value, "Kontaktuppgifter saknas")
    "Old update" -> uiText(value, "Gammal uppdatering")
    "Old observations" -> uiText(value, "Gamla observationer")
    else -> if (value.startsWith("Coverage ")) uiText(value, "Täckning ${value.removePrefix("Coverage ")}") else value
}
