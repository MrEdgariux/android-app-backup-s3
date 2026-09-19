package lt.mredgariux.mediatos3.backup

import androidx.room.withTransaction
import javax.inject.Inject
import lt.mredgariux.mediatos3.data.db.AppDatabase
import lt.mredgariux.mediatos3.data.db.BackupItemDao
import lt.mredgariux.mediatos3.data.db.BackupItemEntity
import lt.mredgariux.mediatos3.domain.model.*

interface RemoteRecordImporter {
    suspend fun import(index: PortableIndexV1): Int
}

class IndexImporter @Inject constructor(
    private val database: AppDatabase,
    private val dao: BackupItemDao
) : RemoteRecordImporter {
    override suspend fun import(index: PortableIndexV1): Int {
        if (index.formatVersion != PortableIndexV1.FORMAT_VERSION) throw UnsupportedIndexVersionException(index.formatVersion)
        val now = System.currentTimeMillis()
        database.withTransaction {
            index.records.forEach { record ->
                val existing = dao.findByRemoteKey(record.remoteKey)
                    ?: dao.findMetadataMatch(record.filename, record.mediaType.name, record.sizeBytes, record.dateModifiedEpochSec)
                val uploadedAt = UtcTimestamps.parse(record.uploadedAt)
                if (existing == null) {
                    dao.insert(BackupItemEntity(
                        mediaStoreKey = null, mediaStoreId = null, mediaUri = null,
                        filename = record.filename, mimeType = record.mimeType, mediaType = record.mediaType,
                        sizeBytes = record.sizeBytes, dateAddedEpochSec = null,
                        dateModifiedEpochSec = record.dateModifiedEpochSec, dateTakenEpochMs = record.dateTakenEpochMs,
                        relativePath = null, remoteKey = record.remoteKey, status = BackupStatus.UPLOADED,
                        uploadedAtEpochMs = uploadedAt, checksumSha256 = record.checksumSha256,
                        remoteEtag = record.remoteEtag, createdAtEpochMs = now, updatedAtEpochMs = now
                    ))
                } else {
                    dao.update(existing.copy(
                        filename = record.filename, mimeType = record.mimeType, mediaType = record.mediaType,
                        sizeBytes = record.sizeBytes, dateModifiedEpochSec = record.dateModifiedEpochSec,
                        dateTakenEpochMs = record.dateTakenEpochMs, remoteKey = record.remoteKey,
                        status = BackupStatus.UPLOADED, uploadedAtEpochMs = uploadedAt,
                        retryCount = 0, lastErrorCode = null, lastErrorMessage = null,
                        lastErrorRetryable = false, checksumSha256 = record.checksumSha256,
                        remoteEtag = record.remoteEtag, updatedAtEpochMs = now
                    ))
                }
            }
        }
        return index.records.size
    }
}
