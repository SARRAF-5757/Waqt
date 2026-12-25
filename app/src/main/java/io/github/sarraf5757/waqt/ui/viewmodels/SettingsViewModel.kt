// State for the Settings screen: preferences, option previews, custom font, and history & settings backup/restore

package io.github.sarraf5757.waqt.ui.viewmodels

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.sarraf5757.waqt.R
import io.github.sarraf5757.waqt.backup.SettingsBackup
import io.github.sarraf5757.waqt.backup.SettingsBackupPayload
import io.github.sarraf5757.waqt.bridge.NativeModels
import io.github.sarraf5757.waqt.bridge.WaqtNativeBridge
import io.github.sarraf5757.waqt.ui.PrayerFormat
import io.github.sarraf5757.waqt.ui.theme.CustomFont
import io.github.sarraf5757.waqt.ui.theme.LEGACY_THEME_KEY_DYNAMIC
import io.github.sarraf5757.waqt.ui.theme.THEME_KEY_DYNAMIC
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Pattern used by every ViewModel here: a private MutableStateFlow (`_x`) the ViewModel writes,
 * exposed as a read-only StateFlow (`x`) the screen observes. Think private member + const getter.
 * `viewModelScope.launch { }` starts a coroutine (lightweight background task) tied to this
 * ViewModel's lifetime; `Dispatchers.IO` moves it onto a worker thread.
 */
class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val _prefs = MutableStateFlow<NativeModels.PreferenceSettings?>(null)
    val prefs: StateFlow<NativeModels.PreferenceSettings?> = _prefs.asStateFlow()

    /** Projected times shown next to each option in the pickers */
    private val _optionPreviews = MutableStateFlow<NativeModels.OptionPreviews?>(null)
    val optionPreviews: StateFlow<NativeModels.OptionPreviews?> = _optionPreviews.asStateFlow()

    private val _pendingRestorePayload = MutableStateFlow<NativeModels.HistoryBackupPayload?>(null)
    val pendingRestorePayload: StateFlow<NativeModels.HistoryBackupPayload?> = _pendingRestorePayload.asStateFlow()

    /** Checked settings from a settings backup, waiting for the user to confirm the restore */
    private val _pendingSettingsRestore = MutableStateFlow<Map<String, String>?>(null)
    val pendingSettingsRestore: StateFlow<Map<String, String>?> = _pendingSettingsRestore.asStateFlow()

    /** One-shot feedback shown as a toast; set back to null once displayed */
    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    /** Message type decides which haptic the screen plays */
    private val _userMessageIsError = MutableStateFlow(false)
    val userMessageIsError: StateFlow<Boolean> = _userMessageIsError.asStateFlow()

    private val appVersion: String = readAppVersion(application)

    /** One JSON codec for export and import (building it per call is slow) */
    private val backupJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    init {
        loadPreferences()
        viewModelScope.launch {
            // Runs the block every time the bridge emits; never returns on its own
            WaqtNativeBridge.preferenceUpdates.collect { loadPreferences() }
        }
    }

    /** Reads preferences and previews; migrates the legacy "Material You" theme key once */
    fun loadPreferences() {
        viewModelScope.launch(Dispatchers.IO) {
            val settings = WaqtNativeBridge.getPreferences()
            if (settings != null && settings.themeColor == LEGACY_THEME_KEY_DYNAMIC) {
                // Writing the new key emits preferenceUpdates, which calls loadPreferences() again
                WaqtNativeBridge.updatePreference("themeColor", THEME_KEY_DYNAMIC)
            } else {
                _prefs.value = settings
                _optionPreviews.value = WaqtNativeBridge.getOptionPreviews()
            }
        }
    }

    private fun write(key: String, value: String) {
        viewModelScope.launch(Dispatchers.IO) { WaqtNativeBridge.updatePreference(key, value) }
    }

    fun updateEndTimeOffset(minutes: Int) {
        write("endTimeOffset", minutes.coerceIn(0, 120).toString())
    }

    fun updateMaghribEndMode(key: String) {
        write("maghribEndMode", key)
    }

    fun updateMaghribEndCustomMinutes(minutes: Int) {
        write("maghribEndCustomMinutes", minutes.coerceIn(10, 180).toString())
    }

    fun updateIshaEndMode(key: String) {
        write("ishaEndMode", key)
    }

    fun updateCalculationMethod(key: String) {
        write("calculationMethod", key)
    }

    fun updateMadhab(key: String) {
        write("madhab", key)
    }

    fun updateShowStartTime(show: Boolean) {
        write("showStartTime", show.toString())
    }

    fun updateShowEndTime(show: Boolean) {
        write("showEndTime", show.toString())
    }

    fun updateThemeColor(key: String) {
        write("themeColor", key)
    }

    fun updateOneHandMode(enabled: Boolean) {
        write("oneHandMode", enabled.toString())
    }

    /** MainActivity switches the launcher icon to match once the app goes to the background */
    fun updateLegacyIcon(legacy: Boolean) {
        write("legacyIcon", legacy.toString())
    }

    /** Copies the picked font file into app storage and makes it the app font */
    fun importFont(uri: Uri) {
        viewModelScope.launch {
            val storedName = withContext(Dispatchers.IO) { CustomFont.importFromUri(getApplication<Application>(), uri) }
            if (storedName == null) {
                postMessage(R.string.font_invalid, isError = true)
            } else {
                withContext(Dispatchers.IO) { WaqtNativeBridge.updatePreference("fontFile", storedName) }
                postMessage(R.string.font_applied)
            }
        }
    }

    /** Back to the system font; deletes the imported file */
    fun clearFont() {
        viewModelScope.launch(Dispatchers.IO) {
            CustomFont.deleteAll(getApplication<Application>())
            WaqtNativeBridge.updatePreference("fontFile", "")
        }
    }

    /** Wipes history only; settings are kept */
    fun deleteAllHistory() {
        viewModelScope.launch(Dispatchers.IO) { WaqtNativeBridge.deleteAllHistory() }
    }

    /** Writes all history as JSON to the document the user picked */
    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            val records = withContext(Dispatchers.IO) { WaqtNativeBridge.getAllHistory() }
            if (records.isEmpty()) {
                postMessage(R.string.export_empty, isError = true)
            } else {
                val payload = NativeModels.HistoryBackupPayload(appVersion = appVersion, totalRecords = records.size, history = records)
                val jsonString = backupJson.encodeToString(NativeModels.HistoryBackupPayload.serializer(), payload)
                val written = withContext(Dispatchers.IO) { writeTextToUri(uri, jsonString) }
                if (written) {
                    postMessage(R.string.export_success, records.size)
                } else {
                    postMessage(R.string.export_failed, isError = true)
                }
            }
        }
    }

    /** Parses and validates a backup file, then asks for confirmation via pendingRestorePayload */
    fun prepareRestore(uri: Uri) {
        viewModelScope.launch {
            val jsonString = withContext(Dispatchers.IO) { readTextFromUri(uri) }
            val payload = if (jsonString == null) null else parseBackup(jsonString)
            if (payload == null) {
                postMessage(R.string.restore_failed_invalid, isError = true)
            } else {
                val validRecords = mutableListOf<NativeModels.PrayerHistoryRecord>()
                for (record in payload.history) {
                    if (isValidRecord(record)) validRecords.add(record)
                }
                // Empty too, so a settings backup picked by mistake can't wipe the history
                if (validRecords.isEmpty()) {
                    postMessage(R.string.restore_failed_invalid, isError = true)
                } else {
                    // copy() = same payload with only the named fields changed (data class feature)
                    _pendingRestorePayload.value = payload.copy(history = validRecords, totalRecords = validRecords.size)
                }
            }
        }
    }

    /** Replaces all history with the confirmed payload */
    fun confirmRestore(payload: NativeModels.HistoryBackupPayload) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { WaqtNativeBridge.replaceAllHistory(payload.history) }
            _pendingRestorePayload.value = null
            if (ok) {
                postMessage(R.string.restore_success, payload.history.size)
            } else {
                postMessage(R.string.restore_failed_invalid, isError = true)
            }
        }
    }

    fun dismissRestoreDialog() {
        _pendingRestorePayload.value = null
    }

    /** Writes the current settings as JSON to the document the user picked */
    fun exportSettings(uri: Uri) {
        viewModelScope.launch {
            val settings = withContext(Dispatchers.IO) { WaqtNativeBridge.getPreferences() }
            if (settings == null) {
                postMessage(R.string.export_settings_failed, isError = true)
            } else {
                val payload = SettingsBackupPayload(appVersion = appVersion, settings = SettingsBackup.fromPreferences(settings))
                val jsonString = backupJson.encodeToString(SettingsBackupPayload.serializer(), payload)
                val written = withContext(Dispatchers.IO) { writeTextToUri(uri, jsonString) }
                if (written) {
                    postMessage(R.string.export_settings_success)
                } else {
                    postMessage(R.string.export_settings_failed, isError = true)
                }
            }
        }
    }

    /** Parses and checks a settings backup, then asks for confirmation via pendingSettingsRestore */
    fun prepareSettingsRestore(uri: Uri) {
        viewModelScope.launch {
            val jsonString = withContext(Dispatchers.IO) { readTextFromUri(uri) }
            val payload = if (jsonString == null) null else parseSettingsBackup(jsonString)
            val settings = if (payload == null) emptyMap() else SettingsBackup.validEntries(payload.settings)
            if (settings.isEmpty()) {
                postMessage(R.string.restore_settings_failed_invalid, isError = true)
            } else {
                _pendingSettingsRestore.value = settings
            }
        }
    }

    /** Stores every checked setting; the screens reload through preferenceUpdates */
    fun confirmSettingsRestore(settings: Map<String, String>) {
        viewModelScope.launch {
            _pendingSettingsRestore.value = null
            withContext(Dispatchers.IO) {
                for (entry in settings.entries) {
                    WaqtNativeBridge.updatePreference(entry.key, entry.value)
                }
            }
            postMessage(R.string.restore_settings_success)
        }
    }

    fun dismissSettingsRestoreDialog() {
        _pendingSettingsRestore.value = null
    }

    fun clearUserMessage() {
        _userMessage.value = null
    }

    /** `vararg args` works like a variadic format call: getString(resId, args...) */
    private fun postMessage(resId: Int, vararg args: Any, isError: Boolean = false) {
        _userMessageIsError.value = isError
        _userMessage.value = getApplication<Application>().getString(resId, *args)
    }

    private fun isValidRecord(record: NativeModels.PrayerHistoryRecord): Boolean {
        try {
            LocalDate.parse(record.dateKey)
        } catch (e: DateTimeParseException) {
            return false
        }
        return record.prayerId in PrayerFormat.PRAYER_IDS
    }

    /** Decodes a backup JSON string; null when it is not a valid backup */
    private fun parseBackup(jsonString: String): NativeModels.HistoryBackupPayload? {
        return try {
            backupJson.decodeFromString(NativeModels.HistoryBackupPayload.serializer(), jsonString)
        } catch (e: Exception) {
            null
        }
    }

    /** Decodes a settings backup JSON string; null when it is not a valid settings backup */
    private fun parseSettingsBackup(jsonString: String): SettingsBackupPayload? {
        return try {
            backupJson.decodeFromString(SettingsBackupPayload.serializer(), jsonString)
        } catch (e: Exception) {
            null
        }
    }

    /** Writes `text` to the document at `uri`; false on any IO failure */
    private fun writeTextToUri(uri: Uri, text: String): Boolean {
        return try {
            val output = getApplication<Application>().contentResolver.openOutputStream(uri)
            if (output == null) {
                false
            } else {
                // `use` closes the writer when the block ends, like an RAII guard
                output.bufferedWriter().use { writer -> writer.write(text) }
                true
            }
        } catch (e: Exception) {
            false
        }
    }

    /** Reads the whole document at `uri` as text; null on any IO failure */
    private fun readTextFromUri(uri: Uri): String? {
        return try {
            val input = getApplication<Application>().contentResolver.openInputStream(uri)
            if (input == null) {
                null
            } else {
                input.bufferedReader().use { reader -> reader.readText() }
            }
        } catch (e: Exception) {
            null
        }
    }

    /** versionName from the manifest, or empty if it cannot be read */
    private fun readAppVersion(application: Application): String {
        return try {
            val info = application.packageManager.getPackageInfo(application.packageName, 0)
            val versionName: String? = info.versionName
            if (versionName == null) "" else versionName
        } catch (e: Exception) {
            ""
        }
    }
}
