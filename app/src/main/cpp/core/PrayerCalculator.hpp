// Computes prayer windows for a civil date, plus enum <-> storage-key conversions

#ifndef WAQT_PRAYER_CALCULATOR_HPP
#define WAQT_PRAYER_CALCULATOR_HPP

#include "DateKey.hpp"
#include "Models.hpp"
#include <string>

namespace waqt {

class PrayerCalculator {
public:
    /** Start and end of all five prayers for the given civil date at the preference's location */
    static PrayerTimes calculatePrayerTimes(CivilDate date, const PreferenceSettings& prefs);

    static CalculationMethod parseCalculationMethod(const std::string& key);
    static const char* calculationMethodKey(CalculationMethod method);
    static Madhab parseMadhab(const std::string& key);
    static const char* madhabKey(Madhab madhab);
    static MaghribEndMode parseMaghribEndMode(const std::string& key);
    static const char* maghribEndModeKey(MaghribEndMode mode);
    static IshaEndMode parseIshaEndMode(const std::string& key);
    static const char* ishaEndModeKey(IshaEndMode mode);

private:
    /** Twilight angles implied by a calculation method */
    struct MethodParams {
        double fajrAngle;
        double ishaAngle;
        double ishaIntervalMinutes;  // > 0 means Isha = Maghrib + interval instead of an angle
    };

    /** Key solar events for one date, as UTC hours relative to that date's UTC midnight */
    struct SolarDay {
        double fajr;
        double sunrise;
        double transit;
        double asr;
        double sunset;
        double isha;
        double declination;
        double seventhOfNight;  // hours; 0 when the high latitude rule doesn't apply
    };

    static MethodParams methodParams(CalculationMethod method);
    static SolarDay computeSolarDay(CivilDate date, const PreferenceSettings& prefs, const MethodParams& params);
    static int64_t toEpoch(CivilDate date, double utcHours);
};

} // namespace waqt

#endif // WAQT_PRAYER_CALCULATOR_HPP
