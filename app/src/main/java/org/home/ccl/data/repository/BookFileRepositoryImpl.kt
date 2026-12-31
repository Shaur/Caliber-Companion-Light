package org.home.ccl.data.repository

import java.io.File
import java.io.IOException
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import okio.buffer
import okio.sink
import org.home.ccl.R
import org.home.ccl.core.LocalizedException
import org.home.ccl.core.network.ServerUrl
import org.home.ccl.data.auth.SessionManager
import org.home.ccl.domain.model.BookDetails
import org.home.ccl.domain.model.BookFormat
import org.home.ccl.domain.model.parseBookFileName
import org.home.ccl.domain.repository.BookFileRepository
import org.home.ccl.domain.repository.DownloadedBook

private val pdfSignature = "%PDF-".encodeUtf8()
private val epubSignature = byteArrayOf(0x50, 0x4B, 0x03, 0x04).let { ByteString.of(*it) }

class BookFileRepositoryImpl(
    private val filesRoot: File,
    private val sessionManager: SessionManager,
) : BookFileRepository {
    override suspend fun download(book: BookDetails, format: BookFormat): File {
        val downloadFormat = book.format(format)
            ?: throw LocalizedException(R.string.error_no_book_format, listOf(format.name))
        val target = bookFile(book.id, format)
        val body = sessionManager.withSession { api, serverUrl ->
            api.download(ServerUrl.resolve(serverUrl, downloadFormat.downloadUrl))
        }
        return when (format) {
            BookFormat.PDF -> PdfDownloadWriter.write(body, target)
            BookFormat.EPUB -> EpubDownloadWriter.write(body, target)
        }
    }

    override suspend fun downloaded(bookId: Int, format: BookFormat): File? =
        bookFile(bookId, format).takeIf { it.isFile && it.length() > 0L }

    override suspend fun downloaded(): List<DownloadedBook> = withContext(Dispatchers.IO) {
        val accountDir = File(filesRoot, sessionManager.accountKey())
        accountDir.listFiles().orEmpty()
            .filter { it.isFile && it.length() > 0L }
            .mapNotNull { file -> parseBookFileName(file.name)?.let { (id, format) -> DownloadedBook(id, format, file) } }
            .sortedBy { it.bookId }
    }

    override suspend fun deleteDownloaded(bookId: Int, format: BookFormat) = withContext(Dispatchers.IO) {
        val file = bookFile(bookId, format)
        if (file.exists() && !file.delete()) {
            throw LocalizedException(R.string.error_file_delete)
        }
    }

    private suspend fun bookFile(bookId: Int, format: BookFormat): File =
        File(File(filesRoot, sessionManager.accountKey()), "$bookId.${format.extension}")
}

object PdfDownloadWriter {
    suspend fun write(body: ResponseBody, target: File): File = BookDownloadWriter.write(
        body = body,
        target = target,
        signature = pdfSignature,
        invalidResponseRes = R.string.error_pdf_invalid_response,
        emptyFileRes = R.string.error_pdf_download_empty,
    )
}

object EpubDownloadWriter {
    suspend fun write(body: ResponseBody, target: File): File = BookDownloadWriter.write(
        body = body,
        target = target,
        signature = epubSignature,
        invalidResponseRes = R.string.error_epub_invalid_response,
        emptyFileRes = R.string.error_epub_download_empty,
        postValidate = ::validateEpub,
    )

    private fun validateEpub(file: File) {
        try {
            ZipFile(file).use { archive ->
                val mimetype = archive.getEntry("mimetype")
                    ?: throw LocalizedException(R.string.error_epub_invalid_response)
                val value = archive.getInputStream(mimetype).bufferedReader().use { it.readText() }.trim()
                if (value != "application/epub+zip") {
                    throw LocalizedException(R.string.error_epub_invalid_response)
                }
            }
        } catch (error: LocalizedException) {
            throw error
        } catch (_: IOException) {
            throw LocalizedException(R.string.error_epub_invalid_response)
        }
    }
}

private object BookDownloadWriter {
    suspend fun write(
        body: ResponseBody,
        target: File,
        signature: ByteString,
        invalidResponseRes: Int,
        emptyFileRes: Int,
        postValidate: (File) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        body.use { responseBody ->
            val source = responseBody.source()
            if (!source.rangeEquals(0, signature)) {
                throw LocalizedException(invalidResponseRes)
            }
            val directory = target.absoluteFile.parentFile
                ?: throw LocalizedException(R.string.error_books_directory)
            directory.mkdirs()
            val pending = File.createTempFile("book-", ".part", directory)
            try {
                pending.sink().buffer().use { it.writeAll(source) }
                if (pending.length() <= signature.size.toLong()) {
                    throw LocalizedException(emptyFileRes)
                }
                postValidate(pending)
                if (!pending.renameTo(target)) {
                    pending.copyTo(target, overwrite = true)
                    pending.delete()
                }
                target
            } finally {
                pending.delete()
            }
        }
    }
}
