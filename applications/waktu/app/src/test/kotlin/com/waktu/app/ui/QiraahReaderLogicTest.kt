package com.waktu.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QiraahReaderLogicTest {
    @Test
    fun `only the 112 prefixed first verses split and rejoin exactly`() {
        var openings = 0
        var chapters = 0
        java.io.File("src/main/assets/quran/uthmani.txt").forEachLine { line ->
            val fields = line.split('|', limit = 3)
            if (fields.size != 3) return@forEachLine
            val surah = fields[0].toInt()
            val ayah = fields[1].toInt()
            val original = fields[2]
            val opening = QiraahReaderLogic.opening(surah, ayah, original)
            if (ayah == 1) chapters++
            assertEquals(ayah == 1 && surah != 1 && surah != 9, opening != null)
            if (opening != null) {
                openings++
                assertEquals(original, opening.first + " " + opening.second)
                assertTrue(opening.second.isNotBlank())
            }
        }
        assertEquals(114, chapters)
        assertEquals(112, openings)
    }

    @Test
    fun `reader capsules fade to readable idle opacity and sharpen on focus or interaction`() {
        assertEquals(0.55f, QiraahReaderLogic.exitOpacity(active = false))
        assertEquals(1f, QiraahReaderLogic.exitOpacity(active = true))
        assertEquals(1f, QiraahReaderLogic.dockOpacity(focus = true, active = false))
        assertEquals(0.8f, QiraahReaderLogic.dockOpacity(focus = false, active = false))
        assertEquals(1f, QiraahReaderLogic.dockOpacity(focus = false, active = true))
    }

    @Test
    fun `verse ends use arabic indic numerals after the quran marker`() {
        assertEquals("۝١", QiraahReaderLogic.verseEndMarker(1))
        assertEquals("۝١٠", QiraahReaderLogic.verseEndMarker(10))
        assertEquals("۝٢٨٦", QiraahReaderLogic.verseEndMarker(286))
    }

    @Test
    fun `quran forces a light surface without changing the selected dark mode`() {
        assertFalse(QiraahReaderLogic.quranSurfaceDark(quran = true, selectedDark = true))
        assertFalse(QiraahReaderLogic.quranSurfaceDark(quran = true, selectedDark = false))
        assertTrue(QiraahReaderLogic.quranSurfaceDark(quran = false, selectedDark = true))
        assertFalse(QiraahReaderLogic.quranSurfaceDark(quran = false, selectedDark = false))
    }

    @Test
    fun `brightness stays inside the readable range`() {
        assertEquals(0.25f, QiraahReaderLogic.clampBrightness(-2f))
        assertEquals(0.25f, QiraahReaderLogic.clampBrightness(0.1f))
        assertEquals(0.7f, QiraahReaderLogic.clampBrightness(0.7f))
        assertEquals(1f, QiraahReaderLogic.clampBrightness(4f))
        assertEquals(1f, QiraahReaderLogic.clampBrightness(Float.NaN))
    }

    @Test
    fun `dragged controls clamp to reachable bounds`() {
        assertEquals(0f, QiraahReaderLogic.clampOffset(-20f, 100f))
        assertEquals(40f, QiraahReaderLogic.clampOffset(40f, 100f))
        assertEquals(100f, QiraahReaderLogic.clampOffset(140f, 100f))
        assertEquals(0f, QiraahReaderLogic.clampOffset(20f, -1f))
        assertEquals(0f, QiraahReaderLogic.clampOffset(Float.NaN, 100f))
    }

    @Test
    fun `calligraphy asset names and aspect ratio cover all surahs`() {
        assertEquals("quran/surah/001.png", QiraahReaderLogic.assetName(1))
        assertEquals("quran/surah/114.png", QiraahReaderLogic.assetName(114))
        assertEquals(960f / 742f, QiraahReaderLogic.SURAH_IMAGE_ASPECT, 0.0001f)
    }
}
