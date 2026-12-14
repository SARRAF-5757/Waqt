// Pure function producing the ordered list of upcoming prayer notifications

#ifndef WAQT_NOTIFICATION_GENERATOR_HPP
#define WAQT_NOTIFICATION_GENERATOR_HPP

#include "DateKey.hpp"
#include "Models.hpp"
#include <map>
#include <vector>

namespace waqt {

class NotificationGenerator {
public:
    /**
     * Builds start and end-warning notifications for `dayCount` logical days beginning at `firstDay`,
     * skipping prayers already completed according to `statusByDateKey`. Sorted by trigger time.
     */
    static std::vector<NotificationIntent> generateSchedule(
        int64_t nowUnixTimestampSec,
        CivilDate firstDay,
        int dayCount,
        const PreferenceSettings& prefs,
        const std::map<std::string, DayStatus>& statusByDateKey
    );
};

} // namespace waqt

#endif // WAQT_NOTIFICATION_GENERATOR_HPP
