package org.home.ccl.data.sync

import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class EpubProgressTextTest {
    private val locator = """{"href":"text/chapter-1.xhtml","type":"application/xhtml+xml","locations":{"fragment":"/4/2[chapter]/1:0","progression":0.42},"text":{"before":"the pen name","after":"Song to pretend"}}"""

    @Test
    fun `formats percentage with one decimal separator dot`() {
        // The RU locale would render a comma; KOSync requires a plain number.
        Locale.setDefault(Locale.forLanguageTag("ru-RU"))

        assertEquals("34.5", epubProgressText(0.345))
    }

    @Test
    fun `formats bounds and clamps out of range values`() {
        assertEquals("0.0", epubProgressText(0.0))
        assertEquals("100.0", epubProgressText(1.0))
        assertEquals("100.0", epubProgressText(1.5))
        assertEquals("0.0", epubProgressText(-0.2))
    }

    @Test
    fun `wraps the locator in a CCL record that parses back`() {
        val text = epubProgressText(0.345, locator)

        val parsed = requireNotNull(parseEpubProgressText(text))
        assertEquals(0.345, parsed.percentage!!, 1e-9)
        // The locator is carried verbatim, key order included.
        assertEquals(Json.parseToJsonElement(locator).jsonObject, Json.parseToJsonElement(parsed.locatorJson!!).jsonObject)
    }

    @Test
    fun `keeps the bare percentage when the locator is missing or not a JSON object`() {
        assertEquals("34.5", epubProgressText(0.345, null))
        assertEquals("34.5", epubProgressText(0.345, "not json"))
        assertEquals("34.5", epubProgressText(0.345, "[1,2]"))
    }

    @Test
    fun `parses a legacy bare percentage`() {
        val parsed = requireNotNull(parseEpubProgressText("34.5"))
        assertEquals(0.345, parsed.percentage!!, 1e-9)
        assertNull(parsed.locatorJson)
    }

    @Test
    fun `rejects garbage, truncated records and foreign JSON`() {
        assertNull(parseEpubProgressText(null))
        assertNull(parseEpubProgressText(""))
        assertNull(parseEpubProgressText("x"))
        assertNull(parseEpubProgressText("""{"ccl":1,"pct":34.5,"loc":{"href":"ch""""))
        assertNull(parseEpubProgressText("""{"progress":"/4/2"}"""))
        assertNull(parseEpubProgressText("""{"ccl":1,"pct":34.5}"""))
    }

    @Test
    fun `a KOReader xpointer is not a percentage and yields no locator`() {
        // KOReader writes its own XPointer; it must not be mistaken for ours.
        assertNull(parseEpubProgressText("/body/DocFragment[12]/body/p[3]"))
        assertNotNull(parseEpubProgressText("12"))
    }
}
