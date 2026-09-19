package lt.mredgariux.mediatos3.domain.repository

import lt.mredgariux.mediatos3.domain.model.MediaItem

interface MediaRepository {
    suspend fun discoverMedia(includePhotos: Boolean = true, includeVideos: Boolean = true): List<MediaItem>
}
