package com.waktu.app.data.hijri

import com.waktu.app.data.timetable.PrayerDay
import java.time.LocalDate

/** A Hijri date exactly as supplied by JAKIM e-Solat (format yyyy-MM-dd). */
data class HijriDate(val year: Int, val month: Int, val day: Int)

data class HijriMonthRef(val year: Int, val month: Int) : Comparable<HijriMonthRef> {
    override fun compareTo(other: HijriMonthRef): Int =
        compareValuesBy(this, other, { it.year }, { it.month })
}

data class HijriCell(val hijriDay: Int, val gregorianDate: LocalDate)

data class HijriMonthView(
    val month: HijriMonthRef,
    val label: String,
    /** Seven columns Sunday..Saturday; null cells pad the beginning/end of the month. */
    val weeks: List<List<HijriCell?>>,
    val dayCount: Int,
    /** True only when cached JAKIM rows cover 1..end of this Hijri month with no gaps. */
    val isComplete: Boolean,
    val missingInternalDates: List<LocalDate>,
    val hasDuplicateOrGap: Boolean,
)

/**
 * Builds a Hijri month grid only from cached JAKIM prayer rows. It never derives or
 * estimates a Hijri date arithmetically; uncached dates are reported as missing.
 * Month names are display labels for the JAKIM-supplied Hijri month number.
 */
object HijriCalendar {
    private val PATTERN = Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})$""")

    val MONTH_NAMES = listOf(
        "Muharam", "Safar", "Rabiulawal", "Rabiulakhir", "Jamadilawal", "Jamadilakhir",
        "Rejab", "Syaaban", "Ramadan", "Syawal", "Zulkaedah", "Zulhijjah",
    )

    fun parse(raw: String): HijriDate? {
        val match = PATTERN.matchEntire(raw.trim()) ?: return null
        val year = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val day = match.groupValues[3].toIntOrNull() ?: return null
        if (year !in 1..9999 || month !in 1..12 || day !in 1..30) return null
        return HijriDate(year, month, day)
    }

    fun monthName(month: Int): String = MONTH_NAMES.getOrElse(month - 1) { "Bulan $month" }

    fun monthLabel(ref: HijriMonthRef): String = "${monthName(ref.month)} ${ref.year}"

    fun format(date: HijriDate): String = "${date.day} ${monthName(date.month)} ${date.year}"

    fun availableMonths(days: List<PrayerDay>, zoneCode: String): List<HijriMonthRef> =
        days.asSequence()
            .filter { it.zoneCode == zoneCode }
            .mapNotNull { parse(it.hijri) }
            .map { HijriMonthRef(it.year, it.month) }
            .distinct()
            .sorted()
            .toList()

    fun buildMonth(days: List<PrayerDay>, zoneCode: String, ref: HijriMonthRef): HijriMonthView? {
        val zoneDays: Map<LocalDate, HijriDate> = days.asSequence()
            .filter { it.zoneCode == zoneCode }
            .mapNotNull { day -> parse(day.hijri)?.let { day.date to it } }
            .toMap()

        val matching = zoneDays.entries
            .filter { (_, hijri) -> hijri.year == ref.year && hijri.month == ref.month }
            .sortedBy { it.key }
        if (matching.isEmpty()) return null

        val firstDate = matching.first().key
        val lastDate = matching.last().key
        val missingInternal = mutableListOf<LocalDate>()
        var cursor = firstDate
        while (!cursor.isAfter(lastDate)) {
            val hijri = zoneDays[cursor]
            if (hijri == null || hijri.year != ref.year || hijri.month != ref.month) {
                missingInternal += cursor
            }
            cursor = cursor.plusDays(1)
        }

        var hasDuplicateOrGap = matching.size != matching.map { it.value.day }.distinct().size
        for (index in 1 until matching.size) {
            val previous = matching[index - 1].value.day
            val current = matching[index].value.day
            if (current != previous + 1) {
                hasDuplicateOrGap = true
                break
            }
        }

        val firstHijri = matching.first().value
        val lastHijri = matching.last().value
        val nextDate = lastDate.plusDays(1)
        val nextHijri = zoneDays[nextDate]
        val endedMonth = when (lastHijri.day) {
            30 -> true
            29 -> nextHijri != null && (nextHijri.year != ref.year || nextHijri.month != ref.month)
            else -> false
        }
        val isComplete = firstHijri.day == 1 &&
            missingInternal.isEmpty() &&
            !hasDuplicateOrGap &&
            endedMonth

        val cells: List<HijriCell?> = matching.map { (date, hijri) -> HijriCell(hijri.day, date) }
        val leadingBlanks = firstDate.dayOfWeek.value % 7 // Sunday = 0 ... Saturday = 6
        val withLeading = List(leadingBlanks) { null } + cells
        val trailingBlanks = (7 - (withLeading.size % 7)) % 7
        val padded = withLeading + List(trailingBlanks) { null }

        return HijriMonthView(
            month = ref,
            label = monthLabel(ref),
            weeks = padded.chunked(7),
            dayCount = matching.size,
            isComplete = isComplete,
            missingInternalDates = missingInternal.toList(),
            hasDuplicateOrGap = hasDuplicateOrGap,
        )
    }
}
