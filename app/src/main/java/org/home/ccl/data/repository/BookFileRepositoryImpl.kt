package org.home.ccl.data.repository

import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import okio.ByteString.Companion.encodeUtf8
import okio.buffer
import okio.sink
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
        val format = requireNotNull(book.pdfFormat) { "У книги нет PDF-файла" }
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
            throw IOException("Не удалось удалить PDF-файл")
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
                throw IOException("Сервер вернул не PDF-файл")
            }
            val directory = target.absoluteFile.parentFile
                ?: throw IOException("Каталог для книг недоступен")
            directory.mkdirs()
            val pending = File.createTempFile("book-", ".part", directory)
            try {
                pending.sink().buffer().use { it.writeAll(source) }
                if (pending.length() <= pdfSignature.size.toLong()) {
                    throw IOException("PDF-файл пуст")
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
