// Kotlin data classes mirroring the C++ structures; constructor signatures are cached in jni_bindings.cpp

package io.github.sarraf5757.waqt.bridge

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

class NativeModels {

    /** One prayer row: stable ID, window in UNIX seconds (0 = unknown), and completion flags */
    @Immutable
    data class UIPrayerItem(
        val id: String,
        val startTime: Long,
        val endTime: Long,
        val isCompleted: Boolean,
        val isOnTime: Boolean,
    )

    /** Home screen state for one logical (Fajr-shifted) day */
    @Immutable
    data class HomeState(
        val dateKey: String,
        val prayers: List<UIPrayerItem>,
        val showStartTime: Boolean,
        val showEndTime: Boolean,
        val currentPrayerIndex: Int,
    )

    /** User preferences; enum-like fields carry their storage keys */
    @Immutable
    data class PreferenceSettings(
        val showStartTime: Boolean,
        val showEndTime: Boolean,
        val calculationMethod: String,
        val madhab: String,
        val themeColor: String,
        val endTimeOffset: Int,
        val latitude: Double,
        val longitude: Double,
        val hasLocation: Boolean,
        val historyMajorView: String,
        val historyGranularity: String,
        val maghribEndMode: String,
        val maghribEndCustomMinutes: Int,
        val ishaEndMode: String,
        val oneHandMode: Boolean,
        /** File name inside the app's fonts directory; empty means the system font */
        val fontFile: String,
        /** Old logo for the launcher icon and the in-app logo */
        val legacyIcon: Boolean,
    )

    /**
     * Projected times for today under each selectable option (0 = no location yet).
     * Array order matches the key lists in PrayerFormat: MAGHRIB_END_KEYS, ISHA_END_KEYS,
     * MADHABS, and CALCULATION_METHODS.
     */
    @Immutable
    class OptionPreviews(
        val maghribEndTimes: LongArray,
        val ishaEndTimes: LongArray,
        val asrStartByMadhab: LongArray,
        val fajrByMethod: LongArray,
        val ishaByMethod: LongArray,
    )

    /** A notification to schedule; the title is built in Kotlin from these fields */
    @Immutable
    data class NotificationIntent(
        val prayerId: String,
        val isEndWarning: Boolean,
        val offsetMinutes: Int,
        val triggerTimestampSec: Long,
        val dateKey: String,
    )

    /** Completion grid for one prayer over a day range */
    @Immutable
    data class PrayerStreak(
        val prayerId: String,
        val completionGrid: BooleanArray,
        val onTimeGrid: BooleanArray,
    )

    /** All five streak grids */
    @Immutable
    data class StreakGridData(
        val totalDays: Int,
        val streaks: List<PrayerStreak>,
    )

    /** Aggregate counts for one prayer */
    @Immutable
    data class PrayerStats(
        val prayerId: String,
        val onTimeCount: Int,
        val lateCount: Int,
        val missedCount: Int,
    )

    /** Aggregate counts for all prayers */
    @Immutable
    data class HistoryStatsData(
        val totalDays: Int,
        val stats: List<PrayerStats>,
    )

    /** One history row for backup export/import */
    @Serializable
    @Immutable
    data class PrayerHistoryRecord(
        val dateKey: String,
        val prayerId: String,
        val completed: Boolean,
        val isOnTime: Boolean,
    )

    /** Backup file payload */
    @Serializable
    @Immutable
    data class HistoryBackupPayload(
        val version: Int = 1,
        val appVersion: String = "",
        val exportedAt: Long = System.currentTimeMillis(),
        val totalRecords: Int = 0,
        val history: List<PrayerHistoryRecord> = emptyList(),
    )
}
