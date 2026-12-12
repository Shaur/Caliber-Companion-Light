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

class ReadingProgressRepository(
    private val sessionManager: SessionManager,
    private val dao: ReadingProgressDao,
    private val client: KoSyncClient,
    private val scheduler: ProgressSyncScheduler,
    private val nowSeconds: () -> Long = { System.currentTimeMillis() / 1000 },
) {
    suspend fun resolve(bookId: Int, file: File): InitialReadingProgress {
        val accountKey = sessionManager.accountKey()
        val documentHash = withContext(Dispatchers.IO) { KoReaderDocumentHash.calculate(file) }
        val stored = dao.get(accountKey, bookId)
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
                    dao.upsert(
                        ReadingProgressEntity(
                            accountKey = accountKey,
                            bookId = bookId,
                            documentHash = documentHash,
                            pageIndex = decision.pageIndex,
                            pageCount = local?.pageCount ?: 0,
                            percentage = remoteProgress.percentage ?: 0.0,
                            updatedAt = remoteProgress.timestamp,
                            pendingSync = false,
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
            if (decision.needsPush) scheduler.schedule(accountKey, bookId)
            InitialReadingProgress(
                accountKey = accountKey,
                documentHash = documentHash,
                pageIndex = decision.pageIndex,
                percentage = decision.percentage,
                usePercentage = decision.source == ProgressSource.REMOTE && remote?.pageIndex == null,
                status = if (decision.needsPush) ReadingSyncStatus.PENDING else ReadingSyncStatus.SYNCED,
            )
        } catch (error: CancellationException) {
            if (error !is TimeoutCancellationException) throw error
            offlineInitial(accountKey, documentHash, local)
        } catch (_: Exception) {
            offlineInitial(accountKey, documentHash, local)
        }
    }

    private fun offlineInitial(
        accountKey: String,
        documentHash: String,
        local: ReadingProgressEntity?,
    ): InitialReadingProgress {
        if (local?.pendingSync == true) scheduler.schedule(accountKey, local.bookId)
        return InitialReadingProgress(
            accountKey = accountKey,
            documentHash = documentHash,
            pageIndex = local?.pageIndex?.coerceAtLeast(0) ?: 0,
            percentage = local?.percentage,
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

    fun observe(accountKey: String, bookId: Int): Flow<ReadingProgressEntity?> = dao.observe(accountKey, bookId)

    suspend fun pushPending(accountKey: String, bookId: Int): PushResult {
        val local = dao.get(accountKey, bookId)?.takeIf { it.pendingSync } ?: return PushResult.SUCCESS
        return try {
            val accepted = client.putProgress(local, deviceName())
            if (accepted) {
                dao.markSyncedIfUnchanged(accountKey, bookId, local.updatedAt)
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
                remoteUpdatedAt = remote.timestamp,
                expectedUpdatedAt = local.updatedAt,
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
    }
}
