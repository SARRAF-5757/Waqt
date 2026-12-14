// Reads the device position and hands it to the core when it has meaningfully changed

package io.github.sarraf5757.waqt.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import io.github.sarraf5757.waqt.bridge.WaqtNativeBridge

/** `object` = a singleton; call as LocationHelper.refreshLocation(context) */
object LocationHelper {

    /** Prayer times barely change within this distance, so smaller moves are ignored */
    private const val MIN_CHANGE_METERS = 5_000f

    /** Uses the last known fix if there is one, otherwise requests a fresh one asynchronously */
    @SuppressLint("MissingPermission") // permission is checked below
    fun refreshLocation(context: Context) {
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) return

        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var lastKnown = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
        if (lastKnown == null) lastKnown = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)

        if (lastKnown != null) {
            applyLocation(lastKnown)
            return
        }

        val provider = if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            LocationManager.GPS_PROVIDER
        } else {
            LocationManager.NETWORK_PROVIDER
        }
        locationManager.getCurrentLocation(provider, null, ContextCompat.getMainExecutor(context)) { location ->
            if (location != null) applyLocation(location)
        }
    }

    /** Writes the coordinates to the core unless they are within a few km of the stored ones */
    private fun applyLocation(location: Location) {
        val prefs = WaqtNativeBridge.getPreferences()
        if (prefs != null && prefs.hasLocation) {
            val distance = FloatArray(1)
            Location.distanceBetween(prefs.latitude, prefs.longitude, location.latitude, location.longitude, distance)
            if (distance[0] < MIN_CHANGE_METERS) return
        }
        WaqtNativeBridge.updateLocation(location.latitude, location.longitude)
    }
}
