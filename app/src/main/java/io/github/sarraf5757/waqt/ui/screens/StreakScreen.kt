// History screen: streak matrix, monthly calendar, per-prayer stats, and a stacked bar chart
//
// Structure: StreakScreen (collects state) -> StreakScreenContent (layout with a pinned ControlPanel
// over scrolling cards) -> ViewSwitcher / PeriodChips / PeriodArrows (controls) and
// PrayerMatrixCard / PrayerStatsCard / BarChartCard (one card per visualization).

package io.github.sarraf5757.waqt.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.sarraf5757.waqt.R
import io.github.sarraf5757.waqt.bridge.NativeModels
import io.github.sarraf5757.waqt.ui.PrayerFormat
import io.github.sarraf5757.waqt.ui.components.CONTROL_PANEL_GAP
import io.github.sarraf5757.waqt.ui.components.ControlPanel
import io.github.sarraf5757.waqt.ui.components.ScreenTitle
import io.github.sarraf5757.waqt.ui.components.controlPanelBottomShape
import io.github.sarraf5757.waqt.ui.components.controlPanelTopShape
import io.github.sarraf5757.waqt.ui.theme.WaqtTheme
import io.github.sarraf5757.waqt.ui.theme.tabular
import io.github.sarraf5757.waqt.ui.viewmodels.Granularity
import io.github.sarraf5757.waqt.ui.viewmodels.HistoryRange
import io.github.sarraf5757.waqt.ui.viewmodels.MajorView
import io.github.sarraf5757.waqt.ui.viewmodels.StreakViewModel
import io.github.sarraf5757.waqt.ui.viewmodels.granularitiesFor
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private val MATRIX_CELL = 16.dp
private val MATRIX_GAP = 4.dp
private val CALENDAR_CELL = 24.dp
private val CALENDAR_GAP = 6.dp

/** Space between History cards */
private val CARD_GAP = 16.dp

@StringRes
fun majorViewLabel(view: MajorView): Int {
    return when (view) {
        MajorView.MATRIX -> R.string.view_matrix
        MajorView.STATS -> R.string.view_stats
        MajorView.BAR_CHART -> R.string.view_bar_chart
    }
}

@StringRes
fun granularityLabel(granularity: Granularity): Int {
    return when (granularity) {
        Granularity.MAX_DAYS -> R.string.granularity_max_days
        Granularity.MONTHLY -> R.string.granularity_monthly
        Granularity.WEEKLY -> R.string.granularity_weekly
        Granularity.YEARLY -> R.string.granularity_yearly
    }
}

/** Grid cell / bar segment state */
private enum class DayState { ON_TIME, LATE, NOT_DONE }

/** Reads one day out of the parallel completion/on-time arrays the core returns */
private fun dayStateAt(completion: BooleanArray, onTime: BooleanArray, index: Int): DayState {
    if (index < 0 || index >= completion.size || !completion[index]) return DayState.NOT_DONE
    if (index < onTime.size && onTime[index]) return DayState.ON_TIME
    return DayState.LATE
}

@Composable
fun StreakScreen(viewModel: StreakViewModel, contentPadding: PaddingValues, oneHandMode: Boolean) {
    StreakScreenContent(
        majorView = viewModel.majorView.collectAsState().value,
        granularity = viewModel.granularity.collectAsState().value,
        dateLabel = viewModel.dateLabel.collectAsState().value,
        range = viewModel.range.collectAsState().value,
        streakData = viewModel.streakData.collectAsState().value,
        statsData = viewModel.statsData.collectAsState().value,
        isLoading = viewModel.isLoading.collectAsState().value,
        canNavigateNext = viewModel.canNavigateNext.collectAsState().value,
        oneHandMode = oneHandMode,
        contentPadding = contentPadding,
        onSetMajorView = viewModel::setMajorView,
        onSetGranularity = viewModel::setGranularity,
        onPrevious = viewModel::previous,
        onNext = viewModel::next,
    )
}

/**
 * Stateless History layout. The controls sit in a ControlPanel that never scrolls, and the cards
 * scroll behind it, so you can page through time while looking at any card.
 *
 *   normal mode   : title, [ panel: view switcher, period chips, arrows ] pinned on top of the cards
 *   one-hand mode : title, cards bottom-aligned, [ panel: arrows, period chips, view switcher ] above the dock
 */
@Composable
fun StreakScreenContent(
    majorView: MajorView,
    granularity: Granularity,
    dateLabel: String,
    range: HistoryRange,
    streakData: NativeModels.StreakGridData?,
    statsData: NativeModels.HistoryStatsData?,
    isLoading: Boolean,
    canNavigateNext: Boolean,
    oneHandMode: Boolean,
    contentPadding: PaddingValues,
    onSetMajorView: (MajorView) -> Unit,
    onSetGranularity: (Granularity) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    // Measured panel height, so the cards can scroll fully clear of the panel
    val panelHeight = remember { mutableStateOf(0.dp) }
    val clearance = panelHeight.value + CONTROL_PANEL_GAP
    // Cut the scroll area to the panel's rounded edge so cards can't peek out past its corners:
    // normal mode at the panel's top, one-hand mode at its bottom (the area ends where the panel does)
    val scrollClip = if (oneHandMode) {
        Modifier.padding(bottom = CONTROL_PANEL_GAP).clip(controlPanelBottomShape())
    } else {
        Modifier.clip(controlPanelTopShape())
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .padding(horizontal = 20.dp),
    ) {
        ScreenTitle(stringResource(R.string.streak_title))

        // Cards scroll in this box & pass behind the panel drawn on top of them
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(if (oneHandMode) Alignment.BottomCenter else Alignment.TopCenter)
                        .then(scrollClip)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(modifier = Modifier.height(if (oneHandMode) 8.dp else clearance))
                    // Gaps only between cards, so the last card ends exactly where the bottom spacer starts
                    if (majorView == MajorView.MATRIX && streakData != null) {
                        for (index in streakData.streaks.indices) {
                            if (index > 0) Spacer(modifier = Modifier.height(CARD_GAP))
                            PrayerMatrixCard(streak = streakData.streaks[index], granularity = granularity, range = range)
                        }
                    } else if (majorView == MajorView.STATS && statsData != null) {
                        for (index in statsData.stats.indices) {
                            if (index > 0) Spacer(modifier = Modifier.height(CARD_GAP))
                            PrayerStatsCard(statsData.stats[index])
                        }
                    } else if (majorView == MajorView.BAR_CHART && statsData != null) {
                        BarChartCard(statsData)
                    }
                    // one-hand: last card stops a gap above the panel (the scroll area already ends at the panel's bottom)
                    Spacer(modifier = Modifier.height(if (oneHandMode) clearance else CARD_GAP))
                }
            }

            ControlPanel(
                modifier = Modifier
                    .align(if (oneHandMode) Alignment.BottomCenter else Alignment.TopCenter)
                    .padding(bottom = if (oneHandMode) CONTROL_PANEL_GAP else 0.dp),
                onHeightChanged = { height -> panelHeight.value = height },
            ) {
                if (oneHandMode) {
                    // Reversed order so the most-used control (view switcher) is closest to the thumb
                    PeriodArrows(dateLabel, canNavigateNext, onPrevious, onNext)
                    PeriodChips(majorView, granularity, onSetGranularity)
                    ViewSwitcher(majorView, onSetMajorView)
                } else {
                    ViewSwitcher(majorView, onSetMajorView)
                    PeriodChips(majorView, granularity, onSetGranularity)
                    PeriodArrows(dateLabel, canNavigateNext, onPrevious, onNext)
                }
            }
        }
    }
}

/** Matrix / Stats / Bars segmented control */
@Composable
private fun ViewSwitcher(majorView: MajorView, onSetMajorView: (MajorView) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val views = MajorView.entries
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        for (index in views.indices) {
            val view = views[index]
            SegmentedButton(
                selected = view == majorView,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onSetMajorView(view)
                },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = views.size),
                label = { Text(stringResource(majorViewLabel(view))) },
            )
        }
    }
}

/** Week / Month / Year (or 15 weeks / Month) filter chips for the current view */
@Composable
private fun PeriodChips(majorView: MajorView, granularity: Granularity, onSetGranularity: (Granularity) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (option in granularitiesFor(majorView)) {
            FilterChip(
                selected = option == granularity,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onSetGranularity(option)
                },
                label = { Text(stringResource(granularityLabel(option))) },
            )
        }
    }
}

/** Previous / next period arrows around the period label */
@Composable
private fun PeriodArrows(dateLabel: String, canNavigateNext: Boolean, onPrevious: () -> Unit, onNext: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        FilledTonalIconButton(onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onPrevious()
        }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.nav_previous_period))
        }
        Text(dateLabel, style = tabular(MaterialTheme.typography.titleMedium))
        FilledTonalIconButton(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onNext()
            },
            enabled = canNavigateNext,
        ) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.nav_next_period))
        }
    }
}

/** One prayer's grid: 15-week matrix or a month calendar */
@Composable
private fun PrayerMatrixCard(streak: NativeModels.PrayerStreak, granularity: Granularity, range: HistoryRange) {
    val context = LocalContext.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
                text = PrayerFormat.prayerName(context, streak.prayerId),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            if (granularity == Granularity.MAX_DAYS) {
                WeekMatrix(completion = streak.completionGrid, onTime = streak.onTimeGrid, start = range.start)
            } else {
                MonthCalendar(completion = streak.completionGrid, onTime = streak.onTimeGrid, monthStart = range.start)
            }
        }
    }
}

/** Cell color for a day: on time, late, or not done */
@Composable
private fun cellColor(state: DayState): Color {
    return when (state) {
        DayState.ON_TIME -> MaterialTheme.colorScheme.primary
        DayState.LATE -> MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
        DayState.NOT_DONE -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
}

/** GitHub-style grid; `start` is a Sunday so row 0 is always Sunday */
@Composable
private fun WeekMatrix(completion: BooleanArray, onTime: BooleanArray, start: LocalDate) {
    val numWeeks = (completion.size + 6) / 7
    val weekdayLetters = stringArrayResource(R.array.weekday_letters)
    val onTimeColor = cellColor(DayState.ON_TIME)
    val lateColor = cellColor(DayState.LATE)
    val emptyColor = cellColor(DayState.NOT_DONE)
    val columnStride = MATRIX_CELL + MATRIX_GAP
    val gridWidth = MATRIX_CELL * numWeeks + MATRIX_GAP * (numWeeks - 1).coerceAtLeast(0)

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        // Weekday labels stay fixed while the grid scrolls horizontally
        Column(
            modifier = Modifier.padding(top = 16.dp, end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(MATRIX_GAP),
        ) {
            for (letter in weekdayLetters) {
                Text(
                    text = letter,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(MATRIX_CELL),
                    textAlign = TextAlign.Center,
                )
            }
        }

        Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            // Month initials above the first column of each new month
            Row(modifier = Modifier.width(gridWidth).height(16.dp)) {
                for (week in 0 until numWeeks) {
                    val weekStart = start.plusDays(week * 7L)
                    val previousWeekStart = start.plusDays((week - 1) * 7L)
                    val showLabel = week == 0 || weekStart.month != previousWeekStart.month
                    Box(modifier = Modifier.width(columnStride)) {
                        if (showLabel) {
                            Text(
                                text = weekStart.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Visible,
                            )
                        }
                    }
                }
            }

            // Canvas = raw drawing; cheaper than 105 composables for a grid of squares
            Canvas(modifier = Modifier.width(gridWidth).height(MATRIX_CELL * 7 + MATRIX_GAP * 6)) {
                val cell = MATRIX_CELL.toPx()
                val gap = MATRIX_GAP.toPx()
                val radius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                for (week in 0 until numWeeks) {
                    for (dayOfWeek in 0 until 7) {
                        val index = week * 7 + dayOfWeek
                        if (index >= completion.size) break
                        val color = when (dayStateAt(completion, onTime, index)) {
                            DayState.ON_TIME -> onTimeColor
                            DayState.LATE -> lateColor
                            DayState.NOT_DONE -> emptyColor
                        }
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(week * (cell + gap), dayOfWeek * (cell + gap)),
                            size = Size(cell, cell),
                            cornerRadius = radius,
                        )
                    }
                }
            }
        }
    }
}

/** Calendar layout for one month with a weekday header row */
@Composable
private fun MonthCalendar(completion: BooleanArray, onTime: BooleanArray, monthStart: LocalDate) {
    val weekdayLetters = stringArrayResource(R.array.weekday_letters)
    val firstDay = monthStart.withDayOfMonth(1)
    val leadingBlanks = firstDay.dayOfWeek.value % 7   // Sunday = 0
    val daysInMonth = firstDay.lengthOfMonth()
    val rows = (daysInMonth + leadingBlanks + 6) / 7

    // Full card width so the grid sits centered, like the 15-week matrix
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CALENDAR_GAP),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(CALENDAR_GAP)) {
            for (letter in weekdayLetters) {
                Text(
                    text = letter,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(CALENDAR_CELL),
                    textAlign = TextAlign.Center,
                )
            }
        }
        for (row in 0 until rows) {
            Row(horizontalArrangement = Arrangement.spacedBy(CALENDAR_GAP)) {
                for (column in 0 until 7) {
                    val dayIndex = row * 7 + column - leadingBlanks
                    if (dayIndex >= 0 && dayIndex < daysInMonth) {
                        Box(
                            modifier = Modifier
                                .size(CALENDAR_CELL)
                                .clip(MaterialTheme.shapes.extraSmall)
                                .background(cellColor(dayStateAt(completion, onTime, dayIndex))),
                        )
                    } else {
                        Spacer(modifier = Modifier.size(CALENDAR_CELL))
                    }
                }
            }
        }
    }
}

/** Per-prayer on-time / late / missed summary with a proportional bar */
@Composable
private fun PrayerStatsCard(stats: NativeModels.PrayerStats) {
    val context = LocalContext.current
    val total = stats.onTimeCount + stats.lateCount + stats.missedCount
    val missedLegendColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = PrayerFormat.prayerName(context, stats.prayerId),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 12.dp),
            )

            // Each segment's weight is its count, so widths are proportional
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                if (total > 0) {
                    if (stats.onTimeCount > 0) {
                        Box(Modifier.weight(stats.onTimeCount.toFloat()).fillMaxHeight().background(cellColor(DayState.ON_TIME)))
                    }
                    if (stats.lateCount > 0) {
                        Box(Modifier.weight(stats.lateCount.toFloat()).fillMaxHeight().background(cellColor(DayState.LATE)))
                    }
                    if (stats.missedCount > 0) {
                        Spacer(Modifier.weight(stats.missedCount.toFloat()))
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                LegendItem(stringResource(R.string.stat_count_on_time, stats.onTimeCount), cellColor(DayState.ON_TIME))
                LegendItem(stringResource(R.string.stat_count_late, stats.lateCount), cellColor(DayState.LATE))
                LegendItem(stringResource(R.string.stat_count_missed, stats.missedCount), missedLegendColor)
            }
        }
    }
}

@Composable
private fun LegendItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = label, style = tabular(MaterialTheme.typography.labelMedium), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** All five prayers as stacked bars (missed on top, late, on time at the bottom) */
@Composable
private fun BarChartCard(statsData: NativeModels.HistoryStatsData) {
    val context = LocalContext.current
    val onTimeColor = cellColor(DayState.ON_TIME)
    val lateColor = cellColor(DayState.LATE)
    val missedColor = cellColor(DayState.NOT_DONE)
    val missedLegendColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                LegendItem(stringResource(R.string.stat_on_time), onTimeColor)
                LegendItem(stringResource(R.string.stat_late), lateColor)
                LegendItem(stringResource(R.string.stat_missed), missedLegendColor)
            }

            Canvas(modifier = Modifier.fillMaxWidth().height(240.dp)) {
                val barGap = 20.dp.toPx()
                val barCount = statsData.stats.size
                if (barCount > 0) {
                    val barWidth = (size.width - barGap * (barCount - 1)) / barCount
                    val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                    for (index in 0 until barCount) {
                        val stats = statsData.stats[index]
                        val total = (stats.onTimeCount + stats.lateCount + stats.missedCount).coerceAtLeast(1).toFloat()
                        val x = index * (barWidth + barGap)
                        val missedHeight = stats.missedCount / total * size.height
                        val lateHeight = stats.lateCount / total * size.height
                        val onTimeHeight = stats.onTimeCount / total * size.height

                        drawRoundRect(missedColor, Offset(x, 0f), Size(barWidth, missedHeight), radius)
                        drawRoundRect(lateColor, Offset(x, missedHeight), Size(barWidth, lateHeight), radius)
                        drawRoundRect(onTimeColor, Offset(x, missedHeight + lateHeight), Size(barWidth, onTimeHeight), radius)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (stats in statsData.stats) {
                    Text(
                        text = PrayerFormat.prayerName(context, stats.prayerId),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** Alternating / every-third-day sample grids for the preview */
private fun previewGrid(days: Int, everyNth: Int): BooleanArray {
    val grid = BooleanArray(days)
    for (day in 0 until days) grid[day] = day % everyNth == 0
    return grid
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
fun StreakScreenPreview() {
    val start = LocalDate.of(2026, 8, 2)   // a Sunday
    WaqtTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            StreakScreenContent(
                majorView = MajorView.MATRIX,
                granularity = Granularity.MAX_DAYS,
                dateLabel = "Aug 2 – Nov 14, 2026",
                range = HistoryRange(start, start.plusDays(104)),
                streakData = NativeModels.StreakGridData(
                    totalDays = 105,
                    streaks = listOf(
                        NativeModels.PrayerStreak("Fajr", previewGrid(105, 2), previewGrid(105, 3)),
                        NativeModels.PrayerStreak("Dhuhr", previewGrid(105, 1), previewGrid(105, 1)),
                    ),
                ),
                statsData = null,
                isLoading = false,
                canNavigateNext = false,
                oneHandMode = false,
                contentPadding = PaddingValues(16.dp),
                onSetMajorView = {},
                onSetGranularity = {},
                onPrevious = {},
                onNext = {},
            )
        }
    }
}
