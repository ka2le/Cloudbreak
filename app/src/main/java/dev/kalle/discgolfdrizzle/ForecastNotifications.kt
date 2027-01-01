package dev.kalle.discgolfdrizzle

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PersistableBundle
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.util.UUID

/** A rejected occurrence stays recoverable independently of tomorrow's alarm. */
internal fun rejectedForecastDue(due: Long, previous: Long, now: Long,
    delivered: (Long) -> Boolean, enqueue: (Long) -> Boolean): Long {
    val occurrence = if (forecastDeliveryDue(due, now)) due else previous
    if (occurrence == 0L || !forecastDeliveryDue(occurrence, now) || delivered(occurrence)) return 0L
    return if (enqueue(occurrence)) 0L else occurrence
}

internal fun scheduleWithFallback(expedite: Boolean, schedule: (Boolean) -> Int): Int {
    if (expedite && schedule(true) == JobScheduler.RESULT_SUCCESS) return JobScheduler.RESULT_SUCCESS
    return schedule(false)
}

/** Opt-in daily work only. No location access, foreground service, or continuous polling. */
object ForecastNotifications {
    const val CHANNEL = "daily-forecast"
    const val ACTION = "dev.kalle.discgolfdrizzle.DAILY_FORECAST"
    private const val JOB = 7401
    private const val PREVIEW_JOB = 7402
    private const val NOTIFICATION = 7401
    private const val PREVIEW_NOTIFICATION = 7402
    fun preferences(context: Context) = context.getSharedPreferences("daily-forecast-v1", Context.MODE_PRIVATE)
    fun settings(context: Context) = DailyForecastSettings.decode(preferences(context).getString("settings", null))
    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)
    fun createChannel(context: Context) {
        manager(context).createNotificationChannel(NotificationChannel(CHANNEL,
            context.interfaceContext().getString(R.string.daily_forecast), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = context.interfaceContext().getString(R.string.forecast_channel_description)
            setShowBadge(false)
        })
    }
    fun permitted(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
        manager(context).areNotificationsEnabled() && manager(context).getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

    fun exactAlarmsAllowed(context: Context): Boolean = Build.VERSION.SDK_INT < 31 ||
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun location(context: Context): LocationBook {
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val legacy = runCatching { Point(prefs.getString("name", "Uppsala")!!,
            prefs.getString("lat", "59.8586")!!.toDouble(), prefs.getString("lon", "17.6389")!!.toDouble()) }.getOrDefault(Point())
        return LocationBook.decode(prefs.getString("locations-v1", null), legacy)
    }
    fun status(context: Context): String? = preferences(context).getString("status", null)
    fun deliveryDetails(context: Context): String? = preferences(context).getString("last-details", null)
    private fun status(context: Context, value: String) { preferences(context).edit().putString("status", value).apply() }
    private fun alarmIntent(context: Context, due: Long, generation: String) = PendingIntent.getBroadcast(context, JOB,
        Intent(context, ForecastAlarmReceiver::class.java).setAction(ACTION).putExtra("due", due).putExtra("generation", generation),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun save(context: Context, settings: DailyForecastSettings) {
        val prefs = preferences(context)
        val previous = settings(context)
        if (prefs.contains("settings") && settings == previous) return
        val scheduleChanged = settings.enabled != previous.enabled || settings.minuteOfDay != previous.minuteOfDay
        val due = if (scheduleChanged || !prefs.contains("due")) nextForecastTime(epoch(), settings.minuteOfDay)
            else prefs.getLong("due", 0)
        prefs.edit().putString("settings", settings.encode()).putString("generation", UUID.randomUUID().toString())
            .putLong("due", due).remove("rejected-due").remove("status").apply()
        context.getSystemService(JobScheduler::class.java).cancel(JOB)
        context.getSystemService(JobScheduler::class.java).cancel(PREVIEW_JOB)
        if (!settings.enabled) {
            manager(context).cancel(NOTIFICATION)
            manager(context).cancel(PREVIEW_NOTIFICATION)
        }
        sync(context, recoverDue = false)
    }

    /** Keep the pending occurrence through process death/reboot; recover only a recent missed day. */
    fun sync(context: Context, recoverDue: Boolean = true, clockChanged: Boolean = false, alarmDue: Long? = null) {
        createChannel(context)
        val prefs = preferences(context)
        val settings = settings(context)
        val alarm = context.getSystemService(AlarmManager::class.java)
        val generation = prefs.getString("generation", "")!!
        if (clockChanged) {
            context.getSystemService(JobScheduler::class.java).cancel(JOB)
            prefs.edit().remove("rejected-due").putLong("due", nextForecastTime(epoch(), settings.minuteOfDay)).apply()
        }
        if (!settings.enabled || !permitted(context)) {
            alarm.cancel(alarmIntent(context, 0, generation))
            context.getSystemService(JobScheduler::class.java).cancel(JOB)
            if (!permitted(context)) context.getSystemService(JobScheduler::class.java).cancel(PREVIEW_JOB)
            return
        }
        val now = epoch()
        var due = prefs.getLong("due", 0)
        val edit = prefs.edit()
        if (recoverDue && !clockChanged) {
            val rejected = rejectedForecastDue(alarmDue ?: due, prefs.getLong("rejected-due", 0), now,
                { delivered(context, it) }, { enqueue(context, it, preview = false) })
            if (rejected == 0L) edit.remove("rejected-due") else edit.putLong("rejected-due", rejected)
        }
        if (due <= now) due = nextForecastTime(now, settings.minuteOfDay)
        edit.putLong("due", due).apply()
        val operation = alarmIntent(context, due, generation)
        // The user-selected morning reminder needs a wakeup even when the process is gone.
        // Access can be revoked between the check and call; retain an inexact fallback.
        val exact = if (exactAlarmsAllowed(context)) {
            try {
                alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due * 1000, operation)
                true
            } catch (_: SecurityException) { false }
        } else false
        if (!exact) alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due * 1000, operation)
        prefs.edit().putBoolean("alarm-exact", exact).apply()
    }

    fun alarm(context: Context, intent: Intent) {
        val due = intent.getLongExtra("due", 0)
        if (intent.getStringExtra("generation") != preferences(context).getString("generation", "")) return
        sync(context, alarmDue = due)
    }

    fun enqueue(context: Context, due: Long = epoch(), preview: Boolean = true): Boolean {
        createChannel(context)
        if (!permitted(context)) return false
        val extras = PersistableBundle().apply {
            putLong("due", due)
            putBoolean("preview", preview)
            putString("generation", preferences(context).getString("generation", ""))
        }
        val scheduler = context.getSystemService(JobScheduler::class.java)
        val id = if (preview) PREVIEW_JOB else JOB
        // Resume/reboot may rediscover an occurrence whose job is already waiting for network.
        if (scheduler.getPendingJob(id)?.extras?.let { it.getLong("due") == due &&
                it.getString("generation") == extras.getString("generation") } == true) return true
        val result = scheduleDeliveryJob(context, id, extras, scheduler::schedule)
        status(context, context.interfaceContext().getString(if (result == JobScheduler.RESULT_SUCCESS) R.string.forecast_waiting else R.string.forecast_schedule_failed))
        return result == JobScheduler.RESULT_SUCCESS
    }

    /** Ordinary jobs can remain deferred all night in Doze, even after an idle alarm fires.
     * Expedited jobs with a network constraint can fetch and post during Doze; Android owns
     * their wake lock. Keep a persisted ordinary retry if expedited quota is unavailable. */
    fun scheduleDeliveryJob(context: Context, id: Int, extras: PersistableBundle,
        schedule: (JobInfo) -> Int): Int {
        fun build(expedited: Boolean) = JobInfo.Builder(id, ComponentName(context, ForecastNotificationJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(!extras.getBoolean("preview")).setExtras(extras)
            .setBackoffCriteria(15 * 60_000L, JobInfo.BACKOFF_POLICY_LINEAR)
            .apply {
                if (Build.VERSION.SDK_INT >= 31) setExpedited(expedited)
                else {
                    // Older Android honours the alarm's temporary background allowlist.
                    @Suppress("DEPRECATION")
                    setImportantWhileForeground(true)
                }
            }.build()
        return scheduleWithFallback(Build.VERSION.SDK_INT >= 31) { expedited -> schedule(build(expedited)) }
    }

    private fun date(due: Long) = Instant.ofEpochSecond(due).atZone(weatherZone).toLocalDate().toString()
    private fun delivered(context: Context, due: Long) = preferences(context).getString("delivered", null) == date(due)
    fun valid(context: Context, extras: PersistableBundle, now: Long): Boolean {
        val preview = extras.getBoolean("preview")
        val due = extras.getLong("due")
        return permitted(context) && (preview || settings(context).enabled) &&
            extras.getString("generation") == preferences(context).getString("generation", "") &&
            forecastDeliveryDue(due, now) && (preview || !delivered(context, due))
    }

    /** Called on the main thread after rechecking settings and the selected point. */
    fun post(context: Context, extras: PersistableBundle, book: LocationBook, forecast: Forecast, nowcast: Nowcast? = null) {
        val now = epoch()
        if (!valid(context, extras, now) || location(context) != book) return
        val day = Instant.ofEpochSecond(extras.getLong("due")).atZone(weatherZone).toLocalDate()
        val text = dailyForecastText(forecast, settings(context), day, now,
            book.currentFixed.takeIf { book.selectedId == CURRENT_LOCATION }, book.displayName, nowcast)
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val preview = extras.getBoolean("preview")
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_forecast_notification)
            .setContentTitle(text.title.takeIf { it.isNotBlank() })
            .setContentText(text.bodySummary.takeIf { it.isNotBlank() })
            .setStyle(Notification.DecoratedCustomViewStyle())
            .setCustomContentView(NotificationViews.build(context, text, false))
            .setCustomBigContentView(NotificationViews.build(context, text, true))
            .setShowWhen(false)
            .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STATUS).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setTimeoutAfter(((day.plusDays(1).atStartOfDay(weatherZone).toEpochSecond() - now) * 1000).coerceAtLeast(1))
            .build()
        try {
            manager(context).notify(if (preview) PREVIEW_NOTIFICATION else NOTIFICATION, notification)
            preferences(context).edit().putString("last-details", text.details).apply()
            if (!preview) preferences(context).edit().putString("delivered", date(extras.getLong("due"))).apply()
            status(context, context.interfaceContext().getString(R.string.forecast_sent, timeLabel(now)))
        } catch (_: SecurityException) { status(context, context.interfaceContext().getString(R.string.forecast_blocked)) }
    }
}

class ForecastAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ForecastNotifications.ACTION -> ForecastNotifications.alarm(context, intent)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> ForecastNotifications.sync(context)
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> ForecastNotifications.sync(context)
            NotificationManager.ACTION_APP_BLOCK_STATE_CHANGED,
            NotificationManager.ACTION_NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED -> ForecastNotifications.sync(context)
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> ForecastNotifications.sync(context, clockChanged = true)
        }
    }
}

class ForecastNotificationJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val jobs = mutableMapOf<Int, Job>()
    // A manual preview can overlap the daily job; serialize their cache writes/pruning.
    private val forecastLock = Mutex()
    override fun onStartJob(params: JobParameters): Boolean {
        if (!ForecastNotifications.valid(this, params.extras, epoch())) return false
        jobs[params.jobId] = scope.launch {
            var retry = false
            try {
                val book = ForecastNotifications.location(this@ForecastNotificationJob)
                // Separate cache avoids racing foreground AtomicFile writes. Same provider cache floor.
                val (forecast, nowcast) = forecastLock.withLock {
                    withContext(Dispatchers.IO) {
                        val repository = WeatherRepository(application, "notification-weather-v1")
                        val forecast = repository.forecast(book.point).first
                        // A history write failure must not prevent notification delivery.
                        try { (application as WeatherApplication).forecasts.history(book.point, forecast) }
                        catch (e: CancellationException) { throw e }
                        catch (_: java.io.IOException) { /* Keep the last readable snapshot. */ }
                        val met = try { repository.met(book.point).first }
                            catch (e: CancellationException) { throw e }
                            catch (_: Exception) { null } // Optional source must not block forecast delivery.
                        repository.pruneCache()
                        forecast to met
                    }
                }
                ensureActive()
                if (epoch() - forecast.fetched > 24 * 3600) error(uiText("Forecast cache too old", "Den sparade prognosen är för gammal"))
                if (ForecastNotifications.location(this@ForecastNotificationJob) != book) {
                    retry = true // A place changed during the fetch; never relabel an old-point result.
                } else ForecastNotifications.post(this@ForecastNotificationJob, params.extras, book, forecast, nowcast)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { retry = true }
            finally {
                if (currentCoroutineContext().isActive) {
                    jobs.remove(params.jobId)
                    jobFinished(params, retry && ForecastNotifications.valid(this@ForecastNotificationJob, params.extras, epoch()))
                }
            }
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean {
        jobs.remove(params.jobId)?.cancel()
        return ForecastNotifications.valid(this, params.extras, epoch())
    }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}
