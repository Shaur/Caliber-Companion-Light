@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)

package org.home.ccl.feature.reader.epub

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.commitNow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.home.ccl.CclApplication
import org.home.ccl.R
import org.home.ccl.core.UiText
import org.home.ccl.core.asString
import org.home.ccl.data.epub.EpubReaderSession
import org.home.ccl.data.epub.toReadiumPreferences
import org.home.ccl.domain.model.EpubColumnCount
import org.home.ccl.domain.model.EpubColumns
import org.home.ccl.domain.model.EpubFont
import org.home.ccl.domain.model.EpubReaderSettings
import org.home.ccl.domain.model.EpubReaderTheme
import org.home.ccl.domain.model.EpubTypography
import org.home.ccl.feature.reader.common.ReaderBottomBar
import org.home.ccl.feature.reader.common.ReaderTopBar
import org.home.ccl.ui.theme.CclTheme
import org.home.ccl.ui.viewModelFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.util.DirectionalNavigationAdapter
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.toUri
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import org.readium.r2.navigator.epub.css.ColCount as ReadiumColCount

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

    /** Font and columns the current navigator instance was created for; drives recreation. */
    private var navigatorLayout: Pair<EpubFont, ReadiumColCount>? = null

    /** Window container size in pixels, reported by Compose; null until the first composition. */
    private var windowSizePx by mutableStateOf<IntSize?>(null)
    private var windowDensity: Float = 0f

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

    /**
     * A tap in the middle of the page toggles the controls; taps near the
     * left and right edges are left to [DirectionalNavigationAdapter], which
     * turns pages there. The edge size matches the adapter's own rule, so the
     * two never act on the same tap. Toggling on every tap made every second
     * page turn reveal the controls.
     */
    private val tapInputListener = object : InputListener {
        override fun onTap(event: TapEvent): Boolean {
            val navigator = navigator ?: return false
            val view = navigator.publicationView
            val width = view.width.toDouble()
            if (width <= 0.0) return false
            if (navigator.overflow.value.scroll) {
                viewModel.toggleControls()
                return true
            }
            val edgeSize = maxOf(TAP_EDGE_MIN_PX, TAP_EDGE_FRACTION * width)
            val inCenter = event.point.x in edgeSize..(width - edgeSize)
            if (!inCenter) return false
            viewModel.toggleControls()
            return true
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

    /**
     * Whether a navigator instance is already attached or FragmentManager is
     * about to restore one from [savedInstanceState]. Attaching a fresh
     * fragment in that window would replace the restored navigator and leave
     * the reader blank after a rotation, so this must be checked only after
     * [super.onCreate] has restored the fragment state.
     */
    private fun hasNavigatorInstance(): Boolean =
        navigator != null || supportFragmentManager.findFragmentByTag(NAVIGATOR_TAG) != null

    private lateinit var navigatorContainer: FragmentContainerView
    private lateinit var stateOverlay: ComposeView
    private lateinit var topOverlay: ComposeView
    private lateinit var bottomOverlay: ComposeView

    override fun onCreate(savedInstanceState: Bundle?) {
        app = application as CclApplication
        restoredSession = app.container.epubReaderRepository.activeSession?.takeIf { session ->
            session.key.bookId == bookId && session.key.filePath == bookFile.path
        }
        restoredSession?.let { session ->
            navigatorLayout = currentLayoutKey()
            supportFragmentManager.fragmentFactory = session.createFragmentFactory(this, currentColumns())
        }
        supportFragmentManager.registerFragmentLifecycleCallbacks(fragmentCallbacks, false)

        // The navigator container must exist before FragmentManager restores
        // fragments in super.onCreate()/onStart(). Creating it lazily from
        // Compose (after the first frame) left the restored navigator without
        // a view, which showed a blank page after every rotation.
        val root = FrameLayout(this)
        navigatorContainer = FragmentContainerView(this).apply { id = R.id.epub_navigator_container }
        root.addView(navigatorContainer, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        applyNavigatorVerticalMargin()
        applyNavigatorBackground(viewModel.state.value.settings.theme)
        // Compose layers sit above the navigator only while visible, so swipes
        // and edge taps reach the WebView underneath whenever controls are hidden.
        stateOverlay = ComposeView(this)
        root.addView(stateOverlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        topOverlay = ComposeView(this)
        root.addView(
            topOverlay,
            FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP),
        )
        bottomOverlay = ComposeView(this)
        root.addView(
            bottomOverlay,
            FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM),
        )
        setContentView(root)


        super.onCreate(if (restoredSession == null) null else savedInstanceState)
        enableEdgeToEdge()
        hideSystemBars()
        // Reading, not the system timeout, decides when the screen goes off: the display
        // stays on while the book is open and the flag goes away with the activity.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        if (bookId < 0 || bookFile.path.isEmpty() || (!bookFile.isFile && restoredSession == null)) {
            finish()
            return
        }

        renderContent()
    }

    private fun renderContent() {
        // Reader logic that must survive independently of the visible chrome.
        stateOverlay.setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(state.settings.theme) { applyNavigatorBackground(state.settings.theme) }

            LaunchedEffect(state.session) {
                state.session?.let(::attachNavigator)
            }
            LaunchedEffect(navigator, state.session, state.settings) {
                if (state.session != null) {
                    navigator?.submitPreferences(state.settings.toReadiumPreferences())
                }
            }
            // Bionic Reading is applied at the resource level and columns through
            // the navigator configuration, so switching either requires a fresh
            // navigator built from the same session; the current locator is
            // preserved across the swap. The window size is part of the key:
            // the activity is not recreated on rotation or fold, so a change of
            // the effective column count must be applied here as well.
            // The container size comes from the window, not from the Configuration,
            // so it is also right in multi-window and while a fold is in motion.
            val containerSize = LocalWindowInfo.current.containerSize
            val density = LocalDensity.current.density
            LaunchedEffect(
                state.session,
                state.settings.font,
                state.settings.columnCount,
                containerSize,
                density,
            ) {
                windowSizePx = containerSize
                windowDensity = density
                val session = state.session ?: return@LaunchedEffect
                val current = navigator
                val layout = currentLayoutKey()
                if (current != null && navigatorLayout != layout) {
                    session.initialLocator = current.currentLocator.value
                    replaceNavigator(session)
                }
            }
            LaunchedEffect(navigator) {
                navigator?.currentLocator?.collect { locator ->
                    viewModel.onLocatorChanged(locator)
                }
            }

            val error = state.error
            val loading = error == null && (state.isLoading || state.session == null || navigator == null)
            // The full-screen layer would swallow touches meant for the navigator,
            // so it is only visible while it actually shows something.
            ToggleHostVisibility(enabled = error != null || loading)

            CclTheme {
                EpubStateOverlay(
                    error = error,
                    loading = loading,
                    onRetry = viewModel::open,
                    onBack = ::finish,
                )
            }
        }

        topOverlay.setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val visible = state.controlsVisible && state.session != null
            ToggleHostVisibility(enabled = visible)
            CclTheme {
                EpubTopOverlay(
                    visible = visible,
                    title = viewModel.bookTitle,
                    state = state,
                    onBack = ::finish,
                    onShowTableOfContents = { viewModel.showTableOfContents(true) },
                    onShowSettings = { viewModel.showSettings(true) },
                )
            }
        }

        bottomOverlay.setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val visible = state.controlsVisible && state.session != null
            val sheetOpen = state.showSettings || state.showTableOfContents
            ToggleHostVisibility(enabled = visible || sheetOpen)
            CclTheme {
                EpubBottomOverlay(
                    visible = visible,
                    state = state,
                    onTocLink = { link -> navigator?.go(link, true) },
                    onDismissTableOfContents = { viewModel.showTableOfContents(false) },
                    onDismissSettings = { viewModel.showSettings(false) },
                    onSettingsChange = viewModel::updateSettings,
                )
            }
        }
    }

    private fun attachNavigator(session: EpubReaderSession) {
        if (hasNavigatorInstance()) return
        navigatorLayout = currentLayoutKey()
        Log.d(
            "EpubLayout",
            "attach: setting=${viewModel.state.value.settings.columnCount} columns=${currentColumns()} " +
                "window=${windowSizePx?.width ?: 0}x${windowSizePx?.height ?: 0}px",
        )
        supportFragmentManager.fragmentFactory = session.createFragmentFactory(this, currentColumns())
        val fragment = supportFragmentManager.fragmentFactory.instantiate(
            classLoader,
            EpubNavigatorFragment::class.java.name,
        )
        supportFragmentManager.commitNow {
            setReorderingAllowed(true)
            replace(R.id.epub_navigator_container, fragment, NAVIGATOR_TAG)
        }
    }

    /** What the current navigator must be built with: font plus effective columns. */
    private fun currentLayoutKey(): Pair<EpubFont, ReadiumColCount> =
        viewModel.state.value.settings.font to currentColumns()

    /**
     * Resolves the column setting for this window; see [EpubColumns.resolve]. Scrolled mode
     * always reports one column: Readium CSS forces `columns: auto auto` there, so the
     * count must not change the layout key on a fold or rotation, which would rebuild the
     * navigator and lose the exact scroll position.
     */
    private fun currentColumns(): ReadiumColCount {
        if (viewModel.state.value.settings.continuousScroll) return ReadiumColCount.ONE
        val size = windowSizePx
        val density = windowDensity
        val widthDp = if (size != null && density > 0f) (size.width / density).toInt() else resources.configuration.screenWidthDp
        val heightDp = if (size != null && density > 0f) (size.height / density).toInt() else resources.configuration.screenHeightDp
        val count = EpubColumns.resolve(
            setting = viewModel.state.value.settings.columnCount,
            widthDp = widthDp,
            heightDp = heightDp,
        )
        return if (count == 2) ReadiumColCount.TWO else ReadiumColCount.ONE
    }

    /** Swaps the navigator for a new instance of the same session in one transaction. */
    private fun replaceNavigator(session: EpubReaderSession) {
        navigatorLayout = currentLayoutKey()
        supportFragmentManager.fragmentFactory = session.createFragmentFactory(this, currentColumns())
        val fragment = supportFragmentManager.fragmentFactory.instantiate(
            classLoader,
            EpubNavigatorFragment::class.java.name,
        )
        supportFragmentManager.commitNow {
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

    /**
     * Hides the system bars for the reader window. Done here rather than only
     * from Compose because the window changes displays when a Fold is folded:
     * the new display starts with the bars shown, and Samsung cover screens
     * in particular kept the status bar visible until the request was repeated
     * from the focused window.
     */
    private fun hideSystemBars() {
        val window = window ?: return
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        hideSystemBars()
        applyNavigatorVerticalMargin()
    }

    /**
     * Readium's own page padding is zeroed out (see dimens.xml): it applied 40dp only in
     * paginated mode, which left a band of empty space above the text that scrolled mode did
     * not have. One padding on the container keeps both modes identical. It is a resource
     * qualified by screen size (0dp on covers and phones, a small padding on larger screens),
     * so it must be re-read when the window moves between displays — the activity is not
     * recreated on a fold, see configChanges. Padding rather than margins, so the strip is
     * painted by the container in the page colour, see [applyNavigatorBackground].
     */
    private fun applyNavigatorVerticalMargin() {
        val padding = resources.getDimensionPixelSize(R.dimen.epub_navigator_vertical_margin)
        if (navigatorContainer.paddingTop == padding && navigatorContainer.paddingBottom == padding) return
        navigatorContainer.setPadding(0, padding, 0, padding)
    }

    /**
     * The navigator container shows through where Readium does not paint: the vertical
     * padding and the display cutout strip above the page. Painted in the current Readium
     * appearance's background, so the strips blend into the page instead of flashing the
     * window background. The values are Readium CSS's `--RS__backgroundColor` per appearance.
     */
    private fun applyNavigatorBackground(theme: EpubReaderTheme) {
        val color = when (theme) {
            EpubReaderTheme.LIGHT -> Color.WHITE
            EpubReaderTheme.DARK -> Color.BLACK
            EpubReaderTheme.SEPIA -> Color.rgb(0xFA, 0xF4, 0xE8)
        }
        navigatorContainer.setBackgroundColor(color)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        // Prefer the navigator's live locator; the ViewModel's copy is the
        // fallback when the fragment is not attached at this moment.
        val currentLocator = navigator?.currentLocator?.value
            ?: viewModel.state.value.locator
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
        private const val TAP_EDGE_MIN_PX = 80.0
        private const val TAP_EDGE_FRACTION = 0.3
        private const val EXTRA_BOOK_ID = "book_id"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_FILE_PATH = "file_path"
        private const val NAVIGATOR_TAG = "epub_navigator"

        fun intent(context: Context, bookId: Int, title: String, file: File): Intent =
            Intent(context, EpubReaderActivity::class.java)
                .putExtra(EXTRA_BOOK_ID, bookId)
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_FILE_PATH, file.absolutePath)

        fun start(context: Context, bookId: Int, title: String, file: File) {
            context.startActivity(intent(context, bookId, title, file))
        }
    }
}

/**
 * Shows or hides the Android [ComposeView] hosting the current composition.
 * Hidden hosts do not intercept touches, so gestures fall through to the
 * navigator underneath.
 */
@Composable
private fun ToggleHostVisibility(enabled: Boolean) {
    val composeView = LocalView.current.parent as? View
    DisposableEffect(composeView, enabled) {
        composeView?.isVisible = enabled
        onDispose { }
    }
}

/** Full-screen layer: opening indicator or an open error. Empty while reading. */
@Composable
private fun EpubStateOverlay(
    error: UiText?,
    loading: Boolean,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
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
        } else if (loading) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CircularProgressIndicator()
                Text(stringResource(R.string.reader_epub_opening))
            }
        }
    }
}

@Composable
private fun EpubTopOverlay(
    visible: Boolean,
    title: String,
    state: EpubReaderUiState,
    onBack: () -> Unit,
    onShowTableOfContents: () -> Unit,
    onShowSettings: () -> Unit,
) {
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
        ReaderTopBar(
            title = title,
            subtitle = state.locator?.title,
            syncStatus = state.syncStatus,
            tocEnabled = true,
            tocDescriptionRes = R.string.reader_toc,
            settingsDescriptionRes = R.string.reader_epub_settings,
            onBack = onBack,
            onOpenToc = onShowTableOfContents,
            onOpenSettings = onShowSettings,
        )
    }
}

@Composable
private fun EpubBottomOverlay(
    visible: Boolean,
    state: EpubReaderUiState,
    onTocLink: (Link) -> Unit,
    onDismissTableOfContents: () -> Unit,
    onDismissSettings: () -> Unit,
    onSettingsChange: (EpubReaderSettings) -> Unit,
) {
    val progression = (state.locator?.locations?.totalProgression ?: 0.0).coerceIn(0.0, 1.0)
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
        ReaderBottomBar(
            progress = progression.toFloat(),
            label = stringResource(R.string.reader_progress_percent, (progression * 100).roundToInt()),
            syncStatus = state.syncStatus,
        )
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
                .verticalScroll(rememberScrollState())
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
            Text(stringResource(R.string.reader_font), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EpubFont.entries.forEach { font ->
                    FilterChip(
                        selected = settings.font == font,
                        onClick = { onSettingsChange(settings.copy(font = font)) },
                        label = {
                            Text(
                                stringResource(
                                    when (font) {
                                        EpubFont.PUBLISHER -> R.string.reader_font_publisher
                                        EpubFont.BIONIC -> R.string.reader_font_bionic
                                    },
                                ),
                            )
                        },
                    )
                }
            }
            if (settings.font == EpubFont.BIONIC) {
                Text(
                    stringResource(R.string.reader_font_bionic_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            HorizontalDivider()
            TypographySection(
                title = stringResource(R.string.reader_page_margins),
                valueLabel = marginsLabel(settings.pageMargins),
                presets = EpubTypography.PAGE_MARGIN_PRESETS.map { preset ->
                    Preset(
                        label = stringResource(marginsPresetLabel(preset)),
                        selected = settings.pageMargins == preset,
                        onClick = { onSettingsChange(settings.copy(pageMargins = preset)) },
                    )
                },
                onDecrease = {
                    onSettingsChange(
                        settings.copy(
                            pageMargins = (settings.pageMargins - PAGE_MARGINS_STEP)
                                .coerceAtLeast(EpubTypography.PAGE_MARGINS_MIN),
                        ),
                    )
                },
                onIncrease = {
                    onSettingsChange(
                        settings.copy(
                            pageMargins = (settings.pageMargins + PAGE_MARGINS_STEP)
                                .coerceAtMost(EpubTypography.PAGE_MARGINS_MAX),
                        ),
                    )
                },
                decreaseEnabled = settings.pageMargins > EpubTypography.PAGE_MARGINS_MIN,
                increaseEnabled = settings.pageMargins < EpubTypography.PAGE_MARGINS_MAX,
                decreaseDescription = stringResource(R.string.reader_page_margins_decrease),
                increaseDescription = stringResource(R.string.reader_page_margins_increase),
            )

            HorizontalDivider()
            TypographySection(
                title = stringResource(R.string.reader_font_size),
                valueLabel = stringResource(
                    R.string.reader_progress_percent,
                    (settings.fontSize * 100).roundToInt(),
                ),
                presets = EpubTypography.FONT_SIZE_PRESETS.map { preset ->
                    Preset(
                        label = fontSizePresetLabel(preset),
                        selected = settings.fontSize == preset,
                        onClick = { onSettingsChange(settings.copy(fontSize = preset)) },
                    )
                },
                onDecrease = {
                    onSettingsChange(
                        settings.copy(
                            fontSize = (settings.fontSize - EpubTypography.FONT_SIZE_STEP)
                                .coerceAtLeast(EpubTypography.FONT_SIZE_MIN),
                        ),
                    )
                },
                onIncrease = {
                    onSettingsChange(
                        settings.copy(
                            fontSize = (settings.fontSize + EpubTypography.FONT_SIZE_STEP)
                                .coerceAtMost(EpubTypography.FONT_SIZE_MAX),
                        ),
                    )
                },
                decreaseEnabled = settings.fontSize > EpubTypography.FONT_SIZE_MIN,
                increaseEnabled = settings.fontSize < EpubTypography.FONT_SIZE_MAX,
                decreaseDescription = stringResource(R.string.reader_font_size_decrease),
                increaseDescription = stringResource(R.string.reader_font_size_increase),
            )

            HorizontalDivider()
            TypographySection(
                title = stringResource(R.string.reader_line_height),
                valueLabel = settings.lineHeight?.let { String.format(Locale.US, "%.2f", it) }
                    ?: stringResource(R.string.reader_preset_publisher),
                presets = EpubTypography.LINE_HEIGHT_PRESETS.map { preset ->
                    Preset(
                        label = stringResource(lineHeightPresetLabel(preset)),
                        selected = settings.lineHeight == preset,
                        onClick = { onSettingsChange(settings.copy(lineHeight = preset)) },
                    )
                } + Preset(
                    label = stringResource(R.string.reader_preset_publisher),
                    selected = settings.lineHeight == null,
                    onClick = { onSettingsChange(settings.copy(lineHeight = null)) },
                ),
                onDecrease = {
                    val current = settings.lineHeight ?: EpubTypography.LINE_HEIGHT_DEFAULT
                    onSettingsChange(
                        settings.copy(
                            lineHeight = (current - LINE_HEIGHT_STEP)
                                .coerceAtLeast(EpubTypography.LINE_HEIGHT_MIN),
                        ),
                    )
                },
                onIncrease = {
                    val current = settings.lineHeight ?: EpubTypography.LINE_HEIGHT_DEFAULT
                    onSettingsChange(
                        settings.copy(
                            lineHeight = (current + LINE_HEIGHT_STEP)
                                .coerceAtMost(EpubTypography.LINE_HEIGHT_MAX),
                        ),
                    )
                },
                decreaseEnabled = (settings.lineHeight ?: EpubTypography.LINE_HEIGHT_DEFAULT) >
                    EpubTypography.LINE_HEIGHT_MIN,
                increaseEnabled = (settings.lineHeight ?: EpubTypography.LINE_HEIGHT_DEFAULT) <
                    EpubTypography.LINE_HEIGHT_MAX,
                decreaseDescription = stringResource(R.string.reader_line_height_decrease),
                increaseDescription = stringResource(R.string.reader_line_height_increase),
                note = if (settings.lineHeight != null) {
                    stringResource(R.string.reader_line_height_overrides_publisher)
                } else {
                    null
                },
            )

            HorizontalDivider()
            Text(stringResource(R.string.reader_columns), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EpubColumnCount.entries.forEach { columns ->
                    FilterChip(
                        selected = settings.columnCount == columns,
                        onClick = { onSettingsChange(settings.copy(columnCount = columns)) },
                        label = {
                            Text(
                                stringResource(
                                    when (columns) {
                                        EpubColumnCount.AUTO -> R.string.reader_columns_auto
                                        EpubColumnCount.ONE -> R.string.reader_columns_one
                                        EpubColumnCount.TWO -> R.string.reader_columns_two
                                    },
                                ),
                            )
                        },
                    )
                }
            }
            Text(
                stringResource(R.string.reader_columns_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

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

private data class Preset(
    val label: String,
    val selected: Boolean,
    val onClick: () -> Unit,
)

/** A typography setting: presets, a fine-grained stepper, and an optional note. */
@Composable
private fun TypographySection(
    title: String,
    valueLabel: String,
    presets: List<Preset>,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    decreaseEnabled: Boolean,
    increaseEnabled: Boolean,
    decreaseDescription: String,
    increaseDescription: String,
    note: String? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            presets.forEach { preset ->
                FilterChip(
                    selected = preset.selected,
                    onClick = preset.onClick,
                    label = { Text(preset.label) },
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDecrease, enabled = decreaseEnabled) {
                Icon(Icons.Filled.Remove, contentDescription = decreaseDescription)
            }
            Text(
                valueLabel,
                modifier = Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.titleMedium,
            )
            IconButton(onClick = onIncrease, enabled = increaseEnabled) {
                Icon(Icons.Filled.Add, contentDescription = increaseDescription)
            }
        }
        note?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun marginsLabel(value: Double): String = String.format(Locale.US, "%.1f", value)

private fun marginsPresetLabel(preset: Double): Int = when (preset) {
    0.5 -> R.string.reader_preset_narrow
    2.0 -> R.string.reader_preset_wide
    else -> R.string.reader_preset_normal
}

private fun fontSizePresetLabel(preset: Double): String = when (preset) {
    0.85 -> "S"
    1.5 -> "XL"
    1.25 -> "L"
    else -> "M"
}

private fun lineHeightPresetLabel(preset: Double): Int = when (preset) {
    1.1 -> R.string.reader_preset_compact
    1.5 -> R.string.reader_preset_relaxed
    else -> R.string.reader_preset_normal
}

private const val PAGE_MARGINS_STEP = 0.25
private const val LINE_HEIGHT_STEP = 0.05

private data class EpubTocEntry(
    val link: Link,
    val depth: Int,
)

private fun flattenToc(links: List<Link>, depth: Int = 0): List<EpubTocEntry> =
    links.flatMap { link ->
        listOf(EpubTocEntry(link, depth)) + flattenToc(link.children, depth + 1)
    }
