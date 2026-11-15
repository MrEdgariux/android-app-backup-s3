package lt.mredgariux.mediatos3.backup

import java.io.ByteArrayInputStream
import java.net.URLEncoder
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import lt.mredgariux.mediatos3.domain.model.*
import lt.mredgariux.mediatos3.domain.repository.ObjectStorageClient
import lt.mredgariux.mediatos3.domain.repository.SettingsRepository
import lt.mredgariux.mediatos3.security.CredentialStore

data class SnapshotPublishResult(val historyKey: String, val recordCount: Int, val checksumSha256: String)

interface IndexSnapshotPublisher {
    suspend fun publish(): SnapshotPublishResult
}

@Singleton
class IndexSnapshotManager @Inject constructor(
    private val exporter: IndexExporter,
    private val storage: ObjectStorageClient,
    private val settingsRepository: SettingsRepository,
    private val credentialStore: CredentialStore
) : IndexSnapshotPublisher {
    private val publishMutex = Mutex()

    override suspend fun publish(): SnapshotPublishResult = publishMutex.withLock {
        val settings = settingsRepository.current()
        val credentials = credentialStore.load()
        val index = exporter.export(settings)
        val compressed = IndexCodec.encode(index)
        val checksum = IndexCodec.sha256(compressed)
        val base = "app-metadata/devices/${settings.deviceId}"
        val historyKey = "$base/history/${System.currentTimeMillis()}-${UUID.randomUUID()}.json.gz"
        val metadata = mapOf(
            "sha256" to checksum,
            "format-version" to PortableIndexV1.FORMAT_VERSION.toString(),
            "record-count" to index.records.size.toString(),
            "device-name" to URLEncoder.encode(settings.deviceFriendlyName, Charsets.UTF_8.name())
        )

        upload(settings.storage, credentials, historyKey, compressed, metadata)
        val verified = requireNotNull(storage.headObject(settings.storage, credentials, historyKey)) { "Uploaded history snapshot could not be verified" }
        require(verified.size == compressed.size.toLong()) { "Uploaded history snapshot size mismatch" }
        require(verified.metadata["sha256"].equals(checksum, ignoreCase = true)) { "Uploaded history snapshot checksum metadata mismatch" }

        upload(settings.storage, credentials, "$base/latest.json.gz", compressed, metadata)
        enforceRetention(settings, credentials, "$base/history/", historyKey)
        settingsRepository.updateLastIndexSnapshot(System.currentTimeMillis())
        SnapshotPublishResult(historyKey, index.records.size, checksum)
    }

    private suspend fun upload(config: StorageConfig, credentials: Credentials, key: String, bytes: ByteArray, metadata: Map<String, String>) {
        storage.uploadObject(config, credentials, key, bytes.size.toLong(), "application/gzip", metadata) { ByteArrayInputStream(bytes) }
    }

    private suspend fun enforceRetention(settings: BackupSettings, credentials: Credentials, prefix: String, newestKnownGoodKey: String) {
        val history = listAll(settings.storage, credentials, prefix).sortedByDescending { it.key }
        val retention = settings.metadataHistoryRetention.coerceAtLeast(2)
        val keep = linkedSetOf(newestKnownGoodKey)
        history.forEach { if (keep.size < retention) keep += it.key }
        history.filterNot { it.key in keep }.forEach {
            storage.deleteObject(settings.storage, credentials, it.key)
        }
    }

    private suspend fun listAll(config: StorageConfig, credentials: Credentials, prefix: String): List<RemoteObject> {
        val result = mutableListOf<RemoteObject>()
        var token: String? = null
        do {
            val page = storage.listObjects(config, credentials, prefix, token)
            result += page.objects
            token = page.nextContinuationToken
        } while (token != null)
        return result
    }
}
