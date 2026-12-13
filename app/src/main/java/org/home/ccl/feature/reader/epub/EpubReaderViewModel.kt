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
import org.home.ccl.core.UiText
import org.home.ccl.core.toUserMessage
import org.home.ccl.data.auth.SessionManager
import org.home.ccl.data.epub.EpubReaderRepository
import org.home.ccl.data.epub.EpubReaderSession
import org.home.ccl.data.epub.toReadiumPreferences
import org.home.ccl.data.local.EpubProgressRepository
import org.home.ccl.data.local.SettingsStore
import org.home.ccl.domain.model.EpubReaderSettings
import org.readium.r2.shared.publication.Locator

class EpubReaderViewModel(
    private val bookId: Int,
    private val file: File,
    val bookTitle: String,
    private val sessionManager: SessionManager,
    private val readerRepository: EpubReaderRepository,
    private val progressRepository: EpubProgressRepository,
    private val settingsStore: SettingsStore,
) : ViewModel() {
    private val _state = MutableStateFlow(EpubReaderUiState())
    val state: StateFlow<EpubReaderUiState> = _state.asStateFlow()
    private var openJob: Job? = null
    private var lastQueuedLocator: String? = null

    init {
        open()
    }

    fun open() {
        if (openJob?.isActive == true) return
        _state.update { it.copy(isLoading = true, error = null) }
        openJob = viewModelScope.launch {
            try {
                val accountKey = sessionManager.accountKey()
                val savedLocator = progressRepository.get(accountKey, bookId)
                val settings = settingsStore.epubReaderSettingsFlow.first()
                val session = readerRepository.open(
                    accountKey = accountKey,
                    bookId = bookId,
                    file = file,
                    locatorJson = savedLocator,
                    settings = settings,
                )
                lastQueuedLocator = null
                _state.update {
                    it.copy(
                        session = session,
                        settings = settings,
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

    fun onLocatorChanged(locator: Locator) {
        _state.update { it.copy(locator = locator) }
        val session = _state.value.session ?: return
        session.initialLocator = locator
        val locatorJson = locator.toJSON().toString()
        if (locatorJson == lastQueuedLocator) return
        lastQueuedLocator = locatorJson
        viewModelScope.launch {
            progressRepository.save(session.key.accountKey, bookId, locatorJson)
        }
    }

    fun updateSettings(settings: EpubReaderSettings) {
        _state.value.session?.preferences = settings.toReadiumPreferences()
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
)
