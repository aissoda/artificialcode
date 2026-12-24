package com.waktu.app.data.timetable

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.Locale

object TimetableParser {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private val isoDate = Regex("""^(\d{4})[-/](\d{1,2})[-/](\d{1,2})$""")
    private val numericDate = Regex("""^(\d{1,2})[-/](\d{1,2})[-/](\d{4})$""")
    private val namedDate = Regex("""^(\d{1,2})[-/ ]([A-Za-z.]+)[-/ ](\d{4})$""")
    private val clockTime = Regex("""^([01]?\d|2[0-3]):([0-5]\d)(?::([0-5]\d))?$""")

    private val monthNumbers = mapOf(
        "jan" to 1, "januari" to 1, "january" to 1,
        "feb" to 2, "februari" to 2, "february" to 2,
        "mac" to 3, "mar" to 3, "march" to 3,
        "apr" to 4, "april" to 4,
        "mei" to 5, "may" to 5,
        "jun" to 6, "june" to 6,
        "jul" to 7, "julai" to 7, "july" to 7,
        "ogos" to 8, "aug" to 8, "august" to 8,
        "sep" to 9, "sept" to 9, "september" to 9,
        "okt" to 10, "oct" to 10, "october" to 10,
        "nov" to 11, "november" to 11,
        "dis" to 12, "des" to 12, "dec" to 12, "december" to 12,
    )

    fun parse(
        jsonText: String,
        requestedZone: String,
        expectedStart: LocalDate,
        expectedEnd: LocalDate,
        sourceUrl: String,
        fetchedAt: Instant,
    ): List<PrayerDay> {
        val response = try {
            json.decodeFromString<EsolatResponse>(jsonText)
        } catch (error: Exception) {
            throw TimetableException.InvalidPayload("Respons JAKIM tidak dapat dibaca.")
        }

        if (response.status?.trim()?.startsWith("OK", ignoreCase = true) != true) {
            throw TimetableException.InvalidPayload("JAKIM tidak memulangkan status yang sah.")
        }
        if (response.zone?.trim() != requestedZone) {
            throw TimetableException.ZoneMismatch(requestedZone, response.zone)
        }
        if (response.prayerTime.isEmpty()) {
            throw TimetableException.InvalidPayload("JAKIM tidak memulangkan waktu solat.")
        }

        val expectedDays = ChronoUnit.DAYS.between(expectedStart, expectedEnd) + 1
        if (response.prayerTime.size.toLong() != expectedDays) {
            throw TimetableException.Coverage(
                "Liputan tarikh tidak lengkap: dijangka $expectedDays hari, diterima ${response.prayerTime.size}.",
            )
        }

        val days = response.prayerTime.map { row ->
            val rawDate = row.date?.trim()
                ?: throw TimetableException.InvalidPayload("Tarikh JAKIM tiada.")
            val date = parseDate(rawDate)
                ?: throw TimetableException.InvalidPayload("Tarikh JAKIM tidak sah: $rawDate.")
            if (date.isBefore(expectedStart) || date.isAfter(expectedEnd)) {
                throw TimetableException.Coverage("Tarikh $date berada di luar liputan yang diminta.")
            }
            PrayerDay(
                zoneCode = requestedZone,
                date = date,
                hijri = row.hijri.orEmpty(),
                imsak = parseTime(row.imsak, "Imsak", date),
                fajr = parseTime(row.fajr, "Subuh", date),
                syuruk = parseTime(row.syuruk, "Syuruk", date),
                dhuha = parseTime(row.dhuha, "Dhuha", date),
                dhuhr = parseTime(row.dhuhr, "Zohor", date),
                asr = parseTime(row.asr, "Asar", date),
                maghrib = parseTime(row.maghrib, "Maghrib", date),
                isha = parseTime(row.isha, "Isyak", date),
                sourceUrl = sourceUrl,
                fetchedAt = fetchedAt,
            )
        }.sortedBy { it.date }

        days.zipWithNext().forEach { (current, next) ->
            if (next.date != current.date.plusDays(1)) {
                throw TimetableException.Coverage(
                    "Liputan tarikh tidak berturutan antara ${current.date} dan ${next.date}.",
                )
            }
        }
        if (days.first().date != expectedStart || days.last().date != expectedEnd) {
            throw TimetableException.Coverage(
                "Liputan tarikh tidak bermula ${expectedStart} dan berakhir ${expectedEnd}.",
            )
        }
        return days
    }

    fun parseDate(raw: String): LocalDate? {
        val value = raw.trim()
        isoDate.matchEntire(value)?.let { match ->
            return buildDate(match.groupValues[1], match.groupValues[2], match.groupValues[3])
        }
        numericDate.matchEntire(value)?.let { match ->
            return buildDate(match.groupValues[3], match.groupValues[2], match.groupValues[1])
        }
        namedDate.matchEntire(value)?.let { match ->
            val month = monthNumbers[match.groupValues[2].lowercase(Locale.ROOT).trimEnd('.')]
                ?: return null
            return buildDate(match.groupValues[3], month.toString(), match.groupValues[1])
        }
        return null
    }

    private fun buildDate(year: String, month: String, day: String): LocalDate? = try {
        LocalDate.of(year.toInt(), month.toInt(), day.toInt())
    } catch (error: DateTimeException) {
        null
    } catch (error: NumberFormatException) {
        null
    }

    private fun parseTime(raw: String?, label: String, date: LocalDate): LocalTime {
        val value = raw?.trim()
            ?: throw TimetableException.InvalidPayload("Waktu $label tiada untuk $date.")
        val match = clockTime.matchEntire(value)
            ?: throw TimetableException.InvalidPayload("Waktu $label tidak sah untuk $date: $value.")
        val hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].toInt()
        val second = match.groupValues[3].ifBlank { "0" }.toInt()
        return LocalTime.of(hour, minute, second)
    }

    @Serializable
    private data class EsolatResponse(
        val prayerTime: List<EsolatDay> = emptyList(),
        val status: String? = null,
        val zone: String? = null,
    )

    @Serializable
    private data class EsolatDay(
        @SerialName("date") val date: String? = null,
        val hijri: String? = null,
        val imsak: String? = null,
        val fajr: String? = null,
        val syuruk: String? = null,
        val dhuha: String? = null,
        val dhuhr: String? = null,
        val asr: String? = null,
        val maghrib: String? = null,
        val isha: String? = null,
    )
}
