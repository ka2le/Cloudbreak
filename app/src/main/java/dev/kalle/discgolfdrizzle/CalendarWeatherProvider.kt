package dev.kalle.discgolfdrizzle

import android.content.ContentProvider
import android.content.ContentProviderOperation
import android.content.ContentProviderResult
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.runBlocking
import java.security.MessageDigest

internal object CalendarSharing {
    val items: Uri = Uri.parse("content://${BuildConfig.APPLICATION_ID}.calendar/v1/items")
    private const val KEY = "calendar-weather-enabled"
    private fun preferences(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun enabled(context: Context) = preferences(context).getBoolean(KEY, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(KEY, enabled).apply()
        notifyChanged(context)
    }

    fun notifyChanged(context: Context) {
        context.contentResolver.notifyChange(items, null, 0)
    }
}

class CalendarWeatherProvider : ContentProvider() {
    override fun onCreate() = true

    @Suppress("DEPRECATION")
    private fun enforceCalendar() {
        val uid = Binder.getCallingUid()
        val caller = callingPackage
        if (caller != CALENDAR_PACKAGE) denied()
        val pm = checkNotNull(context).packageManager
        val info = try {
            pm.getPackageInfo(CALENDAR_PACKAGE, PackageManager.GET_SIGNING_CERTIFICATES)
        } catch (_: PackageManager.NameNotFoundException) {
            denied()
        }
        // Pin the sole current APK signer. Never trust a shared UID or an earlier signing key.
        val signer = info.signingInfo?.apkContentsSigners?.singleOrNull() ?: denied()
        val sha256 = MessageDigest.getInstance("SHA-256").digest(signer.toByteArray())
            .joinToString("") { "%02x".format(it) }
        if (!trustedCalendar(caller, uid, info.applicationInfo?.uid, pm.getPackagesForUid(uid), sha256)) denied()
    }

    private fun checkItems(uri: Uri) {
        enforceCalendar()
        require(uri.buildUpon().clearQuery().build() == CalendarSharing.items) { "Invalid weather URI" }
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?): MatrixCursor {
        checkItems(uri)
        require(selection == null && selectionArgs == null && sortOrder == null)
        val columns = projection?.toList() ?: weatherColumns
        require(columns.isNotEmpty() && columns.all { it in weatherColumns })
        fun bound(key: String, fallback: Long): Long {
            val values = uri.getQueryParameters(key)
            if (values.isEmpty()) return fallback
            return requireNotNull(values.singleOrNull()?.toLongOrNull()) { "Invalid time bound" }
        }
        val from = bound("from", Long.MIN_VALUE)
        val to = bound("to", Long.MAX_VALUE)
        val app = checkNotNull(context).applicationContext as WeatherApplication
        val result = calendarWeather(from, to, columns, { CalendarSharing.enabled(app) },
            { ForecastNotifications.location(app) }) { point ->
            runBlocking { app.forecasts.history(point).first }
        }
        return MatrixCursor(columns.toTypedArray(), result.rows.size).apply {
            setNotificationUri(app.contentResolver, CalendarSharing.items)
            result.rows.forEach { addRow(it) }
            extras = Bundle().apply {
                putBoolean("enabled", result.enabled)
                result.fetchedAtMs?.let { putLong("fetchedAtMs", it) }
            }
        }
    }

    override fun getType(uri: Uri): String {
        checkItems(uri)
        return "vnd.android.cursor.dir/vnd.${BuildConfig.APPLICATION_ID}.weather"
    }

    override fun getTypeAnonymous(uri: Uri): String? = null

    private fun denied(): Nothing = throw SecurityException("Calendar weather access denied")
    private fun unsupported(): Nothing {
        enforceCalendar()
        throw UnsupportedOperationException("Calendar weather is query-only")
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri = unsupported()
    override fun bulkInsert(uri: Uri, values: Array<out ContentValues>): Int = unsupported()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = unsupported()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = unsupported()
    override fun applyBatch(operations: ArrayList<ContentProviderOperation>): Array<ContentProviderResult> = unsupported()
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle = unsupported()
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = unsupported()
    override fun getStreamTypes(uri: Uri, mimeTypeFilter: String): Array<String>? = unsupported()
    override fun canonicalize(uri: Uri): Uri? = unsupported()
    override fun uncanonicalize(uri: Uri): Uri? = unsupported()
    override fun refresh(uri: Uri, extras: Bundle?, cancellationSignal: CancellationSignal?): Boolean = unsupported()
}
