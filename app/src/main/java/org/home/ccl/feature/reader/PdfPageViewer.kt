package org.home.ccl.feature.reader

import android.graphics.Bitmap
import androidx.collection.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.home.ccl.core.pdf.PdfDocumentHandle
import org.home.ccl.core.UiText
import org.home.ccl.core.toUserMessage
import org.home.ccl.R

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

/**
 * LRU cache of rendered page bitmaps shared by paged and continuous viewers.
 * Neighbor pages are rendered ahead of time so swiping shows the next page
 * immediately, like a comic/gallery reader. Sized by bitmap bytes; evicted
 * entries are dropped by reference (never recycled while composables hold them).
 */
internal class PdfPageBitmapCache private constructor(maxBytes: Long) {
    private val lru = object : LruCache<Int, Bitmap>((maxBytes / 1024).toInt()) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount / 1024
    }

    fun get(pageIndex: Int): Bitmap? = lru.get(pageIndex)

    fun put(pageIndex: Int, bitmap: Bitmap) {
        lru.put(pageIndex, bitmap)
    }

    companion object {
        private const val MIN_BUDGET_BYTES = 24L * 1024 * 1024
        private const val MAX_BUDGET_BYTES = 96L * 1024 * 1024

        fun create(): PdfPageBitmapCache {
            val budget = (Runtime.getRuntime().maxMemory() / 5)
                .coerceIn(MIN_BUDGET_BYTES, MAX_BUDGET_BYTES)
            return PdfPageBitmapCache(budget)
        }
    }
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
    val cache = remember(document, autoCrop, targetWidthPx) { PdfPageBitmapCache.create() }
    val pagerState = rememberPagerState(
        initialPage = currentPage.coerceIn(0, document.pageCount - 1),
        pageCount = { document.pageCount },
    )
    val onTapLatest by rememberUpdatedState(onTap)
    val onRequestLatest by rememberUpdatedState(onRequestPage)
    val onChangedLatest by rememberUpdatedState(onPageChanged)
    val onErrorLatest by rememberUpdatedState(onError)

    // Report the settled page so the VM can persist and sync progress.
    LaunchedEffect(pagerState, document) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { index -> onChangedLatest(index, document.pageCount) }
    }

    // Follow external navigation (table of contents, remote position restore).
    LaunchedEffect(document, currentPage) {
        val target = currentPage.coerceIn(0, document.pageCount - 1)
        if (pagerState.targetPage != target) {
            pagerState.animateScrollToPage(target)
        }
    }

    // Render the visible page first, then prefetch its neighbors so the next
    // spread is already on screen before the swipe finishes.
    LaunchedEffect(pagerState, document, targetWidthPx, autoCrop) {
        snapshotFlow { pagerState.currentPage }.collectLatest { page ->
            listOf(page, page + 1, page - 1).forEach { index ->
                if (index < 0 || index >= document.pageCount) return@forEach
                if (cache.get(index) != null) return@forEach
                try {
                    val bitmap = withContext(Dispatchers.IO) {
                        document.renderPage(index, targetWidthPx, autoCrop)
                    }
                    cache.put(index, bitmap)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    onErrorLatest(error.toUserMessage())
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // Tap zones: edges turn pages (flipped for right-to-left books),
            // the center toggles the controls.
            .pointerInput(document, rightToLeft) {
                detectTapGestures { offset ->
                    val width = size.width.toFloat()
                    val isForwardZone = if (rightToLeft) {
                        offset.x < width / 3f
                    } else {
                        offset.x > width * 2f / 3f
                    }
                    val isBackwardZone = if (rightToLeft) {
                        offset.x > width * 2f / 3f
                    } else {
                        offset.x < width / 3f
                    }
                    val anchor = pagerState.currentPage
                    when {
                        isForwardZone && anchor < document.pageCount - 1 ->
                            onRequestLatest(anchor + 1)
                        isBackwardZone && anchor > 0 ->
                            onRequestLatest(anchor - 1)
                        else -> onTapLatest()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val layoutDirection = if (rightToLeft) LayoutDirection.Rtl else LayoutDirection.Ltr
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxSize().testTag("pdfPager"),
            ) { index ->
                PdfPagerPage(
                    document = document,
                    index = index,
                    cache = cache,
                    targetWidthPx = targetWidthPx,
                    autoCrop = autoCrop,
                    onError = onError,
                )
            }
        }
    }
}

@Composable
private fun PdfPagerPage(
    document: PdfDocumentHandle,
    index: Int,
    cache: PdfPageBitmapCache,
    targetWidthPx: Int,
    autoCrop: Boolean,
    onError: (UiText) -> Unit,
) {
    var bitmap by remember { mutableStateOf(cache.get(index)) }
    val onErrorLatest by rememberUpdatedState(onError)

    LaunchedEffect(document, index, targetWidthPx, autoCrop) {
        if (bitmap == null) {
            try {
                val rendered = withContext(Dispatchers.IO) {
                    document.renderPage(index, targetWidthPx, autoCrop)
                }
                cache.put(index, rendered)
                bitmap = rendered
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                onErrorLatest(error.toUserMessage())
            }
        }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val image = bitmap
        if (image == null) {
            CircularProgressIndicator()
        } else {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = stringResource(R.string.reader_page_description, index + 1),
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
    val cache = remember(document, autoCrop, targetWidthPx) { PdfPageBitmapCache.create() }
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

    // Prefetch the page below the visible one so smooth scrolling does not
    // stall on rendering.
    LaunchedEffect(listState, document, targetWidthPx, autoCrop) {
        snapshotFlow { listState.firstVisibleItemIndex }.collectLatest { index ->
            val next = index + 1
            if (next < document.pageCount && cache.get(next) == null) {
                try {
                    val bitmap = withContext(Dispatchers.IO) {
                        document.renderPage(next, targetWidthPx, autoCrop)
                    }
                    cache.put(next, bitmap)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    // The visible page still renders on its own; prefetch is best-effort.
                }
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
                cache = cache,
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
    cache: PdfPageBitmapCache,
    targetWidthPx: Int,
    autoCrop: Boolean,
    onTap: () -> Unit,
    onError: (UiText) -> Unit,
) {
    var bitmap by remember { mutableStateOf(cache.get(index)?.asImageBitmap()) }
    val onErrorLatest by rememberUpdatedState(onError)
    val onTapLatest by rememberUpdatedState(onTap)

    LaunchedEffect(document, index, targetWidthPx, autoCrop) {
        if (bitmap == null) {
            try {
                val rendered = withContext(Dispatchers.IO) {
                    document.renderPage(index, targetWidthPx, autoCrop)
                }
                cache.put(index, rendered)
                bitmap = rendered.asImageBitmap()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                onErrorLatest(error.toUserMessage())
            }
        }
    }

    val image = bitmap
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (image == null) Modifier.aspectRatio(PDF_PLACEHOLDER_PAGE_RATIO) else Modifier)
            .pointerInput(document, index) { detectTapGestures(onTap = { onTapLatest() }) },
        contentAlignment = Alignment.Center,
    ) {
        if (image == null) {
            CircularProgressIndicator()
        } else {
            Image(
                bitmap = image,
                contentDescription = stringResource(R.string.reader_page_description, index + 1),
                modifier = Modifier.fillMaxWidth().background(Color.White),
                contentScale = ContentScale.FillWidth,
            )
        }
    }
}

private const val PDF_PLACEHOLDER_PAGE_RATIO = 0.707f
private const val PAGE_REPORT_DEBOUNCE_MS = 600L
