// SQLite persistence for preferences and prayer history

#include "Database.hpp"
#include "../core/PrayerCalculator.hpp"
#include "sqlite3.h"
#include <algorithm>
#include <cstdlib>

namespace waqt {

namespace {

/** Single source of truth for preference defaults */
namespace Defaults {
    constexpr bool SHOW_START_TIME = true;
    constexpr bool SHOW_END_TIME = true;
    constexpr const char* CALCULATION_METHOD = "MoonsightingCommittee";
    constexpr const char* MADHAB = "shafi";
    constexpr const char* THEME_COLOR = "dynamic";
    constexpr int END_TIME_OFFSET = 15;
    constexpr const char* HISTORY_MAJOR_VIEW = "MATRIX";
    constexpr const char* HISTORY_GRANULARITY = "MAX_DAYS";
    constexpr const char* MAGHRIB_END_MODE = "RED_TWILIGHT";
    constexpr int MAGHRIB_END_CUSTOM_MINUTES = 90;
    constexpr const char* ISHA_END_MODE = "ISLAMIC_MIDNIGHT";
    constexpr bool ONE_HAND_MODE = false;
    constexpr const char* FONT_FILE = "";
    constexpr bool LEGACY_ICON = false;
}

/** Reads a value or the default when the key is missing */
std::string valueOr(const std::map<std::string, std::string>& map, const char* key, const std::string& fallback) {
    auto it = map.find(key);
    return it == map.end() ? fallback : it->second;
}

/** Parses an int, falling back when the text is not a complete number */
int parseIntOr(const std::string& text, int fallback) {
    if (text.empty()) return fallback;
    char* end = nullptr;
    long value = std::strtol(text.c_str(), &end, 10);
    return (end && *end == '\0') ? static_cast<int>(value) : fallback;
}

/** Parses a double, falling back when the text is not a complete number */
double parseDoubleOr(const std::string& text, double fallback) {
    if (text.empty()) return fallback;
    char* end = nullptr;
    double value = std::strtod(text.c_str(), &end);
    return (end && *end == '\0') ? value : fallback;
}

/** Copies a nullable SQLite text column into a std::string */
std::string columnText(sqlite3_stmt* stmt, int column) {
    const unsigned char* text = sqlite3_column_text(stmt, column);
    return text ? reinterpret_cast<const char*>(text) : "";
}

/** RAII wrapper so every prepared statement is finalized */
struct Statement {
    sqlite3_stmt* stmt{nullptr};
    Statement(sqlite3* db, const char* sql) {
        if (db) sqlite3_prepare_v2(db, sql, -1, &stmt, nullptr);
    }
    ~Statement() { if (stmt) sqlite3_finalize(stmt); }
    bool ok() const { return stmt != nullptr; }
    void bindText(int index, const std::string& value) { sqlite3_bind_text(stmt, index, value.c_str(), -1, SQLITE_TRANSIENT); }
    void bindInt(int index, int value) { sqlite3_bind_int(stmt, index, value); }
    bool step() { return sqlite3_step(stmt) == SQLITE_ROW; }
    bool done() { return sqlite3_step(stmt) == SQLITE_DONE; }
};

} // namespace

Database::~Database() { close(); }

void Database::execute(const char* sql) {
    if (!m_db) return;
    char* errorMessage = nullptr;
    sqlite3_exec(m_db, sql, nullptr, nullptr, &errorMessage);
    if (errorMessage) sqlite3_free(errorMessage);
}

void Database::createTables() {
    execute("CREATE TABLE IF NOT EXISTS preferences (key TEXT PRIMARY KEY, value TEXT);");
    execute("CREATE TABLE IF NOT EXISTS history ("
            "  date_key TEXT, prayer_id TEXT, completed INTEGER, is_on_time INTEGER DEFAULT 0,"
            "  PRIMARY KEY (date_key, prayer_id));");
    execute("PRAGMA user_version = 1;");
}

bool Database::open(const std::string& dbPath) {
    close();
    if (sqlite3_open(dbPath.c_str(), &m_db) != SQLITE_OK) {
        close();
        return false;
    }
    createTables();
    return true;
}

void Database::close() {
    if (m_db) {
        sqlite3_close(m_db);
        m_db = nullptr;
    }
}

std::map<std::string, std::string> Database::loadAllPreferences() {
    std::map<std::string, std::string> values;
    Statement query(m_db, "SELECT key, value FROM preferences;");
    while (query.ok() && query.step()) {
        values[columnText(query.stmt, 0)] = columnText(query.stmt, 1);
    }
    return values;
}

PreferenceSettings Database::getPreferences() {
    auto raw = loadAllPreferences();
    PreferenceSettings prefs;
    prefs.showStartTime = valueOr(raw, PrefKey::SHOW_START_TIME, Defaults::SHOW_START_TIME ? "true" : "false") == "true";
    prefs.showEndTime = valueOr(raw, PrefKey::SHOW_END_TIME, Defaults::SHOW_END_TIME ? "true" : "false") == "true";
    prefs.calculationMethod = PrayerCalculator::parseCalculationMethod(valueOr(raw, PrefKey::CALCULATION_METHOD, Defaults::CALCULATION_METHOD));
    prefs.madhab = PrayerCalculator::parseMadhab(valueOr(raw, PrefKey::MADHAB, Defaults::MADHAB));
    prefs.themeColor = valueOr(raw, PrefKey::THEME_COLOR, Defaults::THEME_COLOR);
    prefs.endTimeOffset = parseIntOr(valueOr(raw, PrefKey::END_TIME_OFFSET, ""), Defaults::END_TIME_OFFSET);
    prefs.latitude = parseDoubleOr(valueOr(raw, PrefKey::LATITUDE, ""), 0.0);
    prefs.longitude = parseDoubleOr(valueOr(raw, PrefKey::LONGITUDE, ""), 0.0);
    prefs.hasLocation = valueOr(raw, PrefKey::HAS_LOCATION, "false") == "true";
    prefs.historyMajorView = valueOr(raw, PrefKey::HISTORY_MAJOR_VIEW, Defaults::HISTORY_MAJOR_VIEW);
    prefs.historyGranularity = valueOr(raw, PrefKey::HISTORY_GRANULARITY, Defaults::HISTORY_GRANULARITY);
    prefs.maghribEndMode = PrayerCalculator::parseMaghribEndMode(valueOr(raw, PrefKey::MAGHRIB_END_MODE, Defaults::MAGHRIB_END_MODE));
    prefs.maghribEndCustomMinutes = parseIntOr(valueOr(raw, PrefKey::MAGHRIB_END_CUSTOM_MINUTES, ""), Defaults::MAGHRIB_END_CUSTOM_MINUTES);
    prefs.ishaEndMode = PrayerCalculator::parseIshaEndMode(valueOr(raw, PrefKey::ISHA_END_MODE, Defaults::ISHA_END_MODE));
    prefs.oneHandMode = valueOr(raw, PrefKey::ONE_HAND_MODE, Defaults::ONE_HAND_MODE ? "true" : "false") == "true";
    prefs.fontFile = valueOr(raw, PrefKey::FONT_FILE, Defaults::FONT_FILE);
    prefs.legacyIcon = valueOr(raw, PrefKey::LEGACY_ICON, Defaults::LEGACY_ICON ? "true" : "false") == "true";
    return prefs;
}

void Database::setPreference(const std::string& key, const std::string& value) {
    Statement upsert(m_db, "INSERT OR REPLACE INTO preferences (key, value) VALUES (?, ?);");
    if (!upsert.ok()) return;
    upsert.bindText(1, key);
    upsert.bindText(2, value);
    upsert.done();
}

DayStatus Database::getStatusesForDate(const std::string& dateKey) {
    DayStatus status{};
    Statement query(m_db, "SELECT prayer_id, completed, is_on_time FROM history WHERE date_key = ?;");
    if (!query.ok()) return status;
    query.bindText(1, dateKey);
    while (query.step()) {
        auto prayer = parsePrayer(columnText(query.stmt, 0));
        if (!prayer) continue;
        status[static_cast<int>(*prayer)] = {
            sqlite3_column_int(query.stmt, 1) != 0,
            sqlite3_column_int(query.stmt, 2) != 0
        };
    }
    return status;
}

std::map<std::string, DayStatus> Database::getStatusesInRange(const std::string& startKey, const std::string& endKey) {
    std::map<std::string, DayStatus> result;
    Statement query(m_db, "SELECT date_key, prayer_id, completed, is_on_time FROM history WHERE date_key >= ? AND date_key <= ?;");
    if (!query.ok()) return result;
    query.bindText(1, startKey);
    query.bindText(2, endKey);
    while (query.step()) {
        auto prayer = parsePrayer(columnText(query.stmt, 1));
        if (!prayer) continue;
        result[columnText(query.stmt, 0)][static_cast<int>(*prayer)] = {
            sqlite3_column_int(query.stmt, 2) != 0,
            sqlite3_column_int(query.stmt, 3) != 0
        };
    }
    return result;
}

void Database::setPrayerStatus(const std::string& dateKey, Prayer prayer, bool completed, bool onTime) {
    Statement upsert(m_db, "INSERT OR REPLACE INTO history (date_key, prayer_id, completed, is_on_time) VALUES (?, ?, ?, ?);");
    if (!upsert.ok()) return;
    upsert.bindText(1, dateKey);
    upsert.bindText(2, prayerId(prayer));
    upsert.bindInt(3, completed ? 1 : 0);
    upsert.bindInt(4, onTime ? 1 : 0);
    upsert.done();
}

StreakGridData Database::getRangeGridData(CivilDate start, CivilDate end) {
    StreakGridData grid;
    int numDays = DateKey::daysBetween(start, end) + 1;
    if (numDays <= 0 || numDays > 3660) return grid;
    grid.totalDays = numDays;

    auto statuses = getStatusesInRange(DateKey::format(start), DateKey::format(end));

    for (Prayer prayer : ALL_PRAYERS) {
        PrayerStreak& streak = grid.streaks[static_cast<int>(prayer)];
        streak.prayer = prayer;
        streak.completionGrid.assign(numDays, false);
        streak.onTimeGrid.assign(numDays, false);
    }
    for (int i = 0; i < numDays; ++i) {
        auto found = statuses.find(DateKey::format(DateKey::addDays(start, i)));
        if (found == statuses.end()) continue;
        for (Prayer prayer : ALL_PRAYERS) {
            int index = static_cast<int>(prayer);
            grid.streaks[index].completionGrid[i] = found->second[index].completed;
            grid.streaks[index].onTimeGrid[i] = found->second[index].onTime;
        }
    }
    return grid;
}

HistoryStatsData Database::getRangeStats(CivilDate start, CivilDate end, CivilDate today) {
    HistoryStatsData data;
    int numDays = DateKey::daysBetween(start, end) + 1;
    if (numDays <= 0 || numDays > 3660) return data;
    data.totalDays = numDays;

    // Only days up to and including today can be "missed"
    CivilDate lastCountedDay = std::min(end, today);
    int elapsedDays = std::max(0, DateKey::daysBetween(start, lastCountedDay) + 1);

    std::string startKey = DateKey::format(start);
    std::string endKey = DateKey::format(end);
    for (Prayer prayer : ALL_PRAYERS) {
        PrayerStats& stats = data.stats[static_cast<int>(prayer)];
        stats.prayer = prayer;
        Statement query(m_db, "SELECT COUNT(*), COALESCE(SUM(is_on_time), 0) FROM history "
                              "WHERE prayer_id = ? AND completed = 1 AND date_key >= ? AND date_key <= ?;");
        if (!query.ok()) continue;
        query.bindText(1, prayerId(prayer));
        query.bindText(2, startKey);
        query.bindText(3, endKey);
        if (query.step()) {
            int completedCount = sqlite3_column_int(query.stmt, 0);
            stats.onTimeCount = sqlite3_column_int(query.stmt, 1);
            stats.lateCount = completedCount - stats.onTimeCount;
            stats.missedCount = std::max(0, elapsedDays - completedCount);
        }
    }
    return data;
}

void Database::deleteAllHistory() {
    execute("DELETE FROM history;");
}

std::vector<PrayerHistoryRecord> Database::getAllHistory() {
    std::vector<PrayerHistoryRecord> records;
    Statement query(m_db, "SELECT date_key, prayer_id, completed, is_on_time FROM history ORDER BY date_key ASC, prayer_id ASC;");
    while (query.ok() && query.step()) {
        records.push_back({
            columnText(query.stmt, 0),
            columnText(query.stmt, 1),
            sqlite3_column_int(query.stmt, 2) != 0,
            sqlite3_column_int(query.stmt, 3) != 0
        });
    }
    return records;
}

bool Database::replaceAllHistory(const std::vector<PrayerHistoryRecord>& records) {
    if (!m_db) return false;
    execute("BEGIN TRANSACTION;");
    execute("DELETE FROM history;");

    Statement insert(m_db, "INSERT OR REPLACE INTO history (date_key, prayer_id, completed, is_on_time) VALUES (?, ?, ?, ?);");
    bool success = insert.ok();
    for (const auto& record : records) {
        if (!success) break;
        if (!DateKey::parse(record.dateKey) || !parsePrayer(record.prayerId)) continue;
        insert.bindText(1, record.dateKey);
        insert.bindText(2, record.prayerId);
        insert.bindInt(3, record.completed ? 1 : 0);
        insert.bindInt(4, record.isOnTime ? 1 : 0);
        success = insert.done();
        sqlite3_reset(insert.stmt);
    }

    execute(success ? "COMMIT;" : "ROLLBACK;");
    return success;
}

} // namespace waqt
