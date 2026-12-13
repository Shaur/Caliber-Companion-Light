package org.home.ccl.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.home.ccl.core.UiText
import org.home.ccl.core.toUserMessage
import org.home.ccl.data.auth.SessionManager
import org.home.ccl.data.local.SettingsStore
import org.home.ccl.domain.model.UserProfile

class AuthViewModel(
    private val sessionManager: SessionManager,
    private val settingsStore: SettingsStore,
) : ViewModel() {
    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    init {
        restoreSession()
    }

    fun updateServerUrl(value: String) = _state.update {
        it.copy(serverUrl = value, error = null)
    }

    fun updateUsername(value: String) = _state.update {
        it.copy(username = value, error = null)
    }

    fun updatePassword(value: String) = _state.update {
        it.copy(password = value, error = null)
    }

    fun login() {
        val current = _state.value
        if (current.isSubmitting) return
        _state.update { it.copy(isSubmitting = true, error = null) }
        viewModelScope.launch {
            try {
                val profile = sessionManager.login(
                    serverUrl = current.serverUrl,
                    username = current.username,
                    password = current.password,
                )
                _state.update {
                    it.copy(
                        status = AuthStatus.AUTHENTICATED,
                        user = profile,
                        password = "",
                        isSubmitting = false,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update {
                    it.copy(isSubmitting = false, error = error.toUserMessage())
                }
            }
        }
    }

    fun logout() {
        if (_state.value.isSubmitting) return
        _state.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            sessionManager.logout()
            _state.value = AuthUiState(status = AuthStatus.LOGGED_OUT)
        }
    }

    private fun restoreSession() {
        viewModelScope.launch {
            val account = settingsStore.account()
            _state.update {
                it.copy(
                    status = AuthStatus.RESTORING,
                    serverUrl = account.serverUrl,
                    username = account.username,
                )
            }
            try {
                val profile = sessionManager.restoreSession()
                _state.update {
                    if (profile == null) {
                        it.copy(status = AuthStatus.LOGGED_OUT)
                    } else {
                        it.copy(
                            status = AuthStatus.AUTHENTICATED,
                            user = profile,
                            password = "",
                        )
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        status = AuthStatus.LOGGED_OUT,
                        error = error.toUserMessage(),
                    )
                }
            }
        }
    }
}

data class AuthUiState(
    val status: AuthStatus = AuthStatus.RESTORING,
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val user: UserProfile? = null,
    val isSubmitting: Boolean = false,
    val error: UiText? = null,
)

enum class AuthStatus {
    RESTORING,
    LOGGED_OUT,
    AUTHENTICATED,
}
