// Switches the launcher icon between the Waqt logo and the legacy logo

package io.github.sarraf5757.waqt.launcher

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Each icon is an <activity-alias> of MainActivity in AndroidManifest.xml; exactly one is enabled.
 * (`object` = a singleton: one shared instance, called like a namespace, ex. AppIcon.apply(...))
 */
object AppIcon {
    private const val WAQT_ALIAS = "io.github.sarraf5757.waqt.LauncherWaqt"
    private const val LEGACY_ALIAS = "io.github.sarraf5757.waqt.LauncherLegacy"

    /**
     * Set just before Waqt opens another app's screen (file picker, browser, system settings), so
     * MainActivity.onStop skips the switch, which would close the app mid-pick. onStart clears it.
     */
    var openingOtherScreen = false

    /**
     * Enables the alias for the chosen icon and disables the other. Call it when the app goes to
     * the background: switching while the app is open can close it on some launchers.
     */
    fun apply(context: Context, legacy: Boolean) {
        // Enable the new one first so there is always a launcher entry
        if (legacy) {
            setEnabled(context, LEGACY_ALIAS, enabled = true, enabledInManifest = false)
            setEnabled(context, WAQT_ALIAS, enabled = false, enabledInManifest = true)
        } else {
            setEnabled(context, WAQT_ALIAS, enabled = true, enabledInManifest = true)
            setEnabled(context, LEGACY_ALIAS, enabled = false, enabledInManifest = false)
        }
    }

    /** Changes an alias's state only when needed, without killing the app */
    private fun setEnabled(context: Context, alias: String, enabled: Boolean, enabledInManifest: Boolean) {
        val packageManager = context.packageManager
        val component = ComponentName(context, alias)
        val current = packageManager.getComponentEnabledSetting(component)
        // DEFAULT means "never changed at runtime", so the manifest value applies
        val isEnabled = if (current == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT) {
            enabledInManifest
        } else {
            current == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }
        if (isEnabled == enabled) return

        val newState = if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        packageManager.setComponentEnabledSetting(component, newState, PackageManager.DONT_KILL_APP)
    }
}
