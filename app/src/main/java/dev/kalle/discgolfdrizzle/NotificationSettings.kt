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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.Instant

private fun clockMinutes(minute: Int) = if (minute == 1440) "24:00" else "%02d:%02d".format(minute / 60, minute % 60)

@Composable
fun NotificationSettings(state: ScreenState, book: LocationBook) {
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
    var help by remember { mutableStateOf(false) }
    var deliveryHelp by remember { mutableStateOf(false) }
    var exactAllowed by remember { mutableStateOf(ForecastNotifications.exactAlarmsAllowed(context)) }
    val history = remember { mutableStateListOf<NotificationContent>() }
    var undoRevision by remember { mutableIntStateOf(0) }

    var sendAfterPermission by remember { mutableStateOf(false) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, prefs) {
        fun refresh() {
            settings = ForecastNotifications.settings(context)
            permitted = ForecastNotifications.permitted(context)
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
    fun update(value: DailyForecastSettings) {
        val before = NotificationContent.of(settings)
        if (before != NotificationContent.of(value)) {
            history.add(before)
            if (history.size > 30) history.removeAt(0)
        }
        settings = value; ForecastNotifications.save(context, value)
    }
    fun undo() {
        if (history.isEmpty()) return
        val value = history.removeAt(history.lastIndex).applyTo(ForecastNotifications.settings(context))
        settings = value; ForecastNotifications.save(context, value); undoRevision++
    }
    val notificationDescription = stringResource(R.string.forecast_notification)

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.daily_forecast), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f).clickable { help = true })
        Switch(settings.enabled, { if (it) request(false) else update(settings.copy(enabled = false)) },
            modifier = Modifier.semantics { contentDescription = notificationDescription })
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { showTime = true }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.forecast_time, settings.time), fontSize = 20.sp) }
        Text("  Stockholm", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        TextButton(onClick = { request(true) }) { Text(stringResource(R.string.forecast_send_now)) }
    }
    Text(stringResource(R.string.forecast_selected_place, book.point.name) + if (book.selectedId == CURRENT_LOCATION) " · " + stringResource(R.string.forecast_last_fix) else "",
        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (settings.enabled) {
        Text(stringResource(R.string.forecast_background_delivery), fontSize = 14.sp,
            modifier = Modifier.heightIn(min = 48.dp).wrapContentHeight().clickable { deliveryHelp = true })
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
    val preview = dailyForecastText(state.forecast, settings, day, state.clock, pointName = book.point.name, nowcast = state.nowcast)
    NotificationLayoutEditor(settings, preview, ::update, history.isNotEmpty(), ::undo, undoRevision)
    val visibleParts = settings.calloutParts()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Catch rain between times", fontSize = 14.sp, modifier = Modifier.clickable { help = true })
        }
        Switch(settings.catchRain, { update(settings.copy(catchRain = it)) }, enabled = visibleParts.any { it.weather })
    }
    if (settings.catchRain) TextButton(onClick = { showCoverage = true }) { Text("Coverage ${clockMinutes(settings.rainStart)}–${clockMinutes(settings.rainEnd)}") }
    if ((settings.enabled && !permitted) || permissionDenied) {
        Text(stringResource(R.string.forecast_blocked), fontSize = 12.sp)
        TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }) {
            Text(stringResource(R.string.forecast_android_settings))
        }
    }
    status?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    if (deliveryDetails != null) TextButton(onClick = { showDetails = true }) { Text(stringResource(R.string.forecast_delivery_details)) }
    if (help) NotificationHelp("Daily forecast", stringResource(R.string.forecast_delivery_note) + "\n\nEach of six slots accepts any object; the expanded row holds an optional list. Tap section/dialog titles for explanations. * indicates partial coverage; — means unavailable. Catch rain assigns precipitation or wet symbols to the nearest placed weather callout, including between selected times. Probability alone never creates a rain icon; temperatures keep their chosen time/method.") { help = false }
    if (deliveryHelp) NotificationHelp(stringResource(R.string.forecast_background_delivery),
        stringResource(R.string.forecast_background_help)) { deliveryHelp = false }

    if (showDetails) AlertDialog(onDismissRequest = { showDetails = false }, title = { Text(stringResource(R.string.forecast_delivery_details)) },
        text = { Text(deliveryDetails.orEmpty(), modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = { showDetails = false }) { Text(stringResource(R.string.forecast_close)) } })
    if (showTime) ForecastTimeDialog(settings.minuteOfDay, stringResource(R.string.forecast_clock_title), { showTime = false }) { update(settings.copy(minuteOfDay = it)) }
    if (showCoverage) CoverageDialog(settings.rainStart, settings.rainEnd, { showCoverage = false }) { start, end ->
        update(settings.copy(rainStart = start, rainEnd = end))
    }
}

@Composable internal fun ForecastTimeDialog(minute: Int, label: String, dismiss: () -> Unit, save: (Int) -> Unit) {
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
        confirmButton = { TextButton(onClick = ::close) { Text("Done") } })
}

@Composable private fun CoverageDialog(initialStart: Int, initialEnd: Int, dismiss: () -> Unit, save: (Int, Int) -> Unit) {
    val context = LocalContext.current
    val drafts = remember(context) { context.getSharedPreferences("notification-editor", android.content.Context.MODE_PRIVATE) }
    var start by remember { mutableIntStateOf(drafts.getInt("coverage-start", initialStart)) }
    var end by remember { mutableIntStateOf(drafts.getInt("coverage-end", initialEnd)) }
    fun change(from: Int, until: Int) {
        start = from; end = until
        if (from < until) {
            drafts.edit().remove("coverage-start").remove("coverage-end").apply()
            save(from, until)
        } else drafts.edit().putInt("coverage-start", from).putInt("coverage-end", until).apply()
    }
    var clock by remember { mutableStateOf<String?>(null) }
    var help by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Rain coverage", Modifier.clickable { help = true }) }, text = {
        Column {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(start == 360 && end == 1200, { change(360, 1200) }, label = { Text("06–20") })
                FilterChip(start == 0 && end == 1440, { change(0, 1440) }, label = { Text("All day") })
            }
            TextButton(onClick = { clock = "start" }) { Text("From  ${clockMinutes(start)}") }
            TextButton(onClick = { clock = "end" }) { Text("Until  ${clockMinutes(end)}") }
            if (start >= end) Text("End must be after start · previous coverage still active", color = MaterialTheme.colorScheme.error)
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text("Done") } })
    if (help) NotificationHelp("Rain coverage", "Any precipitation or wet forecast symbol here is represented by the nearest placed weather callout, even between sample times. Temperature keeps its own time/method. Probability alone never creates rain; missing amount coverage is marked *.") { help = false }
    clock?.let { field -> ForecastTimeDialog(if (field == "start") start else end, if (field == "start") "From" else "Until", { clock = null }) {
        if (field == "start") change(it, end) else change(start, if (it == 0) 1440 else it)
    } }
}


