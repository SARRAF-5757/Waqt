// Main engine coordinating prayer math, Fajr-shifted days, persistence, and notification data

#ifndef WAQT_ENGINE_HPP
#define WAQT_ENGINE_HPP

#include "../storage/Database.hpp"
#include "DateKey.hpp"
#include "Models.hpp"
#include <mutex>
#include <optional>
#include <string>
#include <vector>

namespace waqt {

/** Thread-safe facade over the core; every public method takes the engine lock */
class WaqtEngine {
public:
    static WaqtEngine& getInstance();

    /** Opens the SQLite database at the given path */
    bool initialize(const std::string& dbPath);

    /** Stores the device coordinates and marks location as available */
    void setLocation(double latitude, double longitude);
    PreferenceSettings getPreferences();
    /** Writes one raw preference value and invalidates the cache */
    void updatePreference(const std::string& key, const std::string& value);

    /** Home screen state for the logical day `dayOffset` days from today */
    UIHomeState getUIHomeState(int64_t nowUnixTimestampSec, int dayOffset = 0);

    /** Marks a prayer complete/incomplete; "on time" is decided from that day's window and `now` */
    bool setPrayerCompleted(const std::string& dateKey, const std::string& prayerId, bool completed, int64_t nowUnixTimestampSec);
    /** Marks a prayer as completed on time regardless of the clock */
    bool markPrayerOnTime(const std::string& dateKey, const std::string& prayerId);

    StreakGridData getRangeGridData(const std::string& startDateKey, const std::string& endDateKey);
    /** Stats over a range; `now` identifies today so future days are not counted as missed */
    HistoryStatsData getRangeStats(const std::string& startDateKey, const std::string& endDateKey, int64_t nowUnixTimestampSec);

    void deleteAllHistory();
    std::vector<PrayerHistoryRecord> getAllHistory();
    bool replaceAllHistory(const std::vector<PrayerHistoryRecord>& records);

    /** Upcoming notifications for the next ten logical days, nearest first */
    std::vector<NotificationIntent> getNotificationSchedule(int64_t nowUnixTimestampSec);
    /** Today's projected times under every selectable end mode, madhab, and calculation method */
    OptionPreviews getOptionPreviews(int64_t nowUnixTimestampSec);

private:
    WaqtEngine() = default;
    WaqtEngine(const WaqtEngine&) = delete;
    WaqtEngine& operator=(const WaqtEngine&) = delete;

    std::mutex m_mutex;
    Database m_database;
    std::optional<PreferenceSettings> m_prefsCache;

    const PreferenceSettings& prefs();
    /** The logical (Fajr-shifted) day containing `now`: before Fajr belongs to the previous date */
    CivilDate logicalDayOf(int64_t nowUnixTimestampSec);
    /** Prayer windows for a logical day, or all zeros when no location is known */
    PrayerTimes timesForDay(CivilDate day);
};

} // namespace waqt

#endif // WAQT_ENGINE_HPP
