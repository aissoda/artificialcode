package com.waktu.app.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AlarmSettingsTest {
    @Test
    fun `disabled legacy master retains chime settings for reenable`() {
        val settings = AlarmSettings.fromStored(enabled = false, storedPrayers = null)
        assertFalse(settings.enabled)
        for (prayer in Prayer.entries) {
            val expected = if (prayer.isObligatory) ReminderMode.SHORT else ReminderMode.OFF
            assertEquals(expected, settings.modeOf(prayer))
        }
    }

    @Test
    fun `defaults are disabled with all five prayers`() {
        val settings = AlarmSettings.fromStored(enabled = null, storedPrayers = null)

        assertFalse(settings.enabled)
        assertEquals(Prayer.obligatory.toSet(), settings.prayers)
        assertEquals(5, settings.prayers.size)
    }

    @Test
    fun `unknown stored prayer values are discarded`() {
        val settings = AlarmSettings.fromStored(
            enabled = true,
            storedPrayers = setOf("fajr", "unknown", "maghrib", "ISHA"),
        )

        assertEquals(setOf(Prayer.FAJR, Prayer.MAGHRIB, Prayer.ISHA), settings.prayers)
        assertEquals("Subuh", Prayer.byCode("fajr")?.label)
    }

    @Test
    fun `explicitly empty stored prayers stay empty instead of re-enabling everything`() {
        val settings = AlarmSettings.fromStored(enabled = true, storedPrayers = emptySet())

        assertEquals(emptySet<Prayer>(), settings.prayers)
    }

    @Test
    fun `legacy enabled kinds upgrade to short so audible chime behavior is retained`() {
        val settings = AlarmSettings.fromStored(
            enabled = true,
            storedPrayers = setOf("fajr", "dhuhr", "isha"),
        )

        Prayer.obligatory.forEach { prayer ->
            val expected = if (prayer in setOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ISHA)) {
                ReminderMode.SHORT
            } else {
                ReminderMode.OFF
            }
            assertEquals(expected, settings.modeOf(prayer))
        }
    }

    @Test
    fun `legacy master enabled without a stored prayer set upgrades obligatory kinds to short`() {
        val settings = AlarmSettings.fromStored(enabled = true, storedPrayers = null)

        Prayer.obligatory.forEach { prayer ->
            assertEquals(ReminderMode.SHORT, settings.modeOf(prayer))
        }
        Prayer.entries.filterNot { it.isObligatory }.forEach { prayer ->
            assertEquals(ReminderMode.OFF, settings.modeOf(prayer))
        }
    }

    @Test
    fun `a true fresh install still defaults obligatory reminders to full`() {
        val settings = AlarmSettings.fromStored(enabled = null, storedPrayers = null)

        Prayer.obligatory.forEach { prayer ->
            assertEquals(ReminderMode.FULL, settings.modeOf(prayer))
        }
    }

    @Test
    fun `optional imsak syuruk and dhuha stay off in defaults and legacy upgrades`() {
        val fresh = AlarmSettings.fromStored(enabled = null, storedPrayers = null)
        val upgraded = AlarmSettings.fromStored(
            enabled = true,
            storedPrayers = setOf("fajr", "dhuhr", "asr", "maghrib", "isha"),
        )

        listOf(fresh, upgraded).forEach { settings ->
            assertEquals(ReminderMode.OFF, settings.modeOf(Prayer.IMSAK))
            assertEquals(ReminderMode.OFF, settings.modeOf(Prayer.SYURUK))
            assertEquals(ReminderMode.OFF, settings.modeOf(Prayer.DHUHA))
        }
        assertEquals(5, upgraded.prayers.size)
    }

    @Test
    fun `every whole minute from zero to thirty is a valid lead`() {
        assertEquals((0..30).toList(), AlarmSettings.PRE_REMINDER_OPTIONS)
        (0..30).forEach { minutes ->
            assertEquals(true, AlarmSettings.isValidLead(minutes))
        }
        assertFalse(AlarmSettings.isValidLead(-1))
        assertFalse(AlarmSettings.isValidLead(31))
    }

    @Test
    fun `non preset leads two seventeen and twenty nine survive a stored round trip`() {
        val configured = AlarmSettings(
            preReminderMinutes = mapOf(
                Prayer.FAJR to 2,
                Prayer.DHUHR to 17,
                Prayer.ASR to 29,
            ),
        )

        val stored = AlarmSettings.encodePreReminders(configured.preReminderMinutes)
        val decoded = AlarmSettings.fromStored(
            enabled = true,
            storedPrayers = emptySet(),
            storedPreReminders = stored,
        )

        assertEquals(2, decoded.leadOf(Prayer.FAJR))
        assertEquals(17, decoded.leadOf(Prayer.DHUHR))
        assertEquals(29, decoded.leadOf(Prayer.ASR))
        assertEquals(configured.preReminderMinutes, decoded.preReminderMinutes)
    }

    @Test
    fun `out of range or malformed stored leads are rejected`() {
        val settings = AlarmSettings.fromStored(
            enabled = true,
            storedPrayers = emptySet(),
            storedPreReminders = setOf(
                "fajr:31",
                "dhuhr:-1",
                "asr:999",
                "maghrib:2",
                "isha:29",
                "imsak:not-a-number",
                "bad:7",
            ),
        )

        assertEquals(mapOf(Prayer.MAGHRIB to 2, Prayer.ISHA to 29), settings.preReminderMinutes)
    }

    @Test
    fun `stored modes and valid pre-reminders are decoded independently`() {
        val settings = AlarmSettings.fromStored(
            enabled = true,
            storedPrayers = setOf("fajr"),
            storedModes = setOf("fajr:short", "imsak:full", "dhuhr:vibrate", "asr:off"),
            storedPreReminders = setOf("fajr:10", "dhuhr:15", "asr:7", "bad:10"),
        )

        assertEquals(ReminderMode.SHORT, settings.modeOf(Prayer.FAJR))
        assertEquals(ReminderMode.FULL, settings.modeOf(Prayer.IMSAK))
        assertEquals(ReminderMode.VIBRATE, settings.modeOf(Prayer.DHUHR))
        assertEquals(ReminderMode.OFF, settings.modeOf(Prayer.ASR))
        assertEquals(10, settings.leadOf(Prayer.FAJR))
        assertEquals(15, settings.leadOf(Prayer.DHUHR))
        assertEquals(7, settings.leadOf(Prayer.ASR))
    }

    @Test
    fun `all five obligatory volumes remain independent and allow mute`() {
        val volumes = Prayer.obligatory.mapIndexed { index, prayer -> prayer to index * 25 }.toMap()
        val settings = AlarmSettings(volumes = volumes)

        assertEquals(volumes, Prayer.obligatory.associateWith { settings.options(it).volume })
        assertFalse(settings.options(Prayer.FAJR).copy(volume = 0).playsSound)
        assertEquals(100, settings.options(Prayer.ISHA).volume)
    }
}
