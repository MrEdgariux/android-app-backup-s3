package lt.mredgariux.mediatos3.gallery

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import lt.mredgariux.mediatos3.backup.IndexSnapshotPublisher
import lt.mredgariux.mediatos3.data.db.BackupItemDao
import lt.mredgariux.mediatos3.data.db.BackupItemEntity
import lt.mredgariux.mediatos3.data.storage.S3ObjectStorageClient
import lt.mredgariux.mediatos3.data.storage.MediaObjectVersion
import lt.mredgariux.mediatos3.domain.model.BackupStatus
import lt.mredgariux.mediatos3.domain.model.MediaType
import lt.mredgariux.mediatos3.domain.model.StorageConfig
import lt.mredgariux.mediatos3.domain.repository.SettingsRepository
import lt.mredgariux.mediatos3.security.CredentialStore

internal data class GallerySource(val uri: Uri, val temporaryFile: File? = null) {
    fun close() { temporaryFile?.delete() }
}

@Singleton
internal class BackupGallery @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val resolver: ContentResolver,
    private val dao: BackupItemDao,
    private val settings: SettingsRepository,
    private val credentials: CredentialStore,
    private val storage: S3ObjectStorageClient,
    private val snapshotPublisher: IndexSnapshotPublisher
) {
    val items = dao.observeBackedUpMedia()
    private val previews = Semaphore(3)
    private val previewDirectory by lazy {
        File(context.cacheDir, "gallery-previews").apply {
            mkdirs()
            listFiles()?.filter { it.isFile && it.name.startsWith("preview-") }?.forEach { it.delete() }
        }
    }
    private val thumbnails = object : LruCache<Pair<StorageConfig, BackupItemEntity>, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: Pair<StorageConfig, BackupItemEntity>, value: Bitmap): Int = value.allocationByteCount
    }

    suspend fun thumbnail(item: BackupItemEntity): Bitmap? = withContext(Dispatchers.IO) {
        val key = settings.current().storage to item
        thumbnails.get(key)?.let { return@withContext it }
        previews.withPermit {
            val local = localSource(item)
            // Remote video cards use a play icon so scrolling never downloads a video.
            val source = local ?: if (item.mediaType == MediaType.VIDEO) return@withPermit null else remoteSource(item)
            try {
                val bitmap = if (item.mediaType == MediaType.PHOTO) {
                    decodePhoto(source.uri, 384)
                } else if (Build.VERSION.SDK_INT >= 29) {
                    resolver.loadThumbnail(source.uri, android.util.Size(384, 384), null)
                } else {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, source.uri)
                        retriever.frameAtTime?.let { Bitmap.createScaledBitmap(it, 384, (it.height * 384 / it.width).coerceAtLeast(1), true) }
                    } finally {
                        retriever.release()
                    }
                }
                bitmap?.also { thumbnails.put(key, it) }
            } finally {
                source.close()
            }
        }
    }

    suspend fun open(item: BackupItemEntity): GallerySource =
        withContext(Dispatchers.IO) { localSource(item) } ?: remoteSource(item)

    suspend fun photo(source: GallerySource): Bitmap? = withContext(Dispatchers.IO) {
        decodePhoto(source.uri, 2560)
    }

    private fun decodePhoto(uri: Uri, maxDimension: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= 28) {
            val input = if (uri.scheme == ContentResolver.SCHEME_FILE) {
                ImageDecoder.createSource(File(checkNotNull(uri.path)))
            } else ImageDecoder.createSource(resolver, uri)
            return ImageDecoder.decodeBitmap(input) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > maxDimension) {
                    decoder.setTargetSize(
                        (info.size.width.toLong() * maxDimension / longest).toInt().coerceAtLeast(1),
                        (info.size.height.toLong() * maxDimension / longest).toInt().coerceAtLeast(1)
                    )
                }
            }
        }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        var sample = 1
        while (maxOf(options.outWidth, options.outHeight) / sample > maxDimension) sample *= 2
        options.inSampleSize = sample
        options.inJustDecodeBounds = false
        return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }

    private fun localSource(item: BackupItemEntity): GallerySource? {
        val uri = localUri(item) ?: return null
        return try {
            if (matchesLocalItem(uri, item) && resolver.openFileDescriptor(uri, "r")?.use { true } == true) GallerySource(uri) else null
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    private fun localUri(item: BackupItemEntity): Uri? =
        item.mediaUri?.let(Uri::parse) ?: item.mediaStoreId?.let { ContentUris.withAppendedId(collection(item), it) }

    private fun matchesLocalItem(uri: Uri, item: BackupItemEntity): Boolean =
        resolver.query(uri, arrayOf(MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED), null, null, null)
            ?.use { it.moveToFirst() && it.getLong(0) == item.sizeBytes && it.getLong(1) == item.dateModifiedEpochSec } == true

    private fun collection(item: BackupItemEntity) =
        if (item.mediaType == MediaType.PHOTO) MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        else MediaStore.Video.Media.EXTERNAL_CONTENT_URI

    private suspend fun remoteSource(item: BackupItemEntity): GallerySource {
        val temp = withContext(Dispatchers.IO) { File.createTempFile("preview-", ".media", previewDirectory) }
        try {
            val target = settings.current().storage
            storage.downloadMedia(target, credentials.load(), requireMediaKey(item), temp)
            check(temp.length() == item.sizeBytes) { "The downloaded file differs from the backup index" }
            return GallerySource(Uri.fromFile(temp), temp)
        } catch (failure: Throwable) {
            temp.delete()
            throw failure
        }
    }

    suspend fun restore(item: BackupItemEntity, destination: Uri? = null, preview: GallerySource? = null): Boolean =
        withContext(Dispatchers.IO) {
            val current = currentItem(item)
            if (localSource(current) != null) return@withContext false
            val downloaded = preview?.takeIf { it.temporaryFile?.isFile == true } ?: remoteSource(current)
            try {
                if (destination != null) {
                    copyTo(downloaded, destination)
                } else {
                    check(Build.VERSION.SDK_INT >= 29) { "Choose a destination for this file" }
                    restoreToMediaStore(current, downloaded)
                }
                true
            } finally {
                if (downloaded !== preview) downloaded.close()
            }
        }

    @androidx.annotation.RequiresApi(29)
    private suspend fun restoreToMediaStore(item: BackupItemEntity, source: GallerySource) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, safeFilename(item.filename))
            put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, if (item.mediaType == MediaType.PHOTO) "Pictures/MediaToS3" else "Movies/MediaToS3")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = checkNotNull(resolver.insert(collection(item), values)) { "Could not create the restored file" }
        try {
            copyTo(source, uri)
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            val id = ContentUris.parseId(uri)
            val modified = resolver.query(uri, arrayOf(MediaStore.MediaColumns.DATE_MODIFIED), null, null, null)
                ?.use { if (it.moveToFirst()) it.getLong(0) else null }
            dao.update(item.copy(
                mediaStoreKey = "${item.mediaType.name}:$id", mediaStoreId = id, mediaUri = uri.toString(),
                dateModifiedEpochSec = checkNotNull(modified), status = BackupStatus.UPLOADED,
                updatedAtEpochMs = System.currentTimeMillis()
            ))
        } catch (failure: Throwable) {
            resolver.delete(uri, null, null)
            throw failure
        }
    }

    private fun copyTo(source: GallerySource, destination: Uri) {
        val file = checkNotNull(source.temporaryFile)
        val output = checkNotNull(resolver.openOutputStream(destination, "w")) { "Could not open the restore destination" }
        output.use { stream -> file.inputStream().use { it.copyTo(stream) } }
    }

    suspend fun prepareDeletion(item: BackupItemEntity): DeletionTarget = withContext(Dispatchers.IO) {
        val current = currentItem(item)
        val config = settings.current().storage
        verifyRemoteObject(current, config)
        val local = localUri(current)?.takeIf { matchesLocalItem(it, current) }
        if (local == null && current.mediaStoreId != null) {
            val permission = when {
                Build.VERSION.SDK_INT < 33 -> Manifest.permission.READ_EXTERNAL_STORAGE
                current.mediaType == MediaType.PHOTO -> Manifest.permission.READ_MEDIA_IMAGES
                else -> Manifest.permission.READ_MEDIA_VIDEO
            }
            check(ContextCompat.checkSelfPermission(context, permission) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                "Allow full media access to verify whether the phone copy still exists."
            }
        }
        val versions = storage.listMediaVersions(config, credentials.load(), requireMediaKey(current))
        DeletionTarget(current, config, local, versions)
    }

    private suspend fun verifyRemoteObject(item: BackupItemEntity, config: StorageConfig) {
        val head = storage.headObject(config, credentials.load(), requireMediaKey(item))
        check(head == null || (head.size == item.sizeBytes && item.remoteEtag != null && item.remoteEtag == head.eTag)) {
            "The bucket object no longer matches this backup"
        }
    }

    suspend fun deleteLocal(target: DeletionTarget) = withContext(Dispatchers.IO) {
        target.localUri?.let { uri ->
            if (matchesLocalItem(uri, target.item)) {
                check(resolver.delete(uri, null, null) > 0) { "The phone copy could not be deleted" }
            }
        }
    }

    suspend fun deleteRemote(target: DeletionTarget): Boolean = withContext(Dispatchers.IO) {
        check(settings.current().storage == target.config) { "Storage settings changed. Open the item and try again." }
        val current = currentItem(target.item)
        val key = requireMediaKey(current)
        check(localUri(current)?.let { matchesLocalItem(it, current) } != true) { "The phone copy still exists" }
        verifyRemoteObject(current, target.config)
        storage.deleteMediaVersions(target.config, credentials.load(), key, target.versions)
        withContext(NonCancellable) { dao.removeBackup(current.id, key) }
        thumbnails.evictAll()
        try {
            snapshotPublisher.publish()
            true
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun currentItem(item: BackupItemEntity): BackupItemEntity =
        checkNotNull(dao.findById(item.id)?.takeIf { it.remoteKey == item.remoteKey }) { "This backup entry changed. Open it again." }

    private fun requireMediaKey(item: BackupItemEntity): String =
        checkNotNull(item.remoteKey?.takeIf { it.startsWith("media/photos/") || it.startsWith("media/videos/") }) {
            "This object is outside the app's media folders"
        }

    companion object {
        fun safeFilename(name: String) = name.substringAfterLast('/').substringAfterLast('\\').ifBlank { "restored-media" }
    }
}

internal data class DeletionTarget(
    val item: BackupItemEntity,
    val config: StorageConfig,
    val localUri: Uri?,
    val versions: List<MediaObjectVersion>
)
