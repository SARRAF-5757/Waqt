// Civil date helpers for YYYY-MM-DD date keys, built on C++20 chrono calendars

#ifndef WAQT_DATE_KEY_HPP
#define WAQT_DATE_KEY_HPP

#include <chrono>
#include <cstdint>
#include <cstdio>
#include <ctime>
#include <optional>
#include <string>

namespace waqt {

/** A calendar date with no time zone attached */
struct CivilDate {
    int year{1970};
    int month{1};
    int day{1};

    bool operator==(const CivilDate& other) const = default;
    auto operator<=>(const CivilDate& other) const = default;
};

namespace DateKey {

/** Converts to the chrono calendar type (assumes a valid date) */
inline std::chrono::year_month_day toYmd(CivilDate date) {
    return std::chrono::year_month_day{
        std::chrono::year{date.year},
        std::chrono::month{static_cast<unsigned>(date.month)},
        std::chrono::day{static_cast<unsigned>(date.day)}
    };
}

/** Converts from the chrono calendar type */
inline CivilDate fromYmd(std::chrono::year_month_day ymd) {
    return CivilDate{
        static_cast<int>(ymd.year()),
        static_cast<int>(static_cast<unsigned>(ymd.month())),
        static_cast<int>(static_cast<unsigned>(ymd.day()))
    };
}

/** Formats as "YYYY-MM-DD" */
inline std::string format(CivilDate date) {
    char buffer[16];
    std::snprintf(buffer, sizeof(buffer), "%04d-%02d-%02d", date.year, date.month, date.day);
    return buffer;
}

/** Parses "YYYY-MM-DD"; returns nullopt for malformed or impossible dates */
inline std::optional<CivilDate> parse(const std::string& key) {
    int year = 0, month = 0, day = 0;
    if (key.size() != 10 || std::sscanf(key.c_str(), "%4d-%2d-%2d", &year, &month, &day) != 3) {
        return std::nullopt;
    }
    CivilDate date{year, month, day};
    if (!toYmd(date).ok()) return std::nullopt;
    return date;
}

/** Shifts a date by a number of days (negative allowed) */
inline CivilDate addDays(CivilDate date, int days) {
    std::chrono::sys_days sys = std::chrono::sys_days{toYmd(date)} + std::chrono::days{days};
    return fromYmd(std::chrono::year_month_day{sys});
}

/** Number of days from `from` to `to` (positive when `to` is later) */
inline int daysBetween(CivilDate from, CivilDate to) {
    auto diff = std::chrono::sys_days{toYmd(to)} - std::chrono::sys_days{toYmd(from)};
    return static_cast<int>(diff.count());
}

/** UNIX seconds at 00:00 UTC on the given date */
inline int64_t utcMidnightSeconds(CivilDate date) {
    auto sinceEpoch = std::chrono::sys_days{toYmd(date)}.time_since_epoch();
    return std::chrono::duration_cast<std::chrono::seconds>(sinceEpoch).count();
}

/** The local civil date (device time zone) that contains the given UNIX timestamp */
inline CivilDate localDateOf(int64_t unixSeconds) {
    std::time_t t = static_cast<std::time_t>(unixSeconds);
    std::tm local{};
    if (!localtime_r(&t, &local)) return CivilDate{};
    return CivilDate{local.tm_year + 1900, local.tm_mon + 1, local.tm_mday};
}

} // namespace DateKey
} // namespace waqt

#endif // WAQT_DATE_KEY_HPP
