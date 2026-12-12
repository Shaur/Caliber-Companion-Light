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

interface ProgressSyncScheduler {
    fun schedule(accountKey: String, bookId: Int)
}

class WorkManagerProgressSyncScheduler(
    context: Context,
) : ProgressSyncScheduler {
    private val workManager = WorkManager.getInstance(context.applicationContext)

    override fun schedule(accountKey: String, bookId: Int) {
        workManager.enqueueUniqueWork(
            uniqueWorkName(accountKey, bookId),
            ExistingWorkPolicy.REPLACE,
            KoSyncWorker.request(accountKey, bookId),
        )
    }

    companion object {
        fun uniqueWorkName(accountKey: String, bookId: Int) = "kosync-$accountKey-$bookId"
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
        val repository = (applicationContext as CclApplication).container.readingProgressRepository
        return when (repository.pushPending(accountKey, bookId)) {
            PushResult.SUCCESS -> Result.success()
            PushResult.RETRY -> Result.retry()
            PushResult.FAILURE -> Result.failure()
        }
    }

    companion object {
        private const val KEY_ACCOUNT_KEY = "account_key"
        private const val KEY_BOOK_ID = "book_id"

        fun request(accountKey: String, bookId: Int): OneTimeWorkRequest =
            OneTimeWorkRequestBuilder<KoSyncWorker>()
                .setInputData(
                    workDataOf(
                        KEY_ACCOUNT_KEY to accountKey,
                        KEY_BOOK_ID to bookId,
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
