// Kotlin entry point to the C++ engine; emits change events so screens and the scheduler stay in sync

package io.github.sarraf5757.waqt.bridge

import android.content.Context
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import java.io.File

/**
 * `object` = a singleton: the one Kotlin-side handle to the C++ engine.
 * The three MutableSharedFlows below are event buses: tryEmit(Unit) pings every collector
 * (ViewModels, NotificationScheduler) so they reload after a write.
 */
object WaqtNativeBridge {

    /** Fires after any preference write */
    val preferenceUpdates = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Fires after any history write (toggle, mark on time, delete, restore) */
    val historyUpdates = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Fires when the set of alarms that should exist may have changed */
    val scheduleUpdates = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Preference keys whose value changes which notifications should be scheduled */
    private val SCHEDULE_KEYS = setOf(
        "calculationMethod", "madhab", "endTimeOffset", "maghribEndMode", "maghribEndCustomMinutes", "ishaEndMode",
    )

    init {
        System.loadLibrary("waqt_core")
    }

    private fun nowSec(): Long = System.currentTimeMillis() / 1000

    /** Opens the SQLite database inside the app's private files directory */
    fun initialize(context: Context): Boolean {
        return nativeInitialize(File(context.filesDir, "waqt_native.db").absolutePath)
    }

    fun updateLocation(latitude: Double, longitude: Double) {
        nativeUpdateLocation(latitude, longitude)
        preferenceUpdates.tryEmit(Unit)
        scheduleUpdates.tryEmit(Unit)
    }

    fun getHomeState(dayOffset: Int = 0): NativeModels.HomeState? = nativeGetHomeState(nowSec(), dayOffset)

    /** Marks a prayer complete or incomplete; the core decides whether it counts as on time */
    fun setPrayerCompleted(dateKey: String, prayerId: String, completed: Boolean): Boolean {
        val ok = nativeSetPrayerCompleted(dateKey, prayerId, completed, nowSec())
        historyUpdates.tryEmit(Unit)
        scheduleUpdates.tryEmit(Unit)
        return ok
    }

    fun markPrayerOnTime(dateKey: String, prayerId: String): Boolean {
        val ok = nativeMarkPrayerOnTime(dateKey, prayerId)
        historyUpdates.tryEmit(Unit)
        return ok
    }

    fun getPreferences(): NativeModels.PreferenceSettings? = nativeGetPreferences()

    fun updatePreference(key: String, value: String) {
        nativeUpdatePreference(key, value)
        preferenceUpdates.tryEmit(Unit)
        if (key in SCHEDULE_KEYS) scheduleUpdates.tryEmit(Unit)
    }

    fun deleteAllHistory() {
        nativeDeleteAllHistory()
        historyUpdates.tryEmit(Unit)
        scheduleUpdates.tryEmit(Unit)
    }

    fun getRangeGridData(startDate: String, endDate: String): NativeModels.StreakGridData? = nativeGetRangeGridData(startDate, endDate)

    fun getRangeStats(startDate: String, endDate: String): NativeModels.HistoryStatsData? = nativeGetRangeStats(startDate, endDate, nowSec())

    fun getNotificationSchedule(): List<NativeModels.NotificationIntent> {
        val schedule = nativeGetNotificationSchedule(nowSec())
        return if (schedule == null) emptyList() else schedule
    }

    /** Projected times for every Settings option; see NativeModels.OptionPreviews for ordering */
    fun getOptionPreviews(): NativeModels.OptionPreviews? = nativeGetOptionPreviews(nowSec())

    fun getAllHistory(): List<NativeModels.PrayerHistoryRecord> {
        val history = nativeGetAllHistory()
        return if (history == null) emptyList() else history
    }

    /** Replaces all history with the imported batch; emits updates only on success */
    fun replaceAllHistory(records: List<NativeModels.PrayerHistoryRecord>): Boolean {
        // Split the records into four parallel arrays, which is what the JNI function takes
        val dateKeys = Array(records.size) { index -> records[index].dateKey }
        val prayerIds = Array(records.size) { index -> records[index].prayerId }
        val completed = BooleanArray(records.size) { index -> records[index].completed }
        val isOnTime = BooleanArray(records.size) { index -> records[index].isOnTime }
        val ok = nativeReplaceAllHistory(dateKeys, prayerIds, completed, isOnTime)
        if (ok) {
            historyUpdates.tryEmit(Unit)
            scheduleUpdates.tryEmit(Unit)
        }
        return ok
    }

    // Implemented in app/src/main/cpp/bridge/jni_bindings.cpp
    private external fun nativeInitialize(dbPath: String): Boolean
    private external fun nativeUpdateLocation(latitude: Double, longitude: Double)
    private external fun nativeGetHomeState(nowSec: Long, dayOffset: Int): NativeModels.HomeState?
    private external fun nativeSetPrayerCompleted(dateKey: String, prayerId: String, completed: Boolean, nowSec: Long): Boolean
    private external fun nativeMarkPrayerOnTime(dateKey: String, prayerId: String): Boolean
    private external fun nativeGetPreferences(): NativeModels.PreferenceSettings?
    private external fun nativeUpdatePreference(key: String, value: String)
    private external fun nativeDeleteAllHistory()
    private external fun nativeGetRangeGridData(startDate: String, endDate: String): NativeModels.StreakGridData?
    private external fun nativeGetRangeStats(startDate: String, endDate: String, nowSec: Long): NativeModels.HistoryStatsData?
    private external fun nativeGetNotificationSchedule(nowSec: Long): List<NativeModels.NotificationIntent>?
    private external fun nativeGetOptionPreviews(nowSec: Long): NativeModels.OptionPreviews?
    private external fun nativeGetAllHistory(): List<NativeModels.PrayerHistoryRecord>?
    private external fun nativeReplaceAllHistory(
        dateKeys: Array<String>,
        prayerIds: Array<String>,
        completed: BooleanArray,
        isOnTime: BooleanArray,
    ): Boolean
}
