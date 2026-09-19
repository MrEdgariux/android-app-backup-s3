package lt.mredgariux.mediatos3.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import lt.mredgariux.mediatos3.domain.model.*

@Entity(
    tableName = "backup_items",
    indices = [
        Index(value = ["mediaStoreKey"], unique = true),
        Index(value = ["status"]),
        Index(value = ["remoteKey"], unique = true)
    ]
)
data class BackupItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mediaStoreKey: String?,
    val mediaStoreId: Long?,
    val mediaUri: String?,
    val filename: String,
    val mimeType: String,
    val mediaType: MediaType,
    val sizeBytes: Long,
    val dateAddedEpochSec: Long?,
    val dateModifiedEpochSec: Long,
    val dateTakenEpochMs: Long?,
    val relativePath: String?,
    val remoteKey: String?,
    val status: BackupStatus,
    val uploadedAtEpochMs: Long?,
    val retryCount: Int = 0,
    val lastErrorCode: String? = null,
    val lastErrorMessage: String? = null,
    val lastErrorRetryable: Boolean = false,
    val checksumSha256: String? = null,
    val remoteEtag: String? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

fun MediaItem.mediaStoreKey(): String = "${mediaType.name}:$mediaStoreId"

fun MediaItem.toEntity(now: Long): BackupItemEntity = BackupItemEntity(
    mediaStoreKey = mediaStoreKey(), mediaStoreId = mediaStoreId, mediaUri = contentUri,
    filename = filename, mimeType = mimeType, mediaType = mediaType, sizeBytes = sizeBytes,
    dateAddedEpochSec = dateAddedEpochSec, dateModifiedEpochSec = dateModifiedEpochSec,
    dateTakenEpochMs = dateTakenEpochMs, relativePath = relativePath, remoteKey = null,
    status = BackupStatus.PENDING, uploadedAtEpochMs = null,
    createdAtEpochMs = now, updatedAtEpochMs = now
)

fun BackupItemEntity.toDomain() = BackupItem(
    id, mediaStoreKey, mediaStoreId, mediaUri, filename, mimeType, mediaType, sizeBytes,
    dateAddedEpochSec, dateModifiedEpochSec, dateTakenEpochMs, relativePath, remoteKey,
    status, uploadedAtEpochMs, retryCount, lastErrorCode, lastErrorMessage, checksumSha256, remoteEtag
)

fun BackupItemEntity.toMediaItem(): MediaItem? {
    val storeId = mediaStoreId ?: return null
    val uri = mediaUri ?: return null
    return MediaItem(storeId, uri, filename, mimeType, mediaType, sizeBytes, dateAddedEpochSec, dateModifiedEpochSec, dateTakenEpochMs, relativePath)
}

data class BackupOverview(
    val photos: Long,
    val videos: Long,
    val uploaded: Long,
    val pending: Long,
    val failed: Long,
    val missingLocal: Long,
    val actionable: Long
)
