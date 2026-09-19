package lt.mredgariux.mediatos3.data.media

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lt.mredgariux.mediatos3.domain.model.MediaItem
import lt.mredgariux.mediatos3.domain.model.MediaType
import lt.mredgariux.mediatos3.domain.repository.MediaRepository

class MediaStoreRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : MediaRepository {
    override suspend fun discoverMedia(includePhotos: Boolean, includeVideos: Boolean): List<MediaItem> = withContext(Dispatchers.IO) {
        buildList {
            if (includePhotos) addAll(query(MediaType.PHOTO))
            if (includeVideos) addAll(query(MediaType.VIDEO))
        }
    }

    private fun query(type: MediaType): List<MediaItem> {
        val collection = if (type == MediaType.PHOTO) MediaStore.Images.Media.EXTERNAL_CONTENT_URI else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val dateTaken = if (type == MediaType.PHOTO) MediaStore.Images.ImageColumns.DATE_TAKEN else MediaStore.Video.VideoColumns.DATE_TAKEN
        val projection = arrayOf(
            MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE, MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.DATE_MODIFIED,
            dateTaken, MediaStore.MediaColumns.RELATIVE_PATH
        )
        return buildList {
            context.contentResolver.query(collection, projection, null, null, "${MediaStore.MediaColumns.DATE_ADDED} ASC")?.use { cursor ->
                val id = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val name = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val mime = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val size = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val added = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                val modified = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                val taken = cursor.getColumnIndex(dateTaken)
                val path = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(id)
                    add(MediaMetadataMapper.map(
                        mediaId, ContentUris.withAppendedId(collection, mediaId).toString(), cursor.getString(name), cursor.getString(mime), type,
                        cursor.getLong(size), if (cursor.isNull(added)) null else cursor.getLong(added), cursor.getLong(modified),
                        if (taken < 0 || cursor.isNull(taken)) null else cursor.getLong(taken), if (path < 0 || cursor.isNull(path)) null else cursor.getString(path)
                    ))
                }
            }
        }
    }
}
