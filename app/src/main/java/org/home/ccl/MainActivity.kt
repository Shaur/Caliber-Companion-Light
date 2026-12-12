package org.home.ccl

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.home.ccl.feature.auth.AuthStatus
import org.home.ccl.feature.auth.AuthViewModel
import org.home.ccl.feature.auth.LoginScreen
import org.home.ccl.feature.main.MainScreen
import org.home.ccl.ui.theme.CclTheme
import org.home.ccl.ui.viewModelFactory

class MainActivity : ComponentActivity() {
    private val container by lazy { (application as CclApplication).container }
    private val authViewModel: AuthViewModel by viewModels {
        viewModelFactory {
            AuthViewModel(
                sessionManager = container.sessionManager,
                settingsStore = container.settingsStore,
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CclTheme {
                val state by authViewModel.state.collectAsStateWithLifecycle()
                when (state.status) {
                    AuthStatus.RESTORING -> RestoringScreen()
                    AuthStatus.LOGGED_OUT -> LoginScreen(
                        state = state,
                        onServerUrlChange = authViewModel::updateServerUrl,
                        onUsernameChange = authViewModel::updateUsername,
                        onPasswordChange = authViewModel::updatePassword,
                        onLogin = authViewModel::login,
                    )
                    AuthStatus.AUTHENTICATED -> state.user?.let { user ->
                        MainScreen(
                            user = user,
                            serverUrl = state.serverUrl,
                            isLoggingOut = state.isSubmitting,
                            onLogout = authViewModel::logout,
                        )
                    } ?: RestoringScreen()
                }
            }
        }
    }
}

@Composable
private fun RestoringScreen() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}
