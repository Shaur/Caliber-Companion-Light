package org.home.ccl.feature.reader.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.ComponentActivity
import org.home.ccl.R
import org.home.ccl.data.sync.ReadingSyncStatus
import org.home.ccl.ui.KoSyncStatusIcon

/**
 * Hides the system bars for the whole reader session, like a fullscreen
 * reader. Re-applied when the window moves to another display or the
 * configuration changes: folding a Fold moves the window to the cover
 * display, and the new display's insets controller starts with the bars
 * shown, which left a blank strip under the cover camera.
 */
@Composable
internal fun ReaderImmersiveEffect() {
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val displayId = view.display?.displayId
    DisposableEffect(view, displayId, configuration) {
        val window = (view.context as? ComponentActivity)?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, it.decorView) }
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

/** Keeps the display on while the reader is shown; the system screen-off timeout is left alone. */
@Composable
internal fun ReaderKeepScreenOnEffect() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

/** Top inset that still applies while the system bars are hidden: the display cutout. */
private val readerTopBarInsets: WindowInsets
    @Composable get() = WindowInsets.statusBars.union(WindowInsets.displayCutout)

/**
 * Shared reader chrome (top bar): back navigation, title with an optional
 * chapter subtitle, the sync status, and table-of-contents/settings actions.
 * Used by both the PDF and EPUB readers so their controls look identical.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderTopBar(
    title: String,
    subtitle: String?,
    syncStatus: ReadingSyncStatus,
    tocEnabled: Boolean,
    tocDescriptionRes: Int,
    settingsDescriptionRes: Int,
    onBack: () -> Unit,
    onOpenToc: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TopAppBar(
        modifier = modifier,
        title = {
            Column {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                subtitle?.takeIf { it.isNotBlank() && it != title }?.let { line ->
                    Text(
                        line,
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
        windowInsets = readerTopBarInsets,
        actions = {
            KoSyncStatusIcon(syncStatus)
            IconButton(onClick = onOpenToc, enabled = tocEnabled) {
                Icon(
                    Icons.AutoMirrored.Filled.List,
                    contentDescription = stringResource(tocDescriptionRes),
                )
            }
            IconButton(onClick = onOpenSettings) {
                Icon(
                    Icons.Filled.Settings,
                    contentDescription = stringResource(settingsDescriptionRes),
                )
            }
        },
    )
}

/**
 * Shared reader chrome (bottom bar): reading progress plus the sync status
 * and a position label ("33 / 55" for PDF pages, "42%" for EPUB).
 */
@Composable
internal fun ReaderBottomBar(
    progress: Float,
    label: String,
    syncStatus: ReadingSyncStatus,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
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
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.weight(1f),
            )
            KoSyncStatusIcon(syncStatus)
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}
