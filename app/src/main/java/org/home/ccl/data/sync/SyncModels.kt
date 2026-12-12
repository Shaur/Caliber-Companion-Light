package org.home.ccl.data.sync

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
    val status: ReadingSyncStatus,
)

enum class PushResult {
    SUCCESS,
    RETRY,
    FAILURE,
}
