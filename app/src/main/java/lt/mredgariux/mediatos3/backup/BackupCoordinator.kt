package lt.mredgariux.mediatos3.backup

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import lt.mredgariux.mediatos3.data.db.BackupItemDao
import lt.mredgariux.mediatos3.data.db.toMediaItem
import lt.mredgariux.mediatos3.domain.repository.SettingsRepository

data class BackupProgress(
    val running: Boolean = false,
    val status: String = "Idle",
    val currentItem: String? = null,
    val completed: Int = 0,
    val total: Int = 0
)

data class BackupRunResult(
    val scanned: Int,
    val attempted: Int,
    val succeeded: Int,
    val failed: Int,
    val retryableFailures: Int,
    val permanentFailures: Int,
    val snapshotPublished: Boolean,
    val snapshotError: String? = null
)

@Singleton
class BackupCoordinator @Inject constructor(
    private val scanner: BackupScanner,
    private val dao: BackupItemDao,
    private val uploader: MediaUploader,
    private val settingsRepository: SettingsRepository,
    private val snapshotPublisher: IndexSnapshotPublisher
) {
    private val mutex = Mutex()
    private val mutableProgress = MutableStateFlow(BackupProgress())
    val progress: StateFlow<BackupProgress> = mutableProgress.asStateFlow()

    suspend fun runManual(reuseRecentScan: Boolean = true): BackupRunResult = mutex.withLock {
        mutableProgress.value = BackupProgress(true, "Preparing backup")
        dao.resetInterruptedUploads(System.currentTimeMillis())
        val settings = settingsRepository.current()
        val scanned = scanner.scan(reuseRecent = reuseRecentScan)
        val queue = dao.queuedForUpload(settings.backupPhotos, settings.backupVideos)
        var succeeded = 0
        var failed = 0
        var retryableFailures = 0
        var permanentFailures = 0
        queue.forEachIndexed { index, queued ->
            val media = queued.toMediaItem()
            if (media == null || dao.claimForUpload(queued.id, System.currentTimeMillis()) == 0) return@forEachIndexed
            mutableProgress.value = BackupProgress(true, "Uploading", queued.filename, index, queue.size)
            try {
                val result = uploader.upload(media)
                dao.markUploaded(queued.id, result.remoteKey, System.currentTimeMillis(), result.upload.eTag, result.upload.checksum)
                succeeded++
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                val failure = RetryClassifier.classify(error)
                dao.markFailed(queued.id, failure.code, failure.safeMessage, failure.retryable, System.currentTimeMillis())
                failed++
                if (failure.retryable) retryableFailures++ else permanentFailures++
            }
            mutableProgress.value = BackupProgress(true, "Uploading", queued.filename, index + 1, queue.size)
        }
        if (succeeded > 0) settingsRepository.updateLastMediaBackup(System.currentTimeMillis())
        var snapshotPublished = false
        var snapshotError: String? = null
        if (succeeded > 0) {
            mutableProgress.value = BackupProgress(true, "Publishing recovery index", completed = queue.size, total = queue.size)
            runCatching { snapshotPublisher.publish() }
                .onSuccess { snapshotPublished = true }
                .onFailure { snapshotError = it.message ?: "Recovery index publication failed" }
        }
        val result = BackupRunResult(scanned, queue.size, succeeded, failed, retryableFailures, permanentFailures, snapshotPublished, snapshotError)
        val terminalStatus = when {
            snapshotError != null -> "Media backed up; recovery index failed"
            failed > 0 -> "Completed with $failed failure(s)"
            else -> "Backup complete"
        }
        mutableProgress.value = BackupProgress(false, terminalStatus, completed = queue.size, total = queue.size)
        result
    }
}
