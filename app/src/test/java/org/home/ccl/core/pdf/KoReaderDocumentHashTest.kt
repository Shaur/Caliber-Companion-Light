package org.home.ccl.core.pdf

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class KoReaderDocumentHashTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `matches koreader exponential sampling digest`() {
        val file = temporaryFolder.newFile("book.pdf")
        file.writeBytes(pattern(70_000))

        assertEquals("a8e62e445a929390d747e6c121d26f0d", KoReaderDocumentHash.calculate(file))
    }

    @Test
    fun `appended annotations do not change digest when sampled bytes are unchanged`() {
        val file = temporaryFolder.newFile("book.pdf")
        file.writeBytes(pattern(70_000))
        val before = KoReaderDocumentHash.calculate(file)

        file.appendBytes("appended-data".toByteArray())

        assertEquals(before, KoReaderDocumentHash.calculate(file))
    }

    @Test
    fun `changing a sampled byte changes digest`() {
        val file = temporaryFolder.newFile("book.pdf")
        val bytes = pattern(70_000)
        bytes[1024] = (bytes[1024].toInt() xor 0xff).toByte()
        file.writeBytes(bytes)

        assertEquals("d4acfb0b84af7efe47e89d1ce119596f", KoReaderDocumentHash.calculate(file))
    }

    @Test
    fun `short and empty files match koreader edge cases`() {
        val shortFile = temporaryFolder.newFile("short.pdf")
        shortFile.writeBytes(ByteArray(1025) { (it * 17 % 256).toByte() })
        val emptyFile = temporaryFolder.newFile("empty.pdf")

        assertEquals("a89f07bde203301902283055b02bf788", KoReaderDocumentHash.calculate(shortFile))
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", KoReaderDocumentHash.calculate(emptyFile))
    }

    private fun pattern(size: Int) = ByteArray(size) { (it * 31 % 251).toByte() }
}
