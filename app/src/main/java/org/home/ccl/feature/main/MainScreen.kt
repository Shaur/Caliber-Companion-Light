package org.home.ccl.feature.main

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.File
import org.home.ccl.AppContainer
import org.home.ccl.CclApplication
import org.home.ccl.R
import org.home.ccl.domain.model.BookDetails
import org.home.ccl.domain.model.UserProfile
import org.home.ccl.feature.catalog.CatalogMode
import org.home.ccl.feature.catalog.CatalogScreen
import org.home.ccl.feature.catalog.CatalogViewModel
import org.home.ccl.feature.details.BookDetailsScreen
import org.home.ccl.feature.details.BookDetailsViewModel
import org.home.ccl.feature.shelves.ShelvesScreen
import org.home.ccl.ui.viewModelFactory

@Composable
fun MainScreen(
    user: UserProfile,
    serverUrl: String,
    isLoggingOut: Boolean,
    onLogout: () -> Unit,
    onOpenPdf: (BookDetails, File) -> Unit,
    onOpenEpub: (BookDetails, File) -> Unit,
) {
    var currentTabName by rememberSaveable { mutableStateOf(MainTab.LIBRARY.name) }
    val currentTab = MainTab.valueOf(currentTabName)
    val container = (LocalContext.current.applicationContext as CclApplication).container
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val expanded = maxWidth >= EXPANDED_WIDTH
        val bottomContentPadding = if (expanded) {
            0.dp
        } else {
            with(density) { WindowInsets.navigationBars.getBottom(this).toDp() } + NAVIGATION_CONTENT_CLEARANCE
        }
        Row(Modifier.fillMaxSize()) {
            if (expanded) {
                MainNavigationRail(
                    currentTab = currentTab,
                    onTabSelected = { currentTabName = it.name },
                )
            }
            Scaffold(
                modifier = Modifier.weight(1f),
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    when (currentTab) {
                        MainTab.LIBRARY -> CollectionAdaptiveScreen(
                            mode = CatalogMode.LIBRARY,
                            expanded = expanded,
                            bottomContentPadding = bottomContentPadding,
                            onOpenPdf = onOpenPdf,
                            onOpenEpub = onOpenEpub,
                        )
                        MainTab.DISCOVER -> CollectionAdaptiveScreen(
                            mode = CatalogMode.DISCOVER,
                            expanded = expanded,
                            bottomContentPadding = bottomContentPadding,
                            onOpenPdf = onOpenPdf,
                            onOpenEpub = onOpenEpub,
                        )
                        MainTab.PROFILE -> ProfileScreen(
                            user = user,
                            serverUrl = serverUrl,
                            isLoggingOut = isLoggingOut,
                            onLogout = onLogout,
                            bottomContentPadding = bottomContentPadding,
                        )
                        MainTab.SHELVES -> ShelvesScreen(
                            container = container,
                            bottomContentPadding = bottomContentPadding,
                            onOpenPdf = onOpenPdf,
                            onOpenEpub = onOpenEpub,
                        )
                    }
                    if (!expanded) {
                        FloatingMainNavigation(
                            currentTab = currentTab,
                            onTabSelected = { currentTabName = it.name },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingMainNavigation(
    currentTab: MainTab,
    onTabSelected: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .testTag("floatingMainNavigation"),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 2.dp,
            shadowElevation = 8.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MainTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { onTabSelected(tab) },
                        modifier = Modifier.weight(1f),
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(stringResource(tab.labelRes)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun MainNavigationRail(
    currentTab: MainTab,
    onTabSelected: (MainTab) -> Unit,
) {
    NavigationRail(
        header = {
            Icon(
                Icons.AutoMirrored.Filled.MenuBook,
                contentDescription = null,
                modifier = Modifier.padding(vertical = 16.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    ) {
        MainTab.entries.forEach { tab ->
            NavigationRailItem(
                selected = currentTab == tab,
                onClick = { onTabSelected(tab) },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(stringResource(tab.labelRes)) },
            )
        }
    }
}

@Composable
private fun CollectionAdaptiveScreen(
    mode: CatalogMode,
    expanded: Boolean,
    bottomContentPadding: Dp,
    onOpenPdf: (BookDetails, File) -> Unit,
    onOpenEpub: (BookDetails, File) -> Unit,
) {
    val app = LocalContext.current.applicationContext as CclApplication
    val container = app.container
    val catalogViewModel: CatalogViewModel = viewModel(
        key = "catalog-${mode.name}",
        factory = viewModelFactory {
            CatalogViewModel(
                mode = mode,
                catalogRepository = container.catalogRepository,
                settingsStore = container.settingsStore,
            )
        },
    )
    val state by catalogViewModel.state.collectAsStateWithLifecycle()
    var selectedBookId by rememberSaveable(mode) { mutableStateOf<Int?>(null) }

    BackHandler(enabled = !expanded && selectedBookId != null) {
        selectedBookId = null
    }

    val catalogContent: @Composable () -> Unit = {
        CatalogScreen(
            state = state,
            selectedBookId = selectedBookId,
            bottomContentPadding = bottomContentPadding,
            onBookClick = { selectedBookId = it },
            onQueryChange = catalogViewModel::updateQuery,
            onClearQuery = catalogViewModel::clearQuery,
            onSortSelected = catalogViewModel::selectSort,
            onToggleLayout = catalogViewModel::toggleLayout,
            onRefresh = catalogViewModel::refresh,
            onLoadNext = catalogViewModel::loadNext,
            onClearError = catalogViewModel::clearError,
        )
    }
    val detailsContent: @Composable () -> Unit = {
        val bookId = selectedBookId
        if (bookId == null) {
            SelectBookPlaceholder()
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
            Box(Modifier.width(CATALOG_PANE_WIDTH)) {
                catalogContent()
            }
            VerticalDivider()
            Box(Modifier.weight(1f)) {
                detailsContent()
            }
        }
    } else if (selectedBookId == null) {
        catalogContent()
    } else {
        detailsContent()
    }
}

@Composable
internal fun BookDetailsHost(
    bookId: Int,
    container: AppContainer,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onOpenPdf: (BookDetails, File) -> Unit,
    onOpenEpub: (BookDetails, File) -> Unit,
) {
    val detailsViewModel: BookDetailsViewModel = viewModel(
        key = "details-$bookId",
        factory = viewModelFactory {
            BookDetailsViewModel(
                bookId = bookId,
                catalogRepository = container.catalogRepository,
                bookFileRepository = container.bookFileRepository,
            )
        },
    )
    val state by detailsViewModel.state.collectAsStateWithLifecycle()
    BookDetailsScreen(
        state = state,
        bottomContentPadding = bottomContentPadding,
        onBack = onBack,
        onRetry = detailsViewModel::load,
        onDownloadPdf = detailsViewModel::downloadPdf,
        onDownloadEpub = detailsViewModel::downloadEpub,
        onDeletePdf = detailsViewModel::deletePdf,
        onDeleteEpub = detailsViewModel::deleteEpub,
        onOpenPdf = onOpenPdf,
        onOpenEpub = onOpenEpub,
        onMarkAsRead = detailsViewModel::markAsRead,
        onClearMessages = detailsViewModel::clearMessages,
    )
}

@Composable
private fun SelectBookPlaceholder() {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        Icon(
            Icons.AutoMirrored.Filled.MenuBook,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.main_select_book),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ProfileScreen(
    user: UserProfile,
    serverUrl: String,
    isLoggingOut: Boolean,
    onLogout: () -> Unit,
    bottomContentPadding: Dp,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Filled.Person,
                contentDescription = null,
                modifier = Modifier.size(72.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(12.dp))
            Text(user.name, style = MaterialTheme.typography.headlineMedium)
            Text(user.instanceName, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.profile_server), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(serverUrl)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(
                            if (user.koSyncEnabled) R.string.profile_kosync_enabled else R.string.profile_kosync_disabled,
                        ),
                        color = if (user.koSyncEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                }
            }
            if (!user.koSyncEnabled) {
                Spacer(Modifier.height(12.dp))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                ) {
                    Text(
                        stringResource(R.string.profile_kosync_enable_hint),
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onLogout,
                enabled = !isLoggingOut,
                modifier = Modifier.fillMaxWidth().testTag("logoutButton"),
            ) {
                if (isLoggingOut) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.profile_logout))
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                stringResource(R.string.profile_version, "0.1.0"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(bottomContentPadding))
        }
    }
}

private enum class MainTab(@StringRes val labelRes: Int, val icon: ImageVector) {
    LIBRARY(R.string.main_library, Icons.AutoMirrored.Filled.LibraryBooks),
    SHELVES(R.string.main_shelves, Icons.Filled.Bookmarks),
    DISCOVER(R.string.main_discover, Icons.Filled.Explore),
    PROFILE(R.string.main_profile, Icons.Filled.Person),
}

private val EXPANDED_WIDTH = 840.dp
private val CATALOG_PANE_WIDTH = 380.dp
private val NAVIGATION_CONTENT_CLEARANCE = 88.dp
