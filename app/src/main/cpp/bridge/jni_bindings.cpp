// JNI bridge between Kotlin and the C++ Waqt engine: marshals data only, no business logic

#include <jni.h>
#include "../core/PrayerCalculator.hpp"
#include "../core/WaqtEngine.hpp"
#include <array>
#include <cstdint>
#include <string>
#include <vector>

namespace {

/** Cached class and constructor handles, resolved once in JNI_OnLoad */
struct JniCache {
    jclass prayerItemClass;
    jmethodID prayerItemCons;
    jclass homeStateClass;
    jmethodID homeStateCons;
    jclass prefsSettingsClass;
    jmethodID prefsSettingsCons;
    jclass streakGridDataClass;
    jmethodID streakGridDataCons;
    jclass prayerStreakClass;
    jmethodID prayerStreakCons;
    jclass prayerStatsClass;
    jmethodID prayerStatsCons;
    jclass historyStatsDataClass;
    jmethodID historyStatsDataCons;
    jclass notificationIntentClass;
    jmethodID notificationIntentCons;
    jclass optionPreviewsClass;
    jmethodID optionPreviewsCons;
    jclass prayerHistoryRecordClass;
    jmethodID prayerHistoryRecordCons;
    jclass arrayListClass;
    jmethodID arrayListCons;
    jmethodID arrayListAdd;
} g_cache;

constexpr const char* MODELS_PREFIX = "io/github/sarraf5757/waqt/bridge/NativeModels$";

/** Copies a Java string into a std::string (empty when null) */
std::string toStdString(JNIEnv* env, jstring value) {
    if (!value) return "";
    const char* chars = env->GetStringUTFChars(value, nullptr);
    std::string result(chars ? chars : "");
    if (chars) env->ReleaseStringUTFChars(value, chars);
    return result;
}

jobject newArrayList(JNIEnv* env, jint capacity) {
    return env->NewObject(g_cache.arrayListClass, g_cache.arrayListCons, capacity);
}

/** Adds an item to an ArrayList and releases the item's local reference */
void addAndRelease(JNIEnv* env, jobject list, jobject item) {
    env->CallBooleanMethod(list, g_cache.arrayListAdd, item);
    env->DeleteLocalRef(item);
}

/** Copies a vector<bool> into a new Java boolean[] */
jbooleanArray toBooleanArray(JNIEnv* env, const std::vector<bool>& values) {
    jbooleanArray array = env->NewBooleanArray(static_cast<jsize>(values.size()));
    std::vector<jboolean> buffer(values.begin(), values.end());
    env->SetBooleanArrayRegion(array, 0, static_cast<jsize>(buffer.size()), buffer.data());
    return array;
}

/** Copies a fixed-size array of timestamps into a new Java long[] */
template <size_t N>
jlongArray toLongArray(JNIEnv* env, const std::array<int64_t, N>& values) {
    jlongArray array = env->NewLongArray(static_cast<jsize>(N));
    std::vector<jlong> buffer(values.begin(), values.end());
    env->SetLongArrayRegion(array, 0, static_cast<jsize>(N), buffer.data());
    return array;
}

/** Resolves a NativeModels inner class and its constructor; returns false if missing */
bool cacheModel(JNIEnv* env, const char* simpleName, const char* signature, jclass& outClass, jmethodID& outCons) {
    std::string name = std::string(MODELS_PREFIX) + simpleName;
    jclass local = env->FindClass(name.c_str());
    if (!local) return false;
    outCons = env->GetMethodID(local, "<init>", signature);
    outClass = static_cast<jclass>(env->NewGlobalRef(local));
    env->DeleteLocalRef(local);
    return outCons != nullptr;
}

} // namespace

extern "C" {

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void* /*reserved*/) {
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;

    jclass arrayListLocal = env->FindClass("java/util/ArrayList");
    if (!arrayListLocal) return JNI_ERR;
    g_cache.arrayListClass = static_cast<jclass>(env->NewGlobalRef(arrayListLocal));
    g_cache.arrayListCons = env->GetMethodID(g_cache.arrayListClass, "<init>", "(I)V");
    g_cache.arrayListAdd = env->GetMethodID(g_cache.arrayListClass, "add", "(Ljava/lang/Object;)Z");
    env->DeleteLocalRef(arrayListLocal);

    bool ok = true;
    ok &= cacheModel(env, "UIPrayerItem", "(Ljava/lang/String;JJZZ)V", g_cache.prayerItemClass, g_cache.prayerItemCons);
    ok &= cacheModel(env, "HomeState", "(Ljava/lang/String;Ljava/util/List;ZZI)V", g_cache.homeStateClass, g_cache.homeStateCons);
    ok &= cacheModel(env, "PreferenceSettings",
                     "(ZZLjava/lang/String;Ljava/lang/String;Ljava/lang/String;IDDZLjava/lang/String;Ljava/lang/String;Ljava/lang/String;ILjava/lang/String;ZLjava/lang/String;Z)V",
                     g_cache.prefsSettingsClass, g_cache.prefsSettingsCons);
    ok &= cacheModel(env, "StreakGridData", "(ILjava/util/List;)V", g_cache.streakGridDataClass, g_cache.streakGridDataCons);
    ok &= cacheModel(env, "PrayerStreak", "(Ljava/lang/String;[Z[Z)V", g_cache.prayerStreakClass, g_cache.prayerStreakCons);
    ok &= cacheModel(env, "PrayerStats", "(Ljava/lang/String;III)V", g_cache.prayerStatsClass, g_cache.prayerStatsCons);
    ok &= cacheModel(env, "HistoryStatsData", "(ILjava/util/List;)V", g_cache.historyStatsDataClass, g_cache.historyStatsDataCons);
    ok &= cacheModel(env, "NotificationIntent", "(Ljava/lang/String;ZIJLjava/lang/String;)V", g_cache.notificationIntentClass, g_cache.notificationIntentCons);
    ok &= cacheModel(env, "OptionPreviews", "([J[J[J[J[J)V", g_cache.optionPreviewsClass, g_cache.optionPreviewsCons);
    ok &= cacheModel(env, "PrayerHistoryRecord", "(Ljava/lang/String;Ljava/lang/String;ZZ)V", g_cache.prayerHistoryRecordClass, g_cache.prayerHistoryRecordCons);

    return ok ? JNI_VERSION_1_6 : JNI_ERR;
}

JNIEXPORT jboolean JNICALL
Java_io_github_sarraf5757_waqt_bridge_WaqtNativeBridge_nativeInitialize(JNIEnv* env, jobject /*thiz*/, jstring dbPath) {
    if (!dbPath) return JNI_FALSE;
    return waqt::WaqtEngine::getInstance().initialize(toStdString(env, dbPath)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_io_github_sarraf5757_waqt_bridge_WaqtNativeBridge_nativeUpdateLocation(JNIEnv* /*env*/, jobject /*thiz*/, jdouble lat, jdouble lng) {
    waqt::WaqtEngine::getInstance().setLocation(lat, lng);
}

/** Builds a Kotlin HomeState from the engine's UI state */
JNIEXPORT jobject JNICALL
Java_io_github_sarraf5757_waqt_bridge_WaqtNativeBridge_nativeGetHomeState(JNIEnv* env, jobject /*thiz*/, jlong nowSec, jint dayOffset) {
    waqt::UIHomeState state = waqt::WaqtEngine::getInstance().getUIHomeState(nowSec, dayOffset);

    jobject prayers = newArrayList(env, waqt::PRAYER_COUNT);
    for (const auto& item : state.prayers) {
        jstring id = env->NewStringUTF(waqt::prayerId(item.prayer));
        jobject prayerObj = env->NewObject(
            g_cache.prayerItemClass, g_cache.prayerItemCons,
            id,
            static_cast<jlong>(item.window.start),
            static_cast<jlong>(item.window.end),
            item.status.completed ? JNI_TRUE : JNI_FALSE,
            item.status.onTime ? JNI_TRUE : JNI_FALSE
        );
        env->DeleteLocalRef(id);
        addAndRelease(env, prayers, prayerObj);
    }

    jstring dateKey = env->NewStringUTF(state.dateKey.c_str());
    jobject result = env->NewObject(
        g_cache.homeStateClass, g_cache.homeStateCons,
        dateKey, prayers,
        state.showStartTime ? JNI_TRUE : JNI_FALSE,
        state.showEndTime ? JNI_TRUE : JNI_FALSE,
        static_cast<jint>(state.currentPrayerIndex)
    );
    env->DeleteLocalRef(dateKey);
    env->DeleteLocalRef(prayers);
    return result;
}

JNIEXPORT jboolean JNICALL
Java_io_github_sarraf5757_waqt_bridge_WaqtNativeBridge_nativeSetPrayerCompleted(
    JNIEnv* env, jobject /*thiz*/, jstring dateKey, jstring prayerId, jboolean completed, jlong nowSec
) {
    bool ok = waqt::WaqtEngine::getInstance().setPrayerCompleted(
        toStdString(env, dateKey), toStdString(env, prayerId), completed == JNI_TRUE, nowSec);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_io_github_sarraf5757_waqt_bridge_WaqtNativeBridge_nativeMarkPrayerOnTime(JNIEnv* env, jobject /*thiz*/, jstring dateKey, jstring prayerId) {
    bool ok = waqt::WaqtEngine::getInstance().markPrayerOnTime(toStdString(env, dateKey), toStdString(env, prayerId));
    return ok ? JNI_TRUE : JNI_FALSE;
}

/** Builds a Kotlin PreferenceSettings; enums are sent as their storage keys */
JNIEXPORT jobject JNICALL
Java_io_github_sarraf5757_waqt_bridge_WaqtNativeBridge_nativeGetPreferences(JNIEnv* env, jobject /*thiz*/) {
    waqt::PreferenceSettings prefs = waqt::WaqtEngine::getInstance().getPreferences();

    jstring method = env->NewStringUTF(waqt::PrayerCalculator::calculationMethodKey(prefs.calculationMethod));
    jstring madhab = env->NewStringUTF(waqt::PrayerCalculator::madhabKey(prefs.madhab));
    jstring theme = env->NewStringUTF(prefs.themeColor.c_str());
    jstring majorView = env->NewStringUTF(prefs.historyMajorView.c_str());
    jstring granularity = env->NewStringUTF(prefs.historyGranularity.c_str());
    jstring maghribMode = env->NewStringUTF(waqt::PrayerCalculator::maghribEndModeKey(prefs.maghribEndMode));
    jstring ishaMode = env->NewStringUTF(waqt::PrayerCalculator::ishaEndModeKey(prefs.ishaEndMode));
    jstring fontFile = env->NewStringUTF(prefs.fontFile.c_str());

    jobject result = env->NewObject(
        g_cache.prefsSettingsClass, g_cache.prefsSettingsCons,
        prefs.showStartTime ? JNI_TRUE : JNI_FALSE,
        prefs.showEndTime ? JNI_TRUE : JNI_FALSE,
        method, madhab, theme,
        static_cast<jint>(prefs.endTimeOffset),
        prefs.latitude, prefs.longitude,
        prefs.hasLocation ? JNI_TRUE : JNI_FALSE,
        majorView, granularity,
        maghribMode, static_cast<jint>(prefs.maghribEndCustomMinutes), ishaMode,
        prefs.oneHandMode ? JNI_TRUE : JNI_FALSE,
        fontFile,
        prefs.legacyIcon ? JNI_TRUE : JNI_FALSE
    );

    for (jstring s : {method, madhab, theme, majorView, granularity, maghribMode, ishaMode, fontFile}) env->DeleteLocalRef(s);
    return result;
}

JNIEXPORT void JNICALL
Java_io_github_sarraf5757_waqt_bridge_WaqtNativeBridge_nativeUpdatePreference(JNIEnv* env, jobject /*thiz*/, jstring key, jstring value) {
    if (!key || !value) return;
    waqt::WaqtEngine::getInstance().updatePreference(toStdString(env, key), toStdString(env, value));
}

JNIEXPORT void JNICALL
Java_io_github_sarraf5757_waqt_bridge_WaqtNativeBridge_nativeDeleteAllHistory(JNIEnv* /*env*/, jobject /*thiz*/) {
    waqt::WaqtEngine::getInstance().deleteAllHistory();
}

/** Builds a Kotlin StreakGridData for the streak matrix */
JNIEXPORT jobject JNICALL
Java_io_github_sarraf5757_waqt_bridge_WaqtNativeBridge_nativeGetRangeGridData(JNIEnv* env, jobject /*thiz*/, jstring startDate, jstring endDate) {
    waqt::StreakGridData grid = waqt::WaqtEngine::getInstance().getRangeGridData(toStdString(env, startDate), toStdString(env, endDate));

    jobject streaks = newArrayList(env, waqt::PRAYER_COUNT);
    for (const auto& streak : grid.streaks) {
        jstring id = env->NewStringUTF(waqt::prayerId(streak.prayer));
        jbooleanArray completion = toBooleanArray(env, streak.completionGrid);
        jbooleanArray onTime = toBooleanArray(env, streak.onTimeGrid);
        jobject streakObj = env->NewObject(g_cache.prayerStreakClass, g_cache.prayerStreakCons, id, completion, onTime);
        env->DeleteLocalRef(id);
        env->DeleteLocalRef(completion);
        env->DeleteLocalRef(onTime);
        addAndRelease(env, streaks, streakObj);
    }

    jobject result = env->NewObject(g_cache.streakGridDataClass, g_cache.streakGridDataCons, static_cast<jint>(grid.totalDays), streaks);
    env->DeleteLocalRef(streaks);
    return result;
}

/** Builds a Kotlin HistoryStatsData for the stats and bar chart views */
JNIEXPORT jobject JNICALL
Java_io_github_sarraf5757_waqt_bridge_WaqtNativeBridge_nativeGetRangeStats(JNIEnv* env, jobject /*thiz*/, jstring startDate, jstring endDate, jlong nowSec) {
    waqt::HistoryStatsData data = waqt::WaqtEngine::getInstance().getRangeStats(toStdString(env, startDate), toStdString(env, endDate), nowSec);

    jobject stats = newArrayList(env, waqt::PRAYER_COUNT);
    for (const auto& item : data.stats) {
        jstring id = env->NewStringUTF(waqt::prayerId(item.prayer));
        jobject statObj = env->NewObject(g_cache.prayerStatsClass, g_cache.prayerStatsCons, id,
                                         static_cast<jint>(item.onTimeCount), static_cast<jint>(item.lateCount), static_cast<jint>(item.missedCount));
        env->DeleteLocalRef(id);
        addAndRelease(env, stats, statObj);
    }

    jobject result = env->NewObject(g_cache.historyStatsDataClass, g_cache.historyStatsDataCons, static_cast<jint>(data.totalDays), stats);
    env->DeleteLocalRef(stats);
    return result;
}

/** Builds the list of notifications Kotlin should schedule with AlarmManager */
JNIEXPORT jobject JNICALL
Java_io_github_sarraf5757_waqt_bridge_WaqtNativeBridge_nativeGetNotificationSchedule(JNIEnv* env, jobject /*thiz*/, jlong nowSec) {
    auto intents = waqt::WaqtEngine::getInstance().getNotificationSchedule(nowSec);

    jobject result = newArrayList(env, static_cast<jint>(intents.size()));
    for (const auto& intent : intents) {
        jstring id = env->NewStringUTF(waqt::prayerId(intent.prayer));
        jstring dateKey = env->NewStringUTF(intent.dateKey.c_str());
        jobject obj = env->NewObject(
            g_cache.notificationIntentClass, g_cache.notificationIntentCons,
            id,
            intent.isEndWarning ? JNI_TRUE : JNI_FALSE,
            static_cast<jint>(intent.offsetMinutes),
            static_cast<jlong>(intent.triggerTimestampSec),
            dateKey
        );
        env->DeleteLocalRef(id);
        env->DeleteLocalRef(dateKey);
        addAndRelease(env, result, obj);
    }
    return result;
}

/** Builds a Kotlin OptionPreviews holding raw projected timestamps for every selectable option */
JNIEXPORT jobject JNICALL
Java_io_github_sarraf5757_waqt_bridge_WaqtNativeBridge_nativeGetOptionPreviews(JNIEnv* env, jobject /*thiz*/, jlong nowSec) {
    waqt::OptionPreviews previews = waqt::WaqtEngine::getInstance().getOptionPreviews(nowSec);
    jlongArray maghrib = toLongArray(env, previews.maghribEnd);
    jlongArray isha = toLongArray(env, previews.ishaEnd);
    jlongArray asr = toLongArray(env, previews.asrStartByMadhab);
    jlongArray fajrByMethod = toLongArray(env, previews.fajrByMethod);
    jlongArray ishaByMethod = toLongArray(env, previews.ishaByMethod);
    jobject result = env->NewObject(g_cache.optionPreviewsClass, g_cache.optionPreviewsCons, maghrib, isha, asr, fajrByMethod, ishaByMethod);
    for (jlongArray array : {maghrib, isha, asr, fajrByMethod, ishaByMethod}) env->DeleteLocalRef(array);
    return result;
}

/** Builds the full history list for backup export */
JNIEXPORT jobject JNICALL
Java_io_github_sarraf5757_waqt_bridge_WaqtNativeBridge_nativeGetAllHistory(JNIEnv* env, jobject /*thiz*/) {
    auto records = waqt::WaqtEngine::getInstance().getAllHistory();
    jobject result = newArrayList(env, static_cast<jint>(records.size()));
    for (const auto& record : records) {
        jstring dateKey = env->NewStringUTF(record.dateKey.c_str());
        jstring prayerId = env->NewStringUTF(record.prayerId.c_str());
        jobject obj = env->NewObject(
            g_cache.prayerHistoryRecordClass, g_cache.prayerHistoryRecordCons,
            dateKey, prayerId,
            record.completed ? JNI_TRUE : JNI_FALSE,
            record.isOnTime ? JNI_TRUE : JNI_FALSE
        );
        env->DeleteLocalRef(dateKey);
        env->DeleteLocalRef(prayerId);
        addAndRelease(env, result, obj);
    }
    return result;
}

/** Replaces all history from parallel arrays (one entry per record) */
JNIEXPORT jboolean JNICALL
Java_io_github_sarraf5757_waqt_bridge_WaqtNativeBridge_nativeReplaceAllHistory(
    JNIEnv* env, jobject /*thiz*/,
    jobjectArray dateKeys, jobjectArray prayerIds, jbooleanArray completed, jbooleanArray isOnTime
) {
    if (!dateKeys || !prayerIds || !completed || !isOnTime) return JNI_FALSE;
    jsize count = env->GetArrayLength(dateKeys);
    if (env->GetArrayLength(prayerIds) != count || env->GetArrayLength(completed) != count || env->GetArrayLength(isOnTime) != count) {
        return JNI_FALSE;
    }

    jboolean* completedFlags = env->GetBooleanArrayElements(completed, nullptr);
    jboolean* onTimeFlags = env->GetBooleanArrayElements(isOnTime, nullptr);
    if (!completedFlags || !onTimeFlags) {
        // release whichever one did succeed
        if (completedFlags) env->ReleaseBooleanArrayElements(completed, completedFlags, JNI_ABORT);
        if (onTimeFlags) env->ReleaseBooleanArrayElements(isOnTime, onTimeFlags, JNI_ABORT);
        return JNI_FALSE;
    }

    std::vector<waqt::PrayerHistoryRecord> records;
    records.reserve(static_cast<size_t>(count));
    for (jsize i = 0; i < count; ++i) {
        auto dateKey = static_cast<jstring>(env->GetObjectArrayElement(dateKeys, i));
        auto prayerId = static_cast<jstring>(env->GetObjectArrayElement(prayerIds, i));
        records.push_back({toStdString(env, dateKey), toStdString(env, prayerId), completedFlags[i] == JNI_TRUE, onTimeFlags[i] == JNI_TRUE});
        if (dateKey) env->DeleteLocalRef(dateKey);
        if (prayerId) env->DeleteLocalRef(prayerId);
    }
    env->ReleaseBooleanArrayElements(completed, completedFlags, JNI_ABORT);
    env->ReleaseBooleanArrayElements(isOnTime, onTimeFlags, JNI_ABORT);

    return waqt::WaqtEngine::getInstance().replaceAllHistory(records) ? JNI_TRUE : JNI_FALSE;
}

} // extern "C"
