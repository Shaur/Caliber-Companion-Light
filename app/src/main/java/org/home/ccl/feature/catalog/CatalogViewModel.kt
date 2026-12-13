package org.home.ccl.feature.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.annotation.StringRes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
import org.home.ccl.domain.repository.CatalogRepository

class CatalogViewModel(
    private val catalogRepository: CatalogRepository,
    private val settingsStore: SettingsStore,
) : ViewModel() {
    private val _state = MutableStateFlow(CatalogUiState())
    val state: StateFlow<CatalogUiState> = _state.asStateFlow()

    private var requestJob: Job? = null
    private var searchJob: Job? = null
    private var generation = 0L

    init {
        viewModelScope.launch {
            settingsStore.catalogListModeFlow.collect { listMode ->
                _state.update { it.copy(listMode = listMode) }
            }
        }
        viewModelScope.launch {
            _state.update {
                it.copy(filter = CatalogFilter.fromStoredValue(settingsStore.catalogReadFilter()))
            }
            refresh()
        }
    }

    fun refresh() {
        val requestGeneration = ++generation
        requestJob?.cancel()
        val hasItems = _state.value.items.isNotEmpty()
        _state.update {
            it.copy(
                isLoading = !hasItems,
                isRefreshing = hasItems,
                isLoadingMore = false,
                error = null,
            )
        }
        requestJob = viewModelScope.launch {
            val snapshot = _state.value
            try {
                val result = catalogRepository.getBooks(
                    page = 1,
                    perPage = PAGE_SIZE,
                    sort = snapshot.sort.apiValue,
                    search = snapshot.query,
                    readFilter = snapshot.filter.apiValue,
                )
                if (requestGeneration != generation) return@launch
                _state.update {
                    it.copy(
                        items = result.items,
                        page = result.page,
                        total = result.total,
                        endReached = result.items.size >= result.total,
                        isLoading = false,
                        isRefreshing = false,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (requestGeneration != generation) return@launch
                _state.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = error.toUserMessage(),
                    )
                }
            }
        }
    }

    fun loadNext() {
        val current = _state.value
        if (current.endReached || current.isLoading ||
            current.isRefreshing || current.isLoadingMore
        ) {
            return
        }
        val requestGeneration = generation
        _state.update { it.copy(isLoadingMore = true) }
        viewModelScope.launch {
            try {
                val result = catalogRepository.getBooks(
                    page = current.page + 1,
                    perPage = PAGE_SIZE,
                    sort = current.sort.apiValue,
                    search = current.query,
                    readFilter = current.filter.apiValue,
                )
                if (requestGeneration != generation) return@launch
                _state.update { state ->
                    val combined = (state.items + result.items).distinctBy { book -> book.id }
                    state.copy(
                        items = combined,
                        page = result.page,
                        total = result.total,
                        endReached = combined.size >= result.total || result.items.isEmpty(),
                        isLoadingMore = false,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (requestGeneration != generation) return@launch
                _state.update {
                    it.copy(isLoadingMore = false, error = error.toUserMessage())
                }
            }
        }
    }

    fun updateQuery(value: String) {
        _state.update { it.copy(query = value) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            refresh()
        }
    }

    fun clearQuery() {
        searchJob?.cancel()
        _state.update { it.copy(query = "") }
        refresh()
    }

    fun selectSort(sort: CatalogSort) {
        if (_state.value.sort == sort) return
        _state.update { it.copy(sort = sort) }
        refresh()
    }

    fun selectFilter(filter: CatalogFilter) {
        if (_state.value.filter == filter) return
        _state.update { it.copy(filter = filter) }
        viewModelScope.launch { settingsStore.setCatalogReadFilter(filter.storedValue) }
        refresh()
    }

    fun toggleLayout() {
        val enabled = !_state.value.listMode
        _state.update { it.copy(listMode = enabled) }
        viewModelScope.launch { settingsStore.setCatalogListMode(enabled) }
    }

    fun clearError() = _state.update { it.copy(error = null) }

    private companion object {
        const val PAGE_SIZE = 30
        const val SEARCH_DEBOUNCE_MS = 400L
    }
}

data class CatalogUiState(
    val items: List<CatalogBook> = emptyList(),
    val query: String = "",
    val sort: CatalogSort = CatalogSort.NEWEST,
    val filter: CatalogFilter = CatalogFilter.ALL,
    val page: Int = 0,
    val total: Int = 0,
    val listMode: Boolean = false,
    val endReached: Boolean = false,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: UiText? = null,
)

enum class CatalogSort(val apiValue: String, @StringRes val labelRes: Int) {
    NEWEST("new", R.string.catalog_sort_newest),
    TITLE("abc", R.string.catalog_sort_title),
    AUTHOR("authaz", R.string.catalog_sort_author),
}

/**
 * Server-side read-status filter for the library list
 * (`GET /api/v1/books?filter=...`). ALL sends no filter parameter.
 */
enum class CatalogFilter(
    val storedValue: String,
    val apiValue: String?,
    @StringRes val labelRes: Int,
) {
    ALL("all", null, R.string.catalog_filter_all),
    READING("in_progress", "in_progress", R.string.catalog_filter_reading),
    UNREAD("unread", "unread", R.string.catalog_filter_unread),
    FINISHED("read", "read", R.string.catalog_filter_finished),
    ;

    companion object {
        fun fromStoredValue(value: String?): CatalogFilter =
            entries.firstOrNull { it.storedValue == value } ?: ALL
    }
}
