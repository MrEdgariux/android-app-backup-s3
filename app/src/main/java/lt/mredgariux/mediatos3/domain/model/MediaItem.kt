package lt.mredgariux.mediatos3.domain.model

enum class MediaType { PHOTO, VIDEO }

data class MediaItem(
    val mediaStoreId: Long,
    val contentUri: String,
    val filename: String,
    val mimeType: String,
    val mediaType: MediaType,
    val sizeBytes: Long,
    val dateAddedEpochSec: Long?,
    val dateModifiedEpochSec: Long,
    val dateTakenEpochMs: Long?,
    val relativePath: String?
) {
    val localIdentity: String get() = "${mediaType.name}:$mediaStoreId:$sizeBytes:$dateModifiedEpochSec"
}
