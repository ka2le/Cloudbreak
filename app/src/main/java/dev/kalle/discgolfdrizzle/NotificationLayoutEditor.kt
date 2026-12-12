@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package dev.kalle.discgolfdrizzle

import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.border
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val slotNames get() = listOf(uiText("Title · Left", "Rubrik · vänster"), uiText("Title · Center", "Rubrik · mitten"), uiText("Title · Right", "Rubrik · höger"), uiText("Text · Left", "Text · vänster"), uiText("Text · Center", "Text · mitten"), uiText("Text · Right", "Text · höger"))

@Composable
fun NotificationLayoutEditor(settings: DailyForecastSettings, preview: DailyForecastText, update: (DailyForecastSettings) -> Unit,
    canUndo: Boolean = false, undo: () -> Unit = {}, undoRevision: Int = 0) {
    val layout = settings.notificationLayout()
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    var expandedPreview by rememberSaveable { mutableStateOf(false) }
    var editRules by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }
    var transferSource by rememberSaveable { mutableStateOf<Int?>(null) }
    var copying by rememberSaveable { mutableStateOf(false) }
    fun save(value: NotificationLayout) { update(settings.copy(layout = value)) }
    fun eligible(target: Int) = transferSource?.let { source -> target != source && (!copying || layout.item(target) == null) } ?: true
    fun action(target: Int) = if (transferSource == target) uiText("Source", "Källa") else if (copying) {
        if (layout.item(target) == null) uiText("Copy", "Kopiera") else uiText("Occupied", "Upptagen")
    } else if (layout.item(target) != null) uiText("Swap", "Byt plats") else uiText("Move", "Flytta")
    fun select(target: Int) {
        val source = transferSource
        if (source == null) editing = target
        else if (eligible(target)) { save(layout.transfer(source, target, copying)); transferSource = null }
    }
    BackHandler(transferSource != null) { transferSource = null }
    LaunchedEffect(undoRevision) { transferSource = null }
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = .32f)) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Text(uiText("Preview", "Förhandsvisning"), style=MaterialTheme.typography.labelMedium,
                    modifier = Modifier.clickable(role=Role.Button, onClickLabel=uiText("Show help","Visa hjälp")) { help = true }
                        .heightIn(min=48.dp).wrapContentHeight())
                Row {
                    if (canUndo) TextButton(onClick = undo) { Text(uiText("Undo", "Ångra")) }
                    TextButton(onClick = { expandedPreview = !expandedPreview }) {
                        Text(if (expandedPreview) uiText("Collapse", "Fäll ihop") else uiText("Expand", "Fäll ut"))
                    }
                }
            }
            if (preview.title.startsWith(uiText("Saved · ", "Sparad · "))) Text(uiText("Saved forecast", "Sparad prognos"), fontSize = 11.sp)
            for (row in 0..1) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                for (column in 0..2) {
                    val index = row * 3 + column
                    val value = preview.slotValues.getOrNull(index)
                    val weight = if (row == 1 && column != 1) 1.35f else 1f
                    Box(Modifier.weight(weight).heightIn(min = 48.dp).clickable(enabled = transferSource == null) { editing = index }
                        .semantics { contentDescription = "${slotNames[index]}: ${value?.description ?: uiText("Empty", "Tom")}" },
                        contentAlignment = when (column) { 0 -> Alignment.TopStart; 1 -> Alignment.TopCenter; else -> Alignment.TopEnd }) {
                        BasicText((if (expandedPreview) value?.text else value?.compact) ?: "＋",
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface,
                                textAlign = when(column) { 0 -> TextAlign.Start; 1 -> TextAlign.Center; else -> TextAlign.End }),
                            maxLines = if (expandedPreview) 8 else 1, autoSize = TextAutoSize.StepBased(7.sp, if (row == 0) 15.sp else 13.sp))
                    }
                }
            }
            if (expandedPreview) preview.expandedValues.forEach { Text("• ${it.text}", fontSize = 13.sp) }
        }
    }
    Spacer(Modifier.height(12.dp))
    if (transferSource != null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(if (copying) uiText("Copy to an empty position", "Kopiera till en tom plats") else uiText("Move to empty · Swap with occupied", "Flytta till tom plats · byt med upptagen"), fontSize = 13.sp, modifier = Modifier.weight(1f))
        TextButton(onClick = { transferSource = null }) { Text(uiText("Cancel", "Avbryt")) }
    }
    for (row in 0..1) {
        Text(if (row == 0) uiText("Title row", "Rubrikrad") else uiText("Text row", "Textrad"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.clickable { help = true })
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (column in 0..2) {
                val index = row * 3 + column
                Surface(onClick = { select(index) }, enabled = eligible(index), shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).fillMaxHeight().then(if (transferSource == index) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)) else Modifier)
                        .semantics { contentDescription = if (transferSource == null) (if (AppLanguage.swedish) "Redigera ${slotNames[index]}" else "Edit ${slotNames[index]}") else "${action(index)} · ${slotNames[index]}" },
                    color = MaterialTheme.colorScheme.outline.copy(alpha = .2f)) {
                    Column(Modifier.padding(horizontal=6.dp,vertical=10.dp).heightIn(min = 72.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text((if (transferSource != null) action(index) + " · " else "") + listOf(uiText("Left", "Vänster"), uiText("Center", "Mitten"), uiText("Right", "Höger"))[column], fontSize = 11.sp)
                        Text(layout.slots[index]?.label ?: uiText("Empty", "Tom"), fontSize = 13.sp)
                    }
                }
            }
        }
    }
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = .15f)) {
        Column(Modifier.fillMaxWidth().padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(uiText("Expanded row", "Utfälld rad"), fontSize = 14.sp, modifier = Modifier.weight(1f).clickable { help = true })
                TextButton(onClick = { select(6 + layout.expanded.size) }, enabled = layout.expanded.size < 20 || (transferSource?.let { !copying && it >= 6 } == true)) {
                    Text(if (transferSource == null) uiText("+ Add", "+ Lägg till") else if (copying) uiText("Copy · + Expanded row", "Kopiera · + utfälld rad") else uiText("Move · + Expanded row", "Flytta · + utfälld rad"))
                }
            }
            if (layout.expanded.isEmpty()) Text(uiText("Empty", "Tom"), fontSize = 12.sp)
            layout.expanded.forEachIndexed { index, obj ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text((if (transferSource != null) action(6 + index) + " · " else "") + obj.label, fontSize = 13.sp,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).clickable(enabled = eligible(6 + index)) { select(6 + index) }
                            .semantics { contentDescription = if (transferSource == null) (if (AppLanguage.swedish) "Redigera objekt ${index + 1} på den utfällda raden" else "Edit expanded item ${index + 1}") else (if (AppLanguage.swedish) "${action(6 + index)} · objekt ${index + 1} på den utfällda raden" else "${action(6 + index)} · Expanded item ${index + 1}") }
                            .padding(vertical = 12.dp))
                    if (transferSource == null) TextButton(enabled = index > 0, onClick = {
                        val items = layout.expanded.toMutableList(); val item = items.removeAt(index); items.add(index - 1, item); save(layout.copy(expanded = items))
                    }, modifier = Modifier.semantics { contentDescription = (if (AppLanguage.swedish) "Flytta upp ${obj.label}" else "Move ${obj.label} earlier") }) { Text("↑") }
                    if (transferSource == null) TextButton(enabled = index < layout.expanded.lastIndex, onClick = {
                        val items = layout.expanded.toMutableList(); val item = items.removeAt(index); items.add(index + 1, item); save(layout.copy(expanded = items))
                    }, modifier = Modifier.semantics { contentDescription = (if (AppLanguage.swedish) "Flytta ned ${obj.label}" else "Move ${obj.label} later") }) { Text("↓") }
                }
            }
        }
    }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { editRules = true }, enabled = transferSource == null) { Text(uiText("Emoji-vibe / advice rules", "Regler för emojier och råd")) }
        TextButton(onClick = { save(NotificationLayout.defaults(settings.periods)) }, enabled = transferSource == null) { Text(uiText("Reset layout", "Återställ layout")) }
    }
    editing?.let { index -> key(index) {
        val original = if (index < 6) layout.slots[index] else layout.expanded.getOrNull(index - 6)
        val seed = original ?: NotificationObject(NotificationObjectType.DAY_PART, settings.periods[index.coerceAtMost(5) % 3])
        NotificationObjectDialog(if (index < 6) slotNames[index] else uiText("Expanded list item", "Objekt i utfälld lista"), seed, original != null,
            layout, index, { editing = null }, { obj ->
                save(layout.edit(index, obj))
                if (obj == null) editing = null
            }, { copyItem ->
                transferSource = index; copying = copyItem; editing = null
            }, canUndo, undo, undoRevision)
    } }
    if (editRules) CueRulesDialog(settings.cues, { editRules = false }, canUndo, undo) { update(settings.copy(cues = it)) }
    if (help) NotificationHelp(uiText("Notification positions", "Platser i aviseringen"), uiText("Each title/text position accepts any data object, independently. Tap a position to choose its data and options. Empty positions keep their place. Expanded row is an ordered list shown only when the notification is expanded. Compact advice uses a short cue; expanded shows the full selected advice. Long lists remain subject to Android's notification height limit.", "Varje plats på rubrik- och textraden kan visa valfritt värde. Tryck på en plats för att välja innehåll och inställningar. Tomma platser behåller sitt läge. Den utfällda raden är en ordnad lista som bara visas när aviseringen är utfälld. I kompakt läge visas ett kort råd. Fäll ut för att se hela rådet. Android begränsar aviseringens höjd vid långa listor.")) { help = false }
}

@Composable private fun NotificationObjectDialog(label: String, original: NotificationObject, placed: Boolean,
    layout: NotificationLayout, index: Int, dismiss: () -> Unit, save: (NotificationObject?) -> Unit,
    transfer: (Boolean) -> Unit, canUndo: Boolean, undo: () -> Unit, undoRevision: Int) {
    val obj = original
    var chooseType by remember { mutableStateOf(false) }
    var clock by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }
    LaunchedEffect(undoRevision) { clock = false; chooseType = false }
    fun change(value: NotificationObject) { save(value) }
    AlertDialog(onDismissRequest = dismiss, title = { Text(label, Modifier.clickable { help = true }) }, text = {
        Column(Modifier.heightIn(max = 450.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box {
                TextButton(onClick = { chooseType = true }) { Text(obj.type.label + "  ▾") }
                DropdownMenu(chooseType, { chooseType = false }) {
                    NotificationObjectType.entries.forEach { type -> DropdownMenuItem(text = { Text(type.label) }, onClick = {
                        change(obj.copy(type = type)); chooseType = false
                    }) }
                }
            }
            when (obj.type) {
                NotificationObjectType.DAY_PART -> {
                    TextButton(onClick = { clock = true }) { Text(obj.part.time, fontSize = 24.sp) }
                    OptionSwitch(uiText("Temperature", "Temperatur"), obj.part.temperature, obj.part.weather || !obj.part.temperature) { change(obj.copy(part = obj.part.copy(temperature = it))) }
                    OptionSwitch(uiText("Weather icon", "Vädersymbol"), obj.part.weather, obj.part.temperature || !obj.part.weather) { change(obj.copy(part = obj.part.copy(weather = it))) }
                    if (obj.part.temperature) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { TemperatureMode.entries.forEach { mode ->
                            FilterChip(obj.part.mode == mode, { change(obj.copy(part = obj.part.copy(mode = mode))) }, label = { Text(mode.label) })
                        } }
                        if (obj.part.mode != TemperatureMode.AT_TIME) {
                            Text(uiText("Around the selected time", "Kring vald tid"), fontSize = 12.sp)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf(30,60,120,180,240).forEach { radius ->
                                FilterChip(obj.part.radius == radius, { change(obj.copy(part = obj.part.copy(radius = radius))) }, label = { Text("±${radius / 60.0}".replace(".0", "") + "h") })
                            } }
                        }
                    }
                }
                NotificationObjectType.RAIN, NotificationObjectType.WIND -> {
                    OptionSwitch(if (obj.type == NotificationObjectType.RAIN) uiText("Amount, mm", "Mängd, mm") else uiText("Mean speed", "Medelvind"), obj.primary, obj.secondary || !obj.primary) { change(obj.copy(primary = it)) }
                    OptionSwitch(if (obj.type == NotificationObjectType.RAIN) uiText("Highest hourly chance, %", "Högsta sannolikhet per timme, %") else uiText("Maximum gust", "Starkaste vindby"), obj.secondary, obj.primary || !obj.secondary) { change(obj.copy(secondary = it)) }
                }
                NotificationObjectType.EMOJI_VIBE, NotificationObjectType.ADVICE -> {
                    Text(if (obj.type == NotificationObjectType.EMOJI_VIBE) uiText("Maximum icons", "Max antal symboler") else uiText("Maximum advice items", "Max antal råd"), fontSize = 13.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (1..if (obj.type == NotificationObjectType.EMOJI_VIBE) 4 else 3).forEach { limit -> FilterChip(obj.limit.coerceAtMost(if(obj.type == NotificationObjectType.ADVICE) 3 else 4) == limit,
                            { change(obj.copy(limit = limit)) }, label = { Text("$limit") }) }
                    }
                }
                else -> Unit
            }
            if (obj.type in setOf(NotificationObjectType.DAY_PART, NotificationObjectType.RAIN, NotificationObjectType.RANGE, NotificationObjectType.CHANGE, NotificationObjectType.AMOUNT, NotificationObjectType.WIND))
                OptionSwitch(uiText("Units", "Enheter"), obj.units) { change(obj.copy(units = it)) }
            if (placed) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { transfer(false) }) { Text(uiText("Move", "Flytta")) }
                TextButton(onClick = { transfer(true) }, enabled = layout.expanded.size < 20 || layout.slots.any { it == null }) { Text(uiText("Copy", "Kopiera")) }
            }
        }
    }, confirmButton = { TextButton(onClick = { if (!placed) save(obj); dismiss() }) { Text(if (placed) uiText("Done", "Klar") else uiText("Add", "Lägg till")) } }, dismissButton = {
        Row {
            TextButton(onClick = undo, enabled = canUndo) { Text(uiText("Undo", "Ångra")) }
            if (placed) TextButton(onClick = { save(null) }) { Text(uiText("Clear", "Rensa")) }
        }
    })
    if (help) NotificationHelp(obj.type.label, when (obj.type) {
        NotificationObjectType.RANGE -> uiText("Full calendar-day sampled min–max, including overnight/evening. * means partial data.", "Lägsta och högsta prognosvärde under hela kalenderdygnet, inklusive natt och kväll. * anger ofullständiga data.")
        NotificationObjectType.CHANGE -> uiText("Time-weighted average between the earliest and latest placed timed objects compared with the same clock span yesterday. If no timed objects are placed, saved callout times are used. ±0°C means no rounded change. Yesterday uses Open-Meteo model data, not station observations.", "Tidsvägt medelvärde mellan den tidigaste och senaste placerade prognostiden jämfört med samma tidsperiod i går. Utan placerade tider används sparade prognostider. ±0 °C innebär ingen skillnad efter avrundning. Gårdagens värden är modelldata från Open-Meteo och kommer inte från mätstationer.")
        NotificationObjectType.DAY_PART -> uiText("Temperature and weather share a chosen time but retain separate meanings. Temperature can be at-time, lowest, average or min–max within a window. Catch rain assigns wet evidence to the nearest placed weather callout; probability alone never creates rain. Missing coverage is marked *.", "Temperatur och väder delar en vald tid men beräknas var för sig. Temperaturen kan visa ett värde vid tidpunkten eller lägsta värde, medelvärde eller min–max för en period. Fånga regn visar nederbörd vid närmaste placerade prognostid. Enbart sannolikheten ger aldrig en regnsymbol. * anger ofullständigt underlag.")
        NotificationObjectType.RAIN, NotificationObjectType.AMOUNT, NotificationObjectType.CHANCE -> uiText("Precipitation amount covers the full calendar day and includes snow as water equivalent. % is the highest hourly chance, never a combined daily probability. Missing/partial values remain marked.", "Nederbördsmängden gäller hela kalenderdygnet och inkluderar snö omräknad till vatten. % är den högsta sannolikheten under en enskild timme. Det är ingen sammanlagd dygnssannolikhet. Saknade och ofullständiga värden markeras.")
        NotificationObjectType.EMOJI_VIBE, NotificationObjectType.ADVICE -> uiText("Personal cues use the editable Emoji-vibe / advice rules. Rain cues need precipitation evidence, not probability alone. Temperature/wind cues use the callout span; precipitation/snow use the calendar day. Much warmer/colder means compared with yesterday, not a historical normal. Compact advice shows the highest-priority short cue; expand for the selected full wording. Missing data does not produce reassuring advice.", "Personliga tips följer dina regler för emojier och råd. Regntips kräver tecken på nederbörd utöver sannolikheten. Temperatur och vind gäller perioden mellan prognostiderna. Nederbörd och snö gäller kalenderdygnet. Mycket varmare eller kallare jämför med i går, inte med ett historiskt normalvärde. I kompakt läge visas det högst prioriterade tipset. Fäll ut för att läsa hela rådet. Saknade data ger inga lugnande besked.")
        NotificationObjectType.WIND -> uiText("Full-day mean wind and maximum gust in m/s. Compact form shows speed/gust. Missing and partial coverage are marked.", "Dygnets medelvind och starkaste vindby i m/s. Kompakt läge visar hastighet/byvind. Saknade och ofullständiga värden markeras.")
        NotificationObjectType.WEATHER -> uiText("Actual local-noon forecast weather code; not a promise for the entire day.", "Prognosens väderkod klockan 12 lokal tid. Den gäller bara den tidpunkten.")
        NotificationObjectType.LOCATION -> uiText("The selected saved place, or the last actual phone fix in Current location mode.", "Den valda sparade platsen eller telefonens senast fastställda position i läget Aktuell plats.")
        NotificationObjectType.DATE -> uiText("Forecast date in Stockholm time.", "Prognosdatum i Stockholmstid.")
    }) { help = false }
    if (clock) ForecastTimeDialog(obj.part.minute, uiText("Time", "Tid"), { clock = false }) { change(obj.copy(part = obj.part.copy(minute = it))) }
}

@Composable private fun OptionSwitch(label: String, checked: Boolean, enabled: Boolean = true, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked,enabled=enabled,role=Role.Switch,onValueChange=change)
        .semantics { contentDescription = label }.heightIn(min=48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f).padding(end=8.dp).clearAndSetSemantics {})
        Switch(checked, onCheckedChange=null, enabled=enabled)
    }
    if (!enabled) Text(uiText("Keep at least one value", "Behåll minst ett värde"),
        style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable private fun CueRulesDialog(original: NotificationCueRules, dismiss: () -> Unit, canUndo: Boolean, undo: () -> Unit, save: (NotificationCueRules) -> Unit) {
    val rules = original
    var help by remember { mutableStateOf(false) }
    fun change(value: NotificationCueRules) { save(value) }
    @Composable fun Adjust(label: String, value: Int, lower: Int, upper: Int, change: (Int) -> Unit) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 13.sp, modifier = Modifier.weight(1f))
            TextButton(enabled = value > lower, onClick = { change(value - 1) }, modifier = Modifier.semantics { contentDescription = (if (AppLanguage.swedish) "Minska $label" else "Decrease $label") }) { Text("−") }
            Text("$value", fontSize = 16.sp)
            TextButton(enabled = value < upper, onClick = { change(value + 1) }, modifier = Modifier.semantics { contentDescription = (if (AppLanguage.swedish) "Öka $label" else "Increase $label") }) { Text("+") }
        }
    }
    AlertDialog(onDismissRequest = dismiss, title = { Text(uiText("Personal cue rules", "Personliga regler"), Modifier.clickable { help = true }) }, text = {
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            Adjust(uiText("Gloves below °C", "Handskar under °C"), rules.glovesBelow, rules.coatBelow, 30) { change(rules.copy(glovesBelow = it)) }
            Adjust(uiText("Outer layer below °C", "Ytterplagg under °C"), rules.coatBelow, -20, rules.glovesBelow) { change(rules.copy(coatBelow = it)) }
            Adjust(uiText("Wet-day advice, mm ≥", "Regnråd, mm ≥"), rules.wetMm, 1, 30) { change(rules.copy(wetMm = it)) }
            Adjust(uiText("Gust cue, m/s ≥", "Vindbyar, m/s ≥"), rules.gustMs, 1, 30) { change(rules.copy(gustMs = it)) }
            Adjust(uiText("Yesterday change, °C ≥", "Skillnad mot i går, °C ≥"), rules.changeDegrees, 1, 15) { change(rules.copy(changeDegrees = it)) }
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text(uiText("Done", "Klar")) } },
        dismissButton = { TextButton(onClick = undo, enabled = canUndo) { Text(uiText("Undo", "Ångra")) } })
    if (help) NotificationHelp(uiText("Personal cue rules", "Personliga regler"), uiText("Gloves/outer-layer cues use the lowest complete hourly temperature in the callout span. Gusts use that span too. Wet-day advice uses full-day precipitation; the umbrella emoji starts at 1 mm water equivalent. Snow retains its own cue. Warmer/colder advice compares the same hours yesterday. These are personal prompts, not official warnings, feels-like values or clothing guarantees. Missing data never becomes dry/calm/warm advice.", "Råd om handskar och ytterplagg utgår från den lägsta timtemperaturen med fullständigt underlag mellan prognostiderna. Vindbyar gäller samma period. Regnråd utgår från dygnets nederbörd och paraplyet visas från 1 mm räknat i vatten. Snö har en egen symbol. Varmare och kallare jämför med samma timmar i går. Tipsen är personliga och ger inga officiella varningar, upplevda temperaturer eller garantier för klädval. Om data saknas får du inga råd om torrt, lugnt eller varmt väder.")) { help = false }
}

@Composable internal fun NotificationHelp(title: String, body: String, dismiss: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text(title) }, text = {
        Text(body, modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()))
    }, confirmButton = { TextButton(onClick = dismiss) { Text(uiText("Close", "Stäng")) } })
}
