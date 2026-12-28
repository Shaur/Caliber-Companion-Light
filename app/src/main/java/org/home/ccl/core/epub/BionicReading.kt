package org.home.ccl.core.epub

import java.nio.charset.Charset

/**
 * Bionic Reading transform for EPUB HTML resources: the first half of every
 * word is wrapped in a bold span so the eye fixates faster.
 *
 * This is a deliberately conservative HTML scanner rather than a parser: it
 * only rewrites text between tags and copies everything else verbatim, so
 * well-formed XHTML stays well-formed. Markup, attributes, comments, CDATA,
 * and the contents of code-like elements are left untouched, and character
 * references are never split in half.
 */
object BionicReading {
    private const val BOLD_OPEN = "<span style=\"font-weight:700\">"
    private const val BOLD_CLOSE = "</span>"
    private const val SNIFF_BYTES = 2048

    /** Elements whose text must not be emphasized (code, preformatted, metadata). */
    private val SKIPPED_ELEMENTS = setOf(
        "script", "style", "pre", "code", "kbd", "samp", "var", "textarea",
        "title", "math", "svg", "noscript",
    )

    /** Elements whose content is raw text rather than markup. */
    private val RAW_TEXT_ELEMENTS = setOf("script", "style")

    private val ENCODING_DECLARATION = Regex(
        """encoding\s*=\s*["']?\s*([A-Za-z0-9._\-]+)""",
    )

    /** Looks at the first bytes to tell HTML/XHTML resources from other entries. */
    fun looksLikeHtml(bytes: ByteArray): Boolean {
        val start = if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        ) {
            3
        } else {
            0
        }
        val head = bytes.copyOfRange(start, minOf(bytes.size, start + SNIFF_BYTES)).toString(Charsets.ISO_8859_1)
        val trimmed = head.trimStart(' ', '\n', '\r', '\t')
        if (!trimmed.startsWith("<")) return false
        val lower = trimmed.lowercase()
        return lower.contains("<html") && !lower.contains("<ncx")
    }

    /** Decodes, transforms, and re-encodes an HTML document, preserving its charset. */
    fun transformBytes(bytes: ByteArray): ByteArray {
        val charset = detectCharset(bytes)
        return transform(String(bytes, charset)).toByteArray(charset)
    }

    /** Detects the document encoding from a BOM, the XML declaration, or a meta charset. */
    fun detectCharset(bytes: ByteArray): Charset {
        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            when {
                b0 == 0xFF && b1 == 0xFE -> return Charsets.UTF_16LE
                b0 == 0xFE && b1 == 0xFF -> return Charsets.UTF_16BE
            }
        }
        val head = bytes.copyOfRange(0, minOf(bytes.size, SNIFF_BYTES)).toString(Charsets.ISO_8859_1)
        val name = ENCODING_DECLARATION.find(head)?.groupValues?.get(1) ?: return Charsets.UTF_8
        return runCatching { Charset.forName(name) }.getOrDefault(Charsets.UTF_8)
    }

    fun transform(html: String): String {
        val out = StringBuilder(html.length + html.length / 4)
        val skipped = ArrayDeque<String>()
        var i = 0
        val n = html.length

        while (i < n) {
            val lt = html.indexOf('<', i)
            if (lt < 0) {
                appendText(out, html, i, n, skipped.isEmpty())
                break
            }
            if (lt > i) appendText(out, html, i, lt, skipped.isEmpty())

            // Markup: comment, CDATA, processing instruction, doctype, or tag.
            when {
                html.startsWith("<!--", lt) -> {
                    val end = html.indexOf("-->", lt + 4)
                    val stop = if (end < 0) n else end + 3
                    out.append(html, lt, stop)
                    i = stop
                }
                html.startsWith("<![CDATA[", lt) -> {
                    val end = html.indexOf("]]>", lt + 9)
                    val stop = if (end < 0) n else end + 3
                    out.append(html, lt, stop)
                    i = stop
                }
                html.startsWith("<?", lt) -> {
                    val end = html.indexOf("?>", lt + 2)
                    val stop = if (end < 0) n else end + 2
                    out.append(html, lt, stop)
                    i = stop
                }
                html.startsWith("<!", lt) -> {
                    val stop = scanTagEnd(html, lt)
                    out.append(html, lt, stop)
                    i = stop
                }
                else -> {
                    val stop = scanTagEnd(html, lt)
                    val tag = html.substring(lt, stop)
                    out.append(tag)
                    val name = tagName(tag)
                    if (name != null && name in SKIPPED_ELEMENTS) {
                        val closing = tag.startsWith("</")
                        val selfClosing = tag.endsWith("/>")
                        when {
                            closing && skipped.lastOrNull() == name -> skipped.removeLast()
                            !closing && !selfClosing -> skipped.addLast(name)
                        }
                    }
                    i = stop
                    // script and style are raw-text elements: their content is not
                    // markup, so a `<` inside (e.g. `i < n`) must not be read as
                    // a tag. Copy everything up to the matching closing tag.
                    if (!tag.startsWith("</") && !tag.endsWith("/>") && name in RAW_TEXT_ELEMENTS) {
                        val close = html.indexOf("</$name", stop, ignoreCase = true)
                        val contentEnd = if (close < 0) n else close
                        out.append(html, stop, contentEnd)
                        i = contentEnd
                    }
                }
            }
        }
        return out.toString()
    }

    /** Scans a tag to its closing `>`, honouring quoted attribute values. */
    private fun scanTagEnd(html: String, start: Int): Int {
        var quote: Char? = null
        var j = start + 1
        while (j < html.length) {
            val c = html[j]
            if (quote != null) {
                if (c == quote) quote = null
            } else when (c) {
                '"', '\'' -> quote = c
                '>' -> return j + 1
            }
            j++
        }
        return html.length
    }

    private fun tagName(tag: String): String? {
        var j = if (tag.startsWith("</")) 2 else 1
        if (j >= tag.length) return null
        val start = j
        while (j < tag.length && (tag[j].isLetterOrDigit() || tag[j] == ':' || tag[j] == '-')) j++
        return if (j > start) tag.substring(start, j).lowercase() else null
    }

    private fun appendText(out: StringBuilder, html: String, from: Int, to: Int, emphasize: Boolean) {
        if (from >= to) return
        if (!emphasize) {
            out.append(html, from, to)
            return
        }
        var i = from
        while (i < to) {
            val c = html[i]
            if (c.isWhitespace()) {
                out.append(c)
                i++
                continue
            }
            val wordStart = i
            while (i < to && !html[i].isWhitespace()) i++
            appendWord(out, html, wordStart, i)
        }
    }

    /** Splits a whitespace-delimited word into punctuation, a bold head, and a tail. */
    private fun appendWord(out: StringBuilder, html: String, from: Int, to: Int) {
        // Tokens are single code points or whole character references.
        val tokens = ArrayList<IntRange>()
        var i = from
        while (i < to) {
            if (html[i] == '&') {
                val semi = html.indexOf(';', i).takeIf { it in i until to && it - i <= 10 }
                if (semi != null) {
                    tokens.add(i..semi)
                    i = semi + 1
                    continue
                }
            }
            val cp = html.codePointAt(i)
            val len = Character.charCount(cp)
            tokens.add(i until i + len)
            i += len
        }
        if (tokens.isEmpty()) return

        fun isWordChar(range: IntRange): Boolean {
            if (html[range.first] == '&') return false
            val cp = html.codePointAt(range.first)
            return Character.isLetter(cp) || Character.isDigit(cp)
        }

        var lead = 0
        while (lead < tokens.size && !isWordChar(tokens[lead])) lead++
        var trail = tokens.size
        while (trail > lead && !isWordChar(tokens[trail - 1])) trail--
        val coreLength = trail - lead
        if (coreLength == 0) {
            out.append(html, from, to)
            return
        }

        // Short words keep a single fixation point; longer ones emphasize half.
        val split = if (coreLength <= 3) 1 else (coreLength + 1) / 2
        val boldStart = tokens[lead].first
        val boldEnd = tokens[lead + split - 1].last + 1
        out.append(html, from, boldStart)
        out.append(BOLD_OPEN)
        out.append(html, boldStart, boldEnd)
        out.append(BOLD_CLOSE)
        out.append(html, boldEnd, to)
    }
}
