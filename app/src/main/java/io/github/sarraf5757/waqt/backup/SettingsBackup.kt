// Settings backup file: which preferences it holds and how restored values are checked

package io.github.sarraf5757.waqt.backup

import io.github.sarraf5757.waqt.bridge.NativeModels
import io.github.sarraf5757.waqt.ui.PrayerFormat
import kotlinx.serialization.Serializable

/** Settings backup file payload; `settings` maps preference keys to their stored values */
@Serializable
data class SettingsBackupPayload(
    val version: Int = 1,
    val appVersion: String = "",
    val exportedAt: Long = System.currentTimeMillis(),
    val settings: Map<String, String> = emptyMap(),
)

/** `object` = a singleton holding plain functions; call them as SettingsBackup.xxx() */
object SettingsBackup {

    // Location is left out (detected per device), and so is the custom font (the file itself isn't saved)
    private val BOOLEAN_KEYS = setOf("showStartTime", "showEndTime", "oneHandMode", "legacyIcon")

    /** Preference keys and their stored values, in the order Settings shows them */
    fun fromPreferences(prefs: NativeModels.PreferenceSettings): Map<String, String> {
        // linkedMapOf keeps insertion order, so the file reads top to bottom like the screen
        val settings = linkedMapOf<String, String>()
        settings["showStartTime"] = prefs.showStartTime.toString()
        settings["showEndTime"] = prefs.showEndTime.toString()
        settings["endTimeOffset"] = prefs.endTimeOffset.toString()
        settings["calculationMethod"] = prefs.calculationMethod
        settings["madhab"] = prefs.madhab
        settings["maghribEndMode"] = prefs.maghribEndMode
        settings["maghribEndCustomMinutes"] = prefs.maghribEndCustomMinutes.toString()
        settings["ishaEndMode"] = prefs.ishaEndMode
        settings["themeColor"] = prefs.themeColor
        settings["oneHandMode"] = prefs.oneHandMode.toString()
        settings["legacyIcon"] = prefs.legacyIcon.toString()
        return settings
    }

    /** The entries of `settings` worth restoring; unknown keys and bad values are dropped */
    fun validEntries(settings: Map<String, String>): Map<String, String> {
        val valid = linkedMapOf<String, String>()
        for (entry in settings.entries) {
            val value = validValue(entry.key, entry.value)
            if (value != null) valid[entry.key] = value
        }
        return valid
    }

    /** `value` ready to store under `key` (numbers clamped to the slider ranges), or null when invalid */
    private fun validValue(key: String, value: String): String? {
        if (key in BOOLEAN_KEYS) {
            if (value == "true" || value == "false") return value
            return null
        }
        when (key) {
            "endTimeOffset" -> return clampedInt(value, 0, 120)
            "maghribEndCustomMinutes" -> return clampedInt(value, 10, 180)
            "calculationMethod" -> return if (PrayerFormat.indexOf(PrayerFormat.CALCULATION_METHODS, value) >= 0) value else null
            "madhab" -> return if (PrayerFormat.indexOf(PrayerFormat.MADHABS, value) >= 0) value else null
            "maghribEndMode" -> return if (value in PrayerFormat.MAGHRIB_END_KEYS) value else null
            "ishaEndMode" -> return if (value in PrayerFormat.ISHA_END_KEYS) value else null
            "themeColor" -> return if (value.isNotEmpty()) value else null   // unknown keys fall back to the default accent
        }
        return null
    }

    private fun clampedInt(value: String, min: Int, max: Int): String? {
        val number = value.toIntOrNull()
        if (number == null) return null
        return number.coerceIn(min, max).toString()
    }
}
