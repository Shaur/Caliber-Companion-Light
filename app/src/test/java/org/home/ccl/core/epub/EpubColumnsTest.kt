package org.home.ccl.core.epub

import org.home.ccl.domain.model.EpubColumnCount
import org.home.ccl.domain.model.EpubColumns
import org.junit.Assert.assertEquals
import org.junit.Test

class EpubColumnsTest {
    @Test
    fun `auto gives two columns to landscape and nearly square windows`() {
        // Unfolded Fold is reported as portrait (852x883) but reads like an open book.
        assertEquals(2, EpubColumns.resolve(EpubColumnCount.AUTO, widthDp = 852, heightDp = 883))
        assertEquals(2, EpubColumns.resolve(EpubColumnCount.AUTO, widthDp = 1280, heightDp = 800))
    }

    @Test
    fun `auto keeps one column in portrait tablets and phones`() {
        assertEquals(1, EpubColumns.resolve(EpubColumnCount.AUTO, widthDp = 800, heightDp = 1280))
        assertEquals(1, EpubColumns.resolve(EpubColumnCount.AUTO, widthDp = 411, heightDp = 900))
    }

    @Test
    fun `auto keeps one column in short landscape windows`() {
        assertEquals(1, EpubColumns.resolve(EpubColumnCount.AUTO, widthDp = 900, heightDp = 411))
    }

    @Test
    fun `explicit settings win over the window`() {
        assertEquals(2, EpubColumns.resolve(EpubColumnCount.TWO, widthDp = 411, heightDp = 900))
        assertEquals(1, EpubColumns.resolve(EpubColumnCount.ONE, widthDp = 1280, heightDp = 800))
    }
}
