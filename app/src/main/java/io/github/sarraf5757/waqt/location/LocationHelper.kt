// Reads the device position and hands it to the core when it has meaningfully changed

package io.github.sarraf5757.waqt.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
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
        val existing = locationManager.allProviders

        try {
            var lastKnown: Location? = null
            if (existing.contains(LocationManager.GPS_PROVIDER)) {
                lastKnown = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            }
            if (lastKnown == null && existing.contains(LocationManager.NETWORK_PROVIDER)) {
                lastKnown = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            }

            if (lastKnown != null) {
                applyLocation(lastKnown)
                return
            }

            val provider = pickEnabledProvider(locationManager, existing)
            if (provider == null) return   // location is off, keep the stored position
            locationManager.getCurrentLocation(provider, null, ContextCompat.getMainExecutor(context)) { location ->
                if (location != null) applyLocation(location)
            }
        } catch (e: IllegalArgumentException) {
            // provider vanished between the check and the call; try again on the next start
        } catch (e: SecurityException) {
            // permission revoked while running
        }
    }

    /** First provider that exists on this phone and is switched on: GPS, then network, then fused, or null */
    private fun pickEnabledProvider(locationManager: LocationManager, existing: List<String>): String? {
        val candidates = mutableListOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) candidates.add(LocationManager.FUSED_PROVIDER)

        for (provider in candidates) {
            if (existing.contains(provider) && locationManager.isProviderEnabled(provider)) return provider
        }
        return null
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
