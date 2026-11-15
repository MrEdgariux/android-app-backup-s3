package lt.mredgariux.mediatos3.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import lt.mredgariux.mediatos3.backup.BackupCoordinator
import lt.mredgariux.mediatos3.backup.RetryClassifier

@HiltWorker
class BackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val coordinator: BackupCoordinator
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        val run = coordinator.runManual(reuseRecentScan = inputData.getBoolean(KEY_REUSE_RECENT_SCAN, false))
        val output = workDataOf(
            KEY_STATUS to if (run.failed == 0) "Backup complete" else "Backup completed with ${run.failed} failure(s)",
            KEY_SCANNED to run.scanned,
            KEY_ATTEMPTED to run.attempted,
            KEY_UPLOADED to run.succeeded,
            KEY_FAILED to run.failed,
            KEY_INDEX_SAVED to run.snapshotPublished
        )
        when {
            run.retryableFailures > 0 -> Result.retry()
            run.permanentFailures > 0 -> Result.failure(output)
            else -> Result.success(output)
        }
    } catch (error: Throwable) {
        val failure = RetryClassifier.classify(error)
        val output = workDataOf(KEY_STATUS to failure.safeMessage, KEY_ERROR_CODE to failure.code)
        if (failure.retryable) Result.retry() else Result.failure(output)
    }

    companion object {
        const val KEY_STATUS = "status"
        const val KEY_REUSE_RECENT_SCAN = "reuse_recent_scan"
        const val KEY_SCANNED = "scanned"
        const val KEY_ATTEMPTED = "attempted"
        const val KEY_UPLOADED = "uploaded"
        const val KEY_FAILED = "failed"
        const val KEY_INDEX_SAVED = "index_saved"
        const val KEY_ERROR_CODE = "error_code"
    }
}
