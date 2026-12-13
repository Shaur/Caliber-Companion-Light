package org.home.ccl.feature.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import org.home.ccl.R
import org.home.ccl.core.asString
import org.home.ccl.domain.model.CatalogBook

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(
    state: CatalogUiState,
    selectedBookId: Int?,
    bottomContentPadding: Dp = 0.dp,
    onBookClick: (Int) -> Unit,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onSortSelected: (CatalogSort) -> Unit,
    onFilterSelected: (CatalogFilter) -> Unit,
    onToggleLayout: () -> Unit,
    onRefresh: () -> Unit,
    onLoadNext: () -> Unit,
    onClearError: () -> Unit,
) {
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var sortExpanded by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val errorMessage = state.error?.asString()

    LaunchedEffect(state.error) {
        errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            onClearError()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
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
                    if (searchActive) {
                        OutlinedTextField(
                            value = state.query,
                            onValueChange = onQueryChange,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).testTag("catalogSearch"),
                            placeholder = { Text(stringResource(R.string.catalog_search)) },
                            singleLine = true,
                        )
                    } else {
                        Text(
                            stringResource(R.string.main_library),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    if (searchActive) {
                        IconButton(onClick = {
                            searchActive = false
                            onClearQuery()
                        }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.catalog_search_close))
                        }
                    } else {
                        IconButton(onClick = onToggleLayout) {
                            Icon(
                                if (state.listMode) Icons.Filled.GridView else Icons.AutoMirrored.Filled.ViewList,
                                contentDescription = stringResource(
                                    if (state.listMode) R.string.catalog_show_grid else R.string.catalog_show_list,
                                ),
                            )
                        }
                        Box {
                            IconButton(onClick = { sortExpanded = true }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Sort,
                                    contentDescription = stringResource(R.string.catalog_sort),
                                )
                            }
                            DropdownMenu(
                                expanded = sortExpanded,
                                onDismissRequest = { sortExpanded = false },
                            ) {
                                CatalogSort.entries.forEach { sort ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(sort.labelRes)) },
                                        onClick = {
                                            onSortSelected(sort)
                                            sortExpanded = false
                                        },
                                        trailingIcon = if (state.sort == sort) {
                                            { Text("✓") }
                                        } else {
                                            null
                                        },
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { searchActive = true }) {
                            Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.catalog_search))
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            CatalogFilterChips(
                selected = state.filter,
                onFilterSelected = onFilterSelected,
            )
            when {
                state.isLoading && state.items.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.testTag("catalogLoading"))
                    }
                }

                state.items.isEmpty() -> {
                    EmptyCatalog(
                        modifier = Modifier.fillMaxSize(),
                        query = state.query,
                        onRefresh = onRefresh,
                    )
                }

                else -> {
                    PullToRefreshBox(
                        isRefreshing = state.isRefreshing,
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (state.listMode) {
                            CatalogList(
                                state = state,
                                selectedBookId = selectedBookId,
                                bottomContentPadding = bottomContentPadding,
                                onBookClick = onBookClick,
                                onLoadNext = onLoadNext,
                            )
                        } else {
                            CatalogGrid(
                                state = state,
                                selectedBookId = selectedBookId,
                                bottomContentPadding = bottomContentPadding,
                                onBookClick = onBookClick,
                                onLoadNext = onLoadNext,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogFilterChips(
    selected: CatalogFilter,
    onFilterSelected: (CatalogFilter) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("catalogFilterChips"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CatalogFilter.entries.forEach { filter ->
            FilterChip(
                selected = selected == filter,
                onClick = { onFilterSelected(filter) },
                label = { Text(stringResource(filter.labelRes)) },
            )
        }
    }
}

@Composable
private fun CatalogGrid(
    state: CatalogUiState,
    selectedBookId: Int?,
    bottomContentPadding: Dp,
    onBookClick: (Int) -> Unit,
    onLoadNext: () -> Unit,
) {
    BookCardGrid(
        items = state.items,
        selectedBookId = selectedBookId,
        bottomContentPadding = bottomContentPadding,
        isLoadingMore = state.isLoadingMore,
        onBookClick = onBookClick,
        onLoadNext = onLoadNext,
    )
}

@Composable
internal fun BookCardGrid(
    items: List<CatalogBook>,
    selectedBookId: Int?,
    bottomContentPadding: Dp,
    isLoadingMore: Boolean,
    onBookClick: (Int) -> Unit,
    onLoadNext: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = (maxWidth / 170.dp).toInt().coerceIn(2, 5)
        val gridState = rememberLazyGridState()
        LaunchedEffect(gridState, items.size) {
            snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
                .collect { index ->
                    if (index >= items.lastIndex - LOAD_AHEAD_ITEMS) onLoadNext()
                }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxSize().testTag("catalogGrid"),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = 16.dp,
                end = 16.dp,
                bottom = 16.dp + bottomContentPadding,
            ),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            items(items, key = { it.id }) { book ->
                BookGridCard(
                    book = book,
                    selected = book.id == selectedBookId,
                    onClick = { onBookClick(book.id) },
                )
            }
            if (isLoadingMore) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogList(
    state: CatalogUiState,
    selectedBookId: Int?,
    bottomContentPadding: Dp,
    onBookClick: (Int) -> Unit,
    onLoadNext: () -> Unit,
) {
    BookCardList(
        items = state.items,
        selectedBookId = selectedBookId,
        bottomContentPadding = bottomContentPadding,
        isLoadingMore = state.isLoadingMore,
        onBookClick = onBookClick,
        onLoadNext = onLoadNext,
    )
}

@Composable
internal fun BookCardList(
    items: List<CatalogBook>,
    selectedBookId: Int?,
    bottomContentPadding: Dp,
    isLoadingMore: Boolean,
    onBookClick: (Int) -> Unit,
    onLoadNext: () -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(listState, items.size) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { index ->
                if (index >= items.lastIndex - LOAD_AHEAD_ITEMS) onLoadNext()
            }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().testTag("catalogList"),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 16.dp,
            end = 16.dp,
            bottom = 16.dp + bottomContentPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(items, key = { it.id }) { book ->
            BookListCard(
                book = book,
                selected = book.id == selectedBookId,
                onClick = { onBookClick(book.id) },
            )
        }
        if (isLoadingMore) {
            item {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }
    }
}

@Composable
private fun BookGridCard(
    book: CatalogBook,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag("book-${book.id}"),
    ) {
        BookCover(
            coverUrl = book.coverUrl,
            title = book.title,
            modifier = Modifier.fillMaxWidth().aspectRatio(COVER_ASPECT_RATIO),
        )
        Column(Modifier.padding(10.dp)) {
            if (book.inProgress || book.readStatus == "finished") {
                Text(
                    text = stringResource(if (book.inProgress) R.string.reading_in_progress else R.string.reading_finished),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(2.dp))
            }
            Text(
                text = book.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = book.authors.joinToString(", ").ifBlank { stringResource(R.string.catalog_author_unknown) },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (book.formats.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = book.formats.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
        }
    }
}

@Composable
private fun BookListCard(
    book: CatalogBook,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth().testTag("book-${book.id}")) {
        Row(Modifier.padding(10.dp)) {
            BookCover(
                coverUrl = book.coverUrl,
                title = book.title,
                modifier = Modifier.width(68.dp).aspectRatio(COVER_ASPECT_RATIO),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = book.authors.joinToString(", "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                book.series?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        AssistChip(onClick = onClick, label = { Text(book.formats.joinToString(" · ")) })
                    }
                    if (book.inProgress) {
                        item {
                            AssistChip(
                                onClick = onClick,
                                label = { Text(stringResource(R.string.reading_in_progress)) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BookCover(
    coverUrl: String?,
    title: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (coverUrl != null) {
            AsyncImage(
                model = coverUrl,
                contentDescription = stringResource(R.string.catalog_cover_description, title),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Icon(
                Icons.AutoMirrored.Filled.MenuBook,
                contentDescription = null,
                modifier = Modifier.size(42.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyCatalog(
    modifier: Modifier,
    query: String,
    onRefresh: () -> Unit,
) {
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(if (query.isBlank()) R.string.catalog_empty else R.string.catalog_no_results),
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.height(16.dp))
        FilledTonalButton(onClick = onRefresh) {
            Icon(Icons.Filled.Refresh, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.common_refresh))
        }
    }
}

private const val COVER_ASPECT_RATIO = 2f / 3f
private const val LOAD_AHEAD_ITEMS = 5
