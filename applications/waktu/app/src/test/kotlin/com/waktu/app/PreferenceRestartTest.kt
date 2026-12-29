package com.waktu.app

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.waktu.app.alarm.*
import com.waktu.app.data.preferences.DataStoreAppearanceStore
import com.waktu.app.data.preferences.PlannerStore
import com.waktu.app.ui.homeHijri
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate
import java.time.LocalTime

class PreferenceRestartTest {
    @get:Rule val folder = TemporaryFolder()

    private suspend fun open(block: suspend (DataStore<Preferences>) -> Unit) {
        val job = SupervisorJob()
        val data = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) {
            folder.root.resolve("settings.preferences_pb")
        }
        try {
            block(data)
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test fun timetableStartsSimpleAndSurvivesRestart() = runBlocking {
        open {
            val store = DataStoreAppearanceStore(it)
            assertFalse(store.expanded.first())
            store.setExpanded(true)
            assertTrue(store.expanded.first())
        }
        open { assertTrue(DataStoreAppearanceStore(it).expanded.first()) }
    }

    @Test fun mixedModesAndDisabledRowsSurviveRepeatedMuteAndRestart() = runBlocking {
        val pending = ScheduledAlarm("PRK02", LocalDate.of(2026, 12, 24), Prayer.FAJR, LocalTime.NOON, 1000, 30)
        open {
            val store = DataStoreAlarmSettingsStore(it)
            store.setEnabled(true)
            store.setReminder(Prayer.FAJR, ReminderOptions(ReminderMode.SHORT, 30, 37, false))
            store.setReminder(Prayer.ISHA, ReminderOptions(ReminderMode.FULL, 0, 0))
            store.setPrayer(Prayer.ASR, false)
            assertTrue(AlarmGate.shouldRing(pending, "PRK02", true, store.current(), 1000))
            repeat(2) { store.setEnabled(false) }
            store.setPrayer(Prayer.DHUHR, false)
        }
        open {
            val store = DataStoreAlarmSettingsStore(it)
            assertFalse(AlarmGate.shouldRing(pending, "PRK02", true, store.current(), 1000))
            store.setEnabled(true)
            val settings = store.current()
            assertEquals(setOf(Prayer.FAJR, Prayer.MAGHRIB, Prayer.ISHA), settings.prayers)
            assertEquals(ReminderOptions(ReminderMode.SHORT, 30, 37, false), settings.options(Prayer.FAJR))
            assertEquals(0, settings.options(Prayer.ISHA).volume)
            assertTrue(settings.options(Prayer.ISHA).vibrate)
            store.setPrayer(Prayer.FAJR, false)
            store.setPrayer(Prayer.FAJR, true)
            assertEquals(settings.options(Prayer.FAJR), store.current().options(Prayer.FAJR))
            store.setReminder(Prayer.FAJR, settings.options(Prayer.FAJR).copy(lead = 0))
            assertFalse(AlarmGate.shouldRing(pending, "PRK02", true, store.current(), 1000))
        }
    }

    @Test fun individualOffRestoreKeepsNonFullModeVolumeAndLeadAcrossRestart() = runBlocking {
        open {
            val store = DataStoreAlarmSettingsStore(it)
            store.setEnabled(true)
            store.setReminder(Prayer.DHUHR, ReminderOptions(ReminderMode.AZAN, 17, 0, false))
            store.setPrayer(Prayer.DHUHR, false)
        }
        open {
            val store = DataStoreAlarmSettingsStore(it)
            assertEquals(
                ReminderOptions(ReminderMode.OFF, 17, 0, false),
                store.current().options(Prayer.DHUHR),
            )
            store.setEnabled(false)
            store.setEnabled(true)
            val afterMasterMute = store.current()
            assertTrue(afterMasterMute.enabled)
            assertEquals(ReminderMode.OFF, afterMasterMute.modeOf(Prayer.DHUHR))
            store.setPrayer(Prayer.DHUHR, true)
            assertEquals(
                ReminderOptions(ReminderMode.AZAN, 17, 0, false),
                store.current().options(Prayer.DHUHR),
            )
        }
        open {
            val store = DataStoreAlarmSettingsStore(it)
            assertEquals(
                ReminderOptions(ReminderMode.AZAN, 17, 0, false),
                store.current().options(Prayer.DHUHR),
            )
        }
    }

    @Test fun simpleFardhuVolumeSaveReloadPreservesOtherOptionsAndCancelDoesNotWrite() = runBlocking {
        open {
            val store = DataStoreAlarmSettingsStore(it)
            store.setEnabled(true)
            store.setReminder(
                Prayer.FAJR,
                ReminderOptions(ReminderMode.FULL, lead = 4, volume = 37, shortVibration = false),
            )
            // A cancelled draft never calls setReminder, so this transient value is not persisted.
            val cancelledDraft = store.current().options(Prayer.FAJR).copy(volume = 82)
            assertEquals(82, cancelledDraft.volume)
            assertEquals(37, store.current().options(Prayer.FAJR).volume)
        }
        open {
            val store = DataStoreAlarmSettingsStore(it)
            assertEquals(
                ReminderOptions(ReminderMode.FULL, lead = 4, volume = 37, shortVibration = false),
                store.current().options(Prayer.FAJR),
            )
            store.setReminder(Prayer.FAJR, store.current().options(Prayer.FAJR).copy(volume = 0))
            assertEquals(0, store.current().options(Prayer.FAJR).volume)
            assertEquals(100, store.current().options(Prayer.DHUHR).volume)
        }
        open {
            assertEquals(0, DataStoreAlarmSettingsStore(it).current().options(Prayer.FAJR).volume)
        }
    }

    @Test fun soundVibrateAlertAndRememberedLeadPersistAcrossRestart() = runBlocking {
        open {
            val store = DataStoreAlarmSettingsStore(it)
            store.setEnabled(true)
            store.setReminder(Prayer.DHUHR, ReminderOptions(ReminderMode.FULL, 12, 40, true))
            store.toggleSound(Prayer.DHUHR)
        }
        open {
            val store = DataStoreAlarmSettingsStore(it)
            assertEquals(
                ReminderOptions(ReminderMode.VIBRATE, 12, 40, true),
                store.current().options(Prayer.DHUHR),
            )
            store.toggleVibrate(Prayer.DHUHR)
        }
        open {
            val store = DataStoreAlarmSettingsStore(it)
            assertEquals(
                ReminderOptions(ReminderMode.SILENT, 12, 40, true),
                store.current().options(Prayer.DHUHR),
            )
            store.toggleSound(Prayer.DHUHR)
        }
        open {
            val store = DataStoreAlarmSettingsStore(it)
            assertEquals(
                ReminderOptions(ReminderMode.AZAN, 12, 40, true),
                store.current().options(Prayer.DHUHR),
            )
        }
    }

    @Test fun alertTogglesOnlyTheAdvanceNotificationAndRemembersLastLead() = runBlocking {
        open {
            val store = DataStoreAlarmSettingsStore(it)
            store.setEnabled(true)
            store.setReminder(Prayer.FAJR, ReminderOptions(ReminderMode.FULL, 0, 30, true))
            assertFalse(store.setAlertEnabled(Prayer.FAJR, true, null))
            assertTrue(store.setAlertEnabled(Prayer.FAJR, true, 15))
            assertEquals(15, store.current().leadOf(Prayer.FAJR))
            assertEquals(15, store.current().lastLeadOf(Prayer.FAJR))
            assertTrue(store.setAlertEnabled(Prayer.FAJR, false, null))
            val off = store.current()
            assertEquals(0, off.leadOf(Prayer.FAJR))
            assertEquals(15, off.lastLeadOf(Prayer.FAJR))
            assertEquals(ReminderMode.FULL, off.modeOf(Prayer.FAJR))
            assertEquals(30, off.options(Prayer.FAJR).volume)
            store.setLead(Prayer.FAJR, 0)
            assertEquals(15, store.current().lastLeadOf(Prayer.FAJR))
        }
        open {
            val store = DataStoreAlarmSettingsStore(it)
            assertTrue(store.setAlertEnabled(Prayer.FAJR, true, null))
            assertEquals(15, store.current().leadOf(Prayer.FAJR))
            store.setLead(Prayer.FAJR, 20)
            store.setAlertEnabled(Prayer.FAJR, false, null)
        }
        open {
            val store = DataStoreAlarmSettingsStore(it)
            assertEquals(20, store.current().lastLeadOf(Prayer.FAJR))
            assertTrue(store.setAlertEnabled(Prayer.FAJR, true, null))
            assertEquals(20, store.current().leadOf(Prayer.FAJR))
        }
    }

    @Test fun legacyChimeSurvivesSoundVibrationMuteAndRestart() = runBlocking {
        open {
            val store = DataStoreAlarmSettingsStore(it)
            store.setEnabled(true)
            store.setReminder(
                Prayer.FAJR,
                ReminderOptions(ReminderMode.SHORT, 10, 35, false),
            )
            assertEquals(SoundKind.CHIME, store.current().soundKindOf(Prayer.FAJR))
            store.toggleSound(Prayer.FAJR)
            assertEquals(ReminderMode.SILENT, store.current().modeOf(Prayer.FAJR))
        }
        open {
            val store = DataStoreAlarmSettingsStore(it)
            assertEquals(ReminderMode.SILENT, store.current().modeOf(Prayer.FAJR))
            assertEquals(SoundKind.CHIME, store.current().soundKindOf(Prayer.FAJR))
            store.toggleVibrate(Prayer.FAJR)
            assertEquals(ReminderMode.VIBRATE, store.current().modeOf(Prayer.FAJR))
            store.setEnabled(false)
            store.setEnabled(true)
            store.setPrayer(Prayer.FAJR, false)
            store.setPrayer(Prayer.FAJR, true)
            assertEquals(ReminderMode.VIBRATE, store.current().modeOf(Prayer.FAJR))
            store.toggleSound(Prayer.FAJR)
            assertEquals(
                ReminderOptions(ReminderMode.SHORT, 10, 35, true),
                store.current().options(Prayer.FAJR),
            )
            store.toggleVibrate(Prayer.FAJR)
            assertFalse(store.current().options(Prayer.FAJR).shortVibration)
            store.setEnabled(false)
            store.setPrayer(Prayer.FAJR, false)
        }
        open {
            val store = DataStoreAlarmSettingsStore(it)
            store.setEnabled(true)
            store.setPrayer(Prayer.FAJR, true)
            assertEquals(ReminderMode.SHORT, store.current().modeOf(Prayer.FAJR))
            assertFalse(store.current().options(Prayer.FAJR).shortVibration)
            store.toggleSound(Prayer.FAJR)
            assertEquals(ReminderMode.SILENT, store.current().modeOf(Prayer.FAJR))
            assertEquals(SoundKind.CHIME, store.current().soundKindOf(Prayer.FAJR))
        }
        open {
            val store = DataStoreAlarmSettingsStore(it)
            store.toggleSound(Prayer.FAJR)
            val restored = store.current()
            assertEquals(
                ReminderOptions(ReminderMode.SHORT, 10, 35, false),
                restored.options(Prayer.FAJR),
            )
        }
    }

    @Test fun explicitRecordingReplacesChimeAndSurvivesSoundToggleAndRestart() = runBlocking {
        open {
            val store = DataStoreAlarmSettingsStore(it)
            store.setEnabled(true)
            store.setReminder(
                Prayer.DHUHR,
                ReminderOptions(ReminderMode.SHORT, 15, 37, false),
            )
            assertEquals(SoundKind.CHIME, store.current().soundKindOf(Prayer.DHUHR))
            store.useAzanRecording(Prayer.DHUHR)
            val selected = store.current()
            assertEquals(ReminderMode.AZAN, selected.modeOf(Prayer.DHUHR))
            assertEquals(SoundKind.AZAN, selected.soundKindOf(Prayer.DHUHR))
            assertEquals(
                ReminderOptions(ReminderMode.AZAN, 15, 37, false),
                selected.options(Prayer.DHUHR),
            )
            store.toggleSound(Prayer.DHUHR)
            store.setPrayer(Prayer.DHUHR, false)
        }
        open {
            val store = DataStoreAlarmSettingsStore(it)
            assertEquals(ReminderMode.OFF, store.current().modeOf(Prayer.DHUHR))
            assertEquals(SoundKind.AZAN, store.current().soundKindOf(Prayer.DHUHR))
            store.setPrayer(Prayer.DHUHR, true)
            assertEquals(ReminderMode.SILENT, store.current().modeOf(Prayer.DHUHR))
            store.toggleSound(Prayer.DHUHR)
            assertEquals(ReminderMode.AZAN, store.current().modeOf(Prayer.DHUHR))
            store.toggleVibrate(Prayer.DHUHR)
            assertEquals(ReminderMode.FULL, store.current().modeOf(Prayer.DHUHR))
            assertEquals(SoundKind.AZAN, store.current().soundKindOf(Prayer.DHUHR))
        }
    }

    @Test fun sharedRecordingSelectionConvertsChimeRowsIncludingMutedRows() = runBlocking {
        open {
            val store = DataStoreAlarmSettingsStore(it)
            store.setEnabled(true)
            store.setReminder(
                Prayer.FAJR,
                ReminderOptions(ReminderMode.SHORT, 5, 60, true),
            )
            store.setReminder(
                Prayer.ASR,
                ReminderOptions(ReminderMode.SHORT, 0, 80, false),
            )
            store.setPrayer(Prayer.FAJR, false)
            store.useAzanRecording(null)
            val selected = store.current()
            assertEquals(ReminderMode.OFF, selected.modeOf(Prayer.FAJR))
            assertEquals(ReminderMode.FULL, selected.lastModeOf(Prayer.FAJR))
            assertEquals(ReminderMode.AZAN, selected.modeOf(Prayer.ASR))
            assertEquals(SoundKind.AZAN, selected.soundKindOf(Prayer.FAJR))
            assertEquals(SoundKind.AZAN, selected.soundKindOf(Prayer.ASR))
            store.setPrayer(Prayer.FAJR, true)
            assertEquals(ReminderMode.FULL, store.current().modeOf(Prayer.FAJR))
            assertEquals(60, store.current().options(Prayer.FAJR).volume)
            assertEquals(5, store.current().leadOf(Prayer.FAJR))
            assertEquals(80, store.current().options(Prayer.ASR).volume)
        }
        open {
            val store = DataStoreAlarmSettingsStore(it)
            assertEquals(ReminderMode.FULL, store.current().modeOf(Prayer.FAJR))
            assertEquals(ReminderMode.AZAN, store.current().modeOf(Prayer.ASR))
            assertEquals(SoundKind.AZAN, store.current().soundKindOf(Prayer.FAJR))
            assertEquals(SoundKind.AZAN, store.current().soundKindOf(Prayer.ASR))
        }
    }

    @Test fun zeroVolumeStaysSilentUntilDeliberateSoundEnable() = runBlocking {
        open {
            val store = DataStoreAlarmSettingsStore(it)
            store.setEnabled(true)
            store.setReminder(
                Prayer.FAJR,
                ReminderOptions(ReminderMode.FULL, 0, 0, true),
            )
            assertFalse(store.current().options(Prayer.FAJR).playsSound)
            store.toggleVibrate(Prayer.FAJR)
            store.setLead(Prayer.FAJR, 10)
            store.setEnabled(false)
            store.setEnabled(true)
            store.setPrayer(Prayer.FAJR, false)
            store.setPrayer(Prayer.FAJR, true)
            assertEquals(
                ReminderOptions(ReminderMode.AZAN, 10, 0, true),
                store.current().options(Prayer.FAJR),
            )
            assertFalse(store.current().options(Prayer.FAJR).playsSound)
            store.setReminder(
                Prayer.ISHA,
                ReminderOptions(ReminderMode.SHORT, 0, 0, false),
            )
        }
        open {
            val store = DataStoreAlarmSettingsStore(it)
            val silent = store.current()
            assertEquals(0, silent.options(Prayer.FAJR).volume)
            assertFalse(silent.options(Prayer.FAJR).playsSound)
            assertEquals(0, silent.options(Prayer.ISHA).volume)
            assertFalse(silent.options(Prayer.ISHA).playsSound)
            store.toggleSound(Prayer.FAJR)
            assertEquals(
                ReminderOptions(ReminderMode.AZAN, 10, 100, true),
                store.current().options(Prayer.FAJR),
            )
            assertTrue(store.current().options(Prayer.FAJR).playsSound)
            store.toggleSound(Prayer.ISHA)
            assertEquals(
                ReminderOptions(ReminderMode.SHORT, 0, 100, false),
                store.current().options(Prayer.ISHA),
            )
            assertTrue(store.current().options(Prayer.ISHA).playsSound)
            store.setReminder(
                Prayer.DHUHR,
                ReminderOptions(ReminderMode.FULL, 0, 0, true),
            )
        }
        open {
            val store = DataStoreAlarmSettingsStore(it)
            val zero = store.current().options(Prayer.DHUHR)
            assertEquals(0, zero.volume)
            assertFalse(zero.playsSound)
            store.toggleSound(Prayer.DHUHR)
            assertEquals(
                ReminderOptions(ReminderMode.FULL, 0, 100, true),
                store.current().options(Prayer.DHUHR),
            )
        }
    }

    @Test fun vibrationSwitchKeepsTheSoundSelection() {
        assertEquals(ReminderMode.AZAN, ReminderOptions(ReminderMode.FULL).withVibration(false).mode)
        assertEquals(ReminderMode.VIBRATE, ReminderOptions(ReminderMode.SILENT).withVibration(true).mode)
        assertEquals(ReminderMode.SHORT, ReminderOptions(ReminderMode.SHORT).withVibration(false).mode)
        assertFalse(ReminderOptions(ReminderMode.SHORT, volume = 0).playsSound)
        assertFalse(ReminderOptions(ReminderMode.VIBRATE).playsSound)
    }

    @Test fun agendaIsOrderedIsolatedAndEditableAcrossRestart() = runBlocking {
        val date = LocalDate.of(2026, 12, 31)
        val next = date.plusDays(1)
        open {
            val planner = PlannerStore(it)
            assertTrue(runCatching { planner.save(date, null, "  ", null) }.exceptionOrNull() is IllegalArgumentException)
            planner.save(date, null, " Evening ", LocalTime.of(19, 0))
            planner.save(date, null, "All day", null)
            planner.save(date, null, "Morning", LocalTime.of(8, 30))
            planner.save(next, null, "New year", null)
            val entries = planner.agenda(date).first()
            assertEquals(listOf("All day", "Morning", "Evening"), entries.map { entry -> entry.title })
            planner.save(date, entries.last().id, "Early", LocalTime.of(6, 0))
            planner.delete(date, entries.first().id)
        }
        open {
            val planner = PlannerStore(it)
            assertEquals(listOf("Early", "Morning"), planner.agenda(date).first().map { entry -> entry.title })
            assertEquals("New year", planner.agenda(next).first().single().title)
            assertTrue(planner.agenda(date.minusDays(1)).first().isEmpty())
        }
    }

    @Test fun homeUsesTheVerifiedDayAndLocalOrdinal() {
        assertEquals("14th Rejab 1448", homeHijri("1448-07-14", "en"))
        assertEquals("21st Rejab 1448", homeHijri("1448-07-21", "en"))
        assertEquals("7 Rejab 1448", homeHijri("1448-07-07", "ms"))
        assertNull(homeHijri("invalid", "en"))
    }
}
