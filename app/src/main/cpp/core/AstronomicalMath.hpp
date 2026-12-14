// Astronomical and trigonometric utilities for prayer calculations

#ifndef WAQT_ASTRONOMICAL_MATH_HPP
#define WAQT_ASTRONOMICAL_MATH_HPP

#include <optional>

namespace waqt {

/** Solar position math based on Jean Meeus' Astronomical Algorithms */
class AstronomicalMath {
public:
    static double degreesToRadians(double deg);
    static double radiansToDegrees(double rad);
    static double normalizeAngle(double deg);

    /** Julian Day for a civil date at the given UTC hour */
    static double calculateJulianDay(int year, int month, int day, double hoursUtc = 0.0);
    /** Julian centuries since J2000 */
    static double calculateJulianCentury(double julianDay);

    /** Sun's declination in degrees for the given Julian century */
    static double calculateSunDeclination(double julianCentury);
    /** Equation of time in minutes */
    static double calculateEquationOfTime(double julianCentury);
    /** UTC hour of solar noon for a longitude */
    static double calculateSolarTransit(double longitude, double equationOfTime);

    /** Hours from solar noon until the sun reaches `angle` degrees; nullopt if it never does */
    static std::optional<double> calculateHourAngle(double angle, double latitude, double declination);
    /** Like calculateHourAngle but clamps impossible angles to 0 or 12 hours */
    static double calculateHourAngleClamped(double angle, double latitude, double declination);
    /** Hours from solar noon until the Asr shadow ratio is reached */
    static double calculateAsrHourAngle(int shadowFactor, double latitude, double declination);

private:
    static double calculateSunMeanLongitude(double julianCentury);
    static double calculateSunMeanAnomaly(double julianCentury);
    static double calculateSunEquationOfCenter(double julianCentury, double meanAnomaly);
    static double calculateSunApparentLongitude(double julianCentury, double trueLongitude);
    static double calculateMeanObliquityOfEcliptic(double julianCentury);
    static double calculateObliquityCorrection(double julianCentury, double meanObliquity);
    static double cosHourAngle(double angle, double latitude, double declination);
};

} // namespace waqt

#endif // WAQT_ASTRONOMICAL_MATH_HPP
