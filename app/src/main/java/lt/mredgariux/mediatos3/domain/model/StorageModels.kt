package lt.mredgariux.mediatos3.domain.model

data class StorageConfig(val endpoint: String = "", val region: String = "us-west-004", val bucket: String = "", val providerLabel: String = "Backblaze B2") {
    val isComplete: Boolean get() = endpoint.isNotBlank() && region.isNotBlank() && bucket.isNotBlank()
}

data class BackupSettings(
    val storage: StorageConfig = StorageConfig(), val deviceId: String, val deviceFriendlyName: String,
    val backupPhotos: Boolean = true, val backupVideos: Boolean = true, val automaticBackup: Boolean = false,
    val unmeteredOnly: Boolean = true, val chargingOnly: Boolean = false, val metadataHistoryRetention: Int = 10,
    val lastMediaBackupEpochMs: Long? = null, val lastIndexSnapshotEpochMs: Long? = null,
    val onboardingComplete: Boolean = false
)

data class Credentials(val accessKey: String, val secretKey: String) { val isComplete: Boolean get() = accessKey.isNotBlank() && secretKey.isNotBlank() }

enum class StorageErrorCategory(val retryable: Boolean) {
    NETWORK_UNAVAILABLE(true), TIMEOUT(true), SERVICE_UNAVAILABLE(true), UNAUTHORIZED(false), ACCESS_DENIED(false),
    BUCKET_NOT_FOUND(false), INVALID_ENDPOINT(false), OBJECT_NOT_FOUND(false), MEDIA_PERMISSION(false),
    LOCAL_MEDIA_MISSING(false), UNSUPPORTED_CONFIGURATION(false), UNKNOWN(false)
}

class StorageException(val category: StorageErrorCategory, message: String, cause: Throwable? = null) : Exception(message, cause)
data class StorageTestResult(val success: Boolean, val message: String)
data class UploadResult(val eTag: String?, val checksum: String? = null)
data class DownloadResult(val bytes: ByteArray, val metadata: Map<String, String>)
data class ObjectHead(val key: String, val size: Long, val contentType: String?, val eTag: String?, val metadata: Map<String, String>)
data class RemoteObject(val key: String, val size: Long, val lastModified: String?, val eTag: String?)
data class ObjectPage(val objects: List<RemoteObject>, val nextContinuationToken: String?)
