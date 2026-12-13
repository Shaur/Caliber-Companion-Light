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
                val downloaded = bookFileRepository.downloadedPdf(bookId)
                _state.update {
                    it.copy(
                        book = book,
                        downloadedPdf = downloaded,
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

    fun downloadPdf() {
        val book = _state.value.book ?: return
        if (_state.value.isDownloading || _state.value.isDeleting) return
        _state.update {
            it.copy(isDownloading = true, downloadMessage = null, error = null)
        }
        viewModelScope.launch {
            try {
                val file = bookFileRepository.downloadPdf(book)
                _state.update {
                    it.copy(
                        isDownloading = false,
                        downloadedPdf = file,
                        downloadMessage = UiText(R.string.details_pdf_downloaded),
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        isDownloading = false,
                        error = error.toUserMessage(),
                    )
                }
            }
        }
    }

    fun deletePdf() {
        if (_state.value.downloadedPdf == null) return
        if (_state.value.isDownloading || _state.value.isDeleting) return
        _state.update {
            it.copy(isDeleting = true, downloadMessage = null, error = null)
        }
        viewModelScope.launch {
            try {
                bookFileRepository.deleteDownloadedPdf(bookId)
                _state.update {
                    it.copy(
                        isDeleting = false,
                        downloadedPdf = null,
                        downloadMessage = UiText(R.string.details_file_deleted),
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        isDeleting = false,
                        error = error.toUserMessage(),
                    )
                }
            }
        }
    }

    fun clearMessages() = _state.update {
        it.copy(error = null, downloadMessage = null)
    }
}

data class BookDetailsUiState(
    val book: BookDetails? = null,
    val downloadedPdf: File? = null,
    val isLoading: Boolean = true,
    val isDownloading: Boolean = false,
    val isDeleting: Boolean = false,
    val downloadMessage: UiText? = null,
    val error: UiText? = null,
)
