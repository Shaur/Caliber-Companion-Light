package org.home.ccl.feature.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.io.Serializable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.home.ccl.data.local.SettingsStore
import org.home.ccl.domain.model.PdfReaderSettings

data class PdfReaderDestination(
    val bookId: Int,
    val title: String,
    val file: File,
) : Serializable

class PdfReaderViewModel(
    private val settingsStore: SettingsStore,
) : ViewModel() {
    private val _state = MutableStateFlow(PdfReaderUiState())
    val state: StateFlow<PdfReaderUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            settingsStore.pdfReaderSettingsFlow.collect { settings ->
                _state.update { it.copy(settings = settings) }
            }
        }
    }

    fun onDocumentOpened(pageCount: Int) {
        _state.update {
            it.copy(
                currentPage = it.currentPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0)),
                pageCount = pageCount,
                isLoading = false,
                error = null,
            )
        }
    }

    fun onPageChanged(pageIndex: Int, pageCount: Int) {
        if (pageCount <= 0) return
        _state.update {
            it.copy(
                currentPage = pageIndex.coerceIn(0, pageCount - 1),
                pageCount = pageCount,
                isLoading = false,
            )
        }
    }

    fun goToPage(pageIndex: Int) {
        _state.update {
            if (it.pageCount <= 0) it else it.copy(
                currentPage = pageIndex.coerceIn(0, it.pageCount - 1),
            )
        }
    }

    fun onError(message: String) {
        _state.update { it.copy(isLoading = false, error = message) }
    }

    fun setAutoCrop(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setPdfAutoCrop(enabled) }
    }

    fun setContinuousScroll(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setPdfContinuousScroll(enabled) }
    }

    fun setRightToLeft(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setPdfRightToLeft(enabled) }
    }
}

data class PdfReaderUiState(
    val currentPage: Int = 0,
    val pageCount: Int = 0,
    val isLoading: Boolean = true,
    val error: String? = null,
    val settings: PdfReaderSettings = PdfReaderSettings(),
)
