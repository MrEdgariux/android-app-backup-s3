package lt.mredgariux.mediatos3.backup

import java.net.URLDecoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import lt.mredgariux.mediatos3.domain.model.*
import lt.mredgariux.mediatos3.domain.repository.ObjectStorageClient
import lt.mredgariux.mediatos3.domain.repository.SettingsRepository
import lt.mredgariux.mediatos3.security.CredentialStore

data class DeviceNamespace(
    val deviceId: String,
    val friendlyName: String,
    val latestSnapshotTime: String?
)

data class RestoreResult(
    val importedRecords: Int,
    val snapshotKey: String,
    val usedHistoryFallback: Boolean
)

class RestoreFailedException(message: String, cause: Throwable? = null) : IllegalStateException(message, cause)

@Singleton
class RestoreManager @Inject constructor(
    private val storage: ObjectStorageClient,
    private val settingsRepository: SettingsRepository,
    private val credentialStore: CredentialStore,
    private val importer: IndexImporter,
    private val scanner: BackupScanner
) {
    private val discoveryMutex = Mutex()
    private var cachedDiscovery: Pair<StorageConfig, List<DeviceNamespace>>? = null

    suspend fun discoverDevices(forceRefresh: Boolean = false): List<DeviceNamespace> = discoveryMutex.withLock {
        val settings = settingsRepository.current()
        if (!forceRefresh) {
            cachedDiscovery?.takeIf { it.first == settings.storage }?.let { return@withLock it.second }
        }
        val devices = listDeviceNamespaces(settings.storage)
        cachedDiscovery = settings.storage to devices
        devices
    }

    private suspend fun listDeviceNamespaces(config: StorageConfig): List<DeviceNamespace> {
        val credentials = credentialStore.load()
        val prefix = "app-metadata/devices/"
        val grouped = listAll(config, credentials, prefix)
            .mapNotNull { remote ->
                val relative = remote.key.removePrefix(prefix)
                val deviceId = relative.substringBefore('/').takeIf { it.isNotBlank() && relative.contains('/') }
                deviceId?.let { it to remote }
            }
            .groupBy({ it.first }, { it.second })

        return grouped.map { (deviceId, objects) ->
            val latestKey = "$prefix$deviceId/latest.json.gz"
            val descriptorKey = objects.firstOrNull { it.key == latestKey }?.key
                ?: objects.filter { it.key.contains("/history/") }.maxByOrNull { it.key }?.key
            val head = descriptorKey?.let { runCatching { storage.headObject(config, credentials, it) }.getOrNull() }
            val friendly = head?.metadata?.get("device-name")?.let {
                runCatching { URLDecoder.decode(it, Charsets.UTF_8.name()) }.getOrNull()
            }.orEmpty().ifBlank { deviceId }
            DeviceNamespace(deviceId, friendly, objects.mapNotNull { it.lastModified }.maxOrNull())
        }.sortedByDescending { it.latestSnapshotTime }
    }

    suspend fun restore(deviceId: String): RestoreResult {
        val settings = settingsRepository.current()
        val credentials = credentialStore.load()
        val base = "app-metadata/devices/$deviceId"
        val objects = listAll(settings.storage, credentials, "$base/")
        val latest = "$base/latest.json.gz"
        val history = objects.filter { it.key.startsWith("$base/history/") }.sortedByDescending { it.key }.map { it.key }
        val candidates = buildList {
            if (objects.any { it.key == latest }) add(latest)
            addAll(history)
        }.distinct()
        if (candidates.isEmpty()) throw RestoreFailedException("No recovery index snapshots were found for this device")

        var lastFailure: Throwable? = null
        candidates.forEach { key ->
            try {
                val downloaded = storage.downloadObject(settings.storage, credentials, key)
                val expectedChecksum = downloaded.metadata["sha256"]
                    ?: throw IllegalArgumentException("Snapshot has no integrity checksum")
                IndexCodec.verify(downloaded.bytes, expectedChecksum)
                val index = IndexCodec.decode(downloaded.bytes)
                require(index.deviceId == deviceId) { "Snapshot device namespace does not match its contents" }
                val imported = importer.import(index)
                scanner.scan()
                return RestoreResult(imported, key, key != latest)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                lastFailure = failure
            }
        }
        val detail = lastFailure?.message?.takeIf { it.isNotBlank() } ?: "unknown validation failure"
        throw RestoreFailedException("No valid recovery index snapshot was found: $detail", lastFailure)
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
