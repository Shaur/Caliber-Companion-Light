package org.home.ccl.feature.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.io.File
import org.home.ccl.domain.model.BookDetails
import org.home.ccl.R
import org.home.ccl.core.asString
import org.home.ccl.feature.catalog.BookCover

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookDetailsScreen(
    state: BookDetailsUiState,
    bottomContentPadding: Dp = 0.dp,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onDownloadPdf: () -> Unit,
    onDeletePdf: () -> Unit,
    onOpenPdf: (BookDetails, File) -> Unit,
    onClearMessages: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val userMessage = (state.error ?: state.downloadMessage)?.asString()
    LaunchedEffect(state.error, state.downloadMessage) {
        if (userMessage != null) {
            snackbarHostState.showSnackbar(userMessage)
            onClearMessages()
        }
    }
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = bottomContentPadding),
            )
        },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        state.book?.title ?: stringResource(R.string.details_book),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        val book = state.book
        when {
            state.isLoading && book == null -> {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            book == null -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(state.error?.asString() ?: stringResource(R.string.details_load_failed))
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(onClick = onRetry) {
                        Icon(Icons.Filled.Refresh, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.common_retry))
                    }
                }
            }

            else -> {
                BookDetailsContent(
                    book = book,
                    state = state,
                    bottomContentPadding = bottomContentPadding,
                    onDownloadPdf = onDownloadPdf,
                    onDeletePdf = onDeletePdf,
                    onOpenPdf = onOpenPdf,
                    modifier = Modifier.fillMaxSize().padding(padding),
                )
            }
        }
    }
}

@Composable
private fun BookDetailsContent(
    book: BookDetails,
    state: BookDetailsUiState,
    bottomContentPadding: Dp,
    onDownloadPdf: () -> Unit,
    onDeletePdf: () -> Unit,
    onOpenPdf: (BookDetails, File) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val wideHeader = maxWidth >= 640.dp
        val locale = LocalLocale.current.platformLocale
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("bookDetails"),
            contentPadding = PaddingValues(
                start = 20.dp,
                top = 20.dp,
                end = 20.dp,
                bottom = 20.dp + bottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                if (wideHeader) {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        BookCover(
                            coverUrl = book.coverUrl,
                            title = book.title,
                            modifier = Modifier.width(220.dp).aspectRatio(2f / 3f),
                        )
                        BookHeading(book, modifier = Modifier.weight(1f))
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        BookCover(
                            coverUrl = book.coverUrl,
                            title = book.title,
                            modifier = Modifier.width(190.dp).aspectRatio(2f / 3f),
                        )
                        Spacer(Modifier.height(20.dp))
                        BookHeading(book, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            item {
                DownloadSection(
                    book = book,
                    downloadedPdf = state.downloadedPdf,
                    isDownloading = state.isDownloading,
                    isDeleting = state.isDeleting,
                    onDownloadPdf = onDownloadPdf,
                    onDeletePdf = onDeletePdf,
                    onOpenPdf = { file -> onOpenPdf(book, file) },
                )
            }
            if (book.rating != null && book.rating > 0) {
                item {
                    DetailCard(title = stringResource(R.string.details_rating)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            repeat(book.rating / 2) {
                                Icon(
                                    Icons.Filled.Star,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text("%.1f".format(locale, book.rating / 2.0))
                        }
                    }
                }
            }
            if (book.publishers.isNotEmpty() || book.languages.isNotEmpty() || book.publicationDate != null) {
                item {
                    DetailCard(title = stringResource(R.string.details_publication)) {
                        book.publicationDate?.take(10)?.let { InfoRow(stringResource(R.string.details_date), it) }
                        if (book.publishers.isNotEmpty()) {
                            InfoRow(stringResource(R.string.details_publisher), book.publishers.joinToString(", ") { it.name })
                        }
                        if (book.languages.isNotEmpty()) {
                            InfoRow(stringResource(R.string.details_language), book.languages.joinToString(", ") { it.name })
                        }
                    }
                }
            }
            if (book.tags.isNotEmpty()) {
                item {
                    DetailCard(title = stringResource(R.string.details_tags)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(book.tags, key = { it.id }) { tag ->
                                AssistChip(onClick = {}, enabled = false, label = { Text(tag.name) })
                            }
                        }
                    }
                }
            }
            book.description?.let { description ->
                item {
                    DetailCard(title = stringResource(R.string.details_description)) {
                        Text(description, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            item {
                DetailCard(title = stringResource(R.string.details_files)) {
                    book.formats.forEach { format ->
                        InfoRow(
                            label = format.format,
                            value = format.sizeBytes?.let { formatFileSize(it) }
                                ?: stringResource(R.string.details_size_unknown),
                        )
                    }
                    book.uuid?.let { InfoRow("UUID", it) }
                }
            }
        }
    }
}

@Composable
private fun BookHeading(book: BookDetails, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            text = book.title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("detailsTitle"),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = book.authors.joinToString(", ") { it.name },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        book.series?.let { series ->
            Spacer(Modifier.height(10.dp))
            val seriesIndexLabel = book.seriesIndex?.let {
                stringResource(R.string.details_series_book, formatIndex(it))
            }
            Text(
                text = buildString {
                    append(series.name)
                    seriesIndexLabel?.let { append(" · $it") }
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (book.inProgress || book.readStatus == "finished") {
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(if (book.inProgress) R.string.reading_now else R.string.reading_finished),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun DownloadSection(
    book: BookDetails,
    downloadedPdf: File?,
    isDownloading: Boolean,
    isDeleting: Boolean,
    onDownloadPdf: () -> Unit,
    onDeletePdf: () -> Unit,
    onOpenPdf: (File) -> Unit,
) {
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(stringResource(R.string.details_reading), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            val pdf = book.pdfFormat
            when {
                pdf != null -> {
                    downloadedPdf?.let { file ->
                        Button(
                            onClick = { onOpenPdf(file) },
                            modifier = Modifier.fillMaxWidth().testTag("readPdfButton"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.details_read_pdf))
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    if (downloadedPdf == null) {
                        FilledTonalButton(
                            onClick = onDownloadPdf,
                            enabled = !isDownloading && !isDeleting,
                            modifier = Modifier.fillMaxWidth().testTag("downloadPdfButton"),
                        ) {
                            if (isDownloading) {
                                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.Download, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.details_download_pdf))
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = onDeletePdf,
                            enabled = !isDownloading && !isDeleting,
                            modifier = Modifier.fillMaxWidth().testTag("deletePdfButton"),
                        ) {
                            if (isDeleting) {
                                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.Delete, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.details_delete_file))
                            }
                        }
                    }
                    if (isDownloading) {
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    downloadedPdf?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.details_on_device, formatFileSize(it.length())),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                book.formats.any { it.format.equals("EPUB", ignoreCase = true) } -> {
                    Text(
                        stringResource(R.string.details_epub_unavailable),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                else -> {
                    Text(stringResource(R.string.details_no_supported_format))
                }
            }
        }
    }
}

@Composable
private fun DetailCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            label,
            modifier = Modifier.width(100.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
}

private fun formatIndex(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()

@Composable
private fun formatFileSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> stringResource(
        R.string.file_size_gb,
        bytes / (1024.0 * 1024.0 * 1024.0),
    )
    bytes >= 1024L * 1024L -> stringResource(R.string.file_size_mb, bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> stringResource(R.string.file_size_kb, bytes / 1024.0)
    else -> stringResource(R.string.file_size_bytes, bytes)
}
