package org.home.ccl

import android.content.Context
import android.content.Intent
import android.os.Bundle
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import org.home.ccl.domain.model.BookFormat
import org.home.ccl.feature.reader.epub.EpubReaderActivity
import org.home.ccl.ui.theme.CclTheme
import org.home.ccl.ui.viewModelFactory

class MainActivity : ComponentActivity() {
    private val container by lazy { (application as CclApplication).container }

    /** A PDF to open once the session is restored; set from the launching intent (widget). */
    private var pendingOpen by mutableStateOf<PdfReaderDestination?>(null)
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
        pendingOpen = intent.pdfDestination()
        setContent {
            var readerDestination by rememberSaveable {
                mutableStateOf(pendingOpen)
            }
            LaunchedEffect(pendingOpen) {
                pendingOpen?.let { readerDestination = it }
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingOpen = intent.pdfDestination()
    }

    /** The PDF the intent asks to open, if its file is still there. */
    private fun Intent.pdfDestination(): PdfReaderDestination? {
        if (!getBooleanExtra(EXTRA_OPEN_BOOK, false)) return null
        if (getStringExtra(EXTRA_OPEN_FORMAT) != BookFormat.PDF.name) return null
        val file = File(getStringExtra(EXTRA_OPEN_FILE_PATH).orEmpty())
        if (!file.isFile || file.length() == 0L) return null
        return PdfReaderDestination(
            bookId = getIntExtra(EXTRA_OPEN_BOOK_ID, -1),
            title = getStringExtra(EXTRA_OPEN_TITLE).orEmpty(),
            file = file,
        )
    }

    companion object {
        private const val EXTRA_OPEN_BOOK = "org.home.ccl.extra.OPEN_BOOK"
        private const val EXTRA_OPEN_BOOK_ID = "org.home.ccl.extra.OPEN_BOOK_ID"
        private const val EXTRA_OPEN_TITLE = "org.home.ccl.extra.OPEN_TITLE"
        private const val EXTRA_OPEN_FILE_PATH = "org.home.ccl.extra.OPEN_FILE_PATH"
        private const val EXTRA_OPEN_FORMAT = "org.home.ccl.extra.OPEN_FORMAT"

        /** Opens the app, and the given PDF with it when the file exists (used by the book widget). */
        fun openBookIntent(context: Context, bookId: Int, title: String, filePath: String, format: BookFormat): Intent =
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_OPEN_BOOK, true)
                .putExtra(EXTRA_OPEN_BOOK_ID, bookId)
                .putExtra(EXTRA_OPEN_TITLE, title)
                .putExtra(EXTRA_OPEN_FILE_PATH, filePath)
                .putExtra(EXTRA_OPEN_FORMAT, format.name)
    }
}

@Composable
private fun RestoringScreen() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}
