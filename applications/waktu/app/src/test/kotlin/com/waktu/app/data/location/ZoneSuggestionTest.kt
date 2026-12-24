package com.waktu.app.data.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoneSuggestionTest {
    @Test
    fun `state and locality narrow to a verified e-Solat zone`() {
        val result = ZoneSuggestion.suggest(listOf("Ipoh", "Perak", "Malaysia"))

        assertEquals("Perak", result?.state)
        assertEquals(listOf("PRK02"), result?.zones?.map { it.code })
        assertEquals("Ipoh", result?.localityQuery)
    }

    @Test
    fun `federal territory aliases are handled without guessing outside the state`() {
        val result = ZoneSuggestion.suggest(listOf("Kuala Lumpur", "Malaysia"))

        assertEquals("Wilayah Persekutuan", result?.state)
        assertEquals(listOf("WLY01"), result?.zones?.map { it.code })
    }

    @Test
    fun `unknown or incomplete address produces no suggestion`() {
        assertNull(ZoneSuggestion.suggest(emptyList()))
        assertNull(ZoneSuggestion.suggest(listOf("Somewhere", "Atlantis")))
    }

    @Test
    fun `state-only address returns all official zones in that state for confirmation`() {
        val result = ZoneSuggestion.suggest(listOf("Selangor"))

        assertEquals("Selangor", result?.state)
        assertTrue(result?.zones.orEmpty().isNotEmpty())
        assertTrue(result?.zones.orEmpty().all { it.state == "Selangor" })
    }
}
