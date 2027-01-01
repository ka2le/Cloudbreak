package dev.kalle.discgolfdrizzle

import android.app.Instrumentation
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.Intent
import android.os.PersistableBundle
import android.os.Build
import java.time.Instant

/** Isolated emulator checks; restores notification preferences and never requests live weather. */
object ForecastNotificationChecks {
    fun run(instrumentation: Instrumentation): Int {
        val context = instrumentation.targetContext
        val prefs = ForecastNotifications.preferences(context)
        val original = prefs.all.toMap()
        var passed = 0
        fun verify(value: Boolean, reason: String) { check(value) { reason }; passed++ }
        instrumentation.runOnMainSync {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            val manager = context.getSystemService(NotificationManager::class.java)
            try {
                ForecastNotifications.createChannel(context)
                verify(ForecastNotifications.permitted(context), "Grant POST_NOTIFICATIONS on the isolated emulator before running")
                ForecastNotifications.save(context, DailyForecastSettings(true))
                val now = epoch()
                val next = prefs.getLong("due", 0)
                verify(next > now && next <= now + 25 * 3600, "Next daily occurrence is persisted in the future")
                val saved = ForecastNotifications.settings(context)
                val initialGeneration = prefs.getString("generation", null)
                ForecastNotifications.save(context, saved)
                verify(prefs.getString("generation", null) == initialGeneration, "Reopening unchanged controls does not invalidate delivery")
                val edited = saved.copy(layout = saved.notificationLayout().transfer(0, 6, true))
                prefs.edit().putLong("rejected-due", now).apply()
                ForecastNotifications.save(context, edited)
                verify(!prefs.contains("rejected-due"), "New settings invalidate the rejected job from the old generation")
                verify(ForecastNotifications.settings(context) == edited, "Object edit persists immediately with full configuration")
                verify(prefs.getLong("due", 0) == next, "Layout-only edit retains the scheduled occurrence")
                verify(manager.activeNotifications.isEmpty(), "Editing does not send a notification")
                ForecastNotifications.save(context, saved)
                verify(prefs.getBoolean("alarm-exact", false) == ForecastNotifications.exactAlarmsAllowed(context),
                    "Uses an exact idle wakeup when allowed and an inexact fallback otherwise")
                ForecastAlarmReceiver().onReceive(context, Intent(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED))
                verify(prefs.getLong("due", 0) == next, "Granting alarm access rearms the same occurrence")
                val generation = prefs.getString("generation", "")
                fun extras(due: Long = now, preview: Boolean = false) = PersistableBundle().apply {
                    putLong("due", due); putString("generation", generation); putBoolean("preview", preview)
                }
                verify(ForecastNotifications.valid(context, extras(), now), "Enabled due occurrence is valid")
                verify(!ForecastNotifications.valid(context, extras(now + 1), now), "Future occurrence cannot post early")
                verify(!ForecastNotifications.valid(context, extras(now - 7 * 3600), now), "Old occurrence expires")
                verify(!ForecastNotifications.valid(context, extras().apply { putString("generation", "old") }, now), "Old configuration is discarded")

                ForecastNotifications.enqueue(context, next, preview = false)
                val job = scheduler.getPendingJob(7401)
                verify(job != null && job.isPersisted && job.networkType == JobInfo.NETWORK_TYPE_ANY, "Daily job persists and waits for network")
                verify(job!!.extras.getLong("due") == next, "Job retains the intended forecast day")
                if (Build.VERSION.SDK_INT >= 31) {
                    verify(job.isExpedited, "Delivery job can run and use network during Doze")
                    val attempts = mutableListOf<JobInfo>()
                    val result = ForecastNotifications.scheduleDeliveryJob(context, 7401, extras(next)) {
                        attempts += it
                        if (it.isExpedited) JobScheduler.RESULT_FAILURE else JobScheduler.RESULT_SUCCESS
                    }
                    verify(result == JobScheduler.RESULT_SUCCESS && attempts.size == 2 && attempts[0].isExpedited && !attempts[1].isExpedited,
                        "Exhausted expedited quota falls back to regular scheduling")
                    verify(attempts[1].isPersisted && attempts[1].networkType == JobInfo.NETWORK_TYPE_ANY &&
                        attempts[1].extras.getLong("due") == next && attempts[1].extras.getString("generation") == generation,
                        "Quota fallback preserves network, reboot persistence, generation and intended day")
                    verify(ForecastNotifications.scheduleDeliveryJob(context, 7401, extras(next)) { JobScheduler.RESULT_FAILURE } == JobScheduler.RESULT_FAILURE,
                        "Failure of both scheduling modes is reported")
                }
                ForecastNotifications.enqueue(context, next, preview = true)
                verify(scheduler.getPendingJob(7402)?.isPersisted == false, "Manual preview is independent and not persisted")

                // Synchronous on the main thread: cancel before the service can start any I/O.
                prefs.edit().putLong("rejected-due", now).apply()
                ForecastNotifications.save(context, DailyForecastSettings(false))
                verify(!prefs.contains("rejected-due"), "Disabling cancels recovery of rejected work")
                verify(scheduler.getPendingJob(7401) == null && scheduler.getPendingJob(7402) == null, "Disabling cancels daily and preview jobs")
                verify(!ForecastNotifications.valid(context, extras(), now), "Disabled or replaced configuration cannot post")

                ForecastNotifications.save(context, DailyForecastSettings(true))
                val due = epoch()
                prefs.edit().putLong("due", due).commit()
                ForecastAlarmReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
                verify(scheduler.getPendingJob(7401)?.extras?.getLong("due") == due, "Reboot recovers a recent missed enabled occurrence")
                verify(prefs.getLong("due", 0) > due, "Reboot also restores the next alarm")
                ForecastAlarmReceiver().onReceive(context, Intent(Intent.ACTION_TIME_CHANGED))
                verify(scheduler.getPendingJob(7401) == null && prefs.getLong("due", 0) > due, "Clock change cancels obsolete work and recomputes the future time")
                val alarm = Intent(context, ForecastAlarmReceiver::class.java).setAction(ForecastNotifications.ACTION)
                    .putExtra("due", due).putExtra("generation", prefs.getString("generation", ""))
                ForecastAlarmReceiver().onReceive(context, alarm)
                verify(scheduler.getPendingJob(7401)?.extras?.getLong("due") == due, "Alarm enqueues one intended occurrence")
                verify(prefs.getLong("due", 0) > due, "Alarm arms the following local day before fetching")
                scheduler.cancel(7401)

                val book = ForecastNotifications.location(context)
                val day = Instant.ofEpochSecond(due).atZone(weatherZone).toLocalDate()
                val start = day.atStartOfDay(weatherZone).toEpochSecond()
                val end = day.plusDays(1).atStartOfDay(weatherZone).toEpochSecond()
                val hours = generateSequence(start) { it + 3600 }.takeWhile { it <= end }.map {
                    Hour(it, 0.0, 70.0, 0.0, 0.0, 4.0, 2.0, 6.0, 0.0, 3, true)
                }.toList()
                val delivery = extras(due).apply { putString("generation", prefs.getString("generation", "")) }
                ForecastNotifications.post(context, delivery, book, Forecast(due, hours, "instrumentation-fixture"))
                verify(prefs.getString("delivered", "") == day.toString(), "Delivered day is persisted")
                verify(!ForecastNotifications.valid(context, delivery, due), "Duplicate daily delivery is rejected")
                val notification = manager.activeNotifications.find { it.id == 7401 }?.notification
                verify(notification != null && notification.extras.getString("android.text") == "0.0 mm · 70% · 4–4°C · —" &&
                    ForecastNotifications.deliveryDetails(context)?.contains("highest hourly precipitation chance") == true,
                    "Notification body stays compact while details retain hourly chance semantics")
                verify(notification!!.extras.getString("android.title") == "4°C ☁️ · 4°C ☁️ · 4°C ☁️" &&
                    notification.extras.getString("android.text")?.contains(book.point.name) == false &&
                    notification.contentView != null && notification.bigContentView != null,
                    "Default custom notification has three day parts and no mandatory location/date or extra prose")
                val views = notification.contentView.apply(context, null)
                verify(listOf(R.id.forecast_left, R.id.forecast_center, R.id.forecast_right).all {
                    views.findViewById<android.widget.TextView>(it)?.text?.toString() == "4°C ☁️"
                }, "RemoteViews inflate actual left, center and right cells")
                verify(notification.contentIntent != null && notification.smallIcon != null, "Notification opens the app and has a status icon")

                ForecastNotifications.save(context, DailyForecastSettings(false))
                manager.getNotificationChannel(ForecastNotifications.CHANNEL).let { channel ->
                    // Channel block detection is also checked externally with permission revoke/grant.
                    verify(channel.importance != NotificationManager.IMPORTANCE_NONE, "Daily notification channel exists")
                }
                verify(!ForecastNotifications.valid(context, delivery, due), "Disable invalidates an in-flight delivery")
                ForecastAlarmReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
                verify(scheduler.getPendingJob(7401) == null, "Reboot does not enable disabled notifications")
            } finally {
                scheduler.cancel(7401); scheduler.cancel(7402)
                manager.cancel(7401); manager.cancel(7402)
                val edit = prefs.edit().clear()
                original.forEach { (key, value) -> when (value) {
                    is String -> edit.putString(key, value)
                    is Long -> edit.putLong(key, value)
                    is Int -> edit.putInt(key, value)
                    is Boolean -> edit.putBoolean(key, value)
                    is Float -> edit.putFloat(key, value)
                } }
                edit.commit()
                ForecastNotifications.sync(context)
            }
        }
        return passed
    }
}

