package org.home.ccl.feature.reader.epub

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.home.ccl.core.UiText
import org.home.ccl.core.toUserMessage
import org.home.ccl.data.auth.SessionManager
import org.home.ccl.data.epub.EpubReaderRepository
import org.home.ccl.data.epub.EpubReaderSession
import org.home.ccl.data.epub.toReadiumPreferences
import org.home.ccl.data.local.SettingsStore
import org.home.ccl.data.sync.InitialReadingProgress
import org.home.ccl.data.sync.ReadingProgressRepository
import org.home.ccl.data.sync.ReadingSyncStatus
import org.home.ccl.domain.model.BookFormat
import org.home.ccl.domain.model.EpubReaderSettings
import org.readium.r2.shared.publication.Locator

class EpubReaderViewModel(
    private val bookId: Int,
    private val file: File,
    val bookTitle: String,
    private val sessionManager: SessionManager,
    private val readerRepository: EpubReaderRepository,
    private val progressRepository: ReadingProgressRepository,
    private val settingsStore: SettingsStore,
) : ViewModel() {
    private val _state = MutableStateFlow(EpubReaderUiState())
    val state: StateFlow<EpubReaderUiState> = _state.asStateFlow()
    private var openJob: Job? = null
    private var progressIdentity: InitialReadingProgress? = null
    private var lastQueuedLocator: String? = null
    private var localRevision = 0
    private val persistMutex = Mutex()
    private var observationJob: Job? = null

    init {
        open()
    }

    fun open() {
        if (openJob?.isActive == true) return
        _state.update { it.copy(isLoading = true, error = null) }
        openJob = viewModelScope.launch {
            try {
                val initial = progressRepository.resolve(bookId, file, BookFormat.EPUB)
                progressIdentity = initial
                lastQueuedLocator = null
                val settings = settingsStore.epubReaderSettingsFlow.first()
                val session = readerRepository.open(
                    accountKey = initial.accountKey,
                    bookId = bookId,
                    file = file,
                    locatorJson = initial.locatorJson,
                    restorePercentage = if (initial.usePercentage) initial.percentage else null,
                    settings = settings,
                )
                _state.update {
                    it.copy(
                        session = session,
                        settings = settings,
                        isLoading = false,
                        syncStatus = initial.status,
                    )
                }
                observeProgress(initial.accountKey)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update {
                    it.copy(isLoading = false, syncStatus = ReadingSyncStatus.UNAVAILABLE, error = error.toUserMessage())
                }
            }
        }
    }

    private fun observeProgress(accountKey: String) {
        observationJob?.cancel()
        observationJob = viewModelScope.launch {
            progressRepository.observe(accountKey, bookId, BookFormat.EPUB).collect { progress ->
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

    fun onLocatorChanged(locator: Locator) {
        val session = _state.value.session ?: return
        val identity = progressIdentity ?: return
        val locatorJson = locator.toJSON().toString()
        if (locatorJson == lastQueuedLocator) return
        lastQueuedLocator = locatorJson
        session.initialLocator = locator
        val percentage = (locator.locations.totalProgression ?: 0.0).coerceIn(0.0, 1.0)
        _state.update { it.copy(locator = locator) }
        val revision = ++localRevision
        viewModelScope.launch {
            persistMutex.withLock {
                if (revision != localRevision) return@withLock
                try {
                    progressRepository.saveEpubLocal(
                        accountKey = identity.accountKey,
                        bookId = bookId,
                        documentHash = identity.documentHash,
                        locatorJson = locatorJson,
                        percentage = percentage,
                    )
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    _state.update { it.copy(syncStatus = ReadingSyncStatus.UNAVAILABLE) }
                }
            }
        }
    }

    fun updateSettings(settings: EpubReaderSettings) {
        _state.value.session?.let { session ->
            session.preferences = settings.toReadiumPreferences()
            session.font = settings.font
        }
        _state.update { it.copy(settings = settings) }
        viewModelScope.launch {
            settingsStore.saveEpubReaderSettings(settings)
        }
    }

    fun toggleControls() = _state.update { it.copy(controlsVisible = !it.controlsVisible) }

    fun showTableOfContents(show: Boolean) = _state.update { it.copy(showTableOfContents = show) }

    fun showSettings(show: Boolean) = _state.update { it.copy(showSettings = show) }
}

data class EpubReaderUiState(
    val session: EpubReaderSession? = null,
    val locator: Locator? = null,
    val settings: EpubReaderSettings = EpubReaderSettings(),
    val isLoading: Boolean = true,
    val error: UiText? = null,
    val controlsVisible: Boolean = true,
    val showTableOfContents: Boolean = false,
    val showSettings: Boolean = false,
    val syncStatus: ReadingSyncStatus = ReadingSyncStatus.RESOLVING,
)
