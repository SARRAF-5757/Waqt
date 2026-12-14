// Turns core IDs and timestamps into localized display text

package io.github.sarraf5757.waqt.ui

import android.content.Context
import android.text.format.DateFormat
import androidx.annotation.StringRes
import io.github.sarraf5757.waqt.R
import java.util.Date

/** A selectable option: the key the core stores and the string resource for its label */
data class OptionLabel(val key: String, @StringRes val labelRes: Int)

/** `object` = a singleton holding plain functions; call them as PrayerFormat.xxx() */
object PrayerFormat {

    /** Prayer IDs in display order, matching the C++ Prayer enum */
    val PRAYER_IDS = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")

    /** Storage keys for the Maghrib end modes, in the order the core returns previews */
    val MAGHRIB_END_KEYS = listOf("TIED_TO_ISHA", "RED_TWILIGHT", "WHITE_TWILIGHT", "FIXED_MINUTES")

    /** Storage keys for the Isha end modes, in the order the core returns previews */
    val ISHA_END_KEYS = listOf("ISLAMIC_MIDNIGHT", "FIRST_THIRD", "ASTRONOMICAL_MIDNIGHT", "FAJR_START")

    /** Calculation methods in the same order as the C++ CalculationMethod enum */
    val CALCULATION_METHODS = listOf(
        OptionLabel("MoonsightingCommittee", R.string.calc_moonsighting_committee),
        OptionLabel("MuslimWorldLeague", R.string.calc_muslim_world_league),
        OptionLabel("Egyptian", R.string.calc_egyptian),
        OptionLabel("Karachi", R.string.calc_karachi),
        OptionLabel("UmmAlQura", R.string.calc_umm_al_qura),
        OptionLabel("Dubai", R.string.calc_dubai),
        OptionLabel("NorthAmerica", R.string.calc_isna),
        OptionLabel("Kuwait", R.string.calc_kuwait),
        OptionLabel("Qatar", R.string.calc_qatar),
        OptionLabel("Singapore", R.string.calc_singapore),
        OptionLabel("Turkey", R.string.calc_turkey),
        OptionLabel("Tehran", R.string.calc_tehran),
    )

    /** Madhabs in the same order as the C++ Madhab enum */
    val MADHABS = listOf(
        OptionLabel("shafi", R.string.madhab_shafi),
        OptionLabel("hanafi", R.string.madhab_hanafi),
    )

    /** Localized prayer name for a core prayer ID */
    fun prayerName(context: Context, prayerId: String): String {
        val res = when (prayerId) {
            "Fajr" -> R.string.prayer_fajr
            "Dhuhr" -> R.string.prayer_dhuhr
            "Asr" -> R.string.prayer_asr
            "Maghrib" -> R.string.prayer_maghrib
            "Isha" -> R.string.prayer_isha
            else -> return prayerId
        }
        return context.getString(res)
    }

    /** Clock time in the device's 12/24-hour format, or a placeholder when unknown */
    fun formatTime(context: Context, epochSeconds: Long): String {
        if (epochSeconds <= 0) return context.getString(R.string.time_unknown)
        return DateFormat.getTimeFormat(context).format(Date(epochSeconds * 1000))
    }

    /** Remaining duration as "1h 12m" or "12m" */
    fun formatCountdown(context: Context, remainingSeconds: Long): String {
        val totalMinutes = (remainingSeconds.coerceAtLeast(0) + 59) / 60
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return if (hours > 0) {
            context.getString(R.string.countdown_hours_minutes, hours, minutes)
        } else {
            context.getString(R.string.countdown_minutes, minutes)
        }
    }

    @StringRes
    fun maghribEndLabel(key: String): Int {
        return when (key) {
            "RED_TWILIGHT" -> R.string.maghrib_end_red_twilight
            "WHITE_TWILIGHT" -> R.string.maghrib_end_white_twilight
            "FIXED_MINUTES" -> R.string.maghrib_end_fixed_minutes
            else -> R.string.maghrib_end_tied_to_isha
        }
    }

    @StringRes
    fun ishaEndLabel(key: String): Int {
        return when (key) {
            "FIRST_THIRD" -> R.string.isha_end_first_third
            "ASTRONOMICAL_MIDNIGHT" -> R.string.isha_end_astronomical_midnight
            "FAJR_START" -> R.string.isha_end_fajr_start
            else -> R.string.isha_end_islamic_midnight
        }
    }

    /** Position of `key` in an option list, or -1 when it is unknown */
    fun indexOf(options: List<OptionLabel>, key: String): Int {
        for (index in options.indices) {
            if (options[index].key == key) return index
        }
        return -1
    }

    /** Localized label for a storage key, falling back to the key itself */
    fun labelFor(context: Context, options: List<OptionLabel>, key: String): String {
        val index = indexOf(options, key)
        if (index < 0) return key
        return context.getString(options[index].labelRes)
    }
}
