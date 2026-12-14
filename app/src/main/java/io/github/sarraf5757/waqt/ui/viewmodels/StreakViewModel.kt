// State for the History screen: which view, which period, and the data for it

package io.github.sarraf5757.waqt.ui.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.sarraf5757.waqt.bridge.NativeModels
import io.github.sarraf5757.waqt.bridge.WaqtNativeBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.TemporalAdjusters

enum class MajorView { MATRIX, STATS, BAR_CHART }

enum class Granularity { MAX_DAYS, MONTHLY, WEEKLY, YEARLY }

/** Number of days shown by the "max days" matrix before Sunday alignment widens it */
const val MAX_DAYS_SPAN = 105

/** Inclusive date range for one History page */
data class HistoryRange(val start: LocalDate, val end: LocalDate)

/** Which granularities make sense for a view */
fun granularitiesFor(view: MajorView): List<Granularity> {
    return when (view) {
        MajorView.MATRIX -> listOf(Granularity.MAX_DAYS, Granularity.MONTHLY)
        MajorView.STATS, MajorView.BAR_CHART -> listOf(Granularity.WEEKLY, Granularity.MONTHLY, Granularity.YEARLY)
    }
}

/** Sunday on or before `date` (weeks in the matrix start on Sunday) */
fun sundayOnOrBefore(date: LocalDate): LocalDate {
    return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
}

/** Date range for a granularity anchored at `date`; the matrix range always starts on a Sunday */
fun calculateHistoryRange(granularity: Granularity, date: LocalDate): HistoryRange {
    return when (granularity) {
        Granularity.MAX_DAYS -> {
            val roughStart = date.minusDays((MAX_DAYS_SPAN - 1).toLong())
            HistoryRange(sundayOnOrBefore(roughStart), date)
        }
        Granularity.WEEKLY -> {
            val start = sundayOnOrBefore(date)
            HistoryRange(start, start.plusDays(6))
        }
        Granularity.MONTHLY -> HistoryRange(date.with(TemporalAdjusters.firstDayOfMonth()), date.with(TemporalAdjusters.lastDayOfMonth()))
        Granularity.YEARLY -> HistoryRange(date.with(TemporalAdjusters.firstDayOfYear()), date.with(TemporalAdjusters.lastDayOfYear()))
    }
}

/**
 * Every change (view, granularity, date, history) goes through reload(), which cancels the
 * previous load so a slow older query can never overwrite a newer result.
 */
class StreakViewModel(application: Application) : AndroidViewModel(application) {

    private val _majorView = MutableStateFlow(MajorView.MATRIX)
    val majorView: StateFlow<MajorView> = _majorView.asStateFlow()

    private val _granularity = MutableStateFlow(Granularity.MAX_DAYS)
    val granularity: StateFlow<Granularity> = _granularity.asStateFlow()

    /** Today's logical (Fajr-shifted) date, refreshed from the core */
    private var today: LocalDate = LocalDate.now()

    /** The date the current page is anchored on (today until the user pages back) */
    private var baseDate: LocalDate = LocalDate.now()

    private val _range = MutableStateFlow(calculateHistoryRange(Granularity.MAX_DAYS, LocalDate.now()))
    val range: StateFlow<HistoryRange> = _range.asStateFlow()

    private val _streakData = MutableStateFlow<NativeModels.StreakGridData?>(null)
    val streakData: StateFlow<NativeModels.StreakGridData?> = _streakData.asStateFlow()

    private val _statsData = MutableStateFlow<NativeModels.HistoryStatsData?>(null)
    val statsData: StateFlow<NativeModels.HistoryStatsData?> = _statsData.asStateFlow()

    private val _dateLabel = MutableStateFlow("")
    val dateLabel: StateFlow<String> = _dateLabel.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _canNavigateNext = MutableStateFlow(false)
    val canNavigateNext: StateFlow<Boolean> = _canNavigateNext.asStateFlow()

    /** Handle to the running load so the next reload() can cancel it */
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            restoreViewFromPreferences()
            refreshToday()
            reload()
        }
        viewModelScope.launch {
            WaqtNativeBridge.historyUpdates.collect {
                refreshToday()
                reload()
            }
        }
        viewModelScope.launch {
            WaqtNativeBridge.preferenceUpdates.collect {
                refreshToday()
                reload()
            }
        }
    }

    private suspend fun restoreViewFromPreferences() {
        val prefs = withContext(Dispatchers.IO) { WaqtNativeBridge.getPreferences() }
        if (prefs == null) return
        for (view in MajorView.entries) {
            if (view.name == prefs.historyMajorView) _majorView.value = view
        }
        for (granularity in Granularity.entries) {
            if (granularity.name == prefs.historyGranularity) _granularity.value = granularity
        }
    }

    /** Reads today's date key from the core so History agrees with Home after midnight */
    private suspend fun refreshToday() {
        val homeState = withContext(Dispatchers.IO) { WaqtNativeBridge.getHomeState(0) }
        if (homeState == null) return
        val newToday: LocalDate
        try {
            newToday = LocalDate.parse(homeState.dateKey)
        } catch (e: DateTimeParseException) {
            return
        }
        if (newToday != today) {
            val wasOnToday = !baseDate.isBefore(today)
            today = newToday
            if (wasOnToday) baseDate = newToday   // follow the calendar when the user was looking at today
        }
    }

    /** Cancels any running load and starts one for the current view, granularity, and date */
    private fun reload() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch { loadData() }
    }

    private suspend fun loadData() {
        val view = _majorView.value
        val granularity = _granularity.value
        if (_streakData.value == null && _statsData.value == null) _isLoading.value = true

        val range = calculateHistoryRange(granularity, baseDate)
        _range.value = range
        _dateLabel.value = formatLabel(granularity, range)
        _canNavigateNext.value = computeCanNavigateNext(granularity)

        val start = range.start.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val end = range.end.format(DateTimeFormatter.ISO_LOCAL_DATE)
        withContext(Dispatchers.IO) {
            when (view) {
                MajorView.MATRIX -> {
                    _streakData.value = WaqtNativeBridge.getRangeGridData(start, end)
                    _statsData.value = null
                }
                MajorView.STATS, MajorView.BAR_CHART -> {
                    _statsData.value = WaqtNativeBridge.getRangeStats(start, end)
                    _streakData.value = null
                }
            }
        }
        _isLoading.value = false
    }

    /** True while the page can move forward without going past today */
    private fun computeCanNavigateNext(granularity: Granularity): Boolean {
        return when (granularity) {
            Granularity.MAX_DAYS -> baseDate.isBefore(today)
            Granularity.WEEKLY -> sundayOnOrBefore(baseDate).isBefore(sundayOnOrBefore(today))
            Granularity.MONTHLY -> baseDate.withDayOfMonth(1).isBefore(today.withDayOfMonth(1))
            Granularity.YEARLY -> baseDate.year < today.year
        }
    }

    /** Human-readable period label; the device locale decides month names */
    private fun formatLabel(granularity: Granularity, range: HistoryRange): String {
        return when (granularity) {
            Granularity.MAX_DAYS, Granularity.WEEKLY ->
                range.start.format(DateTimeFormatter.ofPattern("MMM d")) + " – " + range.end.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))
            Granularity.MONTHLY -> range.start.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
            Granularity.YEARLY -> range.start.format(DateTimeFormatter.ofPattern("yyyy"))
        }
    }

    fun setMajorView(view: MajorView) {
        _majorView.value = view
        val allowed = granularitiesFor(view)
        if (_granularity.value !in allowed) {
            _granularity.value = allowed[0]
            viewModelScope.launch(Dispatchers.IO) { WaqtNativeBridge.updatePreference("historyGranularity", allowed[0].name) }
        }
        viewModelScope.launch(Dispatchers.IO) { WaqtNativeBridge.updatePreference("historyMajorView", view.name) }
        reload()
    }

    fun setGranularity(granularity: Granularity) {
        _granularity.value = granularity
        viewModelScope.launch(Dispatchers.IO) { WaqtNativeBridge.updatePreference("historyGranularity", granularity.name) }
        reload()
    }

    fun next() {
        if (!_canNavigateNext.value) return
        baseDate = when (_granularity.value) {
            Granularity.MAX_DAYS -> {
                val candidate = baseDate.plusDays(MAX_DAYS_SPAN.toLong())
                if (candidate.isAfter(today)) today else candidate
            }
            Granularity.WEEKLY -> baseDate.plusWeeks(1)
            Granularity.MONTHLY -> baseDate.plusMonths(1)
            Granularity.YEARLY -> baseDate.plusYears(1)
        }
        reload()
    }

    fun previous() {
        baseDate = when (_granularity.value) {
            Granularity.MAX_DAYS -> baseDate.minusDays(MAX_DAYS_SPAN.toLong())
            Granularity.WEEKLY -> baseDate.minusWeeks(1)
            Granularity.MONTHLY -> baseDate.minusMonths(1)
            Granularity.YEARLY -> baseDate.minusYears(1)
        }
        reload()
    }
}
