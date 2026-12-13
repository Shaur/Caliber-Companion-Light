package org.home.ccl.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.home.ccl.R
import org.home.ccl.data.sync.ReadingSyncStatus

/** Small KOSync status indicator shared by the PDF and EPUB readers. */
@Composable
fun KoSyncStatusIcon(status: ReadingSyncStatus) {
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
