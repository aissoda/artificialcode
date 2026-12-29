package com.waktu.app.ui

import androidx.compose.ui.geometry.Offset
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
                KnowledgePane.LEARNINGS,
                KnowledgePane.RECENTS,
                KnowledgePane.BROWSE,
                KnowledgePane.BAITULHIKMAH,
                KnowledgePane.NOTES,
                KnowledgePane.MUKTAYAT,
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
                KnowledgePane.BAITULHIKMAH,
                KnowledgePane.RECENTS,
                KnowledgePane.LEARNINGS,
                KnowledgePane.NOTES,
                KnowledgePane.MUKTAYAT,
            ),
            moved,
        )
    }

    @Test
    fun `crossing the page boundary preserves global order`() {
        val moved = reorderPanes(default, from = 3, to = 4)

        assertEquals(
            listOf(
                KnowledgePane.RECENTS,
                KnowledgePane.BROWSE,
                KnowledgePane.BAITULHIKMAH,
                KnowledgePane.NOTES,
                KnowledgePane.LEARNINGS,
                KnowledgePane.MUKTAYAT,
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

    @Test
    fun `drag hit testing maps real cells and rejects blank space`() {
        val cells = listOf(
            DragCell(index = 0, left = 0, top = 0, width = 100, height = 80),
            DragCell(index = 1, left = 110, top = 0, width = 100, height = 80),
            DragCell(index = 2, left = 0, top = 90, width = 100, height = 80),
            DragCell(index = 3, left = 110, top = 90, width = 100, height = 80),
        )

        assertEquals(0, dragCellAt(cells, Offset(10f, 10f)))
        assertEquals(3, dragCellAt(cells, Offset(190f, 160f)))
        assertEquals(null, dragCellAt(cells, Offset(105f, 85f)))
    }

    @Test
    fun `drag edge selects each adjacent page only inside its edge band`() {
        assertEquals(1, dragEdgePage(x = 90f, width = 100f, page = 0, pageCount = 2))
        assertEquals(0, dragEdgePage(x = 10f, width = 100f, page = 1, pageCount = 2))
        assertEquals(null, dragEdgePage(x = 50f, width = 100f, page = 0, pageCount = 2))
    }
}
