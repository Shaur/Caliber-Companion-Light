package org.home.ccl.data.sync

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class EpubProgressTextTest {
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
}
