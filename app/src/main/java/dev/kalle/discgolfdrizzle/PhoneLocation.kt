package dev.kalle.discgolfdrizzle

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

fun hasLocationPermission(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED ||
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED

/** A bounded foreground fix, cancelled on backgrounding or choosing another place. */
@SuppressLint("MissingPermission")
suspend fun phoneLocation(context: Context): Location = withContext(Dispatchers.Main.immediate) {
    if (!hasLocationPermission(context)) throw PhoneLocationException(LocationIssue.PERMISSION)
    val manager=context.getSystemService(LocationManager::class.java)
    if (!manager.isLocationEnabled) throw PhoneLocationException(LocationIssue.SERVICES)
    val fine=context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
    val providers=manager.getProviders(true).filter {it==LocationManager.NETWORK_PROVIDER ||
        (fine && it==LocationManager.GPS_PROVIDER) || (Build.VERSION.SDK_INT>=31 && it==LocationManager.FUSED_PROVIDER)}
    if (providers.isEmpty()) throw PhoneLocationException(LocationIssue.UNAVAILABLE)
    withTimeout(25_000) {
        suspendCancellableCoroutine { continuation ->
            val cancellations=mutableListOf<CancellationSignal>()
            val listeners=mutableListOf<LocationListener>()
            fun clean() {
                cancellations.forEach {it.cancel()}
                listeners.forEach {manager.removeUpdates(it)}
            }
            fun deliver(location: Location?) {
                if(location!=null && continuation.isActive) {continuation.resume(location); clean()}
            }
            continuation.invokeOnCancellation {clean()}
            var requested=0
            providers.forEach {provider ->
                if(!continuation.isActive) return@forEach
                try {
                    if(Build.VERSION.SDK_INT>=30) {
                        val signal=CancellationSignal().also {cancellations.add(it)}
                        manager.getCurrentLocation(provider,signal,context.mainExecutor) {deliver(it)}
                    } else {
                        @Suppress("DEPRECATION")
                        val listener=object: LocationListener {
                            override fun onLocationChanged(location: Location) {deliver(location)}
                            override fun onProviderEnabled(provider: String) {}
                            override fun onProviderDisabled(provider: String) {}
                            @Suppress("OVERRIDE_DEPRECATION") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                        }
                        listeners.add(listener)
                        @Suppress("DEPRECATION")
                        manager.requestSingleUpdate(provider,listener,Looper.getMainLooper())
                    }
                    requested++
                } catch(_: SecurityException) {} catch(_: IllegalArgumentException) {}
            }
            if(requested==0 && continuation.isActive) {
                val issue = when {
                    !hasLocationPermission(context) -> LocationIssue.PERMISSION
                    !manager.isLocationEnabled -> LocationIssue.SERVICES
                    else -> LocationIssue.UNAVAILABLE
                }
                clean(); continuation.resumeWithException(PhoneLocationException(issue))
            }
        }
    }
}
