package org.home.ccl.feature.reader.epub

import android.content.Context
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Minimal valid EPUB 3 with two reflowable chapters, for reader instrumentation tests. */
internal object TestEpub {
    const val FIRST_CHAPTER = "chapter1.xhtml"
    const val SECOND_CHAPTER = "chapter2.xhtml"
    const val FIRST_CHAPTER_TEXT = "Rotation regression body text for Chapter One."

    fun write(context: Context, name: String = "ccl-test.epub"): File {
        val file = File(context.cacheDir, name)
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("mimetype"))
            zip.write("application/epub+zip".toByteArray())
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("META-INF/container.xml"))
            zip.write(
                """<?xml version="1.0"?>
                <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                  <rootfiles>
                    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                  </rootfiles>
                </container>""".trimIndent().toByteArray(),
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("OEBPS/content.opf"))
            zip.write(
                """<?xml version="1.0" encoding="UTF-8"?>
                <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="BookId">
                  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                    <dc:identifier id="BookId">urn:uuid:ccl-reader-test</dc:identifier>
                    <dc:title>Reader Test</dc:title>
                    <dc:language>en</dc:language>
                  </metadata>
                  <manifest>
                    <item id="c1" href="chapter1.xhtml" media-type="application/xhtml+xml"/>
                    <item id="c2" href="chapter2.xhtml" media-type="application/xhtml+xml"/>
                  </manifest>
                  <spine>
                    <itemref idref="c1"/>
                    <itemref idref="c2"/>
                  </spine>
                </package>""".trimIndent().toByteArray(),
            )
            zip.closeEntry()

            for ((name, title) in listOf(FIRST_CHAPTER to "Chapter One", SECOND_CHAPTER to "Chapter Two")) {
                // Enough prose that a rendered page carries a measurable amount of ink.
                val body = (1..12).joinToString("\n") { n ->
                    "<p>$title paragraph $n. Rotation regression body text for $title: the navigator must keep " +
                        "rendering this chapter after every configuration change, fold, and unfold.</p>"
                }
                zip.putNextEntry(ZipEntry("OEBPS/$name"))
                zip.write(
                    """<?xml version="1.0" encoding="UTF-8"?>
                    <html xmlns="http://www.w3.org/1999/xhtml">
                      <head><title>$title</title></head>
                      <body><h1>$title</h1>$body</body>
                    </html>""".trimIndent().toByteArray(),
                )
                zip.closeEntry()
            }
        }
        file.writeBytes(out.toByteArray())
        return file
    }
}
