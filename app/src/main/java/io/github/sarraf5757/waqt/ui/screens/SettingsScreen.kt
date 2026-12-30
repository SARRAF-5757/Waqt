// Settings screen: reminders, calculation options, appearance, history & settings backup, and the danger zone
//
// Structure: SettingsScreen (ViewModel, file pickers, toasts) -> SettingsScreenContent (layout) ->
// small building blocks at the bottom of this file (SettingsCard, ChoiceRow, SliderSetting,
// ColorSwatch, SingleChoiceDialog). Every option that changes prayer times shows the projected
// time next to it, using OptionPreviews computed by the C++ core.

package io.github.sarraf5757.waqt.ui.screens

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MultiChoiceSegmentedButtonRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.sarraf5757.waqt.R
import io.github.sarraf5757.waqt.launcher.AppIcon
import io.github.sarraf5757.waqt.bridge.NativeModels
import io.github.sarraf5757.waqt.ui.OptionLabel
import io.github.sarraf5757.waqt.ui.PrayerFormat
import io.github.sarraf5757.waqt.ui.components.ScreenTitle
import io.github.sarraf5757.waqt.ui.components.WaqtLogo
import io.github.sarraf5757.waqt.ui.theme.CustomFont
import io.github.sarraf5757.waqt.ui.theme.THEME_ACCENT_OPTIONS
import io.github.sarraf5757.waqt.ui.theme.THEME_KEY_DYNAMIC
import io.github.sarraf5757.waqt.ui.theme.WaqtTheme
import io.github.sarraf5757.waqt.ui.theme.isDynamicThemeKey
import io.github.sarraf5757.waqt.ui.theme.tabular
import io.github.sarraf5757.waqt.ui.viewmodels.SettingsViewModel
import java.time.LocalDate
import kotlin.math.roundToInt

/** Which single-choice dialog is open */
private enum class ChoiceDialog { CALCULATION_METHOD, MADHAB, MAGHRIB_END, ISHA_END }

/** One row in a single-choice dialog: stored key, label, and an optional projected time */
private data class ChoiceOption(val key: String, val label: String, val supporting: String?)

/** Wires the ViewModel, file pickers, and toasts to the stateless content */
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, contentPadding: PaddingValues, onOpenAbout: () -> Unit) {
    // collectAsState() makes this composable re-run whenever the flow's value changes
    val prefs = viewModel.prefs.collectAsState().value
    val previews = viewModel.optionPreviews.collectAsState().value
    val userMessage = viewModel.userMessage.collectAsState().value
    val userMessageIsError = viewModel.userMessageIsError.collectAsState().value
    val pendingRestorePayload = viewModel.pendingRestorePayload.collectAsState().value
    val pendingSettingsRestore = viewModel.pendingSettingsRestore.collectAsState().value
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current

    // System file pickers; the lambda runs with the chosen document (null if the user cancelled)
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) viewModel.exportBackup(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.prepareRestore(uri)
    }
    val settingsExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) viewModel.exportSettings(uri)
    }
    val settingsImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.prepareSettingsRestore(uri)
    }
    val fontLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importFont(uri)
    }

    // One-shot toast for export/restore/font results, with a success or failure haptic
    LaunchedEffect(userMessage) {
        if (userMessage != null) {
            haptics.performHapticFeedback(if (userMessageIsError) HapticFeedbackType.Reject else HapticFeedbackType.Confirm)
            Toast.makeText(context, userMessage, Toast.LENGTH_SHORT).show()
            viewModel.clearUserMessage()
        }
    }

    if (prefs == null) return   // still loading

    SettingsScreenContent(
        settings = prefs,
        previews = previews,
        contentPadding = contentPadding,
        onUpdateEndTimeOffset = viewModel::updateEndTimeOffset,
        onUpdateCalculationMethod = viewModel::updateCalculationMethod,
        onUpdateMadhab = viewModel::updateMadhab,
        onUpdateMaghribEndMode = viewModel::updateMaghribEndMode,
        onUpdateMaghribEndCustomMinutes = viewModel::updateMaghribEndCustomMinutes,
        onUpdateIshaEndMode = viewModel::updateIshaEndMode,
        onUpdateShowStartTime = viewModel::updateShowStartTime,
        onUpdateShowEndTime = viewModel::updateShowEndTime,
        onUpdateThemeColor = viewModel::updateThemeColor,
        onUpdateOneHandMode = viewModel::updateOneHandMode,
        onUpdateLegacyIcon = viewModel::updateLegacyIcon,
        // File managers disagree on font MIME types (font/ttf, application/x-font-ttf, octet-stream),
        // so show every file and let importFont() reject anything that is not a real font.
        // Each picker is another app's screen, so hold the icon switch until the user really leaves
        onPickFont = {
            AppIcon.openingOtherScreen = true
            fontLauncher.launch(arrayOf("*/*"))
        },
        onClearFont = viewModel::clearFont,
        onDeleteAllHistory = viewModel::deleteAllHistory,
        onExportBackup = {
            AppIcon.openingOtherScreen = true
            exportLauncher.launch("waqt_backup_" + LocalDate.now() + ".json")
        },
        onRestoreBackup = {
            AppIcon.openingOtherScreen = true
            importLauncher.launch(arrayOf("application/json", "*/*"))
        },
        onExportSettings = {
            AppIcon.openingOtherScreen = true
            settingsExportLauncher.launch("waqt_settings_" + LocalDate.now() + ".json")
        },
        onRestoreSettings = {
            AppIcon.openingOtherScreen = true
            settingsImportLauncher.launch(arrayOf("application/json", "*/*"))
        },
        onOpenAbout = onOpenAbout,
    )

    if (pendingRestorePayload != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissRestoreDialog,
            title = { Text(stringResource(R.string.restore_confirm_title)) },
            text = { Text(stringResource(R.string.restore_confirm_message, pendingRestorePayload.totalRecords)) },
            confirmButton = {
                TextButton(onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.confirmRestore(pendingRestorePayload)
                }) { Text(stringResource(R.string.restore), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissRestoreDialog) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    if (pendingSettingsRestore != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissSettingsRestoreDialog,
            title = { Text(stringResource(R.string.restore_settings_confirm_title)) },
            text = { Text(stringResource(R.string.restore_settings_confirm_message)) },
            confirmButton = {
                TextButton(onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    viewModel.confirmSettingsRestore(pendingSettingsRestore)
                }) { Text(stringResource(R.string.restore)) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissSettingsRestoreDialog) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** Stateless Settings layout; every callback writes one preference */
@Composable
fun SettingsScreenContent(
    settings: NativeModels.PreferenceSettings,
    previews: NativeModels.OptionPreviews?,
    contentPadding: PaddingValues,
    onUpdateEndTimeOffset: (Int) -> Unit,
    onUpdateCalculationMethod: (String) -> Unit,
    onUpdateMadhab: (String) -> Unit,
    onUpdateMaghribEndMode: (String) -> Unit,
    onUpdateMaghribEndCustomMinutes: (Int) -> Unit,
    onUpdateIshaEndMode: (String) -> Unit,
    onUpdateShowStartTime: (Boolean) -> Unit,
    onUpdateShowEndTime: (Boolean) -> Unit,
    onUpdateThemeColor: (String) -> Unit,
    onUpdateOneHandMode: (Boolean) -> Unit,
    onUpdateLegacyIcon: (Boolean) -> Unit,
    onPickFont: () -> Unit,
    onClearFont: () -> Unit,
    onDeleteAllHistory: () -> Unit,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onExportSettings: () -> Unit,
    onRestoreSettings: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    // remember { mutableStateOf(x) } = a value that survives re-runs of this function and
    // triggers a re-run when its .value changes (Compose's reactive state cell)
    val showDeleteDialog = remember { mutableStateOf(false) }
    val openDialog = remember { mutableStateOf<ChoiceDialog?>(null) }

    // --- Helpers that turn a preview timestamp (0 = unknown) into a short string or null ---

    fun timeAt(times: LongArray?, index: Int): String? {
        if (times == null || index < 0 || index >= times.size) return null
        if (times[index] <= 0) return null
        return PrayerFormat.formatTime(context, times[index])
    }

    fun asrPreview(madhabKey: String): String? {
        val asr = timeAt(previews?.asrStartByMadhab, PrayerFormat.indexOf(PrayerFormat.MADHABS, madhabKey))
        if (asr == null) return null
        return context.getString(R.string.preview_asr_begins, asr)
    }

    fun methodPreview(methodKey: String): String? {
        val index = PrayerFormat.indexOf(PrayerFormat.CALCULATION_METHODS, methodKey)
        val fajr = timeAt(previews?.fajrByMethod, index)
        val isha = timeAt(previews?.ishaByMethod, index)
        if (fajr == null || isha == null) return null
        return context.getString(R.string.preview_fajr_isha, fajr, isha)
    }

    val hasCustomFont = settings.fontFile.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding)
            .padding(horizontal = 20.dp),
    ) {
        ScreenTitle(stringResource(R.string.settings_title)) {
            IconButton(onClick = onOpenAbout) {
                Icon(Icons.Outlined.Info, contentDescription = stringResource(R.string.about_button_desc))
            }
        }

        // ---------- Notifications ----------
        SectionHeader(stringResource(R.string.section_notifications))
        SettingsCard {
            SliderSetting(
                title = stringResource(R.string.end_time_reminder_label),
                value = settings.endTimeOffset,
                range = 0..60,
                step = 5,
                valueText = { minutes ->
                    if (minutes == 0) stringResource(R.string.reminder_off) else stringResource(R.string.minutes_value, minutes)
                },
                onCommit = onUpdateEndTimeOffset,
            )
        }

        // ---------- Prayer times ----------
        SectionHeader(stringResource(R.string.section_prayer_times))
        SettingsCard {
            ChoiceRow(
                label = stringResource(R.string.calculation_method_label),
                value = PrayerFormat.labelFor(context, PrayerFormat.CALCULATION_METHODS, settings.calculationMethod),
                detail = methodPreview(settings.calculationMethod),
                onClick = { openDialog.value = ChoiceDialog.CALCULATION_METHOD },
            )
            SettingsDivider()
            ChoiceRow(
                label = stringResource(R.string.madhab_label),
                value = PrayerFormat.labelFor(context, PrayerFormat.MADHABS, settings.madhab),
                detail = asrPreview(settings.madhab),
                onClick = { openDialog.value = ChoiceDialog.MADHAB },
            )
            SettingsDivider()
            ChoiceRow(
                label = stringResource(R.string.maghrib_end_label),
                value = stringResource(PrayerFormat.maghribEndLabel(settings.maghribEndMode)),
                detail = timeAt(previews?.maghribEndTimes, PrayerFormat.MAGHRIB_END_KEYS.indexOf(settings.maghribEndMode)),
                onClick = { openDialog.value = ChoiceDialog.MAGHRIB_END },
            )
            if (settings.maghribEndMode == "FIXED_MINUTES") {
                SliderSetting(
                    title = stringResource(R.string.maghrib_fixed_minutes_label),
                    value = settings.maghribEndCustomMinutes,
                    range = 30..120,
                    step = 5,
                    valueText = { minutes -> stringResource(R.string.minutes_value, minutes) },
                    onCommit = onUpdateMaghribEndCustomMinutes,
                )
            }
            SettingsDivider()
            ChoiceRow(
                label = stringResource(R.string.isha_end_label),
                value = stringResource(PrayerFormat.ishaEndLabel(settings.ishaEndMode)),
                detail = timeAt(previews?.ishaEndTimes, PrayerFormat.ISHA_END_KEYS.indexOf(settings.ishaEndMode)),
                onClick = { openDialog.value = ChoiceDialog.ISHA_END },
            )
        }

        // ---------- Appearance ----------
        SectionHeader(stringResource(R.string.section_appearance))
        SettingsCard {
            // Which times appear on the Home prayer cards
            ListItem(
                supportingContent = {
                    MultiChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        SegmentedButton(
                            checked = settings.showStartTime,
                            onCheckedChange = { checked ->
                                haptics.performHapticFeedback(if (checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                                onUpdateShowStartTime(checked)
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            label = { Text(stringResource(R.string.start_time)) },
                        )
                        SegmentedButton(
                            checked = settings.showEndTime,
                            onCheckedChange = { checked ->
                                haptics.performHapticFeedback(if (checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                                onUpdateShowEndTime(checked)
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            label = { Text(stringResource(R.string.end_time)) },
                        )
                    }
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                content = { Text(stringResource(R.string.time_display_label)) },
            )
            SettingsDivider()
            // One-hand mode: Home and History move their controls to the bottom
            ListItem(
                supportingContent = { Text(stringResource(R.string.one_hand_mode_desc)) },
                trailingContent = {
                    Switch(
                        checked = settings.oneHandMode,
                        onCheckedChange = { checked ->
                            haptics.performHapticFeedback(if (checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                            onUpdateOneHandMode(checked)
                        },
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable {
                    haptics.performHapticFeedback(if (settings.oneHandMode) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                    onUpdateOneHandMode(!settings.oneHandMode)
                },
                content = { Text(stringResource(R.string.one_hand_mode_label)) },
            )
            SettingsDivider()
            // App font: tap to pick a .ttf/.otf file; the X returns to the system font.
            // The row itself is rendered in the chosen font, so it doubles as the preview.
            ListItem(
                supportingContent = {
                    if (hasCustomFont) {
                        Text(CustomFont.displayName(settings.fontFile), color = MaterialTheme.colorScheme.primary)
                    } else {
                        Column {
                            Text(stringResource(R.string.font_system_default), color = MaterialTheme.colorScheme.primary)
                            Text(stringResource(R.string.font_desc), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                },
                trailingContent = {
                    if (hasCustomFont) {
                        IconButton(onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.ToggleOff)
                            onClearFont()
                        }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.font_clear_desc))
                        }
                    } else {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    }
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable(onClick = onPickFont),
                content = { Text(stringResource(R.string.font_label)) },
            )
            SettingsDivider()
            // Accent color: Material You first, then the presets
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(stringResource(R.string.theme_color_label), style = MaterialTheme.typography.bodyLarge)
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val dynamicPrimary = if (isSystemInDarkTheme()) dynamicDarkColorScheme(context).primary else dynamicLightColorScheme(context).primary
                        ColorSwatch(
                            color = dynamicPrimary,
                            label = stringResource(R.string.material_you),
                            selected = isDynamicThemeKey(settings.themeColor),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                onUpdateThemeColor(THEME_KEY_DYNAMIC)
                            },
                        )
                    }
                    for (option in THEME_ACCENT_OPTIONS) {
                        ColorSwatch(
                            color = option.color,
                            label = stringResource(option.nameRes),
                            selected = !isDynamicThemeKey(settings.themeColor) && settings.themeColor.equals(option.key, ignoreCase = true),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                onUpdateThemeColor(option.key)
                            },
                        )
                    }
                }
            }
            SettingsDivider()
            // App icon: launcher icon and the logo on Home & About
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(stringResource(R.string.app_icon_label), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.app_icon_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconChoice(
                        legacy = false,
                        label = stringResource(R.string.app_icon_waqt),
                        selected = !settings.legacyIcon,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            onUpdateLegacyIcon(false)
                        },
                    )
                    IconChoice(
                        legacy = true,
                        label = stringResource(R.string.app_icon_legacy),
                        selected = settings.legacyIcon,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            onUpdateLegacyIcon(true)
                        },
                    )
                }
            }
        }

        // ---------- Backup ----------
        SectionHeader(stringResource(R.string.section_backup_restore))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledTonalButton(onClick = onExportBackup, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.export_backup_btn))
            }
            FilledTonalButton(onClick = onRestoreBackup, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.restore_backup_btn))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledTonalButton(onClick = onExportSettings, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.export_settings_btn))
            }
            FilledTonalButton(onClick = onRestoreSettings, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.restore_settings_btn))
            }
        }

        // ---------- Danger zone ----------
        SectionHeader(stringResource(R.string.section_danger_zone))
        Button(
            onClick = { showDeleteDialog.value = true },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ),
        ) {
            Text(stringResource(R.string.delete_all_records_btn))
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showDeleteDialog.value) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog.value = false },
            title = { Text(stringResource(R.string.delete_all_records_dialog_title)) },
            text = { Text(stringResource(R.string.delete_all_records_dialog_text)) },
            confirmButton = {
                TextButton(onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    showDeleteDialog.value = false
                    onDeleteAllHistory()
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog.value = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    // ---------- Pickers (one dialog per option kind) ----------
    when (openDialog.value) {
        ChoiceDialog.CALCULATION_METHOD -> {
            val options = mutableListOf<ChoiceOption>()
            for (method in PrayerFormat.CALCULATION_METHODS) {
                options.add(ChoiceOption(method.key, stringResource(method.labelRes), methodPreview(method.key)))
            }
            SingleChoiceDialog(
                title = stringResource(R.string.calculation_method_label),
                options = options,
                selectedKey = settings.calculationMethod,
                onSelect = { key ->
                    onUpdateCalculationMethod(key)
                    openDialog.value = null
                },
                onDismiss = { openDialog.value = null },
            )
        }
        ChoiceDialog.MADHAB -> {
            val options = mutableListOf<ChoiceOption>()
            for (madhab in PrayerFormat.MADHABS) {
                options.add(ChoiceOption(madhab.key, stringResource(madhab.labelRes), asrPreview(madhab.key)))
            }
            SingleChoiceDialog(
                title = stringResource(R.string.madhab_label),
                options = options,
                selectedKey = settings.madhab,
                onSelect = { key ->
                    onUpdateMadhab(key)
                    openDialog.value = null
                },
                onDismiss = { openDialog.value = null },
            )
        }
        ChoiceDialog.MAGHRIB_END -> {
            val options = mutableListOf<ChoiceOption>()
            for (index in PrayerFormat.MAGHRIB_END_KEYS.indices) {
                val key = PrayerFormat.MAGHRIB_END_KEYS[index]
                options.add(ChoiceOption(key, stringResource(PrayerFormat.maghribEndLabel(key)), timeAt(previews?.maghribEndTimes, index)))
            }
            SingleChoiceDialog(
                title = stringResource(R.string.maghrib_end_label),
                options = options,
                selectedKey = settings.maghribEndMode,
                onSelect = { key ->
                    onUpdateMaghribEndMode(key)
                    openDialog.value = null
                },
                onDismiss = { openDialog.value = null },
            )
        }
        ChoiceDialog.ISHA_END -> {
            val options = mutableListOf<ChoiceOption>()
            for (index in PrayerFormat.ISHA_END_KEYS.indices) {
                val key = PrayerFormat.ISHA_END_KEYS[index]
                options.add(ChoiceOption(key, stringResource(PrayerFormat.ishaEndLabel(key)), timeAt(previews?.ishaEndTimes, index)))
            }
            SingleChoiceDialog(
                title = stringResource(R.string.isha_end_label),
                options = options,
                selectedKey = settings.ishaEndMode,
                onSelect = { key ->
                    onUpdateIshaEndMode(key)
                    openDialog.value = null
                },
                onDismiss = { openDialog.value = null },
            )
        }
        null -> Unit
    }
}

// ---------------------------------------------------------------------------------------------
// Building blocks
// ---------------------------------------------------------------------------------------------

/** Small primary-colored section label */
@Composable
fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 24.dp, bottom = 8.dp),
    )
}

/** Tonal card grouping related settings rows; `content` is the rows, stacked vertically */
@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column { content() }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
    )
}

/**
 * Row showing the current choice (`value`) and an optional projected time (`detail`);
 * tapping opens the matching picker dialog.
 */
@Composable
private fun ChoiceRow(label: String, value: String, detail: String?, onClick: () -> Unit) {
    ListItem(
        supportingContent = {
            Column {
                Text(value, color = MaterialTheme.colorScheme.primary)
                if (detail != null) {
                    Text(detail, style = tabular(MaterialTheme.typography.bodySmall), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
        content = { Text(label) },
    )
}

/** Discrete slider that ticks while dragging and commits once released */
@Composable
private fun SliderSetting(
    title: String,
    value: Int,
    range: IntRange,
    step: Int,
    valueText: @Composable (Int) -> String,
    onCommit: (Int) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val steps = ((range.last - range.first) / step - 1).coerceAtLeast(0)
    // Slider position while dragging; remember(value) resets it when a new stored value arrives
    val sliderState = remember(value) { SliderState(value.toFloat(), steps, range.first.toFloat()..range.last.toFloat()) }

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(
                text = valueText(sliderState.value.roundToInt()),
                style = tabular(MaterialTheme.typography.labelLarge),
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            state = sliderState,
            onValueChange = { newValue ->
                val before = sliderState.value.roundToInt()
                sliderState.value = newValue   // setter snaps to the nearest step
                if (sliderState.value.roundToInt() != before) {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                }
            },
            onValueChangeFinished = { onCommit(sliderState.value.roundToInt()) },
        )
    }
}

/** Circular accent swatch with a check mark when selected */
@Composable
private fun ColorSwatch(color: Color, label: String, selected: Boolean, onClick: () -> Unit) {
    val checkTint = if (color.luminance() > 0.5f) Color.Black else Color.White
    val ring = if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(64.dp)
            .clip(MaterialTheme.shapes.medium)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(color)
                .then(ring),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = checkTint)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

/** Launcher-style tile previewing one app icon, outlined when selected */
@Composable
private fun IconChoice(legacy: Boolean, label: String, selected: Boolean, onClick: () -> Unit) {
    val ring = if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.large) else Modifier
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(72.dp)
            .clip(MaterialTheme.shapes.medium)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .then(ring),
            contentAlignment = Alignment.Center,
        ) {
            WaqtLogo(legacy = legacy, modifier = Modifier.size(56.dp))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

/** Radio list dialog for picking one option; `supporting` shows the projected time */
@Composable
private fun SingleChoiceDialog(
    title: String,
    options: List<ChoiceOption>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                for (option in options) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .selectable(
                                selected = option.key == selectedKey,
                                role = Role.RadioButton,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                    onSelect(option.key)
                                },
                            )
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option.key == selectedKey, onClick = null)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(option.label, style = MaterialTheme.typography.bodyLarge)
                            if (option.supporting != null) {
                                Text(option.supporting, style = tabular(MaterialTheme.typography.bodyMedium), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
fun SettingsScreenPreview() {
    val mockSettings = NativeModels.PreferenceSettings(
        showStartTime = true,
        showEndTime = true,
        calculationMethod = "MuslimWorldLeague",
        madhab = "shafi",
        themeColor = "#34C759",
        endTimeOffset = 15,
        latitude = 0.0,
        longitude = 0.0,
        hasLocation = false,
        historyMajorView = "MATRIX",
        historyGranularity = "MAX_DAYS",
        maghribEndMode = "FIXED_MINUTES",
        maghribEndCustomMinutes = 90,
        ishaEndMode = "ISLAMIC_MIDNIGHT",
        oneHandMode = false,
        fontFile = "1731650000000-Inter.ttf",
        legacyIcon = false,
    )
    WaqtTheme(themeKey = "#34C759") {
        Surface(color = MaterialTheme.colorScheme.background) {
            SettingsScreenContent(
                settings = mockSettings,
                previews = NativeModels.OptionPreviews(LongArray(4), LongArray(4), LongArray(2), LongArray(12), LongArray(12)),
                contentPadding = PaddingValues(16.dp),
                onUpdateEndTimeOffset = {},
                onUpdateCalculationMethod = {},
                onUpdateMadhab = {},
                onUpdateMaghribEndMode = {},
                onUpdateMaghribEndCustomMinutes = {},
                onUpdateIshaEndMode = {},
                onUpdateShowStartTime = {},
                onUpdateShowEndTime = {},
                onUpdateThemeColor = {},
                onUpdateOneHandMode = {},
                onUpdateLegacyIcon = {},
                onPickFont = {},
                onClearFont = {},
                onDeleteAllHistory = {},
                onExportBackup = {},
                onRestoreBackup = {},
                onExportSettings = {},
                onRestoreSettings = {},
                onOpenAbout = {},
            )
        }
    }
}
