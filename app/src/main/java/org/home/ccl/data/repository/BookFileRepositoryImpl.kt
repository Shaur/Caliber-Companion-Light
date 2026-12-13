package org.home.ccl.data.repository

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import okio.ByteString.Companion.encodeUtf8
import okio.buffer
import okio.sink
import org.home.ccl.R
import org.home.ccl.core.LocalizedException
import org.home.ccl.core.network.ServerUrl
import org.home.ccl.data.auth.SessionManager
import org.home.ccl.domain.model.BookDetails
import org.home.ccl.domain.repository.BookFileRepository

private val pdfSignature = "%PDF-".encodeUtf8()

class BookFileRepositoryImpl(
    private val filesRoot: File,
    private val sessionManager: SessionManager,
) : BookFileRepository {
    override suspend fun downloadPdf(book: BookDetails): File {
        val format = book.pdfFormat ?: throw LocalizedException(R.string.error_no_pdf)
        val target = pdfFile(book.id)
        val body = sessionManager.withSession { api, serverUrl ->
            api.download(ServerUrl.resolve(serverUrl, format.downloadUrl))
        }
        return PdfDownloadWriter.write(body, target)
    }

    override suspend fun downloadedPdf(bookId: Int): File? =
        pdfFile(bookId).takeIf { it.isFile && it.length() > 0L }

    override suspend fun deleteDownloadedPdf(bookId: Int) = withContext(Dispatchers.IO) {
        val file = pdfFile(bookId)
        if (file.exists() && !file.delete()) {
            throw LocalizedException(R.string.error_file_delete)
        }
    }

    private suspend fun pdfFile(bookId: Int): File =
        File(File(filesRoot, sessionManager.accountKey()), "$bookId.pdf")
}

object PdfDownloadWriter {
    suspend fun write(body: ResponseBody, target: File): File = withContext(Dispatchers.IO) {
        body.use { responseBody ->
            val source = responseBody.source()
            if (!source.rangeEquals(0, pdfSignature)) {
                throw LocalizedException(R.string.error_pdf_invalid_response)
            }
            val directory = target.absoluteFile.parentFile
                ?: throw LocalizedException(R.string.error_books_directory)
            directory.mkdirs()
            val pending = File.createTempFile("book-", ".part", directory)
            try {
                pending.sink().buffer().use { it.writeAll(source) }
                if (pending.length() <= pdfSignature.size.toLong()) {
                    throw LocalizedException(R.string.error_pdf_download_empty)
                }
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
