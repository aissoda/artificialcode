package com.waktu.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class QiraahLaunchDecisionTest {
    @Test
    fun `invalid chapter launch resets reader without taking search back`() {
        assertEquals(
            QuranLaunchAction.RESET_READER,
            quranLaunchAction(initialChapter = null, chapterCount = 114),
        )
        assertEquals(
            QuranLaunchAction.RESET_READER,
            quranLaunchAction(initialChapter = 115, chapterCount = 114),
        )
    }

    @Test
    fun `valid chapter launch opens requested chapter`() {
        assertEquals(
            QuranLaunchAction.OPEN_CHAPTER,
            quranLaunchAction(initialChapter = 18, chapterCount = 114),
        )
    }

    @Test
    fun `user reader close returns to search when origin is active`() {
        assertEquals(
            QuranCloseAction.RETURN_TO_SEARCH,
            quranCloseAction(hasSearchOrigin = true),
        )
        assertEquals(
            QuranCloseAction.CLOSE_READER,
            quranCloseAction(hasSearchOrigin = false),
        )
    }
}
