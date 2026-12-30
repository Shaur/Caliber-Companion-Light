package org.home.ccl.data.sync

import android.os.Build
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.SerializationException
import org.home.ccl.core.pdf.KoReaderDocumentHash
import org.home.ccl.data.auth.SessionManager
import org.home.ccl.data.local.ReadingProgressDao
import org.home.ccl.data.local.ReadingProgressEntity
import org.home.ccl.domain.model.BookFormat

class ReadingProgressRepository(
    private val sessionManager: SessionManager,
    private val dao: ReadingProgressDao,
    private val client: KoSyncClient,
    private val scheduler: ProgressSyncScheduler,
    private val nowSeconds: () -> Long = { System.currentTimeMillis() / 1000 },
) {
    suspend fun resolve(
        bookId: Int,
        file: File,
        format: BookFormat = BookFormat.PDF,
    ): InitialReadingProgress {
        val accountKey = sessionManager.accountKey()
        val documentHash = withContext(Dispatchers.IO) { KoReaderDocumentHash.calculate(file) }
        val stored = dao.get(accountKey, bookId, format.name)
        val local = stored?.takeIf { it.documentHash == documentHash }
            ?: stored?.copy(documentHash = documentHash, pendingSync = true)
        if (local != null && local != stored) dao.upsert(local)

        return try {
            val remote = withTimeout(REMOTE_RESOLVE_TIMEOUT_MS) {
                client.authorize()
                client.getProgress(documentHash)
            }
            val decision = ReadingProgressResolver.decide(local, remote)
            when (decision.source) {
                ProgressSource.REMOTE -> {
                    val remoteProgress = requireNotNull(remote)
                    // The other device's locator is the position; a remote record without one
                    // (an older CCL or another client) restores by percentage, and the local
                    // locator from the previous revision is stale.
                    val remoteLocator = if (format == BookFormat.EPUB) remoteProgress.locatorJson else null
                    dao.upsert(
                        ReadingProgressEntity(
                            accountKey = accountKey,
                            bookId = bookId,
                            format = format.name,
                            documentHash = documentHash,
                            pageIndex = decision.pageIndex,
                            pageCount = local?.pageCount ?: 0,
                            percentage = remoteProgress.percentage ?: 0.0,
                            updatedAt = remoteProgress.timestamp,
                            pendingSync = false,
                            locator = remoteLocator,
                        ),
                    )
                }
                ProgressSource.LOCAL -> {
                    val localProgress = requireNotNull(local)
                    if (decision.needsPush != localProgress.pendingSync) {
                        dao.upsert(localProgress.copy(pendingSync = decision.needsPush))
                    }
                }
                ProgressSource.NONE -> Unit
            }
            if (decision.needsPush) scheduler.schedule(accountKey, bookId, format)
            InitialReadingProgress(
                accountKey = accountKey,
                documentHash = documentHash,
                pageIndex = decision.pageIndex,
                percentage = decision.percentage,
                usePercentage = decision.source == ProgressSource.REMOTE &&
                    remote?.pageIndex == null &&
                    (format != BookFormat.EPUB || remote?.locatorJson == null),
                locatorJson = if (format == BookFormat.EPUB) {
                    if (decision.source == ProgressSource.LOCAL) local?.locator else remote?.locatorJson
                } else {
                    null
                },
                status = if (decision.needsPush) ReadingSyncStatus.PENDING else ReadingSyncStatus.SYNCED,
            )
        } catch (error: CancellationException) {
            if (error !is TimeoutCancellationException) throw error
            offlineInitial(accountKey, documentHash, local, format)
        } catch (_: Exception) {
            offlineInitial(accountKey, documentHash, local, format)
        }
    }

    private fun offlineInitial(
        accountKey: String,
        documentHash: String,
        local: ReadingProgressEntity?,
        format: BookFormat,
    ): InitialReadingProgress {
        if (local?.pendingSync == true) scheduler.schedule(accountKey, local.bookId, format)
        return InitialReadingProgress(
            accountKey = accountKey,
            documentHash = documentHash,
            pageIndex = local?.pageIndex?.coerceAtLeast(0) ?: 0,
            percentage = local?.percentage,
            locatorJson = if (format == BookFormat.EPUB) local?.locator else null,
            status = if (local?.pendingSync == true) {
                ReadingSyncStatus.PENDING
            } else {
                ReadingSyncStatus.UNAVAILABLE
            },
        )
    }

    suspend fun saveLocal(
        accountKey: String,
        bookId: Int,
        documentHash: String,
        pageIndex: Int,
        pageCount: Int,
    ) {
        if (pageCount <= 0) return
        val safePage = pageIndex.coerceIn(0, pageCount - 1)
        val previous = dao.get(accountKey, bookId)
        val timestamp = maxOf(nowSeconds(), (previous?.updatedAt ?: 0L) + 1L)
        dao.upsert(
            ReadingProgressEntity(
                accountKey = accountKey,
                bookId = bookId,
                documentHash = documentHash,
                pageIndex = safePage,
                pageCount = pageCount,
                percentage = (safePage + 1).toDouble() / pageCount,
                updatedAt = timestamp,
                pendingSync = true,
            ),
        )
        scheduler.schedule(accountKey, bookId)
    }

    /** Stores an EPUB locator revision locally and queues the percentage-based push. */
    suspend fun saveEpubLocal(
        accountKey: String,
        bookId: Int,
        documentHash: String,
        locatorJson: String,
        percentage: Double,
    ) {
        if (percentage.isNaN() || percentage.isInfinite()) return
        val previous = dao.get(accountKey, bookId, BookFormat.EPUB.name)
        // Guard against pre-migration rows that kept millisecond timestamps.
        val previousUpdatedAt = previous?.updatedAt
            ?.takeIf { it < MILLIS_TIMESTAMP_THRESHOLD }
            ?: 0L
        val timestamp = maxOf(nowSeconds(), previousUpdatedAt + 1L)
        dao.upsert(
            ReadingProgressEntity(
                accountKey = accountKey,
                bookId = bookId,
                format = BookFormat.EPUB.name,
                documentHash = documentHash,
                pageIndex = 0,
                pageCount = 0,
                percentage = percentage.coerceIn(0.0, 1.0),
                updatedAt = timestamp,
                pendingSync = true,
                locator = locatorJson,
            ),
        )
        scheduler.schedule(accountKey, bookId, BookFormat.EPUB)
    }

    fun observe(
        accountKey: String,
        bookId: Int,
        format: BookFormat = BookFormat.PDF,
    ): Flow<ReadingProgressEntity?> = dao.observe(accountKey, bookId, format.name)

    suspend fun pushPending(
        accountKey: String,
        bookId: Int,
        format: BookFormat = BookFormat.PDF,
    ): PushResult {
        val local = dao.get(accountKey, bookId, format.name)?.takeIf { it.pendingSync }
            ?: return PushResult.SUCCESS
        return try {
            val accepted = client.putProgress(local, deviceName())
            if (accepted) {
                dao.markSyncedIfUnchanged(accountKey, bookId, local.updatedAt, format.name)
                return PushResult.SUCCESS
            }

            // HTTP 200 + accepted:false is a conflict, never a successful write.
            val remote = client.getProgress(local.documentHash) ?: return PushResult.RETRY
            dao.applyRemoteIfUnchanged(
                accountKey = accountKey,
                bookId = bookId,
                pageIndex = remote.pageIndex ?: local.pageIndex,
                pageCount = local.pageCount,
                percentage = remote.percentage ?: local.percentage,
                locator = if (format == BookFormat.EPUB) remote.locatorJson else null,
                remoteUpdatedAt = remote.timestamp,
                expectedUpdatedAt = local.updatedAt,
                format = format.name,
            )
            PushResult.SUCCESS
        } catch (error: CancellationException) {
            throw error
        } catch (_: KoSyncAuthException) {
            PushResult.FAILURE
        } catch (_: SerializationException) {
            PushResult.FAILURE
        } catch (_: IOException) {
            PushResult.RETRY
        }
    }

    private fun deviceName(): String = "CCL ${Build.MANUFACTURER} ${Build.MODEL}".take(MAX_DEVICE_NAME_LENGTH)

    private companion object {
        const val REMOTE_RESOLVE_TIMEOUT_MS = 8_000L
        const val MAX_DEVICE_NAME_LENGTH = 80

        // Timestamps above this value are milliseconds, not seconds.
        const val MILLIS_TIMESTAMP_THRESHOLD = 10_000_000_000L
    }
}
