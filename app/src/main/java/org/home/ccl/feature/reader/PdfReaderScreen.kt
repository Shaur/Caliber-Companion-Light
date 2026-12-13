package org.home.ccl.feature.reader

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.LastPage
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.home.ccl.AppContainer
import org.home.ccl.R
import org.home.ccl.core.asString
import org.home.ccl.core.pdf.PdfTableOfContents
import org.home.ccl.data.sync.ReadingSyncStatus
import org.home.ccl.domain.model.PdfReaderSettings
import org.home.ccl.ui.viewModelFactory

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfReaderScreen(
    destination: PdfReaderDestination,
    container: AppContainer,
    onBack: () -> Unit,
) {
    val readerStore = remember(destination.file) { ViewModelStore() }
    val readerStoreOwner = remember(readerStore) {
        object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = readerStore
        }
    }
    DisposableEffect(readerStore) {
        onDispose { readerStore.clear() }
    }

    val readerViewModel: PdfReaderViewModel = viewModel(
        viewModelStoreOwner = readerStoreOwner,
        key = "pdf-reader-${destination.file.absolutePath}",
        factory = viewModelFactory {
            PdfReaderViewModel(
                settingsStore = container.settingsStore,
                progressRepository = container.readingProgressRepository,
                bookId = destination.bookId,
                file = destination.file,
            )
        },
    )
    val state by readerViewModel.state.collectAsStateWithLifecycle()
    var showOverlay by remember(destination.file) { mutableStateOf(true) }
    var showSettings by remember(destination.file) { mutableStateOf(false) }
    var showToc by remember(destination.file) { mutableStateOf(false) }
    val tocEntries = rememberPdfToc(destination.file, showToc)
    val errorMessage = state.error?.asString()

    ImmersiveReaderEffect()

    fun closePanels() {
        showToc = false
        showSettings = false
        showOverlay = true
    }

    BackHandler {
        when {
            showToc || showSettings -> closePanels()
            else -> onBack()
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (!state.isPositionResolved) {
            ReaderPositionLoading()
        } else if (state.error == null) {
            PdfPageViewer(
                file = destination.file,
                currentPage = state.currentPage,
                autoCrop = state.settings.autoCrop,
                continuous = state.settings.continuousScroll,
                rightToLeft = state.settings.rightToLeft,
                onTap = {
                    when {
                        showToc || showSettings -> closePanels()
                        else -> showOverlay = !showOverlay
                    }
                },
                onRequestPage = readerViewModel::goToPage,
                onPageChanged = readerViewModel::onPageChanged,
                onDocumentOpened = readerViewModel::onDocumentOpened,
                onError = readerViewModel::onError,
            )
        } else {
            ReaderError(
                message = errorMessage ?: stringResource(R.string.common_unknown_error),
                onBack = onBack,
            )
        }

        if (showOverlay) {
            TopAppBar(
                modifier = Modifier.align(Alignment.TopCenter),
                title = {
                    Text(destination.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                    KoSyncStatusIcon(state.syncStatus)
                    if (state.pageCount > 0) {
                        Text(
                            "${state.currentPage + 1} / ${state.pageCount}",
                            modifier = Modifier.padding(end = 16.dp),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )

            if (state.error == null && state.isPositionResolved) {
                PdfReaderBottomBar(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    pageIndex = state.currentPage,
                    pageCount = state.pageCount,
                    onPageSelected = readerViewModel::goToPage,
                    onOpenSettings = {
                        showSettings = !showSettings
                        showOverlay = true
                    },
                    onOpenToc = {
                        showSettings = false
                        showOverlay = false
                        showToc = true
                    },
                )
            }

            if (showSettings) {
                PdfReaderSettingsPanel(
                    settings = state.settings,
                    onSettingsChange = { settings ->
                        if (settings.autoCrop != state.settings.autoCrop) {
                            readerViewModel.setAutoCrop(settings.autoCrop)
                        }
                        if (settings.continuousScroll != state.settings.continuousScroll) {
                            readerViewModel.setContinuousScroll(settings.continuousScroll)
                        }
                        if (settings.rightToLeft != state.settings.rightToLeft) {
                            readerViewModel.setRightToLeft(settings.rightToLeft)
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = READER_BOTTOM_BAR_HEIGHT),
                )
            }
        }

        if (showToc) {
            PdfTocOverlay(
                entries = tocEntries,
                onSelect = { page ->
                    readerViewModel.goToPage(page)
                    closePanels()
                },
                onDismiss = ::closePanels,
            )
        }
    }
}

@Composable
private fun ImmersiveReaderEffect() {
    val activity = LocalView.current.context as? Activity
    DisposableEffect(activity) {
        val window = activity?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, it.decorView) }
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

@Composable
private fun ReaderPositionLoading() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.reader_restore_position),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun KoSyncStatusIcon(status: ReadingSyncStatus) {
    val (icon, descriptionRes) = when (status) {
        ReadingSyncStatus.RESOLVING -> Icons.Filled.Sync to R.string.reader_sync_resolving
        ReadingSyncStatus.SYNCED -> Icons.Filled.CloudDone to R.string.reader_sync_synced
        ReadingSyncStatus.PENDING -> Icons.Filled.CloudUpload to R.string.reader_sync_pending
        ReadingSyncStatus.UNAVAILABLE -> Icons.Filled.CloudOff to R.string.reader_sync_unavailable
    }
    Icon(
        imageVector = icon,
        contentDescription = stringResource(descriptionRes),
        modifier = Modifier.padding(end = 4.dp).size(20.dp),
    )
}

@Composable
private fun ReaderError(message: String, onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(R.string.reader_open_failed), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))
        Button(onClick = onBack) { Text(stringResource(R.string.reader_return_to_book)) }
    }
}

@Composable
private fun PdfReaderBottomBar(
    pageIndex: Int,
    pageCount: Int,
    onPageSelected: (Int) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenToc: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth().height(READER_BOTTOM_BAR_HEIGHT),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { onPageSelected(0) }, enabled = pageIndex > 0) {
                Icon(Icons.Filled.FirstPage, contentDescription = stringResource(R.string.reader_first_page))
            }
            IconButton(onClick = { onPageSelected(pageIndex - 1) }, enabled = pageIndex > 0) {
                Icon(
                    Icons.AutoMirrored.Filled.NavigateBefore,
                    contentDescription = stringResource(R.string.reader_previous_page),
                )
            }
            IconButton(
                onClick = { onPageSelected(pageIndex + 1) },
                enabled = pageCount > 0 && pageIndex < pageCount - 1,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.NavigateNext,
                    contentDescription = stringResource(R.string.reader_next_page),
                )
            }
            IconButton(
                onClick = { onPageSelected(pageCount - 1) },
                enabled = pageCount > 0 && pageIndex < pageCount - 1,
            ) {
                Icon(Icons.AutoMirrored.Filled.LastPage, contentDescription = stringResource(R.string.reader_last_page))
            }
            IconButton(onClick = onOpenToc, enabled = pageCount > 0) {
                Icon(Icons.AutoMirrored.Filled.List, contentDescription = stringResource(R.string.reader_toc))
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.reader_pdf_settings))
            }
        }
    }
}

@Composable
private fun PdfReaderSettingsPanel(
    settings: PdfReaderSettings,
    onSettingsChange: (PdfReaderSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(R.string.reader_reading_mode), style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !settings.continuousScroll,
                    onClick = { onSettingsChange(settings.copy(continuousScroll = false)) },
                    label = { Text(stringResource(R.string.reader_mode_paged)) },
                )
                FilterChip(
                    selected = settings.continuousScroll,
                    onClick = { onSettingsChange(settings.copy(continuousScroll = true)) },
                    label = { Text(stringResource(R.string.reader_mode_continuous)) },
                )
            }
            Text(stringResource(R.string.reader_direction), style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !settings.rightToLeft,
                    onClick = { onSettingsChange(settings.copy(rightToLeft = false)) },
                    label = { Text(stringResource(R.string.reader_direction_ltr)) },
                )
                FilterChip(
                    selected = settings.rightToLeft,
                    onClick = { onSettingsChange(settings.copy(rightToLeft = true)) },
                    label = { Text(stringResource(R.string.reader_direction_rtl)) },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.reader_crop_margins), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(R.string.reader_crop_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(16.dp))
                Switch(
                    checked = settings.autoCrop,
                    onCheckedChange = { onSettingsChange(settings.copy(autoCrop = it)) },
                    modifier = Modifier.testTag("pdfAutoCrop"),
                )
            }
        }
    }
}

@Composable
private fun rememberPdfToc(
    file: File,
    requested: Boolean,
): List<PdfTableOfContents.Entry>? {
    var entries by remember(file) { mutableStateOf<List<PdfTableOfContents.Entry>?>(null) }
    LaunchedEffect(file, requested) {
        if (requested && entries == null) {
            entries = withContext(Dispatchers.IO) { PdfTableOfContents.load(file) }
        }
    }
    return entries
}

@Composable
private fun PdfTocOverlay(
    entries: List<PdfTableOfContents.Entry>?,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.5f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(TOC_HEIGHT_FRACTION)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {},
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        ) {
            Column {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 8.dp, bottom = 4.dp)
                        .size(width = 32.dp, height = 4.dp)
                        .background(
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            RoundedCornerShape(2.dp),
                        ),
                )
                Text(
                    stringResource(R.string.reader_toc),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
                when {
                    entries == null -> Box(
                        Modifier.fillMaxWidth().height(200.dp),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator() }
                    entries.isEmpty() -> Text(
                        stringResource(R.string.reader_toc_empty),
                        modifier = Modifier.padding(24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> LazyColumn {
                        items(entries.size) { index ->
                            val entry = entries[index]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(entry.pageIndex) }
                                    .padding(
                                        start = (20 + entry.level * 16).dp,
                                        end = 20.dp,
                                        top = 12.dp,
                                        bottom = 12.dp,
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    entry.title,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    "${entry.pageIndex + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private val READER_BOTTOM_BAR_HEIGHT = 64.dp
private const val TOC_HEIGHT_FRACTION = 0.75f
