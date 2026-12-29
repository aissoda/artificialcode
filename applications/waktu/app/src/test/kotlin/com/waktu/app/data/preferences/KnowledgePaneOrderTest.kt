package com.waktu.app.data.preferences

import org.junit.Assert.assertEquals
import org.junit.Test

class KnowledgePaneOrderTest {
    private val known = listOf("RECENTS", "BROWSE", "LEARNINGS", "BAITULHIKMAH", "MUKTAYAT", "NOTES")

    @Test
    fun `missing order keeps the canonical pane order`() {
        assertEquals(known, KnowledgePaneOrder.normalize(null, known))
        assertEquals(known, KnowledgePaneOrder.normalize("", known))
    }

    @Test
    fun `stored order is honoured without duplicates or unknown panes`() {
        val raw = " NOTES, SEARCH, BROWSE ,UNKNOWN,NOTES, RECENTS "

        assertEquals(
            listOf("NOTES", "BROWSE", "RECENTS", "LEARNINGS", "BAITULHIKMAH", "MUKTAYAT"),
            KnowledgePaneOrder.normalize(raw, known),
        )
    }

    @Test
    fun `panes added by a later build are appended instead of hidden`() {
        val raw = "NOTES,LEARNINGS"

        assertEquals(
            listOf("NOTES", "LEARNINGS", "RECENTS", "BROWSE", "BAITULHIKMAH", "MUKTAYAT"),
            KnowledgePaneOrder.normalize(raw, known),
        )
    }

    @Test
    fun `four pane legacy order migrates by appending notes and muktayat`() {
        val raw = "RECENTS,BROWSE,BAITULHIKMAH,LEARNINGS"

        assertEquals(
            listOf("RECENTS", "BROWSE", "BAITULHIKMAH", "LEARNINGS", "MUKTAYAT", "NOTES"),
            KnowledgePaneOrder.normalize(raw, known),
        )
    }

    @Test
    fun `serialization round trips a reordered list`() {
        val reordered = listOf("NOTES", "RECENTS", "BROWSE", "LEARNINGS", "MUKTAYAT", "BAITULHIKMAH")

        assertEquals(
            reordered,
            KnowledgePaneOrder.normalize(KnowledgePaneOrder.serialize(reordered), known),
        )
    }
}
