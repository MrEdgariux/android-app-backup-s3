package lt.mredgariux.mediatos3.backup

import android.os.SystemClock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import lt.mredgariux.mediatos3.data.db.*
import lt.mredgariux.mediatos3.domain.model.BackupStatus
import lt.mredgariux.mediatos3.domain.repository.MediaRepository

@Singleton
class BackupScanner @Inject constructor(
    private val mediaRepository: MediaRepository,
    private val dao: BackupItemDao
) {
    private data class ScanResult(val completedAtMs: Long, val count: Int)

    private val scanMutex = Mutex()
    private var lastScan: ScanResult? = null

    suspend fun scan(reuseRecent: Boolean = false): Int = scanMutex.withLock {
        if (reuseRecent) {
            lastScan?.takeIf { SystemClock.elapsedRealtime() - it.completedAtMs < RECENT_SCAN_MS }
                ?.let { return@withLock it.count }
        }
        lastScan = null
        reconcile().also { lastScan = ScanResult(SystemClock.elapsedRealtime(), it) }
    }

    private suspend fun reconcile(): Int {
        val discovered = mediaRepository.discoverMedia(includePhotos = true, includeVideos = true)
        val now = System.currentTimeMillis()
        discovered.forEach { media ->
            val key = media.mediaStoreKey()
            val existing = dao.findByMediaStoreKey(key)
            if (existing == null) {
                val recovered = dao.findRecoveredMatch(media.filename, media.mediaType.name, media.sizeBytes, media.dateModifiedEpochSec)
                if (recovered == null) {
                    dao.insert(media.toEntity(now))
                } else {
                    dao.update(recovered.copy(
                        mediaStoreKey = key, mediaStoreId = media.mediaStoreId, mediaUri = media.contentUri,
                        filename = media.filename, mimeType = media.mimeType, mediaType = media.mediaType,
                        dateAddedEpochSec = media.dateAddedEpochSec, dateTakenEpochMs = media.dateTakenEpochMs,
                        relativePath = media.relativePath, updatedAtEpochMs = now
                    ))
                }
            } else {
                val changed = existing.sizeBytes != media.sizeBytes || existing.dateModifiedEpochSec != media.dateModifiedEpochSec
                val restoredStatus = when {
                    changed -> BackupStatus.PENDING
                    existing.status == BackupStatus.MISSING_LOCAL && existing.remoteKey != null -> BackupStatus.UPLOADED
                    existing.status == BackupStatus.MISSING_LOCAL -> BackupStatus.PENDING
                    else -> existing.status
                }
                dao.update(existing.copy(
                    mediaStoreId = media.mediaStoreId, mediaUri = media.contentUri, filename = media.filename,
                    mimeType = media.mimeType, mediaType = media.mediaType, sizeBytes = media.sizeBytes,
                    dateAddedEpochSec = media.dateAddedEpochSec, dateModifiedEpochSec = media.dateModifiedEpochSec,
                    dateTakenEpochMs = media.dateTakenEpochMs, relativePath = media.relativePath,
                    remoteKey = if (changed) null else existing.remoteKey,
                    status = restoredStatus,
                    uploadedAtEpochMs = if (changed) null else existing.uploadedAtEpochMs,
                    retryCount = if (changed) 0 else existing.retryCount,
                    lastErrorCode = if (changed) null else existing.lastErrorCode,
                    lastErrorMessage = if (changed) null else existing.lastErrorMessage,
                    lastErrorRetryable = if (changed) false else existing.lastErrorRetryable,
                    checksumSha256 = if (changed) null else existing.checksumSha256,
                    remoteEtag = if (changed) null else existing.remoteEtag,
                    updatedAtEpochMs = now
                ))
            }
        }
        val keys = discovered.map { it.mediaStoreKey() }
        if (keys.isEmpty()) dao.markAllMissing(now) else dao.markMissingExcept(keys, now)
        return discovered.size
    }

    private companion object {
        const val RECENT_SCAN_MS = 2 * 60 * 1000L
    }
}
