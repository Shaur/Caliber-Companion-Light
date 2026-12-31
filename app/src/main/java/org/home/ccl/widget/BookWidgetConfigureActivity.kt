package org.home.ccl.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.home.ccl.CclApplication
import org.home.ccl.MainActivity
import org.home.ccl.R
import org.home.ccl.domain.model.BookFormat
import org.home.ccl.feature.catalog.BookCover
import org.home.ccl.ui.theme.CclTheme
import org.home.ccl.ui.viewModelFactory

/**
 * Lets the user pick one of the downloaded books for a new widget. Must finish with RESULT_OK and
 * EXTRA_APPWIDGET_ID, otherwise the launcher drops the widget.
 */
class BookWidgetConfigureActivity : ComponentActivity() {
    private val container by lazy { (application as CclApplication).container }
    private val viewModel: BookWidgetConfigureViewModel by viewModels {
        viewModelFactory {
            BookWidgetConfigureViewModel(
                catalogRepository = container.catalogRepository,
                bookFileRepository = container.bookFileRepository,
            )
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        setContent {
            CclTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                Scaffold(topBar = {
                    TopAppBar(title = { Text(stringResource(R.string.widget_configure_title)) })
                }) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(stringResource(R.string.widget_configure_show_title), style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = state.showTitle, onCheckedChange = viewModel::setShowTitle)
                        }
                        when {
                            state.loading -> Column(
                                Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) { CircularProgressIndicator() }
                            state.rows.isEmpty() -> Column(
                                Modifier.fillMaxSize().padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(stringResource(R.string.widget_configure_empty), style = MaterialTheme.typography.bodyMedium)
                                Spacer(Modifier.height(16.dp))
                                Button(onClick = ::openLibrary) { Text(stringResource(R.string.widget_configure_open_app)) }
                            }
                            else -> LazyColumn(Modifier.fillMaxSize()) {
                                items(state.rows, key = { "${it.bookId}:${it.format}" }) { row ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { choose(appWidgetId, row, state.showTitle) }
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        BookCover(
                                            coverUrl = row.coverUrl,
                                            title = row.title,
                                            modifier = Modifier.size(width = 44.dp, height = 60.dp),
                                        )
                                        Spacer(Modifier.width(16.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(row.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
                                            Text(
                                                if (row.format == BookFormat.EPUB) "EPUB" else "PDF",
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
        }
    }

    private fun choose(appWidgetId: Int, row: DownloadedBookRow, showTitle: Boolean) {
        val spec = BookWidgetSpec(
            appWidgetId = appWidgetId,
            bookId = row.bookId,
            title = row.title,
            format = row.format,
            filePath = row.filePath,
            coverUrl = row.coverUrl,
            showTitle = showTitle,
        )
        BookWidgetUpdater.store(this).save(spec)
        BookWidgetUpdater.updateNow(this, spec)
        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        finish()
    }

    private fun openLibrary() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
}
