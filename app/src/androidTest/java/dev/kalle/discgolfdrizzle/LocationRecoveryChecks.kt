package dev.kalle.discgolfdrizzle

import android.app.Application
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.io.File

/** Local place fixtures on a disposable emulator; no fabricated weather or phone data. */
object LocationRecoveryChecks {
    fun run(test: Instrumentation): Int {
        check(Build.HARDWARE == "ranchu")
        val context = test.targetContext
        val prefs = context.getSharedPreferences("settings", 0)
        val oldBook = prefs.getString("locations-v1", null)
        val book = LocationBook(listOf(
            SavedPlace("one", Point("Park one", 59.8586, 17.6389)),
            SavedPlace("two", Point("Park two", 59.86, 17.65)),
            SavedPlace("three", Point("Park three", 59.87, 17.66))), "two", "one")
        var activity: MainActivity? = null
        var model: DrizzleViewModel? = null
        var passed = 0
        fun verify(value: Boolean, reason: String) { check(value) {reason}; passed++ }
        fun nodes(): List<AccessibilityNodeInfo> {
            test.uiAutomation.clearCache()
            fun visit(node: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> = if(node==null) emptyList()
                else listOf(node)+(0 until node.childCount).flatMap {visit(node.getChild(it))}
            return visit(test.uiAutomation.rootInActiveWindow)
        }
        fun waitFor(reason: String, condition: () -> Boolean) {
            val until = SystemClock.uptimeMillis()+8000
            while(!condition() && SystemClock.uptimeMillis()<until) SystemClock.sleep(120)
            check(condition()) {reason+"\n"+nodes().joinToString("\n") {"${it.text} | ${it.contentDescription}"}}
        }
        fun click(label: String, match: (AccessibilityNodeInfo)->Boolean) {
            waitFor(label) {nodes().any(match)}
            var node: AccessibilityNodeInfo? = nodes().first(match)
            while(node!=null && !node.isClickable) node=node.parent
            check(node?.performAction(AccessibilityNodeInfo.ACTION_CLICK)==true) {label}
            test.waitForIdleSync(); SystemClock.sleep(250)
        }
        fun text(value: String) = click(value) {it.text?.toString()==value}
        fun capture(name: String) {
            test.waitForIdleSync(); SystemClock.sleep(600)
            test.uiAutomation.takeScreenshot()?.let {bitmap ->
                File(context.getExternalFilesDir(null), "$name.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
                bitmap.recycle()
            }
        }
        var issue by mutableStateOf(LocationIssue.TIMEOUT)
        var recovered = 0
        try {
            prefs.edit().putString("locations-v1", book.encode()).commit()
            activity = test.startActivitySync(Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            test.runOnMainSync {
                val vm = DrizzleViewModel(context.applicationContext as Application).also {model=it}
                activity!!.setContent {
                    val state by vm.locations.collectAsState()
                    var open by remember {mutableStateOf(false)}
                    MaterialTheme(colorScheme=darkColorScheme(primary=Color(0xFF5CB7F2), onPrimary=Color(0xFF0E1417),
                        background=Color(0xFF0E1417),surface=Color(0xFF161F24),onSurface=Color(0xFFF1F6FA),
                        onSurfaceVariant=Color(0xFF8EA9BC),outline=Color(0xFF26353F))) {
                        Surface(Modifier.fillMaxSize()) {
                            Box(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp)) {
                                Box {
                                    TextButton(onClick={open=true}) {Text("Places")}
                                    LocationMenu(open,state.copy(locationError=issue),vm,{open=false},{},{recovered++})
                                }
                            }
                        }
                    }
                }
            }
            text("Places")
            for(value in LocationIssue.entries) {
                test.runOnMainSync {issue=value}
                text(value.action)
                verify(recovered==value.ordinal+1,"Recovery action for $value invokes its handler")
                verify(nodes().any {it.text?.toString()=="Park two"},"Saved places remain available with $value")
            }
            test.runOnMainSync {model!!.searchPlaces("Park")}
            click("Edit Park two") {it.contentDescription?.toString()=="Edit Park two"}
            waitFor("Inline name field") {nodes().any {it.isEditable && it.text?.toString()=="Park two"}}
            val field = nodes().first {it.isEditable && it.text?.toString()=="Park two"}
            check(field.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            check(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"Park renamed")
            }))
            waitFor("Name persisted immediately") {model!!.locations.value.book.places[1].point.name=="Park renamed"}
            capture("location-inline-keyboard")
            val state = model!!.locations.value
            verify(state.query=="Park","Rename preserves search")
            verify(state.book.selectedId=="two","Rename preserves selection")
            verify(state.book.places[1].point.key==book.places[1].point.key,"Rename preserves coordinates")
            text("Done")
            waitFor("Name replaces field in same picker") {nodes().any {it.text?.toString()=="Park renamed" && !it.isEditable}}
            verify(nodes().any {it.text?.toString()=="Current location"},"Rename keeps picker open")
            capture("location-inline-done")
            verify(LocationBook.decode(prefs.getString("locations-v1",null)).places[1].point.name=="Park renamed","Reopening storage retains name")
            return passed
        } finally {
            test.runOnMainSync {
                model?.stop(); activity?.finish()
                prefs.edit().apply {if(oldBook==null) remove("locations-v1") else putString("locations-v1",oldBook)}.commit()
            }
            test.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        }
    }
}
