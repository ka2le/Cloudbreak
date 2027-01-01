package dev.kalle.discgolfdrizzle

import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.io.File

/** Runs real notification editors against disposable preferences on an emulator.
 * No permissions requested, notifications sent or provider fixtures passed as live weather. */
object NotificationEditorChecks {
    fun run(test: Instrumentation): Int {
        check(Build.HARDWARE == "ranchu") { "Disposable emulator only" }
        val context = test.targetContext
        val prefs = ForecastNotifications.preferences(context)
        val original = prefs.all.toMap()
        var passed = 0
        fun verify(value: Boolean, reason: String) { check(value) { reason }; passed++ }
        fun nodes(): List<AccessibilityNodeInfo> {
            test.uiAutomation.clearCache()
            fun visit(node: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> =
                if (node == null) emptyList() else listOf(node) + (0 until node.childCount).flatMap { visit(node.getChild(it)) }
            return visit(test.uiAutomation.rootInActiveWindow)
        }
        fun waitFor(reason: String, condition: () -> Boolean) {
            val deadline = SystemClock.uptimeMillis() + 8000
            while (!condition() && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(100)
            check(condition()) { "$reason\n" + nodes().joinToString("\n") { "${it.text} | ${it.contentDescription} | ${it.className}" } }
        }
        fun click(reason: String, match: (AccessibilityNodeInfo) -> Boolean) {
            // Reveal controls on the same production surface, including compact displays.
            repeat(8) {
                if (nodes().any { match(it) && it.isVisibleToUser }) return@repeat
                nodes().firstOrNull { it.isScrollable }?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
                test.waitForIdleSync(); SystemClock.sleep(120)
            }
            repeat(8) {
                if (nodes().any { match(it) && it.isVisibleToUser }) return@repeat
                nodes().firstOrNull { it.isScrollable }?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                test.waitForIdleSync(); SystemClock.sleep(120)
            }
            waitFor("Find $reason") { nodes().any(match) }
            var node: AccessibilityNodeInfo? = nodes().first(match)
            while (node != null && !node.isClickable) node = node.parent
            check(node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) { "Click $reason" }
            test.waitForIdleSync(); SystemClock.sleep(250)
        }
        fun text(value: String) = click(value) { it.text?.toString() == value }
        fun position(value: String) {
            repeat(8) {
                if (nodes().any { it.contentDescription?.toString()?.startsWith("$value:") == true && it.isVisibleToUser }) return@repeat
                nodes().firstOrNull { it.isScrollable }?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
                test.waitForIdleSync(); SystemClock.sleep(100)
            }
            click(value) { it.contentDescription?.toString()?.startsWith("$value:") == true }
        }
        fun settings() = ForecastNotifications.settings(context)
        fun back() { test.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK); test.waitForIdleSync(); SystemClock.sleep(250) }
        fun capture(name: String) {
            test.waitForIdleSync(); SystemClock.sleep(750)
            test.uiAutomation.takeScreenshot()?.let { bitmap ->
                File(context.getExternalFilesDir(null), "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bitmap.recycle()
            }
        }
        var activity: MainActivity? = null
        try {
            test.runOnMainSync { ForecastNotifications.save(context, DailyForecastSettings()) }
            activity = test.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            test.runOnMainSync {
                activity!!.setContent {
                    // Match WeatherApp's production palette while isolating notification
                    // controls from unrelated live provider work.
                    MaterialTheme(colorScheme = darkColorScheme(
                        primary = Color(0xFF5CB7F2), onPrimary = Color(0xFF0E1417),
                        background = Color(0xFF0E1417), surface = Color(0xFF161F24),
                        onSurface = Color(0xFFF1F6FA), onSurfaceVariant = Color(0xFF8EA9BC),
                        outline = Color(0xFF26353F), secondary = Color(0xFF4DA3E3),
                        secondaryContainer = Color(0xFF26353F), onSecondaryContainer = Color(0xFF5CB7F2))) {
                        Surface(Modifier.fillMaxSize()) {
                            val pageScroll = rememberScrollState()
                            Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(pageScroll).padding(16.dp)) {
                                NotificationSettings(ScreenState(), LocationBook.initial(), pageScroll)
                            }
                        }
                    }
                }
            }
            position("Text · Left")
            click("Units switch") { it.contentDescription?.toString() == "Units" }
            waitFor("Units saved while editor remains open") { !settings().notificationLayout().slots[3]!!.units }
            verify(nodes().any { it.text?.toString() == "Done" }, "Immediate edit retains its editor")
            capture("notification-edit-immediate")
            back()
            verify(!settings().notificationLayout().slots[3]!!.units, "Back keeps object changes")
            position("Title · Left")
            waitFor("Undo names the edit in the other position") {
                nodes().any { it.contentDescription?.toString() == "Undo Text · Left" }
            }
            back()
            position("Text · Left"); text("Copy")
            waitFor("Copy destinations on arrangement") { nodes().any { it.text?.toString() == "Copy to an empty position" } }
            capture("notification-edit-copy")
            text("Copy · + Expanded row")
            waitFor("Copy saved") { settings().notificationLayout().expanded.size == 1 }
            verify(settings().notificationLayout().expanded.single() == settings().notificationLayout().slots[3], "Copy retains every option")
            position("Text · Left"); back(); text("Undo")
            waitFor("Copy undone") {settings().notificationLayout().expanded.isEmpty()}
            verify(settings().notificationLayout().slots[3] != null, "Undo copy retains its source")
            position("Text · Left"); text("Copy"); text("Copy · + Expanded row")
            waitFor("Copy restored for independent-edit check") {settings().notificationLayout().expanded.size == 1}
            val beforeSwap = settings().notificationLayout()
            position("Text · Left"); text("Move")
            click("Swap · Title · Center") { it.contentDescription?.toString() == "Swap · Title · Center" }
            waitFor("Swap saved") { settings().notificationLayout().slots[1]?.type == NotificationObjectType.RAIN }
            verify(settings().notificationLayout().slots[3]?.type == NotificationObjectType.DAY_PART, "Swap preserves displaced object")
            position("Title · Center"); back(); text("Undo")
            waitFor("Swap undone") {settings().notificationLayout() == beforeSwap}
            verify(settings().notificationLayout() == beforeSwap, "Undo swap restores both configured objects")
            position("Text · Left"); text("Move")
            click("Swap · Title · Center") { it.contentDescription?.toString() == "Swap · Title · Center" }
            position("Title · Center")
            click("Copied units switch") { it.contentDescription?.toString() == "Units" }
            waitFor("Source edit persisted") { settings().notificationLayout().slots[1]!!.units }
            verify(!settings().notificationLayout().expanded.single().units, "Editing source does not alter its copy")
            back()
            position("Title · Left"); text("08:00")
            // Set actual Material TimeInput fields through accessibility, retaining on Back.
            waitFor("Hour field") { nodes().any { it.isEditable } }
            val hour = nodes().first { it.isEditable }
            check(hour.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, android.os.Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "09")
            }))
            waitFor("Nested time persists") { settings().notificationLayout().slots[0]!!.part.minute == 9 * 60 }
            back()
            if (nodes().any {it.isEditable}) back() // First Back may only hide the IME.
            back()
            verify(settings().notificationLayout().slots[0]!!.part.minute == 9 * 60, "Nested Back keeps edited time")
            fun editHour(index: Int, first: Int, last: Int, done: Boolean) {
                for (value in listOf(first, last)) {
                    waitFor("Hour input") { nodes().any { it.isEditable } }
                    check(nodes().first { it.isEditable }.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, android.os.Bundle().apply {
                        putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value.toString())
                    }))
                    waitFor("Live preview time $value") { settings().notificationLayout().item(index)?.part?.minute == value * 60 }
                }
                if (done) text("Done") else {
                    back()
                    if (nodes().any { it.isEditable }) back()
                }
            }
            val fixed = settings().notificationLayout()
            position("Title · Right"); text("16:00")
            editHour(2, 1, 18, done = false)
            text("Undo")
            verify(settings().notificationLayout() == fixed, "One Undo after Back restores 16:00, not 01:00")
            text("Copy"); text("Copy · + Expanded row")
            val expanded = settings().notificationLayout()
            click("Timed copy") { it.contentDescription?.toString() == "Edit expanded item 2" }
            text("16:00")
            editHour(7, 2, 23, done = true)
            text("Undo")
            verify(settings().notificationLayout() == expanded, "One Undo after Done restores the expanded occurrence only")
            back()
            position("Title · Right"); back(); text("Undo")
            verify(settings().notificationLayout() == fixed, "Next Undo still belongs to the preceding copy")
            position("Text · Right"); text("Clear")
            waitFor("Clear persisted") { settings().notificationLayout().slots[5] == null }
            text("Undo")
            waitFor("Clear undone") { settings().notificationLayout().slots[5]?.type == NotificationObjectType.CHANGE }
            verify(settings().notificationLayout().slots[0]!!.part.minute == 9 * 60, "Undo clear preserves earlier time edit")
            position("Text · Right")
            click("Type selector") { it.text?.toString()?.startsWith("Yesterday Δ  ") == true }
            text("Location")
            waitFor("Type changed") { settings().notificationLayout().slots[5]?.type == NotificationObjectType.LOCATION }
            text("Undo")
            waitFor("Type undone inside editor") { settings().notificationLayout().slots[5]?.type == NotificationObjectType.CHANGE }
            verify(nodes().any { it.text?.toString()?.startsWith("Yesterday Δ  ") == true }, "Undo updates open object editor")
            back()
            val beforeReset = settings().notificationLayout()
            text("Reset layout")
            waitFor("Reset persisted") { settings().notificationLayout() == NotificationLayout.defaults(settings().periods) }
            // Undo is above the arrangement; reveal it by returning to the preview.
            position("Title · Left"); back(); text("Undo")
            waitFor("Reset undone") { settings().notificationLayout() == beforeReset }
            verify(settings().notificationLayout() == beforeReset, "Undo reset restores complete arrangement")
            position("Text · Left"); text("Move")
            capture("notification-edit-targets")
            back()
            verify(settings().notificationLayout() == beforeReset, "Back exits transfer without changing content")
            verify(!settings().enabled, "Editing never opts in to delivery")
            val oldGeneration = prefs.getString("generation", null)
            test.runOnMainSync { ForecastNotifications.save(context, settings().copy(minuteOfDay=333)) }
            val latestDue = prefs.getLong("due",0)
            val latestGeneration = prefs.getString("generation",null)
            position("Title · Left"); back(); text("Undo")
            verify(!settings().enabled && settings().minuteOfDay==333, "Undo preserves current delivery switch and clock")
            verify(prefs.getLong("due",0)==latestDue, "Undo preserves latest pending date")
            verify(prefs.getString("generation",null) != latestGeneration && prefs.getString("generation",null) != oldGeneration,
                "Undo generates fresh scheduling identity")
            verify(context.getSystemService(android.app.job.JobScheduler::class.java).getPendingJob(7402)==null,
                "Undo never enqueues Send now")
            val saved = settings().encode()
            test.runOnMainSync { activity!!.finish() }; activity = null
            verify(DailyForecastSettings.decode(prefs.getString("settings", null)).encode() == saved, "Closing entire activity retains edited configuration")
            return passed
        } finally {
            test.runOnMainSync {
                activity?.finish()
                prefs.edit().clear().apply {
                    original.forEach { (key, value) -> when (value) {
                        is String -> putString(key, value); is Long -> putLong(key, value); is Int -> putInt(key, value)
                        is Boolean -> putBoolean(key, value); is Float -> putFloat(key, value)
                    } }
                }.commit()
                ForecastNotifications.sync(context, recoverDue = false)
            }
        }
    }
}
