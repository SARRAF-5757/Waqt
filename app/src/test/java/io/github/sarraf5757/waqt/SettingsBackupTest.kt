// Unit tests for settings backup serialization and value checks

package io.github.sarraf5757.waqt

import io.github.sarraf5757.waqt.backup.SettingsBackup
import io.github.sarraf5757.waqt.backup.SettingsBackupPayload
import io.github.sarraf5757.waqt.bridge.NativeModels
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsBackupTest {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    private val prefs = NativeModels.PreferenceSettings(
        showStartTime = false,
        showEndTime = true,
        calculationMethod = "MuslimWorldLeague",
        madhab = "hanafi",
        themeColor = "#34C759",
        endTimeOffset = 30,
        latitude = 42.28,
        longitude = -83.74,
        hasLocation = true,
        historyMajorView = "MATRIX",
        historyGranularity = "MAX_DAYS",
        maghribEndMode = "WHITE_TWILIGHT",
        maghribEndCustomMinutes = 75,
        ishaEndMode = "FIRST_THIRD",
        oneHandMode = true,
        fontFile = "1731650000000-Inter.ttf",
        legacyIcon = true,
    )

    /** Export then import gives back every setting unchanged */
    @Test
    fun testRoundTrip() {
        val payload = SettingsBackupPayload(appVersion = "3.0.0", settings = SettingsBackup.fromPreferences(prefs))
        val serialized = json.encodeToString(SettingsBackupPayload.serializer(), payload)
        val parsed = json.decodeFromString(SettingsBackupPayload.serializer(), serialized)
        val restored = SettingsBackup.validEntries(parsed.settings)

        assertEquals(payload.settings, restored)
        assertEquals("hanafi", restored["madhab"])
        assertEquals("true", restored["legacyIcon"])
        assertEquals("30", restored["endTimeOffset"])
    }

    /** Location and the custom font file never end up in the backup */
    @Test
    fun testDeviceSpecificKeysLeftOut() {
        val settings = SettingsBackup.fromPreferences(prefs)
        assertFalse(settings.containsKey("latitude"))
        assertFalse(settings.containsKey("longitude"))
        assertFalse(settings.containsKey("hasLocation"))
        assertFalse(settings.containsKey("fontFile"))
        assertFalse(serializedContains(settings, "42.28"))
    }

    /** Unknown keys and bad values are dropped, numbers are clamped */
    @Test
    fun testValidation() {
        val restored = SettingsBackup.validEntries(
            mapOf(
                "madhab" to "Maliki",                  // not a madhab the app knows
                "calculationMethod" to "Egyptian",
                "showStartTime" to "yes",              // not a boolean
                "oneHandMode" to "false",
                "endTimeOffset" to "500",              // above the slider range
                "maghribEndCustomMinutes" to "abc",
                "ishaEndMode" to "FAJR_START",
                "latitude" to "10.0",                  // never restored
                "fontFile" to "x.ttf",
            )
        )
        assertEquals(
            mapOf(
                "calculationMethod" to "Egyptian",
                "oneHandMode" to "false",
                "endTimeOffset" to "120",
                "ishaEndMode" to "FAJR_START",
            ),
            restored,
        )
    }

    /** A history backup has no settings, so it restores nothing */
    @Test
    fun testHistoryFileHasNoSettings() {
        val historyFile = """{ "version": 1, "totalRecords": 1, "history": [ { "dateKey": "2026-11-01", "prayerId": "Fajr", "completed": true, "isOnTime": true } ] }"""
        val parsed = json.decodeFromString(SettingsBackupPayload.serializer(), historyFile)
        assertTrue(SettingsBackup.validEntries(parsed.settings).isEmpty())
    }

    private fun serializedContains(settings: Map<String, String>, text: String): Boolean {
        val payload = SettingsBackupPayload(settings = settings)
        return json.encodeToString(SettingsBackupPayload.serializer(), payload).contains(text)
    }
}
