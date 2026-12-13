package org.home.ccl.feature.shelves

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.home.ccl.R
import org.home.ccl.core.UiText
import org.home.ccl.core.toUserMessage
import org.home.ccl.data.local.SettingsStore
import org.home.ccl.domain.model.CatalogBook
import org.home.ccl.domain.model.Shelf
import org.home.ccl.domain.repository.CatalogRepository

class ShelvesViewModel(
    private val catalogRepository: CatalogRepository,
    settingsStore: SettingsStore,
) : ViewModel() {
    private val _state = MutableStateFlow(ShelvesUiState())
    val state: StateFlow<ShelvesUiState> = _state.asStateFlow()

    private var shelvesJob: Job? = null
    private var booksJob: Job? = null
    private var booksGeneration = 0L

    init {
        viewModelScope.launch {
            settingsStore.catalogListModeFlow.collect { listMode ->
                _state.update { it.copy(listMode = listMode) }
            }
        }
        loadShelves()
    }

    fun loadShelves() {
        shelvesJob?.cancel()
        shelvesJob = viewModelScope.launch {
            _state.update { it.copy(isShelvesLoading = true, shelvesError = null) }
            try {
                val shelves = catalogRepository.getShelves()
                _state.update { it.copy(shelves = shelves, isShelvesLoading = false) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update {
                    it.copy(isShelvesLoading = false, shelvesError = error.toUserMessage())
                }
            }
        }
    }

    fun selectShelf(shelf: Shelf) {
        if (_state.value.selectedShelf?.id == shelf.id) return
        _state.update {
            it.copy(selectedShelf = shelf, books = ShelfBooksUiState(isLoading = true))
        }
        loadBooks(reset = true)
    }

    fun clearShelfSelection() {
        booksGeneration++
        booksJob?.cancel()
        _state.update { it.copy(selectedShelf = null, books = ShelfBooksUiState()) }
    }

    fun loadNextBooks() {
        val current = _state.value.books
        if (current.isLoading || current.isLoadingMore || current.endReached) return
        loadBooks(reset = false)
    }

    fun clearBooksError() = _state.update { it.copy(booksError = null) }

    private fun loadBooks(reset: Boolean) {
        val shelf = _state.value.selectedShelf ?: return
        val requestGeneration = ++booksGeneration
        val nextPage = if (reset) 1 else _state.value.books.page + 1
        _state.update {
            it.copy(
                booksError = null,
                books = it.books.copy(isLoading = reset, isLoadingMore = !reset),
            )
        }
        booksJob?.cancel()
        booksJob = viewModelScope.launch {
            try {
                val page = catalogRepository.getShelfBooks(
                    shelfId = shelf.id,
                    page = nextPage,
                    perPage = PAGE_SIZE,
                )
                if (requestGeneration != booksGeneration) return@launch
                _state.update { state ->
                    val books = state.books
                    val combined = if (reset) {
                        page.items
                    } else {
                        books.items + page.items.filterNot { added ->
                            books.items.any { it.id == added.id }
                        }
                    }
                    state.copy(
                        books = books.copy(
                            items = combined,
                            total = page.total,
                            page = page.page,
                            perPage = page.perPage,
                            isLoading = false,
                            isLoadingMore = false,
                            endReached = combined.size >= page.total,
                        ),
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (requestGeneration != booksGeneration) return@launch
                _state.update {
                    it.copy(booksError = error.toUserMessage())
                        .copy(books = it.books.copy(isLoading = false, isLoadingMore = false))
                }
            }
        }
    }

    private companion object {
        const val PAGE_SIZE = 30
    }
}

data class ShelvesUiState(
    val shelves: List<Shelf> = emptyList(),
    val isShelvesLoading: Boolean = true,
    val shelvesError: UiText? = null,
    val selectedShelf: Shelf? = null,
    val books: ShelfBooksUiState = ShelfBooksUiState(),
    val booksError: UiText? = null,
    val listMode: Boolean = false,
) {
    val hasShelves: Boolean get() = shelves.isNotEmpty()
}

data class ShelfBooksUiState(
    val items: List<CatalogBook> = emptyList(),
    val total: Int = 0,
    val page: Int = 0,
    val perPage: Int = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val endReached: Boolean = false,
)
