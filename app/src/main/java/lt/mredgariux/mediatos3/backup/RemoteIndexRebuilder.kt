package lt.mredgariux.mediatos3.backup

import java.net.URLDecoder
import javax.inject.Inject
import javax.inject.Singleton
import lt.mredgariux.mediatos3.domain.model.MediaType
import lt.mredgariux.mediatos3.domain.model.PortableIndexRecordV1
import lt.mredgariux.mediatos3.domain.model.PortableIndexV1
import lt.mredgariux.mediatos3.domain.model.RemoteObject
import lt.mredgariux.mediatos3.domain.repository.ObjectStorageClient
import lt.mredgariux.mediatos3.domain.repository.SettingsRepository
import lt.mredgariux.mediatos3.security.CredentialStore

data class RemoteRebuildResult(val listedObjects: Int, val reconstructedRecords: Int, val snapshotKey: String)

@Singleton
class RemoteIndexRebuilder @Inject constructor(
    private val storage: ObjectStorageClient,
    private val settingsRepository: SettingsRepository,
    private val credentialStore: CredentialStore,
    private val importer: RemoteRecordImporter,
    private val snapshotPublisher: IndexSnapshotPublisher
) {
    suspend fun rebuild(): RemoteRebuildResult {
        val settings = settingsRepository.current()
        val credentials = credentialStore.load()
        val objects = listAllPages { token ->
            storage.listObjects(settings.storage, credentials, MEDIA_PREFIX, token)
        }
        val records = objects.mapNotNull { remote ->
            val head = storage.headObject(settings.storage, credentials, remote.key) ?: return@mapNotNull null
            val metadata = head.metadata
            val mediaType = metadata["media-type"]?.let { runCatching { MediaType.valueOf(it) }.getOrNull() }
                ?: when {
                    remote.key.startsWith("media/photos/") -> MediaType.PHOTO
                    remote.key.startsWith("media/videos/") -> MediaType.VIDEO
                    else -> null
                }
                ?: return@mapNotNull null
            val filename = metadata["original-filename"]?.let {
                runCatching { URLDecoder.decode(it, Charsets.UTF_8.name()) }.getOrNull()
            }.orEmpty().ifBlank { remote.key.substringAfterLast('_', remote.key.substringAfterLast('/')) }
            val size = metadata["original-size"]?.toLongOrNull() ?: head.size
            val modified = metadata["date-modified"]?.toLongOrNull()
                ?: remote.lastModified?.let { runCatching { UtcTimestamps.parse(it) / 1_000 }.getOrNull() }
                ?: 0L
            PortableIndexRecordV1(
                remoteKey = remote.key,
                filename = filename,
                mimeType = head.contentType ?: if (mediaType == MediaType.PHOTO) "image/*" else "video/*",
                mediaType = mediaType,
                sizeBytes = size,
                dateModifiedEpochSec = modified,
                dateTakenEpochMs = metadata["date-taken"]?.toLongOrNull(),
                uploadedAt = remote.lastModified?.takeIf { runCatching { UtcTimestamps.parse(it) }.isSuccess }
                    ?: UtcTimestamps.format(System.currentTimeMillis()),
                checksumSha256 = metadata["sha256"],
                remoteEtag = head.eTag ?: remote.eTag
            )
        }
        val rebuilt = PortableIndexV1(
            createdAt = UtcTimestamps.format(System.currentTimeMillis()),
            appVersion = "remote-rebuild",
            deviceId = settings.deviceId,
            deviceName = settings.deviceFriendlyName,
            records = records
        )
        val imported = importer.import(rebuilt)
        val snapshot = snapshotPublisher.publish()
        return RemoteRebuildResult(objects.size, imported, snapshot.historyKey)
    }

    private suspend fun listAllPages(load: suspend (String?) -> lt.mredgariux.mediatos3.domain.model.ObjectPage): List<RemoteObject> {
        val result = mutableListOf<RemoteObject>()
        var token: String? = null
        do {
            val page = load(token)
            result += page.objects.filter { it.key.startsWith(MEDIA_PREFIX) }
            token = page.nextContinuationToken
        } while (token != null)
        return result
    }

    companion object { const val MEDIA_PREFIX = "media/" }
}
