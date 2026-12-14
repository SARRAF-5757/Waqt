// Astronomical and trigonometric utilities for prayer calculations

#include "AstronomicalMath.hpp"
#include <algorithm>
#include <cmath>
#include <numbers>

// Reference: Jean Meeus, Astronomical Algorithms (1991), chapters 7, 12, 22, 25, 28

namespace waqt {

constexpr double PI = std::numbers::pi;

double AstronomicalMath::degreesToRadians(double deg) { return deg * PI / 180.0; }

double AstronomicalMath::radiansToDegrees(double rad) { return rad * 180.0 / PI; }

double AstronomicalMath::normalizeAngle(double deg) {
    double b = deg - 360.0 * std::floor(deg / 360.0);
    if (b < 0.0) b += 360.0;
    return b;
}

/** Julian Day (days since 4713 BC) - Meeus chapter 7 */
double AstronomicalMath::calculateJulianDay(int year, int month, int day, double hoursUtc) {
    if (month <= 2) {
        year -= 1;
        month += 12;
    }
    double A = std::floor(year / 100.0);
    double B = 2.0 - A + std::floor(A / 4.0);
    double dayFraction = day + (hoursUtc / 24.0);
    return std::floor(365.25 * (year + 4716.0)) + std::floor(30.6001 * (month + 1.0)) + dayFraction + B - 1524.5;
}

/** Julian centuries (36525 days) since J2000 - Meeus chapter 12 */
double AstronomicalMath::calculateJulianCentury(double julianDay) {
    return (julianDay - 2451545.0) / 36525.0;
}

/** Geometric mean longitude of the sun - Meeus eq 25.2 */
double AstronomicalMath::calculateSunMeanLongitude(double T) {
    return normalizeAngle(280.46646 + 36000.76983 * T + 0.0003032 * T * T);
}

/** Mean anomaly of the sun - Meeus eq 25.3 */
double AstronomicalMath::calculateSunMeanAnomaly(double T) {
    return normalizeAngle(357.52911 + 35999.05029 * T - 0.0001537 * T * T);
}

/** Equation of center, correcting for the elliptical orbit - Meeus chapter 25 */
double AstronomicalMath::calculateSunEquationOfCenter(double T, double M) {
    double mRad = degreesToRadians(M);
    return (1.914602 - 0.004817 * T - 0.000014 * T * T) * std::sin(mRad)
         + (0.019993 - 0.000101 * T) * std::sin(2.0 * mRad)
         + 0.000289 * std::sin(3.0 * mRad);
}

/** Apparent longitude, corrected for nutation and aberration - Meeus chapter 25 */
double AstronomicalMath::calculateSunApparentLongitude(double T, double trueLongitude) {
    double omega = 125.04 - 1934.136 * T;
    return trueLongitude - 0.00569 - 0.00478 * std::sin(degreesToRadians(omega));
}

/** Mean obliquity of the ecliptic (Earth's axial tilt) - Meeus eq 22.2 */
double AstronomicalMath::calculateMeanObliquityOfEcliptic(double T) {
    double seconds = 21.448 - T * (46.8150 + T * (0.00059 - 0.001813 * T));
    return 23.0 + (26.0 + seconds / 60.0) / 60.0;
}

/** Obliquity corrected for nutation - Meeus chapter 25 */
double AstronomicalMath::calculateObliquityCorrection(double T, double meanObliquity) {
    double omega = 125.04 - 1934.136 * T;
    return meanObliquity + 0.00256 * std::cos(degreesToRadians(omega));
}

/** Sun's declination in degrees */
double AstronomicalMath::calculateSunDeclination(double T) {
    double L0 = calculateSunMeanLongitude(T);
    double M = calculateSunMeanAnomaly(T);
    double C = calculateSunEquationOfCenter(T, M);
    double apparentLongitude = calculateSunApparentLongitude(T, L0 + C);
    double obliquity = calculateObliquityCorrection(T, calculateMeanObliquityOfEcliptic(T));

    double sinDec = std::sin(degreesToRadians(obliquity)) * std::sin(degreesToRadians(apparentLongitude));
    return radiansToDegrees(std::asin(sinDec));
}

/** Equation of time in minutes (solar time minus mean clock time) - Meeus chapter 28 */
double AstronomicalMath::calculateEquationOfTime(double T) {
    double L0 = calculateSunMeanLongitude(T);
    double M = calculateSunMeanAnomaly(T);
    double obliquity = calculateObliquityCorrection(T, calculateMeanObliquityOfEcliptic(T));

    double eRad = degreesToRadians(obliquity);
    double y = std::tan(eRad / 2.0) * std::tan(eRad / 2.0);
    double l0Rad = degreesToRadians(L0);
    double mRad = degreesToRadians(M);
    double ecc = 0.016708634 - T * (0.000042037 + 0.0000001267 * T);

    double eot = y * std::sin(2.0 * l0Rad)
               - 2.0 * ecc * std::sin(mRad)
               + 4.0 * ecc * y * std::sin(mRad) * std::cos(2.0 * l0Rad)
               - 0.5 * y * y * std::sin(4.0 * l0Rad)
               - 1.25 * ecc * ecc * std::sin(2.0 * mRad);

    return radiansToDegrees(eot) * 4.0;  // 4 minutes per degree
}

/** UTC hour of solar noon */
double AstronomicalMath::calculateSolarTransit(double longitude, double equationOfTime) {
    return 12.0 - (longitude / 15.0) - (equationOfTime / 60.0);
}

/** cos(H) = (sin(angle) - sin(lat) * sin(dec)) / (cos(lat) * cos(dec)) */
double AstronomicalMath::cosHourAngle(double angle, double latitude, double declination) {
    double latRad = degreesToRadians(latitude);
    double decRad = degreesToRadians(declination);
    double angRad = degreesToRadians(angle);
    return (std::sin(angRad) - std::sin(latRad) * std::sin(decRad)) / (std::cos(latRad) * std::cos(decRad));
}

std::optional<double> AstronomicalMath::calculateHourAngle(double angle, double latitude, double declination) {
    double cosH = cosHourAngle(angle, latitude, declination);
    if (std::isnan(cosH) || cosH > 1.0 || cosH < -1.0) return std::nullopt;  // sun never reaches this altitude
    return radiansToDegrees(std::acos(cosH)) / 15.0;
}

double AstronomicalMath::calculateHourAngleClamped(double angle, double latitude, double declination) {
    double cosH = cosHourAngle(angle, latitude, declination);
    if (std::isnan(cosH)) cosH = 1.0;
    cosH = std::clamp(cosH, -1.0, 1.0);
    return radiansToDegrees(std::acos(cosH)) / 15.0;
}

/** Asr occurs when shadow length = shadowFactor + shadow at noon */
double AstronomicalMath::calculateAsrHourAngle(int shadowFactor, double latitude, double declination) {
    double deltaLatRad = degreesToRadians(std::abs(latitude - declination));
    double arccot = std::atan(1.0 / (shadowFactor + std::tan(deltaLatRad)));
    return calculateHourAngleClamped(radiansToDegrees(arccot), latitude, declination);
}

} // namespace waqt
