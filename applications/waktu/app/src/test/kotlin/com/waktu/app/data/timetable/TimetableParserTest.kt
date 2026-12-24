package com.waktu.app.data.timetable

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class TimetableParserTest {
    private val fetchedAt = Instant.parse("2026-12-15T02:55:00Z")
    private val source = "https://www.e-solat.gov.my/index.php?r=esolatApi/takwimsolat&zone=PRK02"

    @Test
    fun `parses a full leap year using Malay month names`() {
        val start = LocalDate.of(2028, 1, 1)
        val end = LocalDate.of(2028, 12, 31)

        val days = TimetableParser.parse(
            jsonText = annualPayload(2028, monthStyle = MonthStyle.MALAY),
            requestedZone = "PRK02",
            expectedStart = start,
            expectedEnd = end,
            sourceUrl = source,
            fetchedAt = fetchedAt,
        )

        assertEquals(366, days.size)
        assertEquals(start, days.first().date)
        assertEquals(end, days.last().date)
        assertEquals(LocalDate.of(2028, 2, 29), days[59].date)
        assertTrue(days.all { it.zoneCode == "PRK02" })
        assertTrue(days.all { it.fetchedAt == fetchedAt })
        assertTrue(days.all { it.sourceUrl == source })
    }

    @Test
    fun `parses ISO and English month date variants`() {
        val start = LocalDate.of(2027, 1, 1)
        val end = LocalDate.of(2027, 12, 31)
        val iso = TimetableParser.parse(
            annualPayload(2027, monthStyle = MonthStyle.ISO),
            "PRK02",
            start,
            end,
            source,
            fetchedAt,
        )
        assertEquals(365, iso.size)

        val english = TimetableParser.parse(
            annualPayload(2027, monthStyle = MonthStyle.ENGLISH),
            "PRK02",
            start,
            end,
            source,
            fetchedAt,
        )
        assertEquals(365, english.size)
        assertEquals(iso, english)

        val numeric = TimetableParser.parse(
            annualPayload(2027, monthStyle = MonthStyle.NUMERIC),
            "PRK02",
            start,
            end,
            source,
            fetchedAt,
        )
        assertEquals(365, numeric.size)
        assertEquals(start, numeric.first().date)
        assertEquals(end, numeric.last().date)
    }

    @Test
    fun `rejects malformed JSON`() {
        val error = expectFailure {
            TimetableParser.parse(
                "{not-json",
                "PRK02",
                LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 1, 1),
                source,
                fetchedAt,
            )
        }
        assertTrue(error is TimetableException.InvalidPayload)
    }

    @Test
    fun `rejects a malformed prayer time`() {
        val error = expectFailure {
            TimetableParser.parse(
                payloadForDates(
                    dates = listOf(LocalDate.of(2026, 1, 1)),
                    time = "25:00:00",
                ),
                "PRK02",
                LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 1, 1),
                source,
                fetchedAt,
            )
        }
        assertTrue(error is TimetableException.InvalidPayload)
    }

    @Test
    fun `rejects a mismatched zone`() {
        val error = expectFailure {
            TimetableParser.parse(
                annualPayload(2026, zone = "SGR01"),
                "PRK02",
                LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 1, 1),
                source,
                fetchedAt,
            )
        }
        assertTrue(error is TimetableException.ZoneMismatch)
        assertEquals("PRK02", (error as TimetableException.ZoneMismatch).expected)
        assertEquals("SGR01", error.actual)
    }

    @Test
    fun `rejects a date gap`() {
        val error = expectFailure {
            TimetableParser.parse(
                annualPayload(2026, skip = LocalDate.of(2026, 1, 2)),
                "PRK02",
                LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 1, 3),
                source,
                fetchedAt,
            )
        }
        assertTrue(error is TimetableException.Coverage)
    }

    @Test
    fun `rejects a payload outside the requested coverage`() {
        val error = expectFailure {
            TimetableParser.parse(
                annualPayload(2026),
                "PRK02",
                LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 1, 2),
                source,
                fetchedAt,
            )
        }
        assertTrue(error is TimetableException.Coverage)
    }

    private fun expectFailure(block: () -> Unit): TimetableException {
        try {
            block()
        } catch (error: TimetableException) {
            return error
        }
        throw AssertionError("Expected TimetableException")
    }
}
