package org.home.ccl.core.epub

import java.nio.charset.Charset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BionicReadingTest {
    private val bold = "<span style=\"font-weight:700\">"

    @Test
    fun `emphasizes the first half of longer words`() {
        assertEquals(
            "<p>${bold}Hel</span>lo ${bold}bra</span>ve ${bold}wor</span>ld</p>",
            BionicReading.transform("<p>Hello brave world</p>"),
        )
    }

    @Test
    fun `short words get a single fixation letter`() {
        assertEquals(
            "${bold}a</span> ${bold}o</span>f ${bold}t</span>he ${bold}wo</span>rd",
            BionicReading.transform("a of the word"),
        )
    }

    @Test
    fun `punctuation and quotes stay outside the bold head`() {
        assertEquals(
            "«${bold}Что</span>-то», ${bold}sa</span>id.",
            BionicReading.transform("«Что-то», said."),
        )
    }

    @Test
    fun `character references are never split`() {
        // Stand-alone references are not words; references inside a word stay whole.
        assertEquals("${bold}T</span>om &amp; ${bold}Jer</span>ry", BionicReading.transform("Tom &amp; Jerry"))
        assertEquals("${bold}R</span>&raquo;D", BionicReading.transform("R&raquo;D"))
        assertEquals("&laquo;${bold}H</span>i&raquo;", BionicReading.transform("&laquo;Hi&raquo;"))
    }

    @Test
    fun `surrogate pairs count as one character`() {
        assertEquals("👍👍${bold}wo</span>rd", BionicReading.transform("👍👍word"))
    }

    @Test
    fun `skips code-like elements and resumes afterwards`() {
        val html = "<p>keep <code>int x = 1;</code> and <pre>raw text</pre> tail</p>"
        assertEquals(
            "<p>${bold}ke</span>ep <code>int x = 1;</code> ${bold}a</span>nd <pre>raw text</pre> ${bold}ta</span>il</p>",
            BionicReading.transform(html),
        )
    }

    @Test
    fun `leaves scripts styles comments and cdata untouched`() {
        val html = "<style>p > a {}</style><script>if (a < b) x();</script>" +
            "<!-- not bold --><![CDATA[<raw>]]><p>text</p>"
        assertEquals(
            "<style>p > a {}</style><script>if (a < b) x();</script>" +
                "<!-- not bold --><![CDATA[<raw>]]><p>${bold}te</span>xt</p>",
            BionicReading.transform(html),
        )
    }

    @Test
    fun `handles a greater-than sign inside quoted attributes`() {
        assertEquals(
            "<a title=\"a > b\">${bold}wo</span>rd</a>",
            BionicReading.transform("<a title=\"a > b\">word</a>"),
        )
    }

    @Test
    fun `nested inline markup keeps its structure`() {
        assertEquals(
            "<p>${bold}a</span><b>${bold}bo</span>ld ${bold}inn</span>er</b>${bold}c</span></p>",
            BionicReading.transform("<p>a<b>bold inner</b>c</p>"),
        )
    }

    @Test
    fun `round trips a legacy windows-1251 document`() {
        val cp1251 = Charset.forName("windows-1251")
        val html = "<?xml version=\"1.0\" encoding=\"windows-1251\"?>" +
            "<html><body><p>Привет мир</p></body></html>"
        val input = html.toByteArray(cp1251)

        assertEquals(cp1251, BionicReading.detectCharset(input))
        val output = BionicReading.transformBytes(input).toString(cp1251)
        assertTrue(output.startsWith("<?xml version=\"1.0\" encoding=\"windows-1251\"?>"))
        assertTrue("output: $output", output.contains("<p>${bold}При</span>вет ${bold}м</span>ир</p>"))
    }

    @Test
    fun `detects utf-16 by byte order mark`() {
        assertEquals(
            Charsets.UTF_16LE,
            BionicReading.detectCharset(byteArrayOf(0xFF.toByte(), 0xFE.toByte(), '<'.code.toByte(), 0)),
        )
        assertEquals(
            Charsets.UTF_16BE,
            BionicReading.detectCharset(byteArrayOf(0xFE.toByte(), 0xFF.toByte(), 0, '<'.code.toByte())),
        )
    }

    @Test
    fun `falls back to utf-8 for unknown encodings`() {
        val bytes = "<html><body>x</body></html>".toByteArray()
        assertEquals(Charsets.UTF_8, BionicReading.detectCharset(bytes))
        assertEquals(
            Charsets.UTF_8,
            BionicReading.detectCharset("<?xml version=\"1.0\" encoding=\"no-such-charset\"?><html/>".toByteArray()),
        )
    }

    @Test
    fun `sniffs html resources only`() {
        assertTrue(BionicReading.looksLikeHtml("<?xml version=\"1.0\"?><html xmlns=\"...\"><body/></html>".toByteArray()))
        assertTrue(
            BionicReading.looksLikeHtml(
                byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "<html><body/></html>".toByteArray(),
            ),
        )
        assertFalse(BionicReading.looksLikeHtml("body { color: red }".toByteArray()))
        assertFalse(BionicReading.looksLikeHtml("<ncx xmlns=\"...\"><docTitle/></ncx>".toByteArray()))
        assertFalse(BionicReading.looksLikeHtml(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)))
    }

    @Test
    fun `a less-than sign inside a script does not break tracking`() {
        val html = "<script>for (i = 0; i < n; i++) {}</script><p>after script</p>"
        assertEquals(
            "<script>for (i = 0; i < n; i++) {}</script><p>${bold}aft</span>er ${bold}scr</span>ipt</p>",
            BionicReading.transform(html),
        )
    }
}
