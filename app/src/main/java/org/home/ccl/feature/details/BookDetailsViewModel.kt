package org.home.ccl.feature.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.home.ccl.R
import org.home.ccl.core.UiText
import org.home.ccl.core.toUserMessage
import org.home.ccl.domain.model.BookDetails
import org.home.ccl.domain.model.BookFormat
import org.home.ccl.domain.repository.BookFileRepository
import org.home.ccl.domain.repository.CatalogRepository

class BookDetailsViewModel(
    private val bookId: Int,
    private val catalogRepository: CatalogRepository,
    private val bookFileRepository: BookFileRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(BookDetailsUiState())
    val state: StateFlow<BookDetailsUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(isLoading = it.book == null, error = null) }
        viewModelScope.launch {
            try {
                val book = catalogRepository.getBook(bookId)
                val downloadedPdf = bookFileRepository.downloaded(bookId, BookFormat.PDF)
                val downloadedEpub = bookFileRepository.downloaded(bookId, BookFormat.EPUB)
                _state.update {
                    it.copy(
                        book = book,
                        downloadedPdf = downloadedPdf,
                        downloadedEpub = downloadedEpub,
                        isLoading = false,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update {
                    it.copy(isLoading = false, error = error.toUserMessage())
                }
            }
        }
    }

    fun downloadPdf() = download(BookFormat.PDF)

    fun downloadEpub() = download(BookFormat.EPUB)

    private fun download(format: BookFormat) {
        val book = _state.value.book ?: return
        if (_state.value.isBusy) return
        _state.update {
            it.copy(downloadingFormat = format, downloadMessage = null, error = null)
        }
        viewModelScope.launch {
            try {
                val file = bookFileRepository.download(book, format)
                _state.update { state ->
                    val message = when (format) {
                        BookFormat.PDF -> R.string.details_pdf_downloaded
                        BookFormat.EPUB -> R.string.details_epub_downloaded
                    }
                    state.copy(
                        downloadingFormat = null,
                        downloadedPdf = if (format == BookFormat.PDF) file else state.downloadedPdf,
                        downloadedEpub = if (format == BookFormat.EPUB) file else state.downloadedEpub,
                        downloadMessage = UiText(message),
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update {
                    it.copy(downloadingFormat = null, error = error.toUserMessage())
                }
            }
        }
    }

    fun deletePdf() = delete(BookFormat.PDF)

    fun deleteEpub() = delete(BookFormat.EPUB)

    fun markAsRead() {
        val book = _state.value.book ?: return
        if (_state.value.isBusy) return
        _state.update { it.copy(isMarkingRead = true, downloadMessage = null, error = null) }
        viewModelScope.launch {
            try {
                catalogRepository.setReadStatus(book.id, READ_STATUS_FINISHED)
                val updated = catalogRepository.getBook(book.id)
                _state.update { state ->
                    state.copy(
                        isMarkingRead = false,
                        book = updated,
                        downloadMessage = UiText(R.string.details_marked_read),
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update {
                    it.copy(isMarkingRead = false, error = error.toUserMessage())
                }
            }
        }
    }

    private fun delete(format: BookFormat) {
        val downloaded = when (format) {
            BookFormat.PDF -> _state.value.downloadedPdf
            BookFormat.EPUB -> _state.value.downloadedEpub
        }
        if (downloaded == null || _state.value.isBusy) return
        _state.update {
            it.copy(deletingFormat = format, downloadMessage = null, error = null)
        }
        viewModelScope.launch {
            try {
                bookFileRepository.deleteDownloaded(bookId, format)
                _state.update { state ->
                    state.copy(
                        deletingFormat = null,
                        downloadedPdf = if (format == BookFormat.PDF) null else state.downloadedPdf,
                        downloadedEpub = if (format == BookFormat.EPUB) null else state.downloadedEpub,
                        downloadMessage = UiText(R.string.details_file_deleted),
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update {
                    it.copy(deletingFormat = null, error = error.toUserMessage())
                }
            }
        }
    }

    fun clearMessages() = _state.update {
        it.copy(error = null, downloadMessage = null)
    }

    private companion object {
        const val READ_STATUS_FINISHED = "finished"
    }
}

data class BookDetailsUiState(
    val book: BookDetails? = null,
    val downloadedPdf: File? = null,
    val downloadedEpub: File? = null,
    val isLoading: Boolean = true,
    val downloadingFormat: BookFormat? = null,
    val deletingFormat: BookFormat? = null,
    val downloadMessage: UiText? = null,
    val error: UiText? = null,
    val isMarkingRead: Boolean = false,
) {
    val isBusy: Boolean
        get() = downloadingFormat != null || deletingFormat != null || isMarkingRead

    val canMarkAsRead: Boolean
        get() = book != null && !book.readStatus.equals("finished", ignoreCase = true)
}
