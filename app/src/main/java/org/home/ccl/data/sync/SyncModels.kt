package org.home.ccl.data.sync

import java.util.Locale

data class RemoteReadingProgress(
    val document: String,
    val pageIndex: Int?,
    val percentage: Double?,
    val timestamp: Long,
    val deviceId: String?,
)

enum class ReadingSyncStatus {
    RESOLVING,
    SYNCED,
    PENDING,
    UNAVAILABLE,
}

data class InitialReadingProgress(
    val accountKey: String,
    val documentHash: String,
    val pageIndex: Int,
    val percentage: Double?,
    val usePercentage: Boolean = false,
    val locatorJson: String? = null,
    val status: ReadingSyncStatus,
)

enum class PushResult {
    SUCCESS,
    RETRY,
    FAILURE,
}

/**
 * KOSync progress text for EPUB books. KOReader-compatible servers store the
 * progress string verbatim and drive conflict checks with the separate
 * percentage field, so CCL sends the percent value instead of a KOReader
 * XPointer, which cannot be reproduced without the KOReader layout engine.
 */
fun epubProgressText(percentage: Double): String =
    String.format(Locale.US, "%.1f", percentage.coerceIn(0.0, 1.0) * 100.0)
