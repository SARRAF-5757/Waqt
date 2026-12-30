// Computes prayer windows for a civil date, plus enum <-> storage-key conversions

#include "PrayerCalculator.hpp"
#include "AstronomicalMath.hpp"
#include <algorithm>
#include <cmath>

namespace waqt {

namespace {
    constexpr double SUNRISE_SUNSET_ANGLE = -0.8333;  // refraction + half the solar disc
    constexpr double RED_TWILIGHT_ANGLE = 14.0;
    constexpr double WHITE_TWILIGHT_ANGLE = 18.0;
    constexpr double HIGH_LATITUDE = 48.0;   // from here up, summer twilight can last all night
}

CalculationMethod PrayerCalculator::parseCalculationMethod(const std::string& key) {
    if (key == "MuslimWorldLeague") return CalculationMethod::MuslimWorldLeague;
    if (key == "Egyptian") return CalculationMethod::Egyptian;
    if (key == "Karachi") return CalculationMethod::Karachi;
    if (key == "UmmAlQura") return CalculationMethod::UmmAlQura;
    if (key == "Dubai") return CalculationMethod::Dubai;
    if (key == "NorthAmerica") return CalculationMethod::NorthAmerica;
    if (key == "Kuwait") return CalculationMethod::Kuwait;
    if (key == "Qatar") return CalculationMethod::Qatar;
    if (key == "Singapore") return CalculationMethod::Singapore;
    if (key == "Turkey") return CalculationMethod::Turkey;
    if (key == "Tehran") return CalculationMethod::Tehran;
    return CalculationMethod::MoonsightingCommittee;
}

const char* PrayerCalculator::calculationMethodKey(CalculationMethod method) {
    switch (method) {
        case CalculationMethod::MuslimWorldLeague: return "MuslimWorldLeague";
        case CalculationMethod::Egyptian: return "Egyptian";
        case CalculationMethod::Karachi: return "Karachi";
        case CalculationMethod::UmmAlQura: return "UmmAlQura";
        case CalculationMethod::Dubai: return "Dubai";
        case CalculationMethod::NorthAmerica: return "NorthAmerica";
        case CalculationMethod::Kuwait: return "Kuwait";
        case CalculationMethod::Qatar: return "Qatar";
        case CalculationMethod::Singapore: return "Singapore";
        case CalculationMethod::Turkey: return "Turkey";
        case CalculationMethod::Tehran: return "Tehran";
        case CalculationMethod::MoonsightingCommittee: break;
    }
    return "MoonsightingCommittee";
}

Madhab PrayerCalculator::parseMadhab(const std::string& key) {
    return key == "hanafi" ? Madhab::Hanafi : Madhab::Shafi;
}

const char* PrayerCalculator::madhabKey(Madhab madhab) {
    return madhab == Madhab::Hanafi ? "hanafi" : "shafi";
}

MaghribEndMode PrayerCalculator::parseMaghribEndMode(const std::string& key) {
    if (key == "RED_TWILIGHT") return MaghribEndMode::RedTwilight;
    if (key == "WHITE_TWILIGHT") return MaghribEndMode::WhiteTwilight;
    if (key == "FIXED_MINUTES") return MaghribEndMode::FixedMinutes;
    return MaghribEndMode::TiedToIsha;
}

const char* PrayerCalculator::maghribEndModeKey(MaghribEndMode mode) {
    switch (mode) {
        case MaghribEndMode::RedTwilight: return "RED_TWILIGHT";
        case MaghribEndMode::WhiteTwilight: return "WHITE_TWILIGHT";
        case MaghribEndMode::FixedMinutes: return "FIXED_MINUTES";
        case MaghribEndMode::TiedToIsha: break;
    }
    return "TIED_TO_ISHA";
}

IshaEndMode PrayerCalculator::parseIshaEndMode(const std::string& key) {
    if (key == "FIRST_THIRD") return IshaEndMode::FirstThird;
    if (key == "ASTRONOMICAL_MIDNIGHT") return IshaEndMode::AstronomicalMidnight;
    if (key == "FAJR_START") return IshaEndMode::FajrStart;
    return IshaEndMode::IslamicMidnight;
}

const char* PrayerCalculator::ishaEndModeKey(IshaEndMode mode) {
    switch (mode) {
        case IshaEndMode::FirstThird: return "FIRST_THIRD";
        case IshaEndMode::AstronomicalMidnight: return "ASTRONOMICAL_MIDNIGHT";
        case IshaEndMode::FajrStart: return "FAJR_START";
        case IshaEndMode::IslamicMidnight: break;
    }
    return "ISLAMIC_MIDNIGHT";
}

/** Twilight angles per method (Umm Al-Qura and Qatar use a fixed Isha interval) */
PrayerCalculator::MethodParams PrayerCalculator::methodParams(CalculationMethod method) {
    switch (method) {
        case CalculationMethod::MuslimWorldLeague: return {18.0, 17.0, 0.0};
        case CalculationMethod::Egyptian: return {19.5, 17.5, 0.0};
        case CalculationMethod::Karachi: return {18.0, 18.0, 0.0};
        case CalculationMethod::UmmAlQura: return {18.5, 0.0, 90.0};
        case CalculationMethod::Dubai: return {18.2, 18.2, 0.0};
        case CalculationMethod::NorthAmerica: return {15.0, 15.0, 0.0};
        case CalculationMethod::Kuwait: return {18.0, 17.5, 0.0};
        case CalculationMethod::Qatar: return {18.0, 0.0, 90.0};
        case CalculationMethod::Singapore: return {20.0, 18.0, 0.0};
        case CalculationMethod::Turkey: return {18.0, 17.0, 0.0};
        case CalculationMethod::Tehran: return {17.7, 14.0, 0.0};
        case CalculationMethod::MoonsightingCommittee: break;
    }
    return {18.0, 18.0, 0.0};
}

/** Solar events for one date; hours may fall outside 0..24 and are resolved by toEpoch */
PrayerCalculator::SolarDay PrayerCalculator::computeSolarDay(CivilDate date, const PreferenceSettings& prefs, const MethodParams& params) {
    double julianDay = AstronomicalMath::calculateJulianDay(date.year, date.month, date.day, 12.0);
    double T = AstronomicalMath::calculateJulianCentury(julianDay);
    double declination = AstronomicalMath::calculateSunDeclination(T);
    double eot = AstronomicalMath::calculateEquationOfTime(T);
    double transit = AstronomicalMath::calculateSolarTransit(prefs.longitude, eot);

    double lat = prefs.latitude;
    double horizonHourAngle = AstronomicalMath::calculateHourAngleClamped(SUNRISE_SUNSET_ANGLE, lat, declination);
    int shadowFactor = (prefs.madhab == Madhab::Hanafi) ? 2 : 1;

    SolarDay day{};
    day.declination = declination;
    day.transit = transit;
    day.fajr = transit - AstronomicalMath::calculateHourAngleClamped(-params.fajrAngle, lat, declination);
    day.sunrise = transit - horizonHourAngle;
    day.asr = transit + AstronomicalMath::calculateAsrHourAngle(shadowFactor, lat, declination);
    day.sunset = transit + horizonHourAngle;
    if (params.ishaIntervalMinutes > 0.0) {
        day.isha = day.sunset + params.ishaIntervalMinutes / 60.0;
    } else {
        day.isha = transit + AstronomicalMath::calculateHourAngleClamped(-params.ishaAngle, lat, declination);
    }

    //# High latitude rule - one seventh of the night
    // Isha starts at most a seventh of the night after sunset, Fajr at most a seventh before sunrise.
    // Skipped where the sun doesn't set or rise at all (polar day & night).
    day.seventhOfNight = 0.0;
    bool sunSetsAndRises = AstronomicalMath::calculateHourAngle(SUNRISE_SUNSET_ANGLE, lat, declination).has_value();
    if (std::abs(lat) >= HIGH_LATITUDE && sunSetsAndRises) {
        double night = 24.0 - (day.sunset - day.sunrise);
        day.seventhOfNight = night / 7.0;
        day.isha = std::min(day.isha, day.sunset + day.seventhOfNight);
        day.fajr = std::max(day.fajr, day.sunrise - day.seventhOfNight);
    }
    return day;
}

/** UTC midnight of the date plus fractional hours (negative or > 24 simply roll over) */
int64_t PrayerCalculator::toEpoch(CivilDate date, double utcHours) {
    return DateKey::utcMidnightSeconds(date) + static_cast<int64_t>(std::llround(utcHours * 3600.0));
}

PrayerTimes PrayerCalculator::calculatePrayerTimes(CivilDate date, const PreferenceSettings& prefs) {
    MethodParams params = methodParams(prefs.calculationMethod);
    SolarDay today = computeSolarDay(date, prefs, params);
    CivilDate tomorrowDate = DateKey::addDays(date, 1);
    SolarDay tomorrow = computeSolarDay(tomorrowDate, prefs, params);

    int64_t fajr = toEpoch(date, today.fajr);
    int64_t sunrise = toEpoch(date, today.sunrise);
    int64_t dhuhr = toEpoch(date, today.transit);
    int64_t asr = toEpoch(date, today.asr);
    int64_t maghrib = toEpoch(date, today.sunset);
    int64_t isha = toEpoch(date, today.isha);
    int64_t nextFajr = toEpoch(tomorrowDate, tomorrow.fajr);
    int64_t nextSunrise = toEpoch(tomorrowDate, tomorrow.sunrise);

    // Maghrib end: twilight modes fall back to fixed minutes when the sun never reaches the angle
    int64_t maghribEnd = isha;
    int64_t fixedMaghribEnd = maghrib + static_cast<int64_t>(prefs.maghribEndCustomMinutes) * 60;
    switch (prefs.maghribEndMode) {
        case MaghribEndMode::FixedMinutes:
            maghribEnd = fixedMaghribEnd;
            break;
        case MaghribEndMode::RedTwilight:
        case MaghribEndMode::WhiteTwilight: {
            double angle = (prefs.maghribEndMode == MaghribEndMode::RedTwilight) ? RED_TWILIGHT_ANGLE : WHITE_TWILIGHT_ANGLE;
            auto hourAngle = AstronomicalMath::calculateHourAngle(-angle, prefs.latitude, today.declination);
            if (today.seventhOfNight > 0.0) {
                // same cap as Isha, so Maghrib doesn't jump to fixed minutes the night twilight stops ending
                double capped = today.sunset + today.seventhOfNight;
                maghribEnd = toEpoch(date, hourAngle ? std::min(today.transit + *hourAngle, capped) : capped);
            } else {
                maghribEnd = hourAngle ? toEpoch(date, today.transit + *hourAngle) : fixedMaghribEnd;
            }
            break;
        }
        case MaghribEndMode::TiedToIsha:
            break;
    }
    if (today.seventhOfNight > 0.0) maghribEnd = std::min(maghribEnd, nextFajr);   // ex. fixed minutes in a short night

    int64_t ishaEnd = 0;
    switch (prefs.ishaEndMode) {
        case IshaEndMode::AstronomicalMidnight: ishaEnd = maghrib + (nextSunrise - maghrib) / 2; break;
        case IshaEndMode::FirstThird: ishaEnd = maghrib + (nextFajr - maghrib) / 3; break;
        case IshaEndMode::FajrStart: ishaEnd = nextFajr; break;
        case IshaEndMode::IslamicMidnight: ishaEnd = maghrib + (nextFajr - maghrib) / 2; break;
    }
    if (ishaEnd <= isha) ishaEnd = nextFajr;   // chosen end comes before the start in short nights; Isha stays valid until Fajr

    PrayerTimes times{};
    times[static_cast<int>(Prayer::Fajr)] = {fajr, sunrise};
    times[static_cast<int>(Prayer::Dhuhr)] = {dhuhr, asr};
    times[static_cast<int>(Prayer::Asr)] = {asr, maghrib};
    times[static_cast<int>(Prayer::Maghrib)] = {maghrib, maghribEnd};
    times[static_cast<int>(Prayer::Isha)] = {isha, ishaEnd};
    return times;
}

} // namespace waqt
