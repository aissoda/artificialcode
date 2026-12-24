package com.waktu.app.data.preferences

import org.junit.Assert.assertEquals
import org.junit.Test

class PreferencesSanitizeTest {
    @Test
    fun `legacy installs follow system while explicit appearance overrides it`() {
        for (systemDark in listOf(false, true)) {
            assertEquals(systemDark, DisplayMode.fromStored(null).isDark(systemDark))
            assertEquals(systemDark, DisplayMode.fromStored("unknown").isDark(systemDark))
            assertEquals(false, DisplayMode.fromStored("light").isDark(systemDark))
            assertEquals(true, DisplayMode.fromStored("dark").isDark(systemDark))
        }
    }

    @Test
    fun `unknown favourite codes are discarded and duplicates canonicalised`() {
        assertEquals(
            setOf("PRK02", "WLY01"),
            FavouriteZoneCodes.sanitize(setOf("PRK02", "wly01", "NOPE99", "WLY01")),
        )
    }

    @Test
    fun `stored theme falls back to sage for unknown values`() {
        assertEquals(AppTheme.SAGE, AppTheme.fromStored(null))
        assertEquals(AppTheme.SAGE, AppTheme.fromStored(""))
        assertEquals(AppTheme.SAGE, AppTheme.fromStored("unknown"))
    }

    @Test
    fun `stored theme resolves all eight distinct keys and names`() {
        val expected = linkedMapOf(
            "sage" to AppTheme.SAGE,
            "sky" to AppTheme.SKY,
            "lavender" to AppTheme.LAVENDER,
            "sakura" to AppTheme.SAKURA,
            "peach" to AppTheme.PEACH,
            "lagoon" to AppTheme.LAGOON,
            "sand" to AppTheme.SAND,
            "moonlight" to AppTheme.MOONLIGHT,
        )
        assertEquals(8, AppTheme.entries.size)
        assertEquals(expected.keys, AppTheme.entries.map { it.storageKey }.toSet())
        assertEquals(
            listOf("Sage", "Sky", "Lavender", "Sakura", "Peach", "Lagoon", "Sand", "Moonlight"),
            AppTheme.entries.map { it.label },
        )
        expected.forEach { (key, theme) ->
            assertEquals(theme, AppTheme.fromStored(key))
        }
    }
}
