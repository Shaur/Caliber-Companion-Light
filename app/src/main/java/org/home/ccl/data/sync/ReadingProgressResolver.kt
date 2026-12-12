package org.home.ccl.data.sync

import org.home.ccl.data.local.ReadingProgressEntity

enum class ProgressSource {
    NONE,
    LOCAL,
    REMOTE,
}

data class ProgressDecision(
    val source: ProgressSource,
    val pageIndex: Int,
    val percentage: Double?,
    val needsPush: Boolean,
)

object ReadingProgressResolver {
    fun decide(local: ReadingProgressEntity?, remote: RemoteReadingProgress?): ProgressDecision = when {
        local == null && remote == null -> ProgressDecision(ProgressSource.NONE, 0, null, false)
        local == null -> remote!!.asDecision(needsPush = false)
        remote == null -> local.asDecision(needsPush = local.pendingSync)
        local.pendingSync && local.updatedAt >= remote.timestamp -> local.asDecision(needsPush = true)
        remote.timestamp >= local.updatedAt -> remote.asDecision(needsPush = false)
        else -> local.asDecision(needsPush = true)
    }
}

private fun ReadingProgressEntity.asDecision(needsPush: Boolean) = ProgressDecision(
    source = ProgressSource.LOCAL,
    pageIndex = pageIndex.coerceAtLeast(0),
    percentage = percentage,
    needsPush = needsPush,
)

private fun RemoteReadingProgress.asDecision(needsPush: Boolean) = ProgressDecision(
    source = ProgressSource.REMOTE,
    pageIndex = pageIndex?.coerceAtLeast(0) ?: 0,
    percentage = percentage,
    needsPush = needsPush,
)
