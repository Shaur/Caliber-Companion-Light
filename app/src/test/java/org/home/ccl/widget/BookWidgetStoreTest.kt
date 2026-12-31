package org.home.ccl.widget

import org.home.ccl.domain.model.BookFormat
import org.home.ccl.domain.model.parseBookFileName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookWidgetStoreTest {
    private class MapStorage : KeyValueStorage {
        val map = linkedMapOf<String, String>()
        override fun getString(key: String): String? = map[key]
        override fun putString(key: String, value: String) { map[key] = value }
        override fun remove(key: String) { map.remove(key) }
        override fun keys(): Set<String> = map.keys.toSet()
    }

    private fun spec(id: Int, cover: String? = "https://srv/get_cover/7") = BookWidgetSpec(
        appWidgetId = id, bookId = 7, title = "Yellowface", format = BookFormat.EPUB,
        filePath = "/data/files/acct/7.epub", coverUrl = cover, showTitle = true,
    )

    @Test
    fun `round-trips a widget spec`() {
        val store = BookWidgetStore(MapStorage())
        store.save(spec(31))
        assertEquals(spec(31), store.load(31))
        assertEquals(listOf(31), store.configuredIds())
    }

    @Test
    fun `a missing cover survives the round trip as null`() {
        val store = BookWidgetStore(MapStorage())
        store.save(spec(5, cover = null))
        assertNull(store.load(5)!!.coverUrl)
        assertEquals(listOf(5), store.configuredIds())
    }

    @Test
    fun `showTitle false is kept, absent key defaults to true`() {
        val storage = MapStorage()
        val store = BookWidgetStore(storage)
        store.save(spec(1).copy(showTitle = false))
        store.save(spec(2))
        assertFalse(store.load(1)!!.showTitle)
        assertTrue(store.load(2)!!.showTitle)
    }

    @Test
    fun `remove drops every key of that widget only`() {
        val store = BookWidgetStore(MapStorage())
        store.save(spec(1)); store.save(spec(2))
        store.remove(1)
        assertNull(store.load(1))
        assertEquals(spec(2), store.load(2))
        assertEquals(listOf(2), store.configuredIds())
    }

    @Test
    fun `load returns null when the format is unknown or nothing is stored`() {
        val storage = MapStorage()
        val store = BookWidgetStore(storage)
        assertNull(store.load(99))
        storage.putString("widget.3.book_id", "7"); storage.putString("widget.3.format", "MOBI")
        assertNull(store.load(3))
    }
}

class ParseBookFileNameTest {
    @Test
    fun `parses id and format, case-insensitive extension`() {
        assertEquals(12 to BookFormat.EPUB, parseBookFileName("12.epub"))
        assertEquals(3 to BookFormat.PDF, parseBookFileName("3.PDF"))
    }

    @Test
    fun `rejects everything that is not an id and a known extension`() {
        assertNull(parseBookFileName("12"))
        assertNull(parseBookFileName(".epub"))
        assertNull(parseBookFileName("12.mobi"))
        assertNull(parseBookFileName("abc.epub"))
        assertNull(parseBookFileName("12."))
    }
}
