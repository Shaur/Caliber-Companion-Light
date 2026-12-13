package org.home.ccl.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit
import org.home.ccl.CclApplication
import org.home.ccl.domain.model.BookFormat

interface ProgressSyncScheduler {
    fun schedule(accountKey: String, bookId: Int, format: BookFormat = BookFormat.PDF)
}

class WorkManagerProgressSyncScheduler(
    context: Context,
) : ProgressSyncScheduler {
    private val workManager = WorkManager.getInstance(context.applicationContext)

    override fun schedule(accountKey: String, bookId: Int, format: BookFormat) {
        workManager.enqueueUniqueWork(
            uniqueWorkName(accountKey, bookId, format),
            ExistingWorkPolicy.REPLACE,
            KoSyncWorker.request(accountKey, bookId, format),
        )
    }

    companion object {
        // The legacy PDF name has no format suffix so that work scheduled by
        // previous app versions is still replaced instead of duplicated.
        fun uniqueWorkName(accountKey: String, bookId: Int, format: BookFormat): String =
            if (format == BookFormat.PDF) {
                "kosync-$accountKey-$bookId"
            } else {
                "kosync-$accountKey-$bookId-${format.name}"
            }
    }
}

class KoSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val accountKey = inputData.getString(KEY_ACCOUNT_KEY) ?: return Result.failure()
        val bookId = inputData.getInt(KEY_BOOK_ID, -1)
        if (bookId < 0) return Result.failure()
        val formatName = inputData.getString(KEY_FORMAT) ?: BookFormat.PDF.name
        val format = BookFormat.entries.firstOrNull { it.name == formatName } ?: return Result.failure()
        val repository = (applicationContext as CclApplication).container.readingProgressRepository
        return when (repository.pushPending(accountKey, bookId, format)) {
            PushResult.SUCCESS -> Result.success()
            PushResult.RETRY -> Result.retry()
            PushResult.FAILURE -> Result.failure()
        }
    }

    companion object {
        private const val KEY_ACCOUNT_KEY = "account_key"
        private const val KEY_BOOK_ID = "book_id"
        private const val KEY_FORMAT = "format"

        fun request(
            accountKey: String,
            bookId: Int,
            format: BookFormat = BookFormat.PDF,
        ): OneTimeWorkRequest =
            OneTimeWorkRequestBuilder<KoSyncWorker>()
                .setInputData(
                    workDataOf(
                        KEY_ACCOUNT_KEY to accountKey,
                        KEY_BOOK_ID to bookId,
                        KEY_FORMAT to format.name,
                    ),
                )
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .setInitialDelay(2, TimeUnit.SECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
    }
}
