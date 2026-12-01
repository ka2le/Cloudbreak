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
            waitFor("Find $reason") { nodes().any(match) }
            var node: AccessibilityNodeInfo? = nodes().first(match)
            while (node != null && !node.isClickable) node = node.parent
            check(node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) { "Click $reason" }
            test.waitForIdleSync(); SystemClock.sleep(250)
        }
        fun text(value: String) = click(value) { it.text?.toString() == value }
        fun position(value: String) = click(value) { it.contentDescription?.toString()?.startsWith("$value:") == true }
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
                            Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
                                NotificationSettings(ScreenState(), LocationBook.initial())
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
            position("Text · Left"); text("Copy")
            waitFor("Copy destinations") { nodes().any { it.text?.toString() == "Copy to" } }
            capture("notification-edit-copy")
            text("+ Expanded row")
            waitFor("Copy saved") { settings().notificationLayout().expanded.size == 1 }
            verify(settings().notificationLayout().expanded.single() == settings().notificationLayout().slots[3], "Copy retains every option")
            position("Text · Left"); text("Move"); text("Swap · Title · Center")
            waitFor("Swap saved") { settings().notificationLayout().slots[1]?.type == NotificationObjectType.RAIN }
            verify(settings().notificationLayout().slots[3]?.type == NotificationObjectType.DAY_PART, "Swap preserves displaced object")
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
            back(); back()
            verify(settings().notificationLayout().slots[0]!!.part.minute == 9 * 60, "Nested Back keeps edited time")
            verify(!settings().enabled, "Editing never opts in to delivery")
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
