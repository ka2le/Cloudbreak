@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package dev.kalle.discgolfdrizzle

import android.Manifest
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.Instant

private fun clockMinutes(minute: Int) = if (minute == 1440) "24:00" else "%02d:%02d".format(minute / 60, minute % 60)

private data class UndoEntry(val before: NotificationContent, val edit: NotificationEdit)

/** Leave only the part of the removed controls needed to avoid clamping the
 * current scroll offset. Give back that space as the user scrolls toward the top. */
internal fun coverageSpace(removed: Int, oldMax: Int, offset: Int) =
    (removed - (oldMax - offset)).coerceIn(0, removed)

@Composable
fun NotificationSettings(state: ScreenState, book: LocationBook, pageScroll: ScrollState, onBack: (() -> Unit)? = null) {
    val context = LocalContext.current
    val prefs = remember(context) { ForecastNotifications.preferences(context) }
    var settings by remember { mutableStateOf(ForecastNotifications.settings(context)) }
    var permitted by remember { mutableStateOf(ForecastNotifications.permitted(context)) }
    var status by remember { mutableStateOf(ForecastNotifications.status(context)) }
    var deliveryDetails by remember { mutableStateOf(ForecastNotifications.deliveryDetails(context)) }
    var showDetails by remember { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    var showCoverage by remember { mutableStateOf(false) }
    var coverageHelp by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }
    var deliveryHelp by remember { mutableStateOf(false) }
    var exactAllowed by remember { mutableStateOf(ForecastNotifications.exactAlarmsAllowed(context)) }
    val history = remember { mutableStateListOf<UndoEntry>() }
    var beforeClock by remember { mutableStateOf<NotificationContent?>(null) }
    var undoRevision by remember { mutableIntStateOf(0) }

    var sendAfterPermission by remember { mutableStateOf(false) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, prefs) {
        fun refresh() {
            settings = ForecastNotifications.settings(context)
            permitted = ForecastNotifications.permitted(context)
            if (permitted) permissionDenied = false
            status = ForecastNotifications.status(context)
            deliveryDetails = ForecastNotifications.deliveryDetails(context)
            exactAllowed = ForecastNotifications.exactAlarmsAllowed(context)
        }
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refresh() }
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) refresh() }
        prefs.registerOnSharedPreferenceChangeListener(listener); owner.lifecycle.addObserver(observer)
        ForecastNotifications.createChannel(context); refresh()
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener); owner.lifecycle.removeObserver(observer) }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permitted = ForecastNotifications.permitted(context); permissionDenied = !granted
        if (granted && permitted) {
            if (sendAfterPermission) ForecastNotifications.enqueue(context)
            else ForecastNotifications.save(context, settings.copy(enabled = true))
        }
    }
    fun request(sendNow: Boolean) {
        sendAfterPermission = sendNow; permissionDenied = false
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else if (ForecastNotifications.permitted(context)) {
            if (sendNow) ForecastNotifications.enqueue(context) else ForecastNotifications.save(context, settings.copy(enabled = true))
        } else permissionDenied = true
    }
    fun record(before: NotificationContent, after: DailyForecastSettings, edit: NotificationEdit) {
        if (before != NotificationContent.of(after)) {
            history.add(UndoEntry(before, edit))
            if (history.size > 30) history.removeAt(0)
        }
    }
    // Keep every valid keystroke live, but record only the net change on dismissal.
    fun clockVisit(open: Boolean, edit: NotificationEdit) {
        if (open) beforeClock = NotificationContent.of(settings)
        else {
            beforeClock?.let { record(it, settings, edit) }
            beforeClock = null
        }
    }
    fun update(value: DailyForecastSettings, edit: NotificationEdit? = null) {
        if (edit != null && beforeClock == null) record(NotificationContent.of(settings), value, edit)
        settings = value; ForecastNotifications.save(context, value)
    }
    fun undo() {
        if (history.isEmpty()) return
        val value = history.removeAt(history.lastIndex).before.applyTo(ForecastNotifications.settings(context))
        settings = value; ForecastNotifications.save(context, value); undoRevision++
    }
    val notificationDescription = stringResource(R.string.forecast_notification)

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (onBack!=null) SettingsBack(onBack)
        Text(stringResource(R.string.daily_forecast), style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f).clickable(role=Role.Button, onClickLabel=uiText("Show help","Visa hjälp")) { help = true }
                .heightIn(min=48.dp).wrapContentHeight())
        Switch(settings.enabled, { if (it) request(false) else update(settings.copy(enabled = false)) },
            modifier = Modifier.semantics { contentDescription = notificationDescription })
    }
    val blocked = (settings.enabled && !permitted) || permissionDenied
    if (blocked) {
        Text(uiText("Notifications blocked", "Aviseringar blockerade"),
            color=MaterialTheme.colorScheme.error, style=MaterialTheme.typography.bodyMedium)
        TextButton(onClick = {
            val manager = context.getSystemService(android.app.NotificationManager::class.java)
            val channelBlocked = manager.areNotificationsEnabled() &&
                manager.getNotificationChannel(ForecastNotifications.CHANNEL)?.importance == android.app.NotificationManager.IMPORTANCE_NONE
            val intent = if (channelBlocked) Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_CHANNEL_ID, ForecastNotifications.CHANNEL)
            else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            context.startActivity(intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }, contentPadding = PaddingValues(0.dp)) {
            Text(stringResource(R.string.forecast_android_settings))
        }
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(stringResource(R.string.forecast_selected_place, book.displayName) + if (book.selectedId == CURRENT_LOCATION) " · " + stringResource(R.string.forecast_last_fix) else "",
            modifier=Modifier.weight(1f).padding(end=8.dp),
            style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = { request(true) },contentPadding=PaddingValues(0.dp)) { Text(stringResource(R.string.forecast_send_now)) }
    }
    val clockTitle = stringResource(R.string.forecast_clock_title)
    Row(Modifier.fillMaxWidth().clickable(role=Role.Button, onClickLabel=clockTitle) { showTime = true }
        .heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(settings.time, fontSize=20.sp, color=MaterialTheme.colorScheme.primary)
        Text(uiText("Stockholm time", "Stockholmstid"), Modifier.padding(start=10.dp),
            style=MaterialTheme.typography.bodySmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
    status?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    if (deliveryDetails != null) TextButton(onClick = { showDetails = true }) { Text(stringResource(R.string.forecast_delivery_details)) }
    if (settings.enabled && !blocked) {
        Text(stringResource(R.string.forecast_background_delivery), fontSize = 14.sp,
            modifier = Modifier.clickable(role=Role.Button, onClickLabel=uiText("Show help","Visa hjälp")) { deliveryHelp = true }
                .heightIn(min = 48.dp).wrapContentHeight())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (Build.VERSION.SDK_INT >= 31) TextButton(onClick = {
                runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:${context.packageName}"))) }
                    .onFailure { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }
            }) { Text(stringResource(if (exactAllowed) R.string.forecast_alarm_allowed else R.string.forecast_alarm_allow)) }
            TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"))) }) { Text(stringResource(R.string.forecast_battery_settings)) }
        }
    }
    Spacer(Modifier.height(16.dp))
    val day = Instant.ofEpochSecond(state.clock).atZone(weatherZone).toLocalDate()
    val preview = dailyForecastText(state.forecast, settings, day, state.clock, pointName = book.displayName, nowcast = state.nowcast)
    var editorHeight by remember { mutableIntStateOf(0) }
    Column(Modifier.onSizeChanged { editorHeight = it.height }) {
        NotificationLayoutEditor(settings, preview, ::update, history.lastOrNull()?.edit, ::undo, undoRevision, ::clockVisit)
    }
    val hasWeather = settings.notificationLayout().objects.any { it.type == NotificationObjectType.DAY_PART && it.part.weather }
    if (hasWeather) {
        var coverageHeight by remember { mutableIntStateOf(0) }
        var anchor by remember { mutableStateOf<Int?>(null) }
        var space by remember { mutableIntStateOf(0) }
        // The first Undo button can wrap the preview toolbar above the switch.
        // Keep the switch's distance from the viewport top through that remeasure.
        anchor?.let { top ->
            LaunchedEffect(top) {
                withFrameNanos { }
                val target = editorHeight - top
                if (!pageScroll.isScrollInProgress && target != pageScroll.value) pageScroll.scrollTo(target)
                anchor = null
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
            val label = uiText("Catch rain between times", "Fånga regn mellan tiderna")
            Text(label, fontSize=14.sp, modifier=Modifier.weight(1f)
                .clickable(role=Role.Button,onClickLabel=uiText("Show help","Visa hjälp")) { coverageHelp = true }
                .heightIn(min=48.dp).wrapContentHeight())
            Switch(settings.catchRain, {
                anchor = editorHeight - pageScroll.value
                space = if (it) 0 else coverageSpace(coverageHeight, pageScroll.maxValue, pageScroll.value)
                update(settings.copy(catchRain = it), NotificationEdit.Action.CATCH)
            },
                modifier=Modifier.semantics { contentDescription=label })
        }
        if (settings.catchRain) {
            Column(Modifier.onSizeChanged { coverageHeight = it.height }) {
                val expansion = if (showCoverage) uiText("Expanded", "Utfälld") else uiText("Collapsed", "Hopfälld")
                TextButton(onClick = { showCoverage = !showCoverage },modifier=Modifier.semantics { stateDescription = expansion }) {
                    Text(uiText("Coverage", "Täckning") + " ${clockMinutes(settings.rainStart)}–${clockMinutes(settings.rainEnd)}")
                    Glyph(if (showCoverage) "up" else "down", MaterialTheme.colorScheme.primary)
                }
                if (showCoverage) CoverageOptions(settings.rainStart, settings.rainEnd,
                    { clockVisit(it, NotificationEdit.Action.COVERAGE) }) { start, end ->
                    update(settings.copy(rainStart = start, rainEnd = end), NotificationEdit.Action.COVERAGE)
                }
            }
        } else if (space > 0) {
            if (anchor == null) LaunchedEffect(pageScroll) {
                val naturalEnd = pageScroll.value - space
                snapshotFlow { pageScroll.value }.collect { offset ->
                    space = (offset - naturalEnd).coerceIn(0, space)
                }
            }
            Spacer(Modifier.height(with(LocalDensity.current) { space.toDp() }))
        }
    }
    if (help) NotificationHelp(uiText("Daily forecast", "Daglig prognos"), stringResource(R.string.forecast_delivery_note) + uiText("\n\nEach of six slots accepts any object; the expanded row holds an optional list. Tap section/dialog titles for explanations. * indicates partial coverage; — means unavailable. Catch rain assigns precipitation or wet symbols to the nearest placed weather callout, including between selected times. Probability alone never creates a rain icon; temperatures keep their chosen time/method.", "\n\nVar och en av de sex platserna kan visa valfritt innehåll. Den utfällda raden kan visa en lista. Tryck på en grupp- eller dialogrubrik för en förklaring. * betyder ofullständigt underlag och — att uppgift saknas. Fånga regn visar nederbörd eller nederbördssymboler vid närmaste placerade prognostid, även mellan de valda tiderna. Enbart sannolikhet ger aldrig en regnsymbol. Temperaturen behåller vald tid och metod.")) { help = false }
    if (deliveryHelp) NotificationHelp(stringResource(R.string.forecast_background_delivery),
        stringResource(R.string.forecast_background_help)) { deliveryHelp = false }
    if (coverageHelp) RainCoverageHelp { coverageHelp = false }

    if (showDetails) AlertDialog(onDismissRequest = { showDetails = false }, title = { Text(stringResource(R.string.forecast_delivery_details)) },
        text = { Text(deliveryDetails.orEmpty(), modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = { showDetails = false }) { Text(stringResource(R.string.forecast_close)) } })
    if (showTime) ForecastTimeDialog(settings.minuteOfDay, stringResource(R.string.forecast_clock_title), { showTime = false }) { update(settings.copy(minuteOfDay = it)) }
}

@Composable internal fun ForecastTimeDialog(minute: Int, label: String, dismiss: () -> Unit,
    clockVisit: (Boolean) -> Unit = {}, save: (Int) -> Unit) {
    DisposableEffect(Unit) {
        clockVisit(true)
        onDispose { clockVisit(false) }
    }
    val time = rememberTimePickerState(initialHour = (minute % 1440) / 60, initialMinute = minute % 60, is24Hour = true)
    val latestSave by rememberUpdatedState(save)
    val initial = remember { (minute % 1440) }
    LaunchedEffect(time) {
        var previous = initial
        snapshotFlow { time.hour * 60 + time.minute }.distinctUntilChanged().collect { value ->
            if (value != previous) { previous = value; latestSave(value) }
        }
    }
    fun close() {
        val value = time.hour * 60 + time.minute
        if (value != minute % 1440) save(value)
        dismiss()
    }
    AlertDialog(onDismissRequest = ::close, title = { Text(label) }, text = { TimeInput(time) },
        confirmButton = { TextButton(onClick = ::close) { Text(uiText("Done", "Klar")) } })
}

@Composable private fun CoverageOptions(initialStart: Int, initialEnd: Int, clockVisit: (Boolean) -> Unit, save: (Int, Int) -> Unit) {
    val context = LocalContext.current
    val drafts = remember(context) { context.getSharedPreferences("notification-editor", android.content.Context.MODE_PRIVATE) }
    var start by remember(initialStart,initialEnd) { mutableIntStateOf(drafts.getInt("coverage-start", initialStart)) }
    var end by remember(initialStart,initialEnd) { mutableIntStateOf(drafts.getInt("coverage-end", initialEnd)) }
    fun change(from: Int, until: Int) {
        start = from; end = until
        if (from < until) {
            drafts.edit().remove("coverage-start").remove("coverage-end").apply()
            save(from, until)
        } else drafts.edit().putInt("coverage-start", from).putInt("coverage-end", until).apply()
    }
    var clock by remember { mutableStateOf<String?>(null) }
    val options = remember { BringIntoViewRequester() }
    LaunchedEffect(options) { options.bringIntoView() }
    Column(Modifier.padding(start=12.dp).bringIntoViewRequester(options)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(start == 360 && end == 1200, { change(360, 1200) }, label = { Text("06–20") })
            FilterChip(start == 0 && end == 1440, { change(0, 1440) }, label = { Text(uiText("All day", "Hela dygnet")) })
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(onClick = { clock = "start" }) { Text((if (AppLanguage.swedish) "Från  ${clockMinutes(start)}" else "From  ${clockMinutes(start)}")) }
            TextButton(onClick = { clock = "end" }) { Text((if (AppLanguage.swedish) "Till  ${clockMinutes(end)}" else "Until  ${clockMinutes(end)}")) }
        }
        if (start >= end) Text(uiText("End must be after start · previous coverage still active", "Sluttiden måste vara efter starttiden · tidigare period gäller"), color = MaterialTheme.colorScheme.error)
    }
    clock?.let { field -> ForecastTimeDialog(if (field == "start") start else end, if (field == "start") uiText("From", "Från") else uiText("Until", "Till"), { clock = null }, clockVisit) {
        if (field == "start") change(it, end) else change(start, if (it == 0) 1440 else it)
    } }
}

@Composable private fun RainCoverageHelp(dismiss: () -> Unit) {
    NotificationHelp(uiText("Rain coverage", "Period för regn"), uiText("Any precipitation or wet forecast symbol here is represented by the nearest placed weather callout, even between sample times. Temperature keeps its own time/method. Probability alone never creates rain; missing amount coverage is marked *.", "Nederbörd och nederbördssymboler under perioden visas vid närmaste placerade prognostid, även mellan de valda tidpunkterna. Temperaturen behåller vald tid och metod. Enbart sannolikheten ger aldrig en regnsymbol. * anger ofullständiga mängddata."), dismiss)
}


