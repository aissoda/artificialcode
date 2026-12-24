package com.waktu.app.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AzanAudioRecordsTest {
    private val shared = AzanAudioSelection("content://shared", "Shared")
    private val fajr = AzanAudioSelection("content://fajr", "Fajr")

    @Test
    fun `per-prayer recording overrides the shared fallback`() {
        val records = AzanAudioRecords(shared, mapOf(Prayer.FAJR to fajr))
        assertEquals(fajr, records.selectionFor(Prayer.FAJR))
        assertEquals(shared, records.selectionFor(Prayer.DHUHR))
        assertEquals(shared, AzanAudioRecords(shared = shared).selectionFor(Prayer.FAJR))
    }

    @Test
    fun `blank per-prayer selection falls back without losing shared reference`() {
        val records = AzanAudioRecords(
            shared,
            mapOf(Prayer.FAJR to AzanAudioSelection(" ", null)),
        )
        assertEquals(shared, records.selectionFor(Prayer.FAJR))
        assertEquals(setOf(shared.uri!!), records.referencedUris())
    }

    @Test
    fun `references survive overrides and are released with their final owner`() {
        val records = AzanAudioRecords(shared, mapOf(Prayer.FAJR to fajr))
        assertEquals(setOf(shared.uri!!, fajr.uri!!), records.referencedUris())

        val dhuhr = AzanAudioSelection("content://dhuhr", "Dhuhr")
        val updated = records.update(Prayer.DHUHR, dhuhr)
        assertEquals(dhuhr, updated.selectionFor(Prayer.DHUHR))
        assertEquals(setOf(shared.uri!!, fajr.uri!!, dhuhr.uri!!), updated.referencedUris())

        val withoutFajr = updated.remove(Prayer.FAJR)
        assertEquals(shared, withoutFajr.selectionFor(Prayer.FAJR))
        assertFalse(fajr.uri!! in withoutFajr.referencedUris())
        assertTrue(shared.uri!! in withoutFajr.referencedUris())

        val withoutShared = records.remove(null)
        assertEquals(fajr, withoutShared.selectionFor(Prayer.FAJR))
        assertEquals(AzanAudioSelection(), withoutShared.selectionFor(Prayer.DHUHR))
        assertFalse(shared.uri!! in withoutShared.referencedUris())
        assertTrue(fajr.uri!! in withoutShared.referencedUris())
    }

    @Test
    fun `state lookup uses the prayer state when available`() {
        val sharedState = AzanAudioState(shared, AzanAudioStatus.READY)
        val fajrState = AzanAudioState(fajr, AzanAudioStatus.MISSING, "missing")
        val states = AzanAudioStates(sharedState, mapOf(Prayer.FAJR to fajrState))
        assertEquals(fajrState, states.forPrayer(Prayer.FAJR))
        assertEquals(sharedState, states.forPrayer(Prayer.ISHA))
        assertTrue(sharedState.hasPlayableAudio)
        assertFalse(fajrState.hasPlayableAudio)
    }
}
