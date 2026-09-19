package lt.mredgariux.mediatos3.data.media

import lt.mredgariux.mediatos3.domain.model.MediaItem
import lt.mredgariux.mediatos3.domain.model.MediaType

object MediaMetadataMapper {
    fun map(
        id: Long, contentUri: String, displayName: String?, mimeType: String?, mediaType: MediaType,
        sizeBytes: Long, dateAddedEpochSec: Long?, dateModifiedEpochSec: Long,
        dateTakenEpochMs: Long?, relativePath: String?
    ) = MediaItem(
        mediaStoreId = id,
        contentUri = contentUri,
        filename = displayName?.takeIf(String::isNotBlank) ?: "media-$id",
        mimeType = mimeType?.takeIf(String::isNotBlank) ?: if (mediaType == MediaType.PHOTO) "image/*" else "video/*",
        mediaType = mediaType,
        sizeBytes = sizeBytes.coerceAtLeast(0),
        dateAddedEpochSec = dateAddedEpochSec,
        dateModifiedEpochSec = dateModifiedEpochSec,
        dateTakenEpochMs = dateTakenEpochMs,
        relativePath = relativePath
    )
}
