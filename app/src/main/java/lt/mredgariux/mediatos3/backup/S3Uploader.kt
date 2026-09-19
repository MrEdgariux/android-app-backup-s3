package lt.mredgariux.mediatos3.backup

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.net.Uri
import java.io.FileNotFoundException
import java.net.URLEncoder
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lt.mredgariux.mediatos3.domain.model.MediaItem
import lt.mredgariux.mediatos3.domain.model.StorageErrorCategory
import lt.mredgariux.mediatos3.domain.model.StorageException
import lt.mredgariux.mediatos3.domain.model.UploadResult
import lt.mredgariux.mediatos3.domain.repository.ObjectStorageClient
import lt.mredgariux.mediatos3.domain.repository.SettingsRepository
import lt.mredgariux.mediatos3.security.CredentialStore

data class MediaUploadResult(val remoteKey: String, val upload: UploadResult)

interface MediaUploader {
    suspend fun upload(item: MediaItem): MediaUploadResult
}

class S3Uploader @Inject constructor(
    private val contentResolver: ContentResolver,
    private val storageClient: ObjectStorageClient,
    private val settingsRepository: SettingsRepository,
    private val credentialStore: CredentialStore
) : MediaUploader {
    // ObjectStorageClient owns and closes every stream returned by bodyProvider.
    @SuppressLint("Recycle")
    override suspend fun upload(item: MediaItem): MediaUploadResult = withContext(Dispatchers.IO) {
        val settings = settingsRepository.current()
        val credentials = credentialStore.load()
        val uri = Uri.parse(item.contentUri)
        val key = RemoteKeyGenerator.generate(item, settings.deviceId)
        val metadata = mapOf(
            "app-format-version" to "1",
            "device-id" to settings.deviceId,
            "original-filename" to URLEncoder.encode(item.filename, Charsets.UTF_8.name()),
            "media-type" to item.mediaType.name,
            "original-size" to item.sizeBytes.toString(),
            "date-modified" to item.dateModifiedEpochSec.toString(),
            "date-taken" to (item.dateTakenEpochMs?.toString() ?: "")
        )
        val result = storageClient.uploadObject(
            config = settings.storage,
            credentials = credentials,
            key = key,
            contentLength = item.sizeBytes,
            contentType = item.mimeType,
            metadata = metadata
        ) {
            try {
                contentResolver.openInputStream(uri)
                    ?: throw StorageException(StorageErrorCategory.LOCAL_MEDIA_MISSING, "The local media file is no longer available; rescan to update its status")
            } catch (error: FileNotFoundException) {
                throw StorageException(StorageErrorCategory.LOCAL_MEDIA_MISSING, "The local media file disappeared before upload", error)
            } catch (error: SecurityException) {
                throw StorageException(StorageErrorCategory.MEDIA_PERMISSION, "Media permission is missing or was revoked", error)
            }
        }
        val verified = storageClient.headObject(settings.storage, credentials, key)
            ?: throw StorageException(StorageErrorCategory.OBJECT_NOT_FOUND, "Upload completed but the remote object could not be verified")
        if (verified.size != item.sizeBytes) {
            throw StorageException(StorageErrorCategory.UNKNOWN, "Remote object size verification failed")
        }
        if (!verified.contentType.equals(item.mimeType, ignoreCase = true)) {
            throw StorageException(StorageErrorCategory.UNKNOWN, "Remote object content type verification failed")
        }
        MediaUploadResult(key, result)
    }
}
