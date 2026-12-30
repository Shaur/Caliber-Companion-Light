package org.home.ccl.feature.reader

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.home.ccl.AppContainer
import org.home.ccl.R
import org.home.ccl.core.asString
import org.home.ccl.core.pdf.PdfTableOfContents
import org.home.ccl.domain.model.PdfReaderSettings
import org.home.ccl.feature.reader.common.ReaderBottomBar
import org.home.ccl.feature.reader.common.ReaderImmersiveEffect
import org.home.ccl.feature.reader.common.ReaderKeepScreenOnEffect
import org.home.ccl.feature.reader.common.ReaderTopBar
import org.home.ccl.ui.viewModelFactory
import java.io.File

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

    ReaderImmersiveEffect()
    ReaderKeepScreenOnEffect()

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
            ReaderTopBar(
                title = destination.title,
                subtitle = null,
                syncStatus = state.syncStatus,
                tocEnabled = state.pageCount > 0,
                tocDescriptionRes = R.string.reader_toc,
                settingsDescriptionRes = R.string.reader_pdf_settings,
                onBack = onBack,
                onOpenToc = {
                    showSettings = false
                    showToc = true
                },
                onOpenSettings = {
                    showToc = false
                    showSettings = true
                },
                modifier = Modifier.align(Alignment.TopCenter),
            )

            if (state.error == null && state.isPositionResolved && state.pageCount > 0) {
                ReaderBottomBar(
                    progress = (state.currentPage + 1).toFloat() / state.pageCount,
                    label = "${state.currentPage + 1} / ${state.pageCount}",
                    syncStatus = state.syncStatus,
                    modifier = Modifier.align(Alignment.BottomCenter),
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
                    onDismiss = { showSettings = false },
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfReaderSettingsPanel(
    settings: PdfReaderSettings,
    onSettingsChange: (PdfReaderSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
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
private const val TOC_HEIGHT_FRACTION = 0.75f
