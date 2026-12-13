package org.home.ccl.feature.reader

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.home.ccl.core.pdf.PdfDocumentHandle
import org.home.ccl.core.UiText
import org.home.ccl.core.toUserMessage
import org.home.ccl.R
import kotlin.math.abs

@Composable
fun PdfPageViewer(
    file: File,
    currentPage: Int,
    autoCrop: Boolean,
    continuous: Boolean,
    rightToLeft: Boolean,
    onTap: () -> Unit,
    onRequestPage: (Int) -> Unit,
    onPageChanged: (Int, Int) -> Unit,
    onDocumentOpened: (Int) -> Unit,
    onError: (UiText) -> Unit,
) {
    val document = rememberPdfDocument(file, onDocumentOpened, onError)
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val targetWidthPx = remember(configuration.screenWidthDp, density) {
        with(density) { configuration.screenWidthDp.dp.roundToPx() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("pdfViewer"),
        contentAlignment = Alignment.Center,
    ) {
        when {
            document == null -> CircularProgressIndicator()
            continuous -> PdfContinuousViewer(
                document = document,
                currentPage = currentPage,
                targetWidthPx = targetWidthPx,
                autoCrop = autoCrop,
                onTap = onTap,
                onPageChanged = onPageChanged,
                onError = onError,
            )
            else -> PdfPagedViewer(
                document = document,
                currentPage = currentPage,
                targetWidthPx = targetWidthPx,
                autoCrop = autoCrop,
                rightToLeft = rightToLeft,
                onTap = onTap,
                onRequestPage = onRequestPage,
                onPageChanged = onPageChanged,
                onError = onError,
            )
        }
    }
}

@Composable
private fun rememberPdfDocument(
    file: File,
    onDocumentOpened: (Int) -> Unit,
    onError: (UiText) -> Unit,
): PdfDocumentHandle? {
    var document by remember(file) { mutableStateOf<PdfDocumentHandle?>(null) }
    val onOpenedLatest by rememberUpdatedState(onDocumentOpened)
    val onErrorLatest by rememberUpdatedState(onError)

    LaunchedEffect(file) {
        try {
            val opened = withContext(Dispatchers.IO) { PdfDocumentHandle.open(file) }
            document = opened
            onOpenedLatest(opened.pageCount)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            onErrorLatest(error.toUserMessage())
        }
    }

    DisposableEffect(document) {
        val ownedDocument = document
        onDispose { ownedDocument?.close() }
    }
    return document
}

@Composable
private fun PdfPagedViewer(
    document: PdfDocumentHandle,
    currentPage: Int,
    targetWidthPx: Int,
    autoCrop: Boolean,
    rightToLeft: Boolean,
    onTap: () -> Unit,
    onRequestPage: (Int) -> Unit,
    onPageChanged: (Int, Int) -> Unit,
    onError: (UiText) -> Unit,
) {
    val pageIndex = currentPage.coerceIn(0, document.pageCount - 1)
    var rendered by remember(document) { mutableStateOf<RenderedPdfPage?>(null) }
    val onTapLatest by rememberUpdatedState(onTap)
    val onRequestLatest by rememberUpdatedState(onRequestPage)
    val onChangedLatest by rememberUpdatedState(onPageChanged)
    val onErrorLatest by rememberUpdatedState(onError)
    val currentPageLatest by rememberUpdatedState(pageIndex)
    val swipeThresholdPx = with(LocalDensity.current) { 64.dp.toPx() }

    LaunchedEffect(document, pageIndex, targetWidthPx, autoCrop) {
        try {
            val bitmap = withContext(Dispatchers.IO) {
                document.renderPage(pageIndex, targetWidthPx, autoCrop)
            }
            rendered = RenderedPdfPage(pageIndex, bitmap.asImageBitmap())
            onChangedLatest(pageIndex, document.pageCount)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            onErrorLatest(error.toUserMessage())
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(document) { detectTapGestures(onTap = { onTapLatest() }) }
            .pointerInput(document, rightToLeft, swipeThresholdPx) {
                var totalDrag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { totalDrag = 0f },
                    onHorizontalDrag = { _, amount -> totalDrag += amount },
                    onDragEnd = {
                        if (abs(totalDrag) > swipeThresholdPx) {
                            val forward = (totalDrag > 0) == rightToLeft
                            val offset = if (forward) 1 else -1
                            onRequestLatest(
                                (currentPageLatest + offset).coerceIn(0, document.pageCount - 1),
                            )
                        }
                        totalDrag = 0f
                    },
                    onDragCancel = { totalDrag = 0f },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val page = rendered?.takeIf { it.index == pageIndex }
        if (page == null) {
            CircularProgressIndicator()
        } else {
            Image(
                bitmap = page.bitmap,
                contentDescription = stringResource(R.string.reader_page_description, pageIndex + 1),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        }
    }
}

@OptIn(FlowPreview::class)
@Composable
private fun PdfContinuousViewer(
    document: PdfDocumentHandle,
    currentPage: Int,
    targetWidthPx: Int,
    autoCrop: Boolean,
    onTap: () -> Unit,
    onPageChanged: (Int, Int) -> Unit,
    onError: (UiText) -> Unit,
) {
    val listState = rememberLazyListState()
    var initialScrollDone by remember(document) { mutableStateOf(false) }
    var lastReportedPage by remember(document) { mutableStateOf(currentPage.coerceIn(0, document.pageCount - 1)) }
    val onChangedLatest by rememberUpdatedState(onPageChanged)
    val currentPageLatest by rememberUpdatedState(currentPage)

    LaunchedEffect(document) {
        val target = currentPageLatest.coerceIn(0, document.pageCount - 1)
        lastReportedPage = target
        snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it > 0 }
        listState.scrollToItem(target)
        initialScrollDone = true
    }

    LaunchedEffect(currentPage, initialScrollDone) {
        val target = currentPage.coerceIn(0, document.pageCount - 1)
        if (initialScrollDone && target != lastReportedPage) {
            lastReportedPage = target
            listState.scrollToItem(target)
        }
    }

    // Enable reporting only after initial positioning; skip its first echo as well.
    LaunchedEffect(listState, initialScrollDone) {
        if (!initialScrollDone) return@LaunchedEffect
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .debounce(PAGE_REPORT_DEBOUNCE_MS)
            .collect { index ->
                if (index != lastReportedPage) {
                    lastReportedPage = index
                    onChangedLatest(index, document.pageCount)
                }
            }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
    ) {
        items(count = document.pageCount, key = { it }) { index ->
            PdfContinuousPage(
                document = document,
                index = index,
                targetWidthPx = targetWidthPx,
                autoCrop = autoCrop,
                onTap = onTap,
                onError = onError,
            )
        }
    }
}

@Composable
private fun PdfContinuousPage(
    document: PdfDocumentHandle,
    index: Int,
    targetWidthPx: Int,
    autoCrop: Boolean,
    onTap: () -> Unit,
    onError: (UiText) -> Unit,
) {
    var rendered by remember(document, index, targetWidthPx, autoCrop) {
        mutableStateOf<ImageBitmap?>(null)
    }
    val onErrorLatest by rememberUpdatedState(onError)
    val onTapLatest by rememberUpdatedState(onTap)

    LaunchedEffect(document, index, targetWidthPx, autoCrop) {
        try {
            val bitmap = withContext(Dispatchers.IO) {
                document.renderPage(index, targetWidthPx, autoCrop)
            }
            rendered = bitmap.asImageBitmap()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            onErrorLatest(error.toUserMessage())
        }
    }

    val bitmap = rendered
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (bitmap == null) Modifier.aspectRatio(PDF_PLACEHOLDER_PAGE_RATIO) else Modifier)
            .pointerInput(document, index) { detectTapGestures(onTap = { onTapLatest() }) },
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap == null) {
            CircularProgressIndicator()
        } else {
            Image(
                bitmap = bitmap,
                contentDescription = stringResource(R.string.reader_page_description, index + 1),
                modifier = Modifier.fillMaxWidth().background(Color.White),
                contentScale = ContentScale.FillWidth,
            )
        }
    }
}

private data class RenderedPdfPage(
    val index: Int,
    val bitmap: ImageBitmap,
)

private const val PDF_PLACEHOLDER_PAGE_RATIO = 0.707f
private const val PAGE_REPORT_DEBOUNCE_MS = 600L
