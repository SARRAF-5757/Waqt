// Home screen: today's prayers, the current waqt, and day navigation
//
// Layout at a glance (see HomeScreenContent):
//   normal mode   : [ scrollable: logo, day nav panel, cards ]     top-aligned
//   one-hand mode : [ scrollable: logo, cards ] bottom-aligned  +  [ day nav panel floating above the dock ]

package io.github.sarraf5757.waqt.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.sarraf5757.waqt.R
import io.github.sarraf5757.waqt.launcher.AppIcon
import io.github.sarraf5757.waqt.bridge.NativeModels
import io.github.sarraf5757.waqt.ui.PrayerFormat
import io.github.sarraf5757.waqt.ui.components.CONTROL_PANEL_GAP
import io.github.sarraf5757.waqt.ui.components.ControlPanel
import io.github.sarraf5757.waqt.ui.components.WaqtLogo
import io.github.sarraf5757.waqt.ui.theme.WaqtTheme
import io.github.sarraf5757.waqt.ui.theme.effectsTween
import io.github.sarraf5757.waqt.ui.theme.spatialSpring
import io.github.sarraf5757.waqt.ui.theme.tabular
import io.github.sarraf5757.waqt.ui.viewmodels.HomeViewModel
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** Width of the logo box on the Home screen (the logo's circle covers ~69% of it) */
private val LOGO_SIZE = 176.dp

/** Gap the scroll column puts between its items */
private val ITEM_GAP = 12.dp

/** Normal mode: extra space above & below the logo, on top of the column gap */
private val LOGO_GAP = 24.dp

/** Normal mode: box height as a share of its width, trimming the empty space above & below the circle */
private const val LOGO_CROPPED_HEIGHT = 0.72f

/** "Saturday, Nov 14" for a core date key, or empty when the key is missing or malformed */
private fun formatDateSubtitle(dateKey: String?): String {
    if (dateKey == null) return ""
    return try {
        LocalDate.parse(dateKey).format(DateTimeFormatter.ofPattern("EEEE, MMM d"))
    } catch (e: DateTimeParseException) {
        ""
    }
}

/** Opens the system page where the user can allow exact alarms for this app */
private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName))
    try {
        AppIcon.openingOtherScreen = true
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        // Some OEM builds lack this settings page; nothing else to do
    }
}

/** Collects ViewModel state and keeps a ticking clock for the countdown */
@Composable
fun HomeScreen(viewModel: HomeViewModel, contentPadding: PaddingValues, oneHandMode: Boolean, legacyLogo: Boolean) {
    val homeState = viewModel.homeState.collectAsState().value
    val dayOffset = viewModel.dayOffset.collectAsState().value
    val needsExactAlarm = viewModel.needsExactAlarmPermission.collectAsState().value
    val context = LocalContext.current

    // Re-read the clock every 30 seconds so "Ends in" stays current without touching the core.
    // LaunchedEffect(Unit) runs its block once, when this screen first appears, and cancels it on exit.
    val nowSec = remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            nowSec.longValue = System.currentTimeMillis() / 1000
        }
    }

    HomeScreenContent(
        homeState = homeState,
        dayOffset = dayOffset,
        nowSec = nowSec.longValue,
        needsExactAlarmPermission = needsExactAlarm,
        oneHandMode = oneHandMode,
        legacyLogo = legacyLogo,
        contentPadding = contentPadding,
        onPreviousDay = viewModel::previousDay,
        onNextDay = viewModel::nextDay,
        onTogglePrayer = viewModel::togglePrayer,
        onMarkAsOnTime = viewModel::markAsOnTime,
        onRequestExactAlarm = { openExactAlarmSettings(context) },
    )
}

/**
 * Stateless layout so previews and the live screen share one implementation.
 * `oneHandMode` bottom-aligns the content and floats the day navigation panel above the dock;
 * `legacyLogo` shows the old logo instead of the Waqt one
 */
@Composable
fun HomeScreenContent(
    homeState: NativeModels.HomeState?,
    dayOffset: Int,
    nowSec: Long,
    needsExactAlarmPermission: Boolean,
    oneHandMode: Boolean,
    legacyLogo: Boolean,
    contentPadding: PaddingValues,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onTogglePrayer: (String) -> Unit,
    onMarkAsOnTime: (String) -> Unit,
    onRequestExactAlarm: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    // Which prayer a confirmation dialog is open for (null = no dialog)
    val prayerToUncheck = remember { mutableStateOf<NativeModels.UIPrayerItem?>(null) }
    val prayerToMarkOnTime = remember { mutableStateOf<NativeModels.UIPrayerItem?>(null) }

    val prayers: List<NativeModels.UIPrayerItem> = if (homeState == null) emptyList() else homeState.prayers
    val showStartTime = if (homeState == null) true else homeState.showStartTime
    val showEndTime = if (homeState == null) true else homeState.showEndTime
    val currentIndex = if (homeState == null) -1 else homeState.currentPrayerIndex
    val isToday = dayOffset == 0
    val currentPrayer = if (isToday && currentIndex >= 0 && currentIndex < prayers.size) prayers[currentIndex] else null

    // "Today" / "Yesterday" plus the actual date underneath, e.g. "Saturday, Nov 14"
    val dateTitle = stringResource(if (isToday) R.string.day_today else R.string.day_yesterday)
    val dateSubtitle = formatDateSubtitle(homeState?.dateKey)

    // Measured panel height, so the last card can scroll clear of the floating one-hand panel
    val panelHeight = remember { mutableStateOf(0.dp) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .padding(horizontal = 20.dp),
    ) {
        // Scrollable area; in one-hand mode the day navigation panel floats on top of it
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(if (oneHandMode) Alignment.BottomCenter else Alignment.TopCenter)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(ITEM_GAP),
            ) {
                Spacer(modifier = Modifier.height(if (oneHandMode) 8.dp else LOGO_GAP))

                // normal mode trims the box to the logo's circle, and the bottom padding mirrors the spacer above
                WaqtLogo(
                    legacy = legacyLogo,
                    modifier = Modifier
                        .padding(bottom = if (oneHandMode) 0.dp else LOGO_GAP)
                        .size(width = LOGO_SIZE, height = if (oneHandMode) LOGO_SIZE else LOGO_SIZE * LOGO_CROPPED_HEIGHT),
                )

                if (!oneHandMode) {
                    ControlPanel {
                        DayNavigationRow(dayOffset, dateTitle, dateSubtitle, onPreviousDay, onNextDay)
                    }
                }

                // one-hand: extra gap so the first card sits a little lower and is easier to reach
                if (oneHandMode) {
                    Spacer(modifier = Modifier.height(8.dp))
                }

                if (needsExactAlarmPermission) {
                    ExactAlarmCard(onRequest = onRequestExactAlarm)
                }

                if (currentPrayer != null) {
                    NowCard(prayer = currentPrayer, nowSec = nowSec)
                }

                for (index in prayers.indices) {
                    val prayer = prayers[index]
                    PrayerRow(
                        prayer = prayer,
                        showStartTime = showStartTime,
                        showEndTime = showEndTime,
                        isCurrent = isToday && index == currentIndex,
                        onToggle = {
                            if (prayer.isCompleted && prayer.isOnTime) {
                                prayerToUncheck.value = prayer   // confirm before discarding an on-time record
                            } else {
                                haptics.performHapticFeedback(if (prayer.isCompleted) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                                onTogglePrayer(prayer.id)
                            }
                        },
                        onMarkOnTime = { prayerToMarkOnTime.value = prayer },
                    )
                }

                // one-hand: last card stops a gap above the panel, which floats a gap above the dock
                // (minus ITEM_GAP, which the column already adds before this spacer)
                Spacer(modifier = Modifier.height(if (oneHandMode) panelHeight.value + CONTROL_PANEL_GAP * 2 - ITEM_GAP else 16.dp))
            }

            if (oneHandMode) {
                ControlPanel(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = CONTROL_PANEL_GAP),
                    onHeightChanged = { height -> panelHeight.value = height },
                ) {
                    DayNavigationRow(dayOffset, dateTitle, dateSubtitle, onPreviousDay, onNextDay)
                }
            }
        }
    }

    val uncheckTarget = prayerToUncheck.value
    if (uncheckTarget != null) {
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = { prayerToUncheck.value = null },
            title = { Text(stringResource(R.string.uncheck_prayer_title)) },
            text = { Text(stringResource(R.string.uncheck_prayer_message, PrayerFormat.prayerName(context, uncheckTarget.id))) },
            confirmButton = {
                TextButton(onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.ToggleOff)
                    onTogglePrayer(uncheckTarget.id)
                    prayerToUncheck.value = null
                }) { Text(stringResource(R.string.confirm_uncheck)) }
            },
            dismissButton = {
                TextButton(onClick = { prayerToUncheck.value = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    val markOnTimeTarget = prayerToMarkOnTime.value
    if (markOnTimeTarget != null) {
        AlertDialog(
            onDismissRequest = { prayerToMarkOnTime.value = null },
            title = { Text(stringResource(R.string.mark_on_time_title)) },
            text = { Text(stringResource(R.string.mark_on_time_message)) },
            confirmButton = {
                TextButton(onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onMarkAsOnTime(markOnTimeTarget.id)
                    prayerToMarkOnTime.value = null
                }) { Text(stringResource(R.string.confirm_mark_on_time)) }
            },
            dismissButton = {
                TextButton(onClick = { prayerToMarkOnTime.value = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** Previous/next day arrows around the "Today" label; only today and yesterday are reachable */
@Composable
private fun DayNavigationRow(
    dayOffset: Int,
    dateTitle: String,
    dateSubtitle: String,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        FilledTonalIconButton(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onPreviousDay()
            },
            enabled = dayOffset > -1,
        ) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.nav_previous_day))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(dateTitle, style = MaterialTheme.typography.headlineSmall)
            Text(dateSubtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FilledTonalIconButton(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onNextDay()
            },
            enabled = dayOffset < 0,
        ) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.nav_next_day))
        }
    }
}

/** Highlights the prayer whose window is open right now, with time remaining */
@Composable
private fun NowCard(prayer: NativeModels.UIPrayerItem, nowSec: Long) {
    val context = LocalContext.current
    val windowLength = (prayer.endTime - prayer.startTime).coerceAtLeast(1)
    val elapsedFraction = ((nowSec - prayer.startTime).toFloat() / windowLength).coerceIn(0f, 1f)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.now_label), style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(PrayerFormat.prayerName(context, prayer.id), style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = stringResource(R.string.ends_in, PrayerFormat.formatCountdown(context, prayer.endTime - nowSec)),
                    style = tabular(MaterialTheme.typography.titleMedium),
                )
            }
            LinearProgressIndicator(
                progress = { elapsedFraction },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f),
            )
        }
    }
}

/**
 * One prayer card. Tapping anywhere toggles completion; the card tints and rounds off when checked.
 * Row contents, left to right: checkbox, name (+ "Now" tag), late marker (if any), time chips
 * (the end chip drops under the start one when the card is too narrow).
 */
@Composable
fun PrayerRow(
    prayer: NativeModels.UIPrayerItem,
    showStartTime: Boolean,
    showEndTime: Boolean,
    isCurrent: Boolean,
    onToggle: () -> Unit,
    onMarkOnTime: () -> Unit,
) {
    val context = LocalContext.current
    // animate*AsState: whenever the target changes, the returned value glides to it over time
    val containerColor = animateColorAsState(
        targetValue = if (prayer.isCompleted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = effectsTween(),
        label = "prayerCardColor",
    ).value
    val cornerRadius = animateDpAsState(
        targetValue = if (prayer.isCompleted) 28.dp else 16.dp,
        animationSpec = spatialSpring(),
        label = "prayerCardCorner",
    ).value
    val contentColor = if (prayer.isCompleted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val cardShape = RoundedCornerShape(cornerRadius)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)   // keeps the tap ripple inside the rounded corners
            .toggleable(value = prayer.isCompleted, role = Role.Checkbox, onValueChange = { onToggle() }),
        shape = cardShape,
        color = containerColor,
        contentColor = contentColor,
        border = if (isCurrent) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        // Unweighted children are measured first, in order: the name gets its full width, the times what's left
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Checkbox(checked = prayer.isCompleted, onCheckedChange = null)

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = PrayerFormat.prayerName(context, prayer.id),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    softWrap = false,   // never break a name into single letters on narrow screens
                )
                if (isCurrent) {
                    Text(
                        text = stringResource(R.string.now_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            if (prayer.isCompleted && !prayer.isOnTime) {
                LateIndicator(onClick = onMarkOnTime)
            }

            // Start and end on one line, or the end drops under the start when the card is too narrow
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (showStartTime) TimePill(PrayerFormat.formatTime(context, prayer.startTime))
                if (showEndTime) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (showStartTime) {
                            Text(stringResource(R.string.prayer_time_separator), style = MaterialTheme.typography.labelLarge)
                        }
                        TimePill(PrayerFormat.formatTime(context, prayer.endTime))
                    }
                }
            }
        }
    }
}

/** Minimal "prayed late" marker: a dot inside a soft ring. Tapping offers to mark the prayer on time. */
@Composable
private fun LateIndicator(onClick: () -> Unit) {
    val description = stringResource(R.string.late_indicator_desc)
    val tint = LocalContentColor.current
    Box(
        modifier = Modifier
            .size(28.dp)   // same height as a time chip so a late card isn't taller; the visual ring is smaller
            .clip(CircleShape)
            .clickable(onClick = onClick, role = Role.Button)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.size(18.dp).clip(CircleShape).background(tint.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(tint.copy(alpha = 0.7f)))
        }
    }
}

/** Small rounded chip holding a clock time with tabular digits */
@Composable
fun TimePill(timeText: String) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = LocalContentColor.current.copy(alpha = 0.08f),
    ) {
        Text(
            text = timeText,
            style = tabular(MaterialTheme.typography.labelLarge),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

/** Shown when exact alarms are blocked by the system, with a shortcut to the setting */
@Composable
private fun ExactAlarmCard(onRequest: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.exact_alarm_title), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.exact_alarm_message), style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onRequest) { Text(stringResource(R.string.exact_alarm_action)) }
        }
    }
}

/** Sample data shared by the previews below */
private fun previewHomeState(now: Long): NativeModels.HomeState {
    return NativeModels.HomeState(
        dateKey = "2026-11-14",
        prayers = listOf(
            NativeModels.UIPrayerItem("Fajr", now - 30_000, now - 25_000, isCompleted = true, isOnTime = true),
            NativeModels.UIPrayerItem("Dhuhr", now - 3_000, now + 9_000, isCompleted = true, isOnTime = false),
            NativeModels.UIPrayerItem("Asr", now + 9_000, now + 18_000, isCompleted = false, isOnTime = false),
            NativeModels.UIPrayerItem("Maghrib", now + 18_000, now + 23_000, isCompleted = true, isOnTime = false),
            NativeModels.UIPrayerItem("Isha", now + 23_000, now + 45_000, isCompleted = false, isOnTime = false),
        ),
        showStartTime = true,
        showEndTime = true,
        currentPrayerIndex = 1,
    )
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
fun HomeScreenPreview() {
    val now = 1_800_000_000L
    WaqtTheme(themeKey = "#34C759") {
        Surface(color = MaterialTheme.colorScheme.background) {
            HomeScreenContent(
                homeState = previewHomeState(now),
                dayOffset = 0,
                nowSec = now,
                needsExactAlarmPermission = true,
                oneHandMode = false,
                legacyLogo = false,
                contentPadding = PaddingValues(16.dp),
                onPreviousDay = {},
                onNextDay = {},
                onTogglePrayer = {},
                onMarkAsOnTime = {},
                onRequestExactAlarm = {},
            )
        }
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
fun HomeScreenOneHandPreview() {
    val now = 1_800_000_000L
    WaqtTheme(themeKey = "#AF52DE") {
        Surface(color = MaterialTheme.colorScheme.background) {
            HomeScreenContent(
                homeState = previewHomeState(now),
                dayOffset = 0,
                nowSec = now,
                needsExactAlarmPermission = false,
                oneHandMode = true,
                legacyLogo = false,
                contentPadding = PaddingValues(16.dp),
                onPreviousDay = {},
                onNextDay = {},
                onTogglePrayer = {},
                onMarkAsOnTime = {},
                onRequestExactAlarm = {},
            )
        }
    }
}

/** Narrowest common phone width with a late prayer, where names used to break into letters */
@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
fun HomeScreenNarrowPreview() {
    val now = 1_800_000_000L
    WaqtTheme(themeKey = "#34C759") {
        Surface(color = MaterialTheme.colorScheme.background) {
            HomeScreenContent(
                homeState = previewHomeState(now),
                dayOffset = 0,
                nowSec = now,
                needsExactAlarmPermission = false,
                oneHandMode = false,
                legacyLogo = false,
                contentPadding = PaddingValues(0.dp),
                onPreviousDay = {},
                onNextDay = {},
                onTogglePrayer = {},
                onMarkAsOnTime = {},
                onRequestExactAlarm = {},
            )
        }
    }
}
