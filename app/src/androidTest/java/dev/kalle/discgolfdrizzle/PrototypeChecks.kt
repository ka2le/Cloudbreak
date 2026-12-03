package dev.kalle.discgolfdrizzle

import android.app.Instrumentation
import android.os.Bundle
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Device-side tests of Android AtomicFile/Base64 caching with deterministic HTTP responses.
 * No production providers, preferences, or weather history are changed by this suite. */
class PrototypeChecks: Instrumentation() {
    private var notificationsOnly = false
    private var layoutOnly = false
    private var weatherIconsOnly = false
    private var editorOnly = false
    private var recoveryOnly = false
    private var wakeupMode: String? = null
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        notificationsOnly = arguments?.getString("suite") == "notifications"
        layoutOnly = arguments?.getString("suite") == "notification-layout"
        weatherIconsOnly = arguments?.getString("suite") == "weather-icons"
        editorOnly = arguments?.getString("suite") == "notification-editor"
        recoveryOnly = arguments?.getString("suite") == "location-recovery"
        wakeupMode = arguments?.getString("suite")?.takeIf { it == "wakeup-arm" || it == "wakeup-disarm" }
        start()
    }
    override fun onStart() {
        if (recoveryOnly) {
            try {
                val passed = LocationRecoveryChecks.run(this)
                finish(0, Bundle().apply { putString("result", "$passed location recovery/editor checks passed") })
            } catch (e: Throwable) { finish(1, Bundle().apply { putString("error", e.stackTraceToString()) }) }
            return
        }
        if (editorOnly) {
            try {
                val passed = NotificationEditorChecks.run(this)
                finish(0, Bundle().apply { putString("result", "$passed notification editor checks passed") })
            } catch (e: Throwable) { finish(1, Bundle().apply { putString("error", e.stackTraceToString()) }) }
            return
        }
        if (weatherIconsOnly) {
            try {
                WeatherIconPreview.render(this)
                finish(0, Bundle().apply { putString("result", "Rendered native rain/fog/freezing-fog icons at chart and enlarged sizes") })
            } catch (e: Throwable) { finish(1, Bundle().apply { putString("error", e.stackTraceToString()) }) }
            return
        }
        wakeupMode?.let { mode ->
            // Explicit opt-in integration scenario on a disposable emulator only. Real provider
            // data; leave instrumentation before the alarm so delivery must start a new process.
            try {
                check(android.os.Build.HARDWARE == "ranchu") { "Disposable emulator only" }
                runOnMainSync {
                    ForecastNotifications.save(targetContext, DailyForecastSettings(mode == "wakeup-arm"))
                    if (mode == "wakeup-arm") {
                        val due = epoch() + 45
                        ForecastNotifications.preferences(targetContext).edit().putLong("due", due).remove("delivered").commit()
                        ForecastNotifications.sync(targetContext, recoverDue = false)
                    }
                }
                finish(0, Bundle().apply { putString("result", "$mode due=${ForecastNotifications.preferences(targetContext).getLong("due", 0)}") })
            } catch (e: Throwable) { finish(1, Bundle().apply { putString("error", e.stackTraceToString()) }) }
            return
        }
        if (layoutOnly) {
            try {
                val passed = NotificationLayoutChecks.run(this)
                finish(0, Bundle().apply { putString("result", "$passed notification layout checks passed") })
            } catch (e: Throwable) { finish(1, Bundle().apply { putString("error", e.stackTraceToString()) }) }
            return
        }
        if (notificationsOnly) {
            try {
                val passed = ForecastNotificationChecks.run(this)
                finish(0, Bundle().apply { putString("result", "$passed notification checks passed") })
            } catch (e: Throwable) {
                finish(1, Bundle().apply { putString("error", e.stackTraceToString()) })
            }
            return
        }
        val root=File(targetContext.cacheDir,"http-checks-${System.nanoTime()}")
        var passed=0
        fun verify(value: Boolean,reason: String) { check(value) {reason}; passed++ }
        try {
            runBlocking {
                var now=1000L; var calls=0; var status=200; var body="good"; var expires=0L; var retry: String?=null
                var lastConnection: HttpURLConnection?=null
                val store=HttpStore(root,connection={
                    calls++
                    object: HttpURLConnection(URL(it)) {
                        override fun disconnect() {}
                        override fun usingProxy()=false
                        override fun connect() {}
                        override fun getResponseCode()=status
                        override fun getInputStream()=ByteArrayInputStream(body.toByteArray())
                        override fun getHeaderField(name: String?): String? = when(name) { "Last-Modified" -> "Wed, 21 Oct 2026 00:00:00 GMT"; "ETag" -> "test-etag"; "Retry-After" -> retry; else -> null }
                        override fun getHeaderFieldDate(name: String?,default: Long): Long= if(name=="Expires" && expires>0) expires*1000 else default
                    }.also { lastConnection=it }
                },clock={now})
                val url="https://fixtures.invalid/forecast"
                val a=store.get(url,300)
                verify(a.body=="good" && a.fetched==1000L,"Initial body and fetch time")
                coroutineScope { repeat(5) { launch { store.get(url,300) } } }
                verify(calls==1,"Concurrent requests deduplicate against cache")
                now=1400; status=304
                val b=store.get(url,300)
                verify(b.body=="good" && b.fetched==1400L,"304 reuses body and revalidates fetch time")
                verify(lastConnection!!.getRequestProperty("If-None-Match")=="test-etag" && lastConnection!!.getRequestProperty("If-Modified-Since")!=null,"Conditional request headers retained")
                now=1800; status=429; retry="1200"
                val c=store.get(url,300)
                verify(c.body=="good" && c.fetched==1400L && c.warning!!.contains("429"),"429 preserves last good data and age")
                val before=calls; now=2000; store.get(url,300)
                verify(calls==before,"Retry-After prevents early retry")
                now=3100; status=200; retry=null; body="corrupt"
                val d=store.get(url,300,validate={ check(it.toString(Charsets.UTF_8)!="corrupt") {"Malformed fixture"} })
                verify(d.body=="good" && d.warning!=null,"Malformed new body cannot replace last good cache")
                now=4000; body="new"; expires=8000
                val e=store.get(url,300)
                verify(e.body=="new","Recovery replaces cached body")
                val count=calls; now=6000; store.get(url,300)
                verify(calls==count,"Provider Expires prevents early refresh")
                val reopened=HttpStore(root,connection={error("Unexpected network")},clock={now})
                verify(reopened.get(url,300).body=="new","Disk cache survives repository/process reconstruction")
                // Simulate a broken write with AtomicFile's recoverable backup.
                val file=File(root,digest(url)+".json"); val valid=file.readBytes()
                File(file.path+".bak").writeBytes(valid); file.writeText("broken")
                verify(reopened.get(url,300).body=="new","Interrupted write restores the backup")
                val isolated=store.get("https://fixtures.invalid/other-point",300)
                verify(isolated.body=="new" && calls==count+1,"Point/request cache keys are isolated")
                now=9000; status=404
                val unavailable=runCatching { store.get("https://fixtures.invalid/no-cache",300) }
                verify(unavailable.isFailure,"HTTP failure without cache remains unavailable")
                val failedCalls=calls
                verify(runCatching {store.get("https://fixtures.invalid/no-cache",300)}.isFailure && calls==failedCalls,"Failed uncached requests respect backoff")
                // Malformed cache without a backup is ignored and recovered by a valid response.
                File(root,digest(url)+".json").writeText("not json")
                status=200; body="recovered"; expires=0
                verify(store.get(url,300).body=="recovered","Malformed disk metadata recovers from network")
            }
            finish(-1,Bundle().apply { putString("stream","\n$passed Android cache/HTTP checks passed.\n") })
        } catch(e: Throwable) {
            finish(1,Bundle().apply { putString("stream","\nFAILED after $passed checks: ${e.stackTraceToString()}\n") })
        } finally { root.deleteRecursively() }
    }
}
