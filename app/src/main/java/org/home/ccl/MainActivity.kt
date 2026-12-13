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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.home.ccl.feature.auth.AuthStatus
import org.home.ccl.feature.auth.AuthViewModel
import org.home.ccl.feature.auth.LoginScreen
import org.home.ccl.feature.main.MainScreen
import org.home.ccl.feature.reader.PdfReaderDestination
import org.home.ccl.feature.reader.PdfReaderScreen
import org.home.ccl.feature.reader.epub.EpubReaderActivity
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
            var readerDestination by rememberSaveable {
                mutableStateOf<PdfReaderDestination?>(null)
            }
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
                    AuthStatus.AUTHENTICATED -> {
                        val reader = readerDestination
                        when {
                            reader != null -> PdfReaderScreen(
                                destination = reader,
                                container = container,
                                onBack = { readerDestination = null },
                            )
                            state.user != null -> MainScreen(
                                user = state.user!!,
                                serverUrl = state.serverUrl,
                                isLoggingOut = state.isSubmitting,
                                onLogout = authViewModel::logout,
                                onOpenPdf = { book, file ->
                                    readerDestination = PdfReaderDestination(book.id, book.title, file)
                                },
                                onOpenEpub = { book, file ->
                                    EpubReaderActivity.start(this, book.id, book.title, file)
                                },
                            )
                            else -> RestoringScreen()
                        }
                    }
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
