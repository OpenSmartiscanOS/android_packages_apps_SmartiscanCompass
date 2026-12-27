package org.smartiscan.compass

import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper

/** Each subscription gets its own callback so late fixes cannot re-populate a hidden row. */
internal class ForegroundLocation(
    private val manager: LocationManager,
    private val display: (Location?) -> Unit
) {
    private var listener: LocationListener? = null

    fun stop() {
        val old = listener ?: return
        listener = null
        manager.removeUpdates(old)
    }

    fun refresh() {
        stop()
        display(null)
        var lastFix = -1L
        val subscription = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (listener !== this || location.elapsedRealtimeNanos < lastFix) return
                lastFix = location.elapsedRealtimeNanos
                display(location)
            }
            override fun onProviderDisabled(provider: String) {
                if (listener === this && !manager.isLocationEnabled) display(null)
            }
        }
        listener = subscription
        try {
            for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
                if (!manager.hasProvider(provider)) continue
                manager.requestLocationUpdates(provider, 1000L, 0f, subscription, Looper.getMainLooper())
                if (manager.isProviderEnabled(provider)) {
                    manager.getLastKnownLocation(provider)?.let(subscription::onLocationChanged)
                }
            }
        } catch (_: SecurityException) {
            stop()
            display(null)
        }
    }
}
