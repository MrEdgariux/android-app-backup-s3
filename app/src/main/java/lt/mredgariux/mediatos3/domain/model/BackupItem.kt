package lt.mredgariux.mediatos3.domain.model

enum class BackupStatus { PENDING, UPLOADING, UPLOADED, FAILED, MISSING_LOCAL }

data class BackupItem(
    val id: Long,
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
    val retryCount: Int,
    val lastErrorCode: String?,
    val lastErrorMessage: String?,
    val checksumSha256: String?,
    val remoteEtag: String?
)
