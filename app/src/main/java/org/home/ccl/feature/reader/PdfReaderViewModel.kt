package org.home.ccl.feature.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.io.Serializable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.home.ccl.R
import org.home.ccl.core.UiText
import org.home.ccl.data.local.SettingsStore
import org.home.ccl.data.sync.InitialReadingProgress
import org.home.ccl.data.sync.ReadingProgressRepository
import org.home.ccl.data.sync.ReadingSyncStatus
import org.home.ccl.domain.model.PdfReaderSettings
import kotlin.math.floor

data class PdfReaderDestination(
    val bookId: Int,
    val title: String,
    val file: File,
) : Serializable

class PdfReaderViewModel(
    private val settingsStore: SettingsStore,
    private val progressRepository: ReadingProgressRepository,
    private val bookId: Int,
    private val file: File,
) : ViewModel() {
    private val _state = MutableStateFlow(PdfReaderUiState())
    val state: StateFlow<PdfReaderUiState> = _state.asStateFlow()

    private var progressIdentity: InitialReadingProgress? = null
    private var lastRecordedPage: Int? = null
    private var useRemotePercentage = false
    private var observationJob: Job? = null
    private val persistMutex = Mutex()
    private var localRevision = 0L

    init {
        viewModelScope.launch {
            settingsStore.pdfReaderSettingsFlow.collect { settings ->
                _state.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch { initializeProgress() }
    }

    private suspend fun initializeProgress() {
        val initial = try {
            progressRepository.resolve(bookId, file)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }

        progressIdentity = initial
        lastRecordedPage = initial?.pageIndex
        useRemotePercentage = initial?.usePercentage == true
        _state.update {
            it.copy(
                currentPage = initial?.pageIndex?.coerceAtLeast(0) ?: 0,
                isPositionResolved = true,
                syncStatus = initial?.status ?: ReadingSyncStatus.UNAVAILABLE,
            )
        }
        if (initial != null) observeProgress(initial.accountKey)
    }

    private fun observeProgress(accountKey: String) {
        observationJob?.cancel()
        observationJob = viewModelScope.launch {
            progressRepository.observe(accountKey, bookId).collect { progress ->
                if (progress != null) {
                    _state.update {
                        val status = when {
                            progress.pendingSync -> ReadingSyncStatus.PENDING
                            it.syncStatus == ReadingSyncStatus.UNAVAILABLE -> ReadingSyncStatus.UNAVAILABLE
                            else -> ReadingSyncStatus.SYNCED
                        }
                        it.copy(syncStatus = status)
                    }
                }
            }
        }
    }

    fun onDocumentOpened(pageCount: Int) {
        if (pageCount <= 0) {
            onError(UiText(R.string.error_pdf_empty))
            return
        }
        _state.update {
            val fromPercentage = if (useRemotePercentage && it.currentPage == 0) {
                val percentage = progressIdentity?.percentage?.coerceIn(0.0, 1.0) ?: 0.0
                floor(percentage * pageCount).toInt().coerceIn(0, pageCount - 1)
            } else {
                it.currentPage
            }
            val safePage = fromPercentage.coerceIn(0, pageCount - 1)
            lastRecordedPage = safePage
            useRemotePercentage = false
            it.copy(
                currentPage = safePage,
                pageCount = pageCount,
                isLoading = false,
                error = null,
            )
        }
    }

    fun onPageChanged(pageIndex: Int, pageCount: Int) {
        if (pageCount <= 0 || !_state.value.isPositionResolved) return
        val safePage = pageIndex.coerceIn(0, pageCount - 1)
        _state.update {
            it.copy(
                currentPage = safePage,
                pageCount = pageCount,
                isLoading = false,
            )
        }
        recordPageIfChanged(safePage, pageCount)
    }

    fun goToPage(pageIndex: Int) {
        val pageCount = _state.value.pageCount
        if (pageCount <= 0 || !_state.value.isPositionResolved) return
        val safePage = pageIndex.coerceIn(0, pageCount - 1)
        _state.update { it.copy(currentPage = safePage) }
        recordPageIfChanged(safePage, pageCount)
    }

    private fun recordPageIfChanged(pageIndex: Int, pageCount: Int) {
        val identity = progressIdentity ?: return
        if (lastRecordedPage == pageIndex) return
        lastRecordedPage = pageIndex
        val revision = ++localRevision
        viewModelScope.launch {
            persistMutex.withLock {
                if (revision != localRevision) return@withLock
                try {
                    progressRepository.saveLocal(
                        accountKey = identity.accountKey,
                        bookId = bookId,
                        documentHash = identity.documentHash,
                        pageIndex = pageIndex,
                        pageCount = pageCount,
                    )
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    _state.update { it.copy(syncStatus = ReadingSyncStatus.UNAVAILABLE) }
                }
            }
        }
    }

    fun onError(message: UiText) {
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
    val isPositionResolved: Boolean = false,
    val syncStatus: ReadingSyncStatus = ReadingSyncStatus.RESOLVING,
    val error: UiText? = null,
    val settings: PdfReaderSettings = PdfReaderSettings(),
)
