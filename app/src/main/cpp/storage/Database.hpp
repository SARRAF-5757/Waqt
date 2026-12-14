// SQLite persistence for preferences and prayer history

#ifndef WAQT_DATABASE_HPP
#define WAQT_DATABASE_HPP

#include "../core/DateKey.hpp"
#include "../core/Models.hpp"
#include <map>
#include <string>
#include <vector>

struct sqlite3;

namespace waqt {

class Database {
public:
    Database() = default;
    ~Database();
    Database(const Database&) = delete;
    Database& operator=(const Database&) = delete;

    /** Opens (creating if needed) the database file and ensures the schema exists */
    bool open(const std::string& dbPath);
    void close();

    /** Loads every stored preference, applies defaults, and parses typed fields safely */
    PreferenceSettings getPreferences();
    /** Writes one raw preference value */
    void setPreference(const std::string& key, const std::string& value);

    /** Completion records for one logical day */
    DayStatus getStatusesForDate(const std::string& dateKey);
    /** Completion records for every day in [start, end] that has at least one row */
    std::map<std::string, DayStatus> getStatusesInRange(const std::string& startKey, const std::string& endKey);
    /** Upserts one prayer's completion record */
    void setPrayerStatus(const std::string& dateKey, Prayer prayer, bool completed, bool onTime);

    /** Per-day completion grids for every prayer over [start, end] */
    StreakGridData getRangeGridData(CivilDate start, CivilDate end);
    /** On-time / late / missed counts over [start, end]; days after `today` are not counted as missed */
    HistoryStatsData getRangeStats(CivilDate start, CivilDate end, CivilDate today);

    void deleteAllHistory();
    std::vector<PrayerHistoryRecord> getAllHistory();
    /** Replaces all history rows in one transaction; rows with unknown prayer IDs or dates are skipped */
    bool replaceAllHistory(const std::vector<PrayerHistoryRecord>& records);

private:
    sqlite3* m_db{nullptr};

    void createTables();
    std::map<std::string, std::string> loadAllPreferences();
    void execute(const char* sql);
};

} // namespace waqt

#endif // WAQT_DATABASE_HPP
