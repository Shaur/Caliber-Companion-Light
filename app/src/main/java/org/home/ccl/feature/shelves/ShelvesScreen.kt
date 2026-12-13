package org.home.ccl.feature.shelves

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.File
import org.home.ccl.AppContainer
import org.home.ccl.CclApplication
import org.home.ccl.R
import org.home.ccl.core.asString
import org.home.ccl.domain.model.BookDetails
import org.home.ccl.domain.model.Shelf
import org.home.ccl.feature.catalog.BookCardGrid
import org.home.ccl.feature.catalog.BookCardList
import org.home.ccl.feature.details.BookDetailsScreen
import org.home.ccl.feature.main.BookDetailsHost
import org.home.ccl.ui.viewModelFactory

private val SHELVES_PANE_WIDTH = 380.dp
private val EXPANDED_WIDTH = 840.dp

@Composable
fun ShelvesScreen(
    container: AppContainer,
    bottomContentPadding: Dp,
    onOpenPdf: (BookDetails, File) -> Unit,
    onOpenEpub: (BookDetails, File) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val expanded = maxWidth >= EXPANDED_WIDTH
        val app = LocalContext.current.applicationContext as CclApplication
        val shelvesViewModel: ShelvesViewModel = viewModel(
            key = "shelves",
            factory = viewModelFactory {
                ShelvesViewModel(
                    catalogRepository = app.container.catalogRepository,
                    settingsStore = app.container.settingsStore,
                )
            },
        )
        val state by shelvesViewModel.state.collectAsStateWithLifecycle()
        var selectedBookId by rememberSaveable { mutableStateOf<Int?>(null) }

        BackHandler(enabled = !expanded && selectedBookId != null) {
            selectedBookId = null
        }
        BackHandler(enabled = !expanded && selectedBookId == null && state.selectedShelf != null) {
            shelvesViewModel.clearShelfSelection()
        }

        val booksContent: @Composable () -> Unit = {
            ShelfBooksPane(
                state = state,
                selectedBookId = selectedBookId,
                bottomContentPadding = bottomContentPadding,
                expanded = expanded,
                onBack = shelvesViewModel::clearShelfSelection,
                onBookClick = { selectedBookId = it },
                onLoadNext = shelvesViewModel::loadNextBooks,
            )
        }
        val detailsContent: @Composable () -> Unit = {
            val bookId = selectedBookId
            if (bookId == null) {
                SelectShelfBookPlaceholder()
            } else {
                BookDetailsHost(
                    bookId = bookId,
                    container = container,
                    bottomContentPadding = bottomContentPadding,
                    onBack = { selectedBookId = null },
                    onOpenPdf = onOpenPdf,
                    onOpenEpub = onOpenEpub,
                )
            }
        }

        if (expanded) {
            Row(Modifier.fillMaxSize()) {
                ShelvesPane(
                    state = state,
                    selectedShelfId = state.selectedShelf?.id,
                    bottomContentPadding = bottomContentPadding,
                    showHeader = false,
                    onShelfClick = shelvesViewModel::selectShelf,
                    onRetry = shelvesViewModel::loadShelves,
                    modifier = Modifier.width(SHELVES_PANE_WIDTH),
                )
                VerticalDivider()
                Box(Modifier.weight(1f)) {
                    if (selectedBookId != null) {
                        detailsContent()
                    } else {
                        booksContent()
                    }
                }
            }
        } else {
            Box(Modifier.fillMaxSize()) {
                when {
                    selectedBookId != null -> detailsContent()
                    state.selectedShelf != null -> booksContent()
                    else -> ShelvesPane(
                        state = state,
                        selectedShelfId = null,
                        bottomContentPadding = bottomContentPadding,
                        showHeader = true,
                        onShelfClick = shelvesViewModel::selectShelf,
                        onRetry = shelvesViewModel::loadShelves,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShelfBooksPane(
    state: ShelvesUiState,
    selectedBookId: Int?,
    bottomContentPadding: Dp,
    expanded: Boolean,
    onBack: () -> Unit,
    onBookClick: (Int) -> Unit,
    onLoadNext: () -> Unit,
) {
    val shelf = state.selectedShelf
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (!expanded && shelf != null) {
                TopAppBar(
                    title = {
                        Text(
                            shelf.name,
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
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.books.isLoading -> Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.shelves_loading))
                }

                state.booksError != null -> Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(state.booksError.asString())
                    OutlinedButton(onClick = onBack) {
                        Text(stringResource(R.string.common_back))
                    }
                }

                state.books.items.isEmpty() -> Text(
                    stringResource(R.string.shelf_empty),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                state.listMode -> BookCardList(
                    items = state.books.items,
                    selectedBookId = selectedBookId,
                    bottomContentPadding = bottomContentPadding,
                    isLoadingMore = state.books.isLoadingMore,
                    onBookClick = onBookClick,
                    onLoadNext = onLoadNext,
                )

                else -> BookCardGrid(
                    items = state.books.items,
                    selectedBookId = selectedBookId,
                    bottomContentPadding = bottomContentPadding,
                    isLoadingMore = state.books.isLoadingMore,
                    onBookClick = onBookClick,
                    onLoadNext = onLoadNext,
                )
            }
        }
    }
}

@Composable
private fun ShelvesPane(
    state: ShelvesUiState,
    selectedShelfId: Int?,
    bottomContentPadding: Dp,
    showHeader: Boolean,
    onShelfClick: (Shelf) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        if (showHeader) {
            Text(
                stringResource(R.string.main_shelves),
                modifier = Modifier.padding(start = 20.dp, top = 20.dp, end = 20.dp),
                style = MaterialTheme.typography.titleLarge,
            )
        }
        when {
            state.isShelvesLoading -> Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }

            state.shelvesError != null -> Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(state.shelvesError.asString())
                Spacer(Modifier.height(16.dp))
                OutlinedButton(onClick = onRetry) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.common_retry))
                }
            }

            !state.hasShelves -> Text(
                stringResource(R.string.shelves_empty),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .wrapContentSize(Alignment.Center)
                    .padding(24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            else -> LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .testTag("shelvesList"),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    top = if (showHeader) 12.dp else 16.dp,
                    end = 12.dp,
                    bottom = 16.dp + bottomContentPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.shelves, key = { it.id }) { shelf ->
                    ShelfCard(
                        shelf = shelf,
                        selected = shelf.id == selectedShelfId,
                        onClick = { onShelfClick(shelf) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ShelfCard(
    shelf: Shelf,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shelf-${shelf.id}"),
        colors = if (selected) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                Icons.AutoMirrored.Filled.MenuBook,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                shelf.name,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
            )
            Badge { Text(shelf.bookCount.toString()) }
        }
    }
}

@Composable
private fun SelectShelfBookPlaceholder() {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.AutoMirrored.Filled.MenuBook,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(vertical = 16.dp),
        )
        Text(stringResource(R.string.shelf_select_book))
    }
}
