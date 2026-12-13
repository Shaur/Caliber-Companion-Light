package org.home.ccl.data.repository

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EpubDownloadWriterTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `writes valid epub to target`() = runBlocking {
        val target = File(temporaryFolder.root, "nested/book.epub")
        val bytes = epubBytes(includeMimetype = true)

        EpubDownloadWriter.write(
            bytes.toResponseBody("application/epub+zip".toMediaType()),
            target,
        )

        assertEquals(bytes.toList(), target.readBytes().toList())
    }

    @Test
    fun `rejects non epub without destroying existing file`() = runBlocking {
        val target = temporaryFolder.newFile("book.epub")
        target.writeText("existing-valid-file")

        assertThrows(IOException::class.java) {
            runBlocking {
                EpubDownloadWriter.write(
                    "<html>login</html>".toResponseBody("text/html".toMediaType()),
                    target,
                )
            }
        }

        assertEquals("existing-valid-file", target.readText())
    }

    @Test
    fun `rejects zip without epub mimetype`() {
        val target = File(temporaryFolder.root, "invalid.epub")
        assertThrows(IOException::class.java) {
            runBlocking {
                EpubDownloadWriter.write(epubBytes(includeMimetype = false).toResponseBody(), target)
            }
        }
    }

    private fun epubBytes(includeMimetype: Boolean): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { archive ->
            if (includeMimetype) {
                archive.putNextEntry(ZipEntry("mimetype"))
                archive.write("application/epub+zip".toByteArray())
                archive.closeEntry()
            }
            archive.putNextEntry(ZipEntry("OPS/content.opf"))
            archive.write("<package/>".toByteArray())
            archive.closeEntry()
        }
        return output.toByteArray()
    }
}
