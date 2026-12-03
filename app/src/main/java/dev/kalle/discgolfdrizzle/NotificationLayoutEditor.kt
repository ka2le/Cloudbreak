@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package dev.kalle.discgolfdrizzle

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val slotNames = listOf("Title · Left", "Title · Center", "Title · Right", "Text · Left", "Text · Center", "Text · Right")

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
    fun action(target: Int) = if (transferSource == target) "Source" else if (copying) {
        if (layout.item(target) == null) "Copy" else "Occupied"
    } else if (layout.item(target) != null) "Swap" else "Move"
    fun select(target: Int) {
        val source = transferSource
        if (source == null) editing = target
        else if (eligible(target)) { save(layout.transfer(source, target, copying)); transferSource = null }
    }
    BackHandler(transferSource != null) { transferSource = null }
    LaunchedEffect(undoRevision) { transferSource = null }
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = .32f)) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Preview", fontSize = 11.sp, modifier = Modifier.weight(1f).clickable { help = true })
                TextButton(onClick = undo, enabled = canUndo) { Text("Undo") }
                TextButton(onClick = { expandedPreview = !expandedPreview }) { Text(if (expandedPreview) "Expanded" else "Compact") }
            }
            if (preview.title.startsWith("Saved · ")) Text("Saved forecast", fontSize = 11.sp)
            for (row in 0..1) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                for (column in 0..2) {
                    val index = row * 3 + column
                    val value = preview.slotValues.getOrNull(index)
                    val weight = if (row == 1 && column != 1) 1.35f else 1f
                    Box(Modifier.weight(weight).heightIn(min = 48.dp).clickable(enabled = transferSource == null) { editing = index }
                        .semantics { contentDescription = "${slotNames[index]}: ${value?.description ?: "Empty"}" },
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
        Text(if (copying) "Copy to an empty position" else "Move to empty · Swap with occupied", fontSize = 13.sp, modifier = Modifier.weight(1f))
        TextButton(onClick = { transferSource = null }) { Text("Cancel") }
    }
    for (row in 0..1) {
        Text(if (row == 0) "Title row" else "Text row", style = MaterialTheme.typography.titleMedium, modifier = Modifier.clickable { help = true })
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (column in 0..2) {
                val index = row * 3 + column
                Surface(onClick = { select(index) }, enabled = eligible(index), shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).then(if (transferSource == index) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)) else Modifier)
                        .semantics { contentDescription = if (transferSource == null) "Edit ${slotNames[index]}" else "${action(index)} · ${slotNames[index]}" },
                    color = MaterialTheme.colorScheme.outline.copy(alpha = .2f)) {
                    Column(Modifier.padding(10.dp).heightIn(min = 72.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text((if (transferSource != null) action(index) + " · " else "") + listOf("Left", "Center", "Right")[column], fontSize = 11.sp)
                        Text(layout.slots[index]?.label ?: "Empty", fontSize = 13.sp)
                    }
                }
            }
        }
    }
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = .15f)) {
        Column(Modifier.fillMaxWidth().padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Expanded row", fontSize = 14.sp, modifier = Modifier.weight(1f).clickable { help = true })
                TextButton(onClick = { select(6 + layout.expanded.size) }, enabled = layout.expanded.size < 20 || (transferSource?.let { !copying && it >= 6 } == true)) {
                    Text(if (transferSource == null) "+ Add" else if (copying) "Copy · + Expanded row" else "Move · + Expanded row")
                }
            }
            if (layout.expanded.isEmpty()) Text("Empty", fontSize = 12.sp)
            layout.expanded.forEachIndexed { index, obj ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text((if (transferSource != null) action(6 + index) + " · " else "") + obj.label, fontSize = 13.sp,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).clickable(enabled = eligible(6 + index)) { select(6 + index) }
                            .semantics { contentDescription = if (transferSource == null) "Edit expanded item ${index + 1}" else "${action(6 + index)} · Expanded item ${index + 1}" }
                            .padding(vertical = 12.dp))
                    if (transferSource == null) TextButton(enabled = index > 0, onClick = {
                        val items = layout.expanded.toMutableList(); val item = items.removeAt(index); items.add(index - 1, item); save(layout.copy(expanded = items))
                    }, modifier = Modifier.semantics { contentDescription = "Move ${obj.label} earlier" }) { Text("↑") }
                    if (transferSource == null) TextButton(enabled = index < layout.expanded.lastIndex, onClick = {
                        val items = layout.expanded.toMutableList(); val item = items.removeAt(index); items.add(index + 1, item); save(layout.copy(expanded = items))
                    }, modifier = Modifier.semantics { contentDescription = "Move ${obj.label} later" }) { Text("↓") }
                }
            }
        }
    }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { editRules = true }, enabled = transferSource == null) { Text("Emoji-vibe / advice rules") }
        TextButton(onClick = { save(NotificationLayout.defaults(settings.periods)) }, enabled = transferSource == null) { Text("Reset layout") }
    }
    editing?.let { index -> key(index) {
        val original = if (index < 6) layout.slots[index] else layout.expanded.getOrNull(index - 6)
        val seed = original ?: NotificationObject(NotificationObjectType.DAY_PART, settings.periods[index.coerceAtMost(5) % 3])
        NotificationObjectDialog(if (index < 6) slotNames[index] else "Expanded list item", seed, original != null,
            layout, index, { editing = null }, { obj ->
                save(layout.edit(index, obj))
                if (obj == null) editing = null
            }, { copyItem ->
                transferSource = index; copying = copyItem; editing = null
            }, canUndo, undo, undoRevision)
    } }
    if (editRules) CueRulesDialog(settings.cues, { editRules = false }, canUndo, undo) { update(settings.copy(cues = it)) }
    if (help) NotificationHelp("Notification positions", "Each title/text position accepts any data object, independently. Tap a position to choose its data and options. Empty positions keep their place. Expanded row is an ordered list shown only when the notification is expanded. Compact advice uses a short cue; expanded shows the full selected advice. Long lists remain subject to Android's notification height limit.") { help = false }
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
                    OptionSwitch("Temperature", obj.part.temperature, obj.part.weather || !obj.part.temperature) { change(obj.copy(part = obj.part.copy(temperature = it))) }
                    OptionSwitch("Weather icon", obj.part.weather, obj.part.temperature || !obj.part.weather) { change(obj.copy(part = obj.part.copy(weather = it))) }
                    if (obj.part.temperature) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { TemperatureMode.entries.forEach { mode ->
                            FilterChip(obj.part.mode == mode, { change(obj.copy(part = obj.part.copy(mode = mode))) }, label = { Text(mode.label) })
                        } }
                        if (obj.part.mode != TemperatureMode.AT_TIME) {
                            Text("Around the selected time", fontSize = 12.sp)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf(30,60,120,180,240).forEach { radius ->
                                FilterChip(obj.part.radius == radius, { change(obj.copy(part = obj.part.copy(radius = radius))) }, label = { Text("±${radius / 60.0}".replace(".0", "") + "h") })
                            } }
                        }
                    }
                }
                NotificationObjectType.RAIN, NotificationObjectType.WIND -> {
                    OptionSwitch(if (obj.type == NotificationObjectType.RAIN) "Amount, mm" else "Mean speed", obj.primary, obj.secondary || !obj.primary) { change(obj.copy(primary = it)) }
                    OptionSwitch(if (obj.type == NotificationObjectType.RAIN) "Highest hourly chance, %" else "Maximum gust", obj.secondary, obj.primary || !obj.secondary) { change(obj.copy(secondary = it)) }
                }
                NotificationObjectType.EMOJI_VIBE, NotificationObjectType.ADVICE -> {
                    Text(if (obj.type == NotificationObjectType.EMOJI_VIBE) "Maximum icons" else "Maximum advice items", fontSize = 13.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (1..if (obj.type == NotificationObjectType.EMOJI_VIBE) 4 else 3).forEach { limit -> FilterChip(obj.limit.coerceAtMost(if(obj.type == NotificationObjectType.ADVICE) 3 else 4) == limit,
                            { change(obj.copy(limit = limit)) }, label = { Text("$limit") }) }
                    }
                }
                else -> Unit
            }
            if (obj.type in setOf(NotificationObjectType.DAY_PART, NotificationObjectType.RAIN, NotificationObjectType.RANGE, NotificationObjectType.CHANGE, NotificationObjectType.AMOUNT, NotificationObjectType.WIND))
                OptionSwitch("Units", obj.units) { change(obj.copy(units = it)) }
            if (placed) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { transfer(false) }) { Text("Move") }
                TextButton(onClick = { transfer(true) }, enabled = layout.expanded.size < 20 || layout.slots.any { it == null }) { Text("Copy") }
            }
        }
    }, confirmButton = { TextButton(onClick = { if (!placed) save(obj); dismiss() }) { Text(if (placed) "Done" else "Add") } }, dismissButton = {
        Row {
            TextButton(onClick = undo, enabled = canUndo) { Text("Undo") }
            if (placed) TextButton(onClick = { save(null) }) { Text("Clear") }
        }
    })
    if (help) NotificationHelp(obj.type.label, when (obj.type) {
        NotificationObjectType.RANGE -> "Full calendar-day sampled min–max, including overnight/evening. * means partial data."
        NotificationObjectType.CHANGE -> "Time-weighted average between the earliest and latest placed timed objects compared with the same clock span yesterday. If no timed objects are placed, saved callout times are used. ±0°C means no rounded change. Yesterday uses Open-Meteo model data, not station observations."
        NotificationObjectType.DAY_PART -> "Temperature and weather share a chosen time but retain separate meanings. Temperature can be at-time, lowest, average or min–max within a window. Catch rain assigns wet evidence to the nearest placed weather callout; probability alone never creates rain. Missing coverage is marked *."
        NotificationObjectType.RAIN, NotificationObjectType.AMOUNT, NotificationObjectType.CHANCE -> "Precipitation amount covers the full calendar day and includes snow as water equivalent. % is the highest hourly chance, never a combined daily probability. Missing/partial values remain marked."
        NotificationObjectType.EMOJI_VIBE, NotificationObjectType.ADVICE -> "Personal cues use the editable Emoji-vibe / advice rules. Rain cues need precipitation evidence, not probability alone. Temperature/wind cues use the callout span; precipitation/snow use the calendar day. Much warmer/colder means compared with yesterday, not a historical normal. Compact advice shows the highest-priority short cue; expand for the selected full wording. Missing data does not produce reassuring advice."
        NotificationObjectType.WIND -> "Full-day mean wind and maximum gust in m/s. Compact form shows speed/gust. Missing and partial coverage are marked."
        NotificationObjectType.WEATHER -> "Actual local-noon forecast weather code; not a promise for the entire day."
        NotificationObjectType.LOCATION -> "The selected saved place, or the last actual phone fix in Current location mode."
        NotificationObjectType.DATE -> "Forecast date in Stockholm time."
    }) { help = false }
    if (clock) ForecastTimeDialog(obj.part.minute, "Time", { clock = false }) { change(obj.copy(part = obj.part.copy(minute = it))) }
}

@Composable private fun OptionSwitch(label: String, checked: Boolean, enabled: Boolean = true, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, change, enabled = enabled, modifier = Modifier.semantics { contentDescription = label })
    }
}

@Composable private fun CueRulesDialog(original: NotificationCueRules, dismiss: () -> Unit, canUndo: Boolean, undo: () -> Unit, save: (NotificationCueRules) -> Unit) {
    val rules = original
    var help by remember { mutableStateOf(false) }
    fun change(value: NotificationCueRules) { save(value) }
    @Composable fun Adjust(label: String, value: Int, lower: Int, upper: Int, change: (Int) -> Unit) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 13.sp, modifier = Modifier.weight(1f))
            TextButton(enabled = value > lower, onClick = { change(value - 1) }, modifier = Modifier.semantics { contentDescription = "Decrease $label" }) { Text("−") }
            Text("$value", fontSize = 16.sp)
            TextButton(enabled = value < upper, onClick = { change(value + 1) }, modifier = Modifier.semantics { contentDescription = "Increase $label" }) { Text("+") }
        }
    }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Personal cue rules", Modifier.clickable { help = true }) }, text = {
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            Adjust("Gloves below °C", rules.glovesBelow, rules.coatBelow, 30) { change(rules.copy(glovesBelow = it)) }
            Adjust("Outer layer below °C", rules.coatBelow, -20, rules.glovesBelow) { change(rules.copy(coatBelow = it)) }
            Adjust("Wet-day advice, mm ≥", rules.wetMm, 1, 30) { change(rules.copy(wetMm = it)) }
            Adjust("Gust cue, m/s ≥", rules.gustMs, 1, 30) { change(rules.copy(gustMs = it)) }
            Adjust("Yesterday change, °C ≥", rules.changeDegrees, 1, 15) { change(rules.copy(changeDegrees = it)) }
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text("Done") } },
        dismissButton = { TextButton(onClick = undo, enabled = canUndo) { Text("Undo") } })
    if (help) NotificationHelp("Personal cue rules", "Gloves/outer-layer cues use the lowest complete hourly temperature in the callout span. Gusts use that span too. Wet-day advice uses full-day precipitation; the umbrella emoji starts at 1 mm water equivalent. Snow retains its own cue. Warmer/colder advice compares the same hours yesterday. These are personal prompts, not official warnings, feels-like values or clothing guarantees. Missing data never becomes dry/calm/warm advice.") { help = false }
}

@Composable internal fun NotificationHelp(title: String, body: String, dismiss: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text(title) }, text = {
        Text(body, modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()))
    }, confirmButton = { TextButton(onClick = dismiss) { Text("Close") } })
}
