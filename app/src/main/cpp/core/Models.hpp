// Data models and enums shared by the Waqt engine, storage, and bridge

#ifndef WAQT_MODELS_HPP
#define WAQT_MODELS_HPP

#include <array>
#include <cstdint>
#include <optional>
#include <string>
#include <vector>

namespace waqt {

/** The five daily prayers; the integer value is the stable index used in arrays and the UI */
enum class Prayer : int { Fajr = 0, Dhuhr = 1, Asr = 2, Maghrib = 3, Isha = 4 };

constexpr int PRAYER_COUNT = 5;

/** All prayers in canonical order */
constexpr std::array<Prayer, PRAYER_COUNT> ALL_PRAYERS = {
    Prayer::Fajr, Prayer::Dhuhr, Prayer::Asr, Prayer::Maghrib, Prayer::Isha
};

/** Stable storage identifier for a prayer (also the ID sent across the JNI bridge) */
inline const char* prayerId(Prayer prayer) {
    static constexpr const char* IDS[PRAYER_COUNT] = {"Fajr", "Dhuhr", "Asr", "Maghrib", "Isha"};
    return IDS[static_cast<int>(prayer)];
}

/** Parses a storage identifier back into a Prayer, or nullopt for unknown IDs */
inline std::optional<Prayer> parsePrayer(const std::string& id) {
    for (Prayer prayer : ALL_PRAYERS) {
        if (id == prayerId(prayer)) return prayer;
    }
    return std::nullopt;
}

/** Standard prayer time calculation methods */
enum class CalculationMethod {
    MoonsightingCommittee, MuslimWorldLeague, Egyptian, Karachi, UmmAlQura, Dubai,
    NorthAmerica, Kuwait, Qatar, Singapore, Turkey, Tehran
};

/** Asr shadow-ratio convention */
enum class Madhab { Shafi, Hanafi };

/** How the end of Maghrib is determined */
enum class MaghribEndMode { TiedToIsha, RedTwilight, WhiteTwilight, FixedMinutes };

/** How the end of Isha is determined */
enum class IshaEndMode { IslamicMidnight, FirstThird, AstronomicalMidnight, FajrStart };

/** Preference keys as stored in the SQLite key-value table (shared with Kotlin) */
namespace PrefKey {
    inline constexpr const char* SHOW_START_TIME = "showStartTime";
    inline constexpr const char* SHOW_END_TIME = "showEndTime";
    inline constexpr const char* CALCULATION_METHOD = "calculationMethod";
    inline constexpr const char* MADHAB = "madhab";
    inline constexpr const char* THEME_COLOR = "themeColor";
    inline constexpr const char* END_TIME_OFFSET = "endTimeOffset";
    inline constexpr const char* LATITUDE = "latitude";
    inline constexpr const char* LONGITUDE = "longitude";
    inline constexpr const char* HAS_LOCATION = "hasLocation";
    inline constexpr const char* HISTORY_MAJOR_VIEW = "historyMajorView";
    inline constexpr const char* HISTORY_GRANULARITY = "historyGranularity";
    inline constexpr const char* MAGHRIB_END_MODE = "maghribEndMode";
    inline constexpr const char* MAGHRIB_END_CUSTOM_MINUTES = "maghribEndCustomMinutes";
    inline constexpr const char* ISHA_END_MODE = "ishaEndMode";
    inline constexpr const char* ONE_HAND_MODE = "oneHandMode";
    inline constexpr const char* FONT_FILE = "fontFile";
    inline constexpr const char* LEGACY_ICON = "legacyIcon";
}

/** Typed user settings. String fields are opaque UI keys the core never interprets */
struct PreferenceSettings {
    bool showStartTime{true};
    bool showEndTime{true};
    CalculationMethod calculationMethod{CalculationMethod::MoonsightingCommittee};
    Madhab madhab{Madhab::Shafi};
    std::string themeColor;
    int endTimeOffset{15};
    double latitude{0.0};
    double longitude{0.0};
    bool hasLocation{false};
    std::string historyMajorView;
    std::string historyGranularity;
    MaghribEndMode maghribEndMode{MaghribEndMode::RedTwilight};
    int maghribEndCustomMinutes{90};
    IshaEndMode ishaEndMode{IshaEndMode::IslamicMidnight};
    bool oneHandMode{false};
    std::string fontFile;   // file name inside the app's fonts directory; empty = system font
    bool legacyIcon{false};   // old logo for the launcher & in-app logo instead of the Waqt one
};

/** Start and end of one prayer window in UNIX seconds (0 when unknown) */
struct PrayerWindow {
    int64_t start{0};
    int64_t end{0};
};

/** Windows for all five prayers of one logical day, indexed by Prayer */
using PrayerTimes = std::array<PrayerWindow, PRAYER_COUNT>;

/** Completion record for one prayer */
struct PrayerStatus {
    bool completed{false};
    bool onTime{false};
};

/** Completion records for all five prayers of one logical day, indexed by Prayer */
using DayStatus = std::array<PrayerStatus, PRAYER_COUNT>;

/** A notification the Kotlin layer must schedule; Kotlin builds the text */
struct NotificationIntent {
    Prayer prayer{Prayer::Fajr};
    bool isEndWarning{false};
    int offsetMinutes{0};
    int64_t triggerTimestampSec{0};
    std::string dateKey;
};

/** One prayer's row in the home list */
struct UIPrayerItem {
    Prayer prayer{Prayer::Fajr};
    PrayerWindow window;
    PrayerStatus status;
};

/** Everything the Home screen needs for one logical day */
struct UIHomeState {
    std::string dateKey;
    std::array<UIPrayerItem, PRAYER_COUNT> prayers;
    bool showStartTime{true};
    bool showEndTime{true};
    int currentPrayerIndex{-1};  // index of the prayer whose window contains "now", or -1
};

/** Completion/on-time flags for one prayer over a consecutive day range */
struct PrayerStreak {
    Prayer prayer{Prayer::Fajr};
    std::vector<bool> completionGrid;
    std::vector<bool> onTimeGrid;
};

/** Grid data for all prayers over a date range */
struct StreakGridData {
    int totalDays{0};
    std::array<PrayerStreak, PRAYER_COUNT> streaks;
};

/** Aggregate counts for one prayer over a date range */
struct PrayerStats {
    Prayer prayer{Prayer::Fajr};
    int onTimeCount{0};
    int lateCount{0};
    int missedCount{0};
};

/** Aggregate counts for all prayers over a date range */
struct HistoryStatsData {
    int totalDays{0};
    std::array<PrayerStats, PRAYER_COUNT> stats;
};

/** Raw history row used for backup export/import */
struct PrayerHistoryRecord {
    std::string dateKey;
    std::string prayerId;
    bool completed{false};
    bool isOnTime{false};
};

constexpr int CALCULATION_METHOD_COUNT = 12;

/**
 * Projected times for today under every selectable option, so Settings can show
 * "what would this choice mean" next to each one. Arrays follow the enum order of
 * MaghribEndMode, IshaEndMode, Madhab, and CalculationMethod respectively.
 */
struct OptionPreviews {
    std::array<int64_t, 4> maghribEnd{};                              // end of Maghrib per MaghribEndMode
    std::array<int64_t, 4> ishaEnd{};                                 // end of Isha per IshaEndMode
    std::array<int64_t, 2> asrStartByMadhab{};                        // start of Asr for Shafi, Hanafi
    std::array<int64_t, CALCULATION_METHOD_COUNT> fajrByMethod{};     // start of Fajr per CalculationMethod
    std::array<int64_t, CALCULATION_METHOD_COUNT> ishaByMethod{};     // start of Isha per CalculationMethod
};

} // namespace waqt

#endif // WAQT_MODELS_HPP
