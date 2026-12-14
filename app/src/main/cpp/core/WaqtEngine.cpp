// Main engine coordinating prayer math, Fajr-shifted days, persistence, and notification data

#include "WaqtEngine.hpp"
#include "NotificationGenerator.hpp"
#include "PrayerCalculator.hpp"

namespace waqt {

namespace {
    constexpr int NOTIFICATION_HORIZON_DAYS = 10;
}

WaqtEngine& WaqtEngine::getInstance() {
    static WaqtEngine instance;
    return instance;
}

bool WaqtEngine::initialize(const std::string& dbPath) {
    std::lock_guard<std::mutex> lock(m_mutex);
    m_prefsCache.reset();
    return m_database.open(dbPath);
}

const PreferenceSettings& WaqtEngine::prefs() {
    if (!m_prefsCache) m_prefsCache = m_database.getPreferences();
    return *m_prefsCache;
}

void WaqtEngine::setLocation(double latitude, double longitude) {
    std::lock_guard<std::mutex> lock(m_mutex);
    m_database.setPreference(PrefKey::LATITUDE, std::to_string(latitude));
    m_database.setPreference(PrefKey::LONGITUDE, std::to_string(longitude));
    m_database.setPreference(PrefKey::HAS_LOCATION, "true");
    m_prefsCache.reset();
}

PreferenceSettings WaqtEngine::getPreferences() {
    std::lock_guard<std::mutex> lock(m_mutex);
    return prefs();
}

void WaqtEngine::updatePreference(const std::string& key, const std::string& value) {
    std::lock_guard<std::mutex> lock(m_mutex);
    m_database.setPreference(key, value);
    m_prefsCache.reset();
}

PrayerTimes WaqtEngine::timesForDay(CivilDate day) {
    if (!prefs().hasLocation) return PrayerTimes{};
    return PrayerCalculator::calculatePrayerTimes(day, prefs());
}

CivilDate WaqtEngine::logicalDayOf(int64_t nowUnixTimestampSec) {
    CivilDate calendarDay = DateKey::localDateOf(nowUnixTimestampSec);
    if (!prefs().hasLocation) return calendarDay;
    PrayerTimes times = PrayerCalculator::calculatePrayerTimes(calendarDay, prefs());
    int64_t fajr = times[static_cast<int>(Prayer::Fajr)].start;
    // A day runs until the next Fajr, so the early hours still belong to yesterday
    return (nowUnixTimestampSec < fajr) ? DateKey::addDays(calendarDay, -1) : calendarDay;
}

UIHomeState WaqtEngine::getUIHomeState(int64_t nowUnixTimestampSec, int dayOffset) {
    std::lock_guard<std::mutex> lock(m_mutex);
    CivilDate day = DateKey::addDays(logicalDayOf(nowUnixTimestampSec), dayOffset);
    std::string dateKey = DateKey::format(day);
    PrayerTimes times = timesForDay(day);
    DayStatus status = m_database.getStatusesForDate(dateKey);

    UIHomeState state;
    state.dateKey = dateKey;
    state.showStartTime = prefs().showStartTime;
    state.showEndTime = prefs().showEndTime;
    for (Prayer prayer : ALL_PRAYERS) {
        int index = static_cast<int>(prayer);
        state.prayers[index] = {prayer, times[index], status[index]};
        bool windowKnown = times[index].start > 0 && times[index].end > 0;
        if (dayOffset == 0 && windowKnown && times[index].start <= nowUnixTimestampSec && nowUnixTimestampSec < times[index].end) {
            state.currentPrayerIndex = index;
        }
    }
    return state;
}

bool WaqtEngine::setPrayerCompleted(const std::string& dateKey, const std::string& prayerId, bool completed, int64_t nowUnixTimestampSec) {
    std::lock_guard<std::mutex> lock(m_mutex);
    auto prayer = parsePrayer(prayerId);
    auto day = DateKey::parse(dateKey);
    if (!prayer || !day) return false;

    bool onTime = false;
    if (completed) {
        const PrayerWindow& window = timesForDay(*day)[static_cast<int>(*prayer)];
        onTime = window.start > 0 && window.start <= nowUnixTimestampSec && nowUnixTimestampSec <= window.end;
    }
    m_database.setPrayerStatus(dateKey, *prayer, completed, onTime);
    return true;
}

bool WaqtEngine::markPrayerOnTime(const std::string& dateKey, const std::string& prayerId) {
    std::lock_guard<std::mutex> lock(m_mutex);
    auto prayer = parsePrayer(prayerId);
    if (!prayer || !DateKey::parse(dateKey)) return false;
    m_database.setPrayerStatus(dateKey, *prayer, true, true);
    return true;
}

StreakGridData WaqtEngine::getRangeGridData(const std::string& startDateKey, const std::string& endDateKey) {
    std::lock_guard<std::mutex> lock(m_mutex);
    auto start = DateKey::parse(startDateKey);
    auto end = DateKey::parse(endDateKey);
    if (!start || !end) return StreakGridData{};
    return m_database.getRangeGridData(*start, *end);
}

HistoryStatsData WaqtEngine::getRangeStats(const std::string& startDateKey, const std::string& endDateKey, int64_t nowUnixTimestampSec) {
    std::lock_guard<std::mutex> lock(m_mutex);
    auto start = DateKey::parse(startDateKey);
    auto end = DateKey::parse(endDateKey);
    if (!start || !end) return HistoryStatsData{};
    return m_database.getRangeStats(*start, *end, logicalDayOf(nowUnixTimestampSec));
}

void WaqtEngine::deleteAllHistory() {
    std::lock_guard<std::mutex> lock(m_mutex);
    m_database.deleteAllHistory();
}

std::vector<PrayerHistoryRecord> WaqtEngine::getAllHistory() {
    std::lock_guard<std::mutex> lock(m_mutex);
    return m_database.getAllHistory();
}

bool WaqtEngine::replaceAllHistory(const std::vector<PrayerHistoryRecord>& records) {
    std::lock_guard<std::mutex> lock(m_mutex);
    return m_database.replaceAllHistory(records);
}

std::vector<NotificationIntent> WaqtEngine::getNotificationSchedule(int64_t nowUnixTimestampSec) {
    std::lock_guard<std::mutex> lock(m_mutex);
    if (!prefs().hasLocation) return {};
    CivilDate firstDay = logicalDayOf(nowUnixTimestampSec);
    CivilDate lastDay = DateKey::addDays(firstDay, NOTIFICATION_HORIZON_DAYS - 1);
    auto statuses = m_database.getStatusesInRange(DateKey::format(firstDay), DateKey::format(lastDay));
    return NotificationGenerator::generateSchedule(nowUnixTimestampSec, firstDay, NOTIFICATION_HORIZON_DAYS, prefs(), statuses);
}

OptionPreviews WaqtEngine::getOptionPreviews(int64_t nowUnixTimestampSec) {
    std::lock_guard<std::mutex> lock(m_mutex);
    OptionPreviews previews;
    if (!prefs().hasLocation) return previews;   // all zeros: Kotlin shows labels without times
    CivilDate today = logicalDayOf(nowUnixTimestampSec);

    // Each preview recalculates today with exactly one setting swapped out
    auto timesWith = [&](auto&& modify) {
        PreferenceSettings variant = prefs();
        modify(variant);
        return PrayerCalculator::calculatePrayerTimes(today, variant);
    };

    const MaghribEndMode maghribModes[] = {
        MaghribEndMode::TiedToIsha, MaghribEndMode::RedTwilight, MaghribEndMode::WhiteTwilight, MaghribEndMode::FixedMinutes
    };
    for (int i = 0; i < 4; ++i) {
        previews.maghribEnd[i] = timesWith([&](PreferenceSettings& p) { p.maghribEndMode = maghribModes[i]; })[static_cast<int>(Prayer::Maghrib)].end;
    }

    const IshaEndMode ishaModes[] = {
        IshaEndMode::IslamicMidnight, IshaEndMode::FirstThird, IshaEndMode::AstronomicalMidnight, IshaEndMode::FajrStart
    };
    for (int i = 0; i < 4; ++i) {
        previews.ishaEnd[i] = timesWith([&](PreferenceSettings& p) { p.ishaEndMode = ishaModes[i]; })[static_cast<int>(Prayer::Isha)].end;
    }

    const Madhab madhabs[] = {Madhab::Shafi, Madhab::Hanafi};
    for (int i = 0; i < 2; ++i) {
        previews.asrStartByMadhab[i] = timesWith([&](PreferenceSettings& p) { p.madhab = madhabs[i]; })[static_cast<int>(Prayer::Asr)].start;
    }

    for (int i = 0; i < CALCULATION_METHOD_COUNT; ++i) {
        PrayerTimes times = timesWith([&](PreferenceSettings& p) { p.calculationMethod = static_cast<CalculationMethod>(i); });
        previews.fajrByMethod[i] = times[static_cast<int>(Prayer::Fajr)].start;
        previews.ishaByMethod[i] = times[static_cast<int>(Prayer::Isha)].start;
    }
    return previews;
}

} // namespace waqt
