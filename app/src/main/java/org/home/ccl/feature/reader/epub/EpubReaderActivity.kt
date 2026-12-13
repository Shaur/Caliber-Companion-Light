@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)

package org.home.ccl.feature.reader.epub

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.commit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File
import kotlin.math.roundToInt
import org.home.ccl.CclApplication
import org.home.ccl.R
import org.home.ccl.core.asString
import org.home.ccl.data.epub.EpubReaderSession
import org.home.ccl.data.epub.toReadiumPreferences
import org.home.ccl.domain.model.EpubReaderSettings
import org.home.ccl.domain.model.EpubReaderTheme
import org.home.ccl.ui.theme.CclTheme
import org.home.ccl.ui.KoSyncStatusIcon
import org.home.ccl.ui.viewModelFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.util.DirectionalNavigationAdapter
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.toUri

@OptIn(ExperimentalMaterial3Api::class)
class EpubReaderActivity : FragmentActivity(), EpubNavigatorFragment.Listener {
    private val bookId: Int
        get() = intent.getIntExtra(EXTRA_BOOK_ID, -1)
    private val bookTitle: String
        get() = intent.getStringExtra(EXTRA_TITLE).orEmpty()
    private val bookFile: File
        get() = File(intent.getStringExtra(EXTRA_FILE_PATH).orEmpty())

    private lateinit var app: CclApplication
    private var restoredSession: EpubReaderSession? = null
    private var navigator by mutableStateOf<EpubNavigatorFragment?>(null)

    private val viewModel: EpubReaderViewModel by viewModels {
        viewModelFactory {
            EpubReaderViewModel(
                bookId = bookId,
                file = bookFile,
                bookTitle = bookTitle,
                sessionManager = app.container.sessionManager,
                readerRepository = app.container.epubReaderRepository,
                progressRepository = app.container.readingProgressRepository,
                settingsStore = app.container.settingsStore,
            )
        }
    }

    private val tapInputListener = object : InputListener {
        override fun onTap(event: TapEvent): Boolean {
            viewModel.toggleControls()
            return false
        }
    }

    private val fragmentCallbacks = object : FragmentManager.FragmentLifecycleCallbacks() {
        override fun onFragmentAttached(
            fragmentManager: FragmentManager,
            fragment: Fragment,
            context: Context,
        ) {
            if (fragment is EpubNavigatorFragment) {
                navigator = fragment
                fragment.addInputListener(tapInputListener)
                fragment.addInputListener(
                    DirectionalNavigationAdapter(fragment, animatedTransition = true),
                )
            }
        }

        override fun onFragmentDetached(fragmentManager: FragmentManager, fragment: Fragment) {
            if (fragment === navigator) {
                fragment.removeInputListener(tapInputListener)
                navigator = null
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        app = application as CclApplication
        restoredSession = app.container.epubReaderRepository.activeSession?.takeIf { session ->
            session.key.bookId == bookId && session.key.filePath == bookFile.path
        }
        restoredSession?.let { session ->
            supportFragmentManager.fragmentFactory = session.createFragmentFactory(this)
        }
        supportFragmentManager.registerFragmentLifecycleCallbacks(fragmentCallbacks, false)
        super.onCreate(if (restoredSession == null) null else savedInstanceState)
        enableEdgeToEdge()

        if (bookId < 0 || bookFile.path.isEmpty() || (!bookFile.isFile && restoredSession == null)) {
            finish()
            return
        }

        renderContent()
    }

    private fun renderContent() {
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()

            LaunchedEffect(state.session) {
                state.session?.let(::attachNavigator)
            }
            LaunchedEffect(navigator, state.session, state.settings) {
                if (state.session != null) {
                    navigator?.submitPreferences(state.settings.toReadiumPreferences())
                }
            }
            LaunchedEffect(navigator) {
                navigator?.currentLocator?.collect { locator ->
                    viewModel.onLocatorChanged(locator)
                }
            }

            CclTheme {
                EpubReaderScreen(
                    title = viewModel.bookTitle,
                    state = state,
                    navigator = navigator,
                    onBack = ::finish,
                    onRetry = viewModel::open,
                    onToggleControls = viewModel::toggleControls,
                    onShowTableOfContents = { viewModel.showTableOfContents(true) },
                    onDismissTableOfContents = { viewModel.showTableOfContents(false) },
                    onShowSettings = { viewModel.showSettings(true) },
                    onDismissSettings = { viewModel.showSettings(false) },
                    onTocLink = { link -> navigator?.go(link, true) },
                    onSettingsChange = viewModel::updateSettings,
                )
            }
        }
    }

    private fun attachNavigator(session: EpubReaderSession) {
        if (supportFragmentManager.findFragmentByTag(NAVIGATOR_TAG) != null) return
        supportFragmentManager.fragmentFactory = session.createFragmentFactory(this)
        val fragment = supportFragmentManager.fragmentFactory.instantiate(
            classLoader,
            EpubNavigatorFragment::class.java.name,
        )
        supportFragmentManager.commit {
            setReorderingAllowed(true)
            replace(R.id.epub_navigator_container, fragment, NAVIGATOR_TAG)
        }
    }

    override fun onExternalLinkActivated(url: AbsoluteUrl) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (_: ActivityNotFoundException) {
            // Keep reading when no external application can handle the link.
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        val currentLocator = navigator?.currentLocator?.value
        if (currentLocator != null && ::app.isInitialized) {
            app.container.epubReaderRepository.activeSession?.initialLocator = currentLocator
        }
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        supportFragmentManager.unregisterFragmentLifecycleCallbacks(fragmentCallbacks)
        navigator = null
        if (isFinishing && ::app.isInitialized) {
            app.container.epubReaderRepository.activeSession?.takeIf { session ->
                session.key.bookId == bookId && session.key.filePath == bookFile.path
            }?.let(app.container.epubReaderRepository::close)
        }
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_BOOK_ID = "book_id"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_FILE_PATH = "file_path"
        private const val NAVIGATOR_TAG = "epub_navigator"

        fun start(context: Context, bookId: Int, title: String, file: File) {
            context.startActivity(
                Intent(context, EpubReaderActivity::class.java)
                    .putExtra(EXTRA_BOOK_ID, bookId)
                    .putExtra(EXTRA_TITLE, title)
                    .putExtra(EXTRA_FILE_PATH, file.absolutePath),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EpubReaderScreen(
    title: String,
    state: EpubReaderUiState,
    navigator: EpubNavigatorFragment?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onToggleControls: () -> Unit,
    onShowTableOfContents: () -> Unit,
    onDismissTableOfContents: () -> Unit,
    onShowSettings: () -> Unit,
    onDismissSettings: () -> Unit,
    onTocLink: (Link) -> Unit,
    onSettingsChange: (EpubReaderSettings) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("epubReader"),
    ) {
        if (state.session != null) {
            AndroidView(
                factory = { context ->
                    FragmentContainerView(context).apply {
                        id = R.id.epub_navigator_container
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("epubNavigator"),
            )
        }

        val error = state.error
        if (error != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(error.asString(), style = MaterialTheme.typography.bodyLarge)
                Button(onClick = onRetry) {
                    Text(stringResource(R.string.common_retry))
                }
                TextButton(onClick = onBack) {
                    Text(stringResource(R.string.common_back))
                }
            }
        } else if (state.isLoading || state.session == null || navigator == null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CircularProgressIndicator()
                Text(stringResource(R.string.reader_epub_opening))
            }
        }

        AnimatedVisibility(
            visible = state.controlsVisible && state.session != null,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            TopAppBar(
                title = {
                    Column {
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        state.locator?.title?.takeIf { it.isNotBlank() && it != title }?.let { chapter ->
                            Text(
                                chapter,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onShowTableOfContents,
                        modifier = Modifier.testTag("epubTocButton"),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.List,
                            contentDescription = stringResource(R.string.reader_toc),
                        )
                    }
                    IconButton(
                        onClick = onShowSettings,
                        modifier = Modifier.testTag("epubSettingsButton"),
                    ) {
                        Icon(
                            Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.reader_epub_settings),
                        )
                    }
                },
            )
        }

        AnimatedVisibility(
            visible = state.controlsVisible && state.session != null,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            EpubProgressBar(state = state, onToggleControls = onToggleControls)
        }
    }

    if (state.showTableOfContents && state.session != null) {
        EpubTableOfContentsSheet(
            session = state.session,
            onDismiss = onDismissTableOfContents,
            onLink = {
                onTocLink(it)
                onDismissTableOfContents()
            },
        )
    }
    if (state.showSettings && state.session != null) {
        EpubSettingsSheet(
            settings = state.settings,
            onDismiss = onDismissSettings,
            onSettingsChange = onSettingsChange,
        )
    }
}

@Composable
private fun EpubProgressBar(
    state: EpubReaderUiState,
    onToggleControls: () -> Unit,
) {
    val progression = (state.locator?.locations?.totalProgression ?: 0.0)
        .coerceIn(0.0, 1.0)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        onClick = onToggleControls,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LinearProgressIndicator(
                progress = { progression.toFloat() },
                modifier = Modifier.weight(1f),
            )
            if (state.session != null) {
                KoSyncStatusIcon(state.syncStatus)
            }
            Text(
                stringResource(R.string.reader_progress_percent, (progression * 100).roundToInt()),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EpubTableOfContentsSheet(
    session: EpubReaderSession,
    onDismiss: () -> Unit,
    onLink: (Link) -> Unit,
) {
    val entries = remember(session) { flattenToc(session.publication.tableOfContents) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            stringResource(R.string.reader_toc),
            modifier = Modifier.padding(horizontal = 24.dp),
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.height(12.dp))
        if (entries.isEmpty()) {
            Text(
                stringResource(R.string.reader_toc_empty),
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .testTag("epubTableOfContents"),
            ) {
                items(entries) { entry ->
                    TextButton(
                        onClick = { onLink(entry.link) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            entry.link.title?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.reader_untitled_chapter),
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = (entry.depth * 20).dp),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EpubSettingsSheet(
    settings: EpubReaderSettings,
    onDismiss: () -> Unit,
    onSettingsChange: (EpubReaderSettings) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
                .testTag("epubSettings"),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(R.string.reader_epub_settings),
                style = MaterialTheme.typography.titleLarge,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.reader_mode_continuous),
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = settings.continuousScroll,
                    onCheckedChange = { enabled ->
                        onSettingsChange(settings.copy(continuousScroll = enabled))
                    },
                )
            }
            HorizontalDivider()
            Text(stringResource(R.string.reader_font_size), style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        onSettingsChange(settings.copy(fontSize = (settings.fontSize - 0.1).coerceAtLeast(0.8)))
                    },
                    enabled = settings.fontSize > 0.8,
                ) {
                    Icon(
                        Icons.Filled.Remove,
                        contentDescription = stringResource(R.string.reader_font_size_decrease),
                    )
                }
                Text(
                    stringResource(R.string.reader_progress_percent, (settings.fontSize * 100).roundToInt()),
                    style = MaterialTheme.typography.titleMedium,
                )
                IconButton(
                    onClick = {
                        onSettingsChange(settings.copy(fontSize = (settings.fontSize + 0.1).coerceAtMost(2.0)))
                    },
                    enabled = settings.fontSize < 2.0,
                ) {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = stringResource(R.string.reader_font_size_increase),
                    )
                }
            }
            HorizontalDivider()
            Text(stringResource(R.string.reader_theme), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EpubReaderTheme.entries.forEach { theme ->
                    FilterChip(
                        selected = settings.theme == theme,
                        onClick = { onSettingsChange(settings.copy(theme = theme)) },
                        label = {
                            Text(
                                stringResource(
                                    when (theme) {
                                        EpubReaderTheme.LIGHT -> R.string.reader_theme_light
                                        EpubReaderTheme.DARK -> R.string.reader_theme_dark
                                        EpubReaderTheme.SEPIA -> R.string.reader_theme_sepia
                                    },
                                ),
                            )
                        },
                    )
                }
            }
            Card {
                Text(
                    stringResource(R.string.reader_epub_sync_note),
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private data class EpubTocEntry(
    val link: Link,
    val depth: Int,
)

private fun flattenToc(links: List<Link>, depth: Int = 0): List<EpubTocEntry> =
    links.flatMap { link ->
        listOf(EpubTocEntry(link, depth)) + flattenToc(link.children, depth + 1)
    }
