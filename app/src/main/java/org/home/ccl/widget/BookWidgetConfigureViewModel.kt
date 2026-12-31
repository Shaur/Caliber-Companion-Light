package org.home.ccl.widget

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.home.ccl.domain.repository.BookFileRepository
import org.home.ccl.domain.repository.CatalogRepository
import org.home.ccl.domain.repository.DownloadedBook

/** One row of the picker: a downloaded file plus whatever the catalog knows about it. */
data class DownloadedBookRow(
    val bookId: Int,
    val format: org.home.ccl.domain.model.BookFormat,
    val filePath: String,
    val title: String,
    val coverUrl: String?,
)

data class BookWidgetConfigureState(
    val loading: Boolean = true,
    val rows: List<DownloadedBookRow> = emptyList(),
    val showTitle: Boolean = true,
)

/**
 * Lists the account's downloaded files and looks up titles and covers in the catalog. Titles are
 * server-side only (nothing but progress is stored locally), so an offline picker shows ids.
 */
class BookWidgetConfigureViewModel(
    private val catalogRepository: CatalogRepository,
    private val bookFileRepository: BookFileRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(BookWidgetConfigureState())
    val state: StateFlow<BookWidgetConfigureState> = _state

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val files: List<DownloadedBook> = runCatching { bookFileRepository.downloaded() }.getOrDefault(emptyList())
            val rows = files.map { downloaded ->
                val details = runCatching { catalogRepository.getBook(downloaded.bookId) }.getOrNull()
                DownloadedBookRow(
                    bookId = downloaded.bookId,
                    format = downloaded.format,
                    filePath = downloaded.file.absolutePath,
                    title = details?.title?.takeIf { it.isNotBlank() } ?: "#${downloaded.bookId}",
                    coverUrl = details?.coverUrl,
                )
            }
            _state.update { it.copy(loading = false, rows = rows) }
        }
    }

    fun setShowTitle(show: Boolean) = _state.update { it.copy(showTitle = show) }
}
