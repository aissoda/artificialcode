package com.waktu.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class KnowledgePaneReorderTest {
    private val default = KnowledgePane.landingPanes

    @Test
    fun `moving a pane earlier keeps every identity exactly once`() {
        val moved = reorderPanes(default, from = 3, to = 0)

        assertEquals(
            listOf(
                KnowledgePane.BAITULHIKMAH,
                KnowledgePane.RECENTS,
                KnowledgePane.BROWSE,
                KnowledgePane.LEARNINGS,
            ),
            moved,
        )
        assertEquals(default.toSet(), moved.toSet())
        assertEquals(default, KnowledgePane.landingPanes)
    }

    @Test
    fun `moving a pane later shifts the panes between the two positions`() {
        val moved = reorderPanes(default, from = 0, to = 2)

        assertEquals(
            listOf(
                KnowledgePane.BROWSE,
                KnowledgePane.LEARNINGS,
                KnowledgePane.RECENTS,
                KnowledgePane.BAITULHIKMAH,
            ),
            moved,
        )
    }

    @Test
    fun `invalid and no-op moves leave the order untouched`() {
        assertSame(default, reorderPanes(default, from = -1, to = 2))
        assertSame(default, reorderPanes(default, from = 0, to = 9))
        assertSame(default, reorderPanes(default, from = 3, to = 3))
    }
}
