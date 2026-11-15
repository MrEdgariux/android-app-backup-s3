package lt.mredgariux.mediatos3.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface BackupItemDao {
    @Query("SELECT * FROM backup_items WHERE mediaStoreKey = :key LIMIT 1")
    suspend fun findByMediaStoreKey(key: String): BackupItemEntity?

    @Query("SELECT * FROM backup_items WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): BackupItemEntity?

    @Query("SELECT * FROM backup_items WHERE remoteKey = :remoteKey LIMIT 1")
    suspend fun findByRemoteKey(remoteKey: String): BackupItemEntity?

    @Query("SELECT * FROM backup_items WHERE filename = :filename AND mediaType = :mediaType AND sizeBytes = :sizeBytes AND dateModifiedEpochSec = :dateModified LIMIT 1")
    suspend fun findMetadataMatch(filename: String, mediaType: String, sizeBytes: Long, dateModified: Long): BackupItemEntity?

    @Query("SELECT * FROM backup_items WHERE mediaStoreKey IS NULL AND status = 'UPLOADED' AND filename = :filename AND mediaType = :mediaType AND sizeBytes = :sizeBytes AND dateModifiedEpochSec = :dateModified LIMIT 1")
    suspend fun findRecoveredMatch(filename: String, mediaType: String, sizeBytes: Long, dateModified: Long): BackupItemEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: BackupItemEntity): Long

    @Update
    suspend fun update(item: BackupItemEntity)

    @Query("SELECT * FROM backup_items WHERE (status = 'PENDING' OR (status = 'FAILED' AND lastErrorRetryable = 1)) AND ((mediaType = 'PHOTO' AND :includePhotos = 1) OR (mediaType = 'VIDEO' AND :includeVideos = 1)) ORDER BY dateAddedEpochSec, id")
    suspend fun queuedForUpload(includePhotos: Boolean, includeVideos: Boolean): List<BackupItemEntity>

    @Query("SELECT * FROM backup_items WHERE status IN ('UPLOADED', 'MISSING_LOCAL') AND remoteKey IS NOT NULL ORDER BY remoteKey")
    suspend fun uploaded(): List<BackupItemEntity>

    @Query("SELECT * FROM backup_items WHERE remoteKey IS NOT NULL AND status IN ('UPLOADED', 'MISSING_LOCAL') ORDER BY uploadedAtEpochMs DESC, id DESC")
    fun observeBackedUpMedia(): Flow<List<BackupItemEntity>>

    @Query("DELETE FROM backup_items WHERE id = :id AND remoteKey = :remoteKey")
    suspend fun removeBackup(id: Long, remoteKey: String)

    @Query("UPDATE backup_items SET status = 'UPLOADING', updatedAtEpochMs = :now WHERE id = :id AND (status = 'PENDING' OR (status = 'FAILED' AND lastErrorRetryable = 1))")
    suspend fun claimForUpload(id: Long, now: Long): Int

    @Query("UPDATE backup_items SET status = 'UPLOADED', remoteKey = :remoteKey, uploadedAtEpochMs = :uploadedAt, remoteEtag = :etag, checksumSha256 = :checksum, lastErrorCode = NULL, lastErrorMessage = NULL, lastErrorRetryable = 0, updatedAtEpochMs = :uploadedAt WHERE id = :id")
    suspend fun markUploaded(id: Long, remoteKey: String, uploadedAt: Long, etag: String?, checksum: String?)

    @Query("UPDATE backup_items SET status = 'FAILED', retryCount = retryCount + 1, lastErrorCode = :code, lastErrorMessage = :message, lastErrorRetryable = :retryable, updatedAtEpochMs = :now WHERE id = :id")
    suspend fun markFailed(id: Long, code: String, message: String, retryable: Boolean, now: Long)

    @Query("UPDATE backup_items SET status = 'PENDING', updatedAtEpochMs = :now WHERE status = 'UPLOADING'")
    suspend fun resetInterruptedUploads(now: Long)

    @Query("UPDATE backup_items SET status = 'MISSING_LOCAL', mediaUri = NULL, updatedAtEpochMs = :now WHERE mediaStoreKey IS NOT NULL AND mediaStoreKey NOT IN (:seenKeys)")
    suspend fun markMissingExcept(seenKeys: List<String>, now: Long)

    @Query("UPDATE backup_items SET status = 'MISSING_LOCAL', mediaUri = NULL, updatedAtEpochMs = :now WHERE mediaStoreKey IS NOT NULL")
    suspend fun markAllMissing(now: Long)

    @Query("SELECT COALESCE(SUM(CASE WHEN mediaType = 'PHOTO' AND status != 'MISSING_LOCAL' THEN 1 ELSE 0 END), 0) AS photos, COALESCE(SUM(CASE WHEN mediaType = 'VIDEO' AND status != 'MISSING_LOCAL' THEN 1 ELSE 0 END), 0) AS videos, COALESCE(SUM(CASE WHEN status = 'UPLOADED' THEN 1 ELSE 0 END), 0) AS uploaded, COALESCE(SUM(CASE WHEN status = 'PENDING' OR status = 'UPLOADING' THEN 1 ELSE 0 END), 0) AS pending, COALESCE(SUM(CASE WHEN status = 'FAILED' THEN 1 ELSE 0 END), 0) AS failed, COALESCE(SUM(CASE WHEN status = 'MISSING_LOCAL' THEN 1 ELSE 0 END), 0) AS missingLocal, COALESCE(SUM(CASE WHEN status = 'PENDING' OR (status = 'FAILED' AND lastErrorRetryable = 1) THEN 1 ELSE 0 END), 0) AS actionable FROM backup_items")
    fun observeOverview(): Flow<BackupOverview>

    @Query("SELECT COUNT(*) FROM backup_items")
    suspend fun count(): Int
}
