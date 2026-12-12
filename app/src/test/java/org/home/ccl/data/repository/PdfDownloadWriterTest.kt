package org.home.ccl.data.repository

import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PdfDownloadWriterTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `writes valid pdf to target`() = runBlocking {
        val target = File(temporaryFolder.root, "nested/book.pdf")
        val bytes = "%PDF-1.7\nbook-content".toByteArray()

        PdfDownloadWriter.write(bytes.toResponseBody("application/pdf".toMediaType()), target)

        assertEquals(bytes.toList(), target.readBytes().toList())
    }

    @Test
    fun `rejects non pdf without destroying existing file`() = runBlocking {
        val target = temporaryFolder.newFile("book.pdf")
        target.writeText("existing-valid-file")

        assertThrows(IOException::class.java) {
            runBlocking {
                PdfDownloadWriter.write(
                    "<html>login</html>".toResponseBody("text/html".toMediaType()),
                    target,
                )
            }
        }

        assertEquals("existing-valid-file", target.readText())
    }

    @Test
    fun `rejects signature only response`() {
        val target = File(temporaryFolder.root, "empty.pdf")
        assertThrows(IOException::class.java) {
            runBlocking {
                PdfDownloadWriter.write("%PDF-".toResponseBody(), target)
            }
        }
    }
}
