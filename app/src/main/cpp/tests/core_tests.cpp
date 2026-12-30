// Dependency-free regression tests for the Waqt C++ core (run on the desktop, see CMakeLists.txt)

#include "AstronomicalMath.hpp"
#include "DateKey.hpp"
#include "Models.hpp"
#include "NotificationGenerator.hpp"
#include "PrayerCalculator.hpp"
#include "WaqtEngine.hpp"

#include <cstdio>
#include <cstdlib>
#include <ctime>
#include <string>

using namespace waqt;

static int g_failures = 0;
static int g_checks = 0;

#define CHECK(condition)                                                              \
    do {                                                                              \
        ++g_checks;                                                                   \
        if (!(condition)) {                                                           \
            ++g_failures;                                                             \
            std::printf("FAIL %s:%d  %s\n", __FILE__, __LINE__, #condition);          \
        }                                                                             \
    } while (0)

#define CHECK_EQ(a, b) CHECK((a) == (b))

namespace {

/** Reference location: New York City, ISNA angles, Shafi Asr */
PreferenceSettings newYorkPrefs() {
    PreferenceSettings prefs;
    prefs.latitude = 40.7128;
    prefs.longitude = -74.0060;
    prefs.hasLocation = true;
    prefs.calculationMethod = CalculationMethod::NorthAmerica;
    prefs.madhab = Madhab::Shafi;
    prefs.maghribEndMode = MaghribEndMode::TiedToIsha;
    return prefs;
}

/** UNIX seconds for a UTC wall-clock moment */
int64_t utc(int year, int month, int day, int hour, int minute) {
    return DateKey::utcMidnightSeconds({year, month, day}) + hour * 3600 + minute * 60;
}

/** UNIX seconds for a New York (EST, UTC-5) wall-clock moment in November */
int64_t newYorkNovember(int day, int hour, int minute) {
    return utc(2026, 11, day, hour + 5, minute);
}

int index(Prayer prayer) { return static_cast<int>(prayer); }

void testDateKey() {
    CHECK_EQ(DateKey::format({2026, 11, 14}), "2026-11-14");
    CHECK_EQ(DateKey::format({2026, 1, 5}), "2026-01-05");

    auto parsed = DateKey::parse("2026-11-14");
    CHECK(parsed.has_value());
    CHECK(parsed && *parsed == (CivilDate{2026, 11, 14}));
    CHECK(!DateKey::parse("2026-13-99").has_value());
    CHECK(!DateKey::parse("invalid-date").has_value());
    CHECK(!DateKey::parse("2026-02-30").has_value());

    CHECK_EQ(DateKey::addDays({2026, 11, 14}, -1), (CivilDate{2026, 11, 13}));
    CHECK_EQ(DateKey::addDays({2026, 12, 31}, 1), (CivilDate{2027, 1, 1}));
    CHECK_EQ(DateKey::addDays({2024, 3, 1}, -1), (CivilDate{2024, 2, 29}));
    CHECK_EQ(DateKey::daysBetween({2026, 11, 9}, {2026, 11, 15}), 6);
    CHECK_EQ(DateKey::localDateOf(newYorkNovember(14, 0, 30)), (CivilDate{2026, 11, 14}));
}

void testPrayerTimesOrdering() {
    PrayerTimes times = PrayerCalculator::calculatePrayerTimes({2026, 11, 14}, newYorkPrefs());
    const PrayerWindow& fajr = times[index(Prayer::Fajr)];
    const PrayerWindow& dhuhr = times[index(Prayer::Dhuhr)];
    const PrayerWindow& asr = times[index(Prayer::Asr)];
    const PrayerWindow& maghrib = times[index(Prayer::Maghrib)];
    const PrayerWindow& isha = times[index(Prayer::Isha)];

    CHECK(fajr.start < fajr.end);           // Fajr before sunrise
    CHECK(fajr.end < dhuhr.start);          // sunrise before noon
    CHECK_EQ(dhuhr.end, asr.start);
    CHECK_EQ(asr.end, maghrib.start);
    CHECK_EQ(maghrib.end, isha.start);      // default: Maghrib ends at Isha
    CHECK(isha.start < isha.end);
    CHECK(isha.end > maghrib.start);

    // Solar noon in New York mid-November is about 11:41 local (16:41 UTC); allow a generous window
    CHECK(dhuhr.start > utc(2026, 11, 14, 16, 25));
    CHECK(dhuhr.start < utc(2026, 11, 14, 17, 10));

    // Islamic midnight falls between Maghrib and the next day's Fajr
    PrayerTimes tomorrow = PrayerCalculator::calculatePrayerTimes({2026, 11, 15}, newYorkPrefs());
    CHECK(isha.end > maghrib.start);
    CHECK(isha.end < tomorrow[index(Prayer::Fajr)].start);
}

void testEquatorEquinoxSunrise() {
    PreferenceSettings prefs;
    prefs.latitude = 0.0;
    prefs.longitude = 0.0;
    prefs.hasLocation = true;
    PrayerTimes times = PrayerCalculator::calculatePrayerTimes({2026, 3, 20}, prefs);

    int64_t sunrise = times[index(Prayer::Fajr)].end;
    int64_t sunset = times[index(Prayer::Asr)].end;
    CHECK(sunrise > utc(2026, 3, 20, 5, 50));
    CHECK(sunrise < utc(2026, 3, 20, 6, 10));
    int64_t dayLengthMinutes = (sunset - sunrise) / 60;
    CHECK(dayLengthMinutes > 12 * 60 - 10);
    CHECK(dayLengthMinutes < 12 * 60 + 15);
}

void testHourAngleHighLatitude() {
    // Midsummer at 70 degrees north: the sun never gets 18 degrees below the horizon
    CHECK(!AstronomicalMath::calculateHourAngle(-18.0, 70.0, 23.4).has_value());
    CHECK(AstronomicalMath::calculateHourAngle(-18.0, 40.0, 0.0).has_value());
    double clamped = AstronomicalMath::calculateHourAngleClamped(-18.0, 70.0, 23.4);
    CHECK(clamped >= 0.0 && clamped <= 12.0);
}

void testMaghribEndFallsBackWhenTwilightNeverEnds() {
    PreferenceSettings prefs = newYorkPrefs();
    prefs.latitude = 70.0;
    prefs.maghribEndMode = MaghribEndMode::WhiteTwilight;
    prefs.maghribEndCustomMinutes = 60;
    PrayerTimes times = PrayerCalculator::calculatePrayerTimes({2026, 6, 21}, prefs);
    const PrayerWindow& maghrib = times[index(Prayer::Maghrib)];
    CHECK_EQ(maghrib.end - maghrib.start, 60 * 60);
}

/** Reviewer's case: London summer, default settings. Isha must have a real window before the next Fajr */
void testHighLatitudeSummerIsha() {
    PreferenceSettings prefs;   // default method, Islamic midnight, red twilight
    prefs.latitude = 51.5074;
    prefs.longitude = -0.1278;
    prefs.hasLocation = true;

    for (CivilDate date : {CivilDate{2026, 5, 20}, CivilDate{2026, 6, 21}}) {
        PrayerTimes times = PrayerCalculator::calculatePrayerTimes(date, prefs);
        PrayerTimes tomorrow = PrayerCalculator::calculatePrayerTimes(DateKey::addDays(date, 1), prefs);
        const PrayerWindow& maghrib = times[index(Prayer::Maghrib)];
        const PrayerWindow& isha = times[index(Prayer::Isha)];
        int64_t nextFajr = tomorrow[index(Prayer::Fajr)].start;

        CHECK(isha.end > isha.start);
        CHECK(isha.end <= nextFajr);
        CHECK(nextFajr - isha.start > 3 * 3600);                        // one seventh keeps Isha & Fajr hours apart
        CHECK(isha.start - maghrib.start <= 90 * 60);                   // at most a seventh of a ~7 hour night
        CHECK(maghrib.end > maghrib.start && maghrib.end <= isha.start);
    }

    // 21 June: Isha 22:24 BST (21:24 UTC), a seventh of the night after sunset, give or take a few minutes
    PrayerTimes midsummer = PrayerCalculator::calculatePrayerTimes({2026, 6, 21}, prefs);
    int64_t ishaStart = midsummer[index(Prayer::Isha)].start;
    CHECK(ishaStart > utc(2026, 6, 21, 21, 15) && ishaStart < utc(2026, 6, 21, 21, 35));
}

void testEnumKeysRoundTrip() {
    CHECK_EQ(PrayerCalculator::parseCalculationMethod(PrayerCalculator::calculationMethodKey(CalculationMethod::Tehran)), CalculationMethod::Tehran);
    CHECK_EQ(PrayerCalculator::parseCalculationMethod("garbage"), CalculationMethod::MoonsightingCommittee);
    CHECK_EQ(PrayerCalculator::parseMaghribEndMode("FIXED_MINUTES"), MaghribEndMode::FixedMinutes);
    CHECK_EQ(PrayerCalculator::parseIshaEndMode("FAJR_START"), IshaEndMode::FajrStart);
    CHECK(parsePrayer("Isha").has_value());
    CHECK(!parsePrayer("Tahajjud").has_value());
    CHECK_EQ(std::string(prayerId(Prayer::Maghrib)), "Maghrib");
}

/** Engine-level tests share one in-memory database */
WaqtEngine& freshEngine() {
    WaqtEngine& engine = WaqtEngine::getInstance();
    engine.initialize(":memory:");
    engine.setLocation(40.7128, -74.0060);
    engine.updatePreference(PrefKey::CALCULATION_METHOD, "NorthAmerica");
    engine.updatePreference(PrefKey::MADHAB, "shafi");
    engine.updatePreference(PrefKey::END_TIME_OFFSET, "15");
    return engine;
}

void testFajrShiftedDateKey() {
    WaqtEngine& engine = freshEngine();
    CHECK_EQ(engine.getUIHomeState(newYorkNovember(14, 0, 30)).dateKey, "2026-11-13");   // before Fajr: still the 13th
    CHECK_EQ(engine.getUIHomeState(newYorkNovember(14, 9, 0)).dateKey, "2026-11-14");
    CHECK_EQ(engine.getUIHomeState(newYorkNovember(14, 23, 59)).dateKey, "2026-11-14");
    CHECK_EQ(engine.getUIHomeState(newYorkNovember(14, 9, 0), -1).dateKey, "2026-11-13");
}

void testCurrentPrayerIndex() {
    WaqtEngine& engine = freshEngine();
    CHECK_EQ(engine.getUIHomeState(newYorkNovember(14, 13, 0)).currentPrayerIndex, index(Prayer::Dhuhr));
    CHECK_EQ(engine.getUIHomeState(newYorkNovember(14, 9, 0)).currentPrayerIndex, -1);   // between sunrise and Dhuhr
    CHECK_EQ(engine.getUIHomeState(newYorkNovember(14, 13, 0), -1).currentPrayerIndex, -1);
}

void testNotificationsAfterMidnightUseTheRightDay() {
    WaqtEngine& engine = freshEngine();
    int64_t now = newYorkNovember(14, 0, 30);
    for (Prayer prayer : ALL_PRAYERS) {
        engine.setPrayerCompleted("2026-11-13", prayerId(prayer), true, now);
    }

    auto schedule = engine.getNotificationSchedule(now);
    bool hasFajrFor14th = false;
    bool hasAnythingFor13th = false;
    for (const auto& intent : schedule) {
        if (intent.dateKey == "2026-11-14" && intent.prayer == Prayer::Fajr && !intent.isEndWarning) hasFajrFor14th = true;
        if (intent.dateKey == "2026-11-13") hasAnythingFor13th = true;
        CHECK(intent.triggerTimestampSec > now);
    }
    CHECK(hasFajrFor14th);
    CHECK(!hasAnythingFor13th);
    CHECK(schedule.size() >= 90);   // 10 days x 5 prayers x 2 minus the completed day and nothing else
    for (size_t i = 1; i < schedule.size(); ++i) {
        CHECK(schedule[i - 1].triggerTimestampSec <= schedule[i].triggerTimestampSec);
    }
}

void testCompletedPrayersAreNotNotified() {
    WaqtEngine& engine = freshEngine();
    int64_t now = newYorkNovember(14, 9, 0);
    engine.setPrayerCompleted("2026-11-14", "Dhuhr", true, now);
    for (const auto& intent : engine.getNotificationSchedule(now)) {
        CHECK(!(intent.dateKey == "2026-11-14" && intent.prayer == Prayer::Dhuhr));
    }
}

void testOnTimeDecision() {
    WaqtEngine& engine = freshEngine();
    engine.setPrayerCompleted("2026-11-14", "Dhuhr", true, newYorkNovember(14, 13, 0));
    CHECK(engine.getUIHomeState(newYorkNovember(14, 13, 0)).prayers[index(Prayer::Dhuhr)].status.onTime);

    engine.setPrayerCompleted("2026-11-14", "Fajr", true, newYorkNovember(14, 13, 0));   // logged late
    CHECK(engine.getUIHomeState(newYorkNovember(14, 13, 0)).prayers[index(Prayer::Fajr)].status.completed);
    CHECK(!engine.getUIHomeState(newYorkNovember(14, 13, 0)).prayers[index(Prayer::Fajr)].status.onTime);

    engine.markPrayerOnTime("2026-11-14", "Fajr");
    CHECK(engine.getUIHomeState(newYorkNovember(14, 13, 0)).prayers[index(Prayer::Fajr)].status.onTime);

    CHECK(!engine.setPrayerCompleted("2026-11-14", "Tahajjud", true, 0));
    CHECK(!engine.setPrayerCompleted("not-a-date", "Fajr", true, 0));
}

void testStatsDoNotCountFutureDaysAsMissed() {
    WaqtEngine& engine = freshEngine();
    int64_t now = newYorkNovember(14, 9, 0);
    engine.setPrayerCompleted("2026-11-10", "Fajr", true, now);
    HistoryStatsData stats = engine.getRangeStats("2026-11-09", "2026-11-15", now);
    CHECK_EQ(stats.totalDays, 7);
    const PrayerStats& fajr = stats.stats[index(Prayer::Fajr)];
    CHECK_EQ(fajr.lateCount, 1);
    CHECK_EQ(fajr.onTimeCount, 0);
    CHECK_EQ(fajr.missedCount, 5);   // Nov 9..14 elapsed (6 days) minus one completed
    CHECK_EQ(stats.stats[index(Prayer::Isha)].missedCount, 6);
}

void testGridData() {
    WaqtEngine& engine = freshEngine();
    engine.markPrayerOnTime("2026-11-10", "Asr");
    StreakGridData grid = engine.getRangeGridData("2026-11-09", "2026-11-15");
    CHECK_EQ(grid.totalDays, 7);
    CHECK(grid.streaks[index(Prayer::Asr)].completionGrid[1]);
    CHECK(grid.streaks[index(Prayer::Asr)].onTimeGrid[1]);
    CHECK(!grid.streaks[index(Prayer::Asr)].completionGrid[0]);
    CHECK_EQ(engine.getRangeGridData("bad", "2026-11-15").totalDays, 0);
}

void testPreferenceParsingIsSafe() {
    WaqtEngine& engine = freshEngine();
    engine.updatePreference(PrefKey::END_TIME_OFFSET, "abc");
    engine.updatePreference(PrefKey::LATITUDE, "");
    engine.updatePreference(PrefKey::MAGHRIB_END_CUSTOM_MINUTES, "12x");
    PreferenceSettings prefs = engine.getPreferences();
    CHECK_EQ(prefs.endTimeOffset, 15);
    CHECK_EQ(prefs.latitude, 0.0);
    CHECK_EQ(prefs.maghribEndCustomMinutes, 90);

    engine.updatePreference(PrefKey::END_TIME_OFFSET, "30");
    CHECK_EQ(engine.getPreferences().endTimeOffset, 30);

    // The font file name is stored verbatim; empty means "system font"
    CHECK(engine.getPreferences().fontFile.empty());
    engine.updatePreference(PrefKey::FONT_FILE, "Inter-Regular.ttf");
    CHECK_EQ(engine.getPreferences().fontFile, std::string("Inter-Regular.ttf"));
    engine.updatePreference(PrefKey::FONT_FILE, "");
    CHECK(engine.getPreferences().fontFile.empty());

    // The Waqt logo is the default; the legacy icon is opt-in
    CHECK(!engine.getPreferences().legacyIcon);
    engine.updatePreference(PrefKey::LEGACY_ICON, "true");
    CHECK(engine.getPreferences().legacyIcon);
    engine.updatePreference(PrefKey::LEGACY_ICON, "garbage");
    CHECK(!engine.getPreferences().legacyIcon);
}

void testBackupRoundTrip() {
    WaqtEngine& engine = freshEngine();
    std::vector<PrayerHistoryRecord> records = {
        {"2026-11-01", "Fajr", true, true},
        {"2026-11-01", "Tahajjud", true, true},     // unknown prayer: skipped
        {"2026-13-40", "Isha", true, false},        // bad date: skipped
        {"2026-11-02", "Isha", true, false},
    };
    CHECK(engine.replaceAllHistory(records));
    auto stored = engine.getAllHistory();
    CHECK_EQ(stored.size(), 2u);
    engine.deleteAllHistory();
    CHECK(engine.getAllHistory().empty());
}

void testOptionPreviews() {
    WaqtEngine& engine = freshEngine();
    OptionPreviews previews = engine.getOptionPreviews(newYorkNovember(14, 9, 0));
    PrayerTimes times = PrayerCalculator::calculatePrayerTimes({2026, 11, 14}, engine.getPreferences());
    CHECK_EQ(previews.maghribEnd[0], times[index(Prayer::Isha)].start);        // tied to Isha
    CHECK_EQ(previews.ishaEnd[3], PrayerCalculator::calculatePrayerTimes({2026, 11, 15}, engine.getPreferences())[index(Prayer::Fajr)].start);
    CHECK(previews.ishaEnd[1] < previews.ishaEnd[0]);                           // first third before midnight
    for (int64_t value : previews.maghribEnd) CHECK(value > 0);

    // Hanafi Asr (shadow factor 2) is always later than Shafi Asr
    CHECK(previews.asrStartByMadhab[1] > previews.asrStartByMadhab[0]);
    CHECK_EQ(previews.asrStartByMadhab[0], times[index(Prayer::Asr)].start);   // engine is set to shafi

    // ISNA (15 degrees) gives a later Fajr than Muslim World League (18 degrees)
    int isna = static_cast<int>(CalculationMethod::NorthAmerica);
    int mwl = static_cast<int>(CalculationMethod::MuslimWorldLeague);
    CHECK(previews.fajrByMethod[isna] > previews.fajrByMethod[mwl]);
    CHECK_EQ(previews.fajrByMethod[isna], times[index(Prayer::Fajr)].start);
    for (int64_t value : previews.ishaByMethod) CHECK(value > 0);
}

void testDefaultMaghribEndIsRedTwilight() {
    WaqtEngine& engine = freshEngine();
    CHECK_EQ(engine.getPreferences().maghribEndMode, MaghribEndMode::RedTwilight);
    PrayerTimes times = PrayerCalculator::calculatePrayerTimes({2026, 11, 14}, engine.getPreferences());
    const PrayerWindow& maghrib = times[index(Prayer::Maghrib)];
    CHECK(maghrib.end > maghrib.start);
    CHECK(maghrib.end < times[index(Prayer::Isha)].start);   // 14 degrees comes before ISNA's 15-degree Isha
}

} // namespace

int main() {
    setenv("TZ", "America/New_York", 1);
    tzset();

    testDateKey();
    testPrayerTimesOrdering();
    testEquatorEquinoxSunrise();
    testHourAngleHighLatitude();
    testMaghribEndFallsBackWhenTwilightNeverEnds();
    testHighLatitudeSummerIsha();
    testEnumKeysRoundTrip();
    testFajrShiftedDateKey();
    testCurrentPrayerIndex();
    testNotificationsAfterMidnightUseTheRightDay();
    testCompletedPrayersAreNotNotified();
    testOnTimeDecision();
    testStatsDoNotCountFutureDaysAsMissed();
    testGridData();
    testPreferenceParsingIsSafe();
    testBackupRoundTrip();
    testOptionPreviews();
    testDefaultMaghribEndIsRedTwilight();

    std::printf("%d checks, %d failures\n", g_checks, g_failures);
    return g_failures == 0 ? 0 : 1;
}
