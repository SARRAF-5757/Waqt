// Pure function producing the ordered list of upcoming prayer notifications

#include "NotificationGenerator.hpp"
#include "PrayerCalculator.hpp"
#include <algorithm>

namespace waqt {

std::vector<NotificationIntent> NotificationGenerator::generateSchedule(
    int64_t nowUnixTimestampSec,
    CivilDate firstDay,
    int dayCount,
    const PreferenceSettings& prefs,
    const std::map<std::string, DayStatus>& statusByDateKey
) {
    std::vector<NotificationIntent> schedule;
    int offsetMinutes = prefs.endTimeOffset;

    for (int dayOffset = 0; dayOffset < dayCount; ++dayOffset) {
        // The logical day and the calendar day of its prayer times are the same date
        CivilDate day = DateKey::addDays(firstDay, dayOffset);
        std::string dateKey = DateKey::format(day);
        PrayerTimes times = PrayerCalculator::calculatePrayerTimes(day, prefs);

        DayStatus status{};
        auto found = statusByDateKey.find(dateKey);
        if (found != statusByDateKey.end()) status = found->second;

        for (Prayer prayer : ALL_PRAYERS) {
            int index = static_cast<int>(prayer);
            if (status[index].completed) continue;

            const PrayerWindow& window = times[index];
            if (window.start > nowUnixTimestampSec) {
                schedule.push_back({prayer, false, 0, window.start, dateKey});
            }
            if (window.end > 0 && offsetMinutes > 0) {
                int64_t warnAt = window.end - static_cast<int64_t>(offsetMinutes) * 60;
                if (warnAt > nowUnixTimestampSec && warnAt >= window.start) {
                    schedule.push_back({prayer, true, offsetMinutes, warnAt, dateKey});
                }
            }
        }
    }

    std::sort(schedule.begin(), schedule.end(), [](const NotificationIntent& a, const NotificationIntent& b) {
        return a.triggerTimestampSec < b.triggerTimestampSec;
    });
    return schedule;
}

} // namespace waqt
