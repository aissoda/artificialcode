package com.waktu.app.alarm

import androidx.annotation.StringRes
import com.waktu.app.R
import com.waktu.app.data.timetable.PrayerDay
import java.time.LocalTime

/**
 * A timed reminder kind. The five obligatory prayers are [obligatory]; Imsak, Syuruk and
 * Dhuha are optional reminders and are off by default.
 */
enum class Prayer(
    val code: String,
    val label: String,
    val isObligatory: Boolean,
    @StringRes val labelRes: Int,
) {
    IMSAK("imsak", "Imsak", false, R.string.prayer_imsak),
    FAJR("fajr", "Subuh", true, R.string.prayer_fajr),
    SYURUK("syuruk", "Syuruk", false, R.string.prayer_syuruk),
    DHUHA("dhuha", "Dhuha", false, R.string.prayer_dhuha),
    DHUHR("dhuhr", "Zohor", true, R.string.prayer_dhuhr),
    ASR("asr", "Asar", true, R.string.prayer_asr),
    MAGHRIB("maghrib", "Maghrib", true, R.string.prayer_maghrib),
    ISHA("isha", "Isyak", true, R.string.prayer_isha),
    ;

    fun timeOf(day: PrayerDay): LocalTime = when (this) {
        IMSAK -> day.imsak
        FAJR -> day.fajr
        SYURUK -> day.syuruk
        DHUHA -> day.dhuha
        DHUHR -> day.dhuhr
        ASR -> day.asr
        MAGHRIB -> day.maghrib
        ISHA -> day.isha
    }

    companion object {
        val obligatory: List<Prayer> = entries.filter { it.isObligatory }

        fun byCode(code: String): Prayer? = entries.firstOrNull { it.code == code || it.name == code }
    }
}

enum class ReminderMode(
    val storageKey: String,
    val label: String,
    @StringRes val labelRes: Int,
) {
    OFF("off", "Mati", R.string.reminder_off),
    SHORT("short", "Loceng pendek (lama)", R.string.reminder_short),
    VIBRATE("vibrate", "Getaran", R.string.reminder_vibrate),
    SILENT("silent", "Senyap", R.string.reminder_silent),
    AZAN("azan", "Azan", R.string.reminder_azan),
    FULL("full", "Azan + getaran", R.string.reminder_azan_vibrate),
    ;

    companion object {
        fun fromStored(raw: String?): ReminderMode =
            entries.firstOrNull { it.storageKey == raw } ?: OFF
    }
}

/** The sound selected independently of whether sound is currently on, off, or muted. */
enum class SoundKind(val storageKey: String) {
    CHIME("chime"),
    AZAN("azan"),
    ;

    companion object {
        fun fromStored(raw: String?): SoundKind? =
            entries.firstOrNull { it.storageKey == raw }
    }
}
