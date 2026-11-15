package lt.mredgariux.mediatos3.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.InputStream
import java.net.URLEncoder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import lt.mredgariux.mediatos3.backup.*
import lt.mredgariux.mediatos3.domain.model.*
import lt.mredgariux.mediatos3.domain.repository.*
import lt.mredgariux.mediatos3.security.CredentialStore

@RunWith(AndroidJUnit4::class)
class IndexRecoveryIntegrationTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var dao: BackupItemDao
    private lateinit var credentials: CredentialStore

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        dao = database.backupItemDao()
        credentials = CredentialStore(context).also { it.save(Credentials("access", "secret")) }
    }

    @After fun tearDown() { credentials.clear(); database.close() }

    @Test fun snapshotPublishesHistoryBeforeLatestAndRetainsNewestTen() = runTest {
        val item = recoveryMedia(1)
        val id = dao.insert(item.toEntity(1))
        dao.claimForUpload(id, 2)
        dao.markUploaded(id, "media/photos/2026/09/one.jpg", 3, "etag", "content-checksum")
        val settings = RecoverySettingsRepository(BackupSettings(
            storage = StorageConfig("https://example.test", "region", "bucket"),
            deviceId = "device-1", deviceFriendlyName = "Test Phone", metadataHistoryRetention = 10
        ))
        val storage = MemoryObjectStorage()
        val manager = IndexSnapshotManager(IndexExporter(dao, context), storage, settings, credentials)

        repeat(12) { manager.publish() }

        val history = storage.keys().filter { it.startsWith("app-metadata/devices/device-1/history/") }
        assertEquals(10, history.size)
        assertTrue(storage.keys().contains("app-metadata/devices/device-1/latest.json.gz"))
        assertNotNull(settings.current().lastIndexSnapshotEpochMs)
        val lastHistoryUpload = storage.operations.indexOfLast { it.startsWith("upload:app-metadata/devices/device-1/history/") }
        val lastLatestUpload = storage.operations.indexOfLast { it == "upload:app-metadata/devices/device-1/latest.json.gz" }
        assertTrue(lastHistoryUpload < lastLatestUpload)
        val latest = storage.get("app-metadata/devices/device-1/latest.json.gz")!!
        IndexCodec.verify(latest.bytes, latest.metadata.getValue("sha256"))
        assertEquals(1, IndexCodec.decode(latest.bytes).records.size)
    }

    @Test fun corruptLatestFallsBackAndReconcilesWithoutReupload() = runTest {
        val deviceId = "restored-device"
        val index = PortableIndexV1(
            createdAt = "2026-09-19T10:00:00.000Z", appVersion = "1.0", deviceId = deviceId,
            deviceName = "Old Phone", records = listOf(
                PortableIndexRecordV1("media/photos/2026/09/recovered.jpg", "recovered.jpg", "image/jpeg", MediaType.PHOTO, 500, 123, 456, "2026-09-19T09:00:00.000Z", null, "etag")
            )
        )
        val valid = IndexCodec.encode(index)
        val storage = MemoryObjectStorage().apply {
            put("app-metadata/devices/$deviceId/history/100-valid.json.gz", valid, mapOf("sha256" to IndexCodec.sha256(valid), "device-name" to URLEncoder.encode("Old Phone", "UTF-8")))
            put("app-metadata/devices/$deviceId/latest.json.gz", "corrupt".toByteArray(), mapOf("sha256" to IndexCodec.sha256(valid), "device-name" to URLEncoder.encode("Old Phone", "UTF-8")))
        }
        val settings = RecoverySettingsRepository(BackupSettings(
            storage = StorageConfig("https://example.test", "region", "bucket"), deviceId = "new-install", deviceFriendlyName = "New Phone"
        ))
        val currentMedia = recoveryMedia(999).copy(filename = "recovered.jpg", sizeBytes = 500, dateModifiedEpochSec = 123, dateTakenEpochMs = 456)
        val scanner = BackupScanner(RecoveryMediaRepository(listOf(currentMedia)), dao)
        val manager = RestoreManager(storage, settings, credentials, IndexImporter(database, dao), scanner)

        val devices = manager.discoverDevices()
        assertEquals("Old Phone", devices.single().friendlyName)
        val restored = manager.restore(deviceId)

        assertTrue(restored.usedHistoryFallback)
        assertEquals(1, restored.importedRecords)
        val row = requireNotNull(dao.findByMediaStoreKey("PHOTO:999"))
        assertEquals(BackupStatus.UPLOADED, row.status)
        assertEquals(currentMedia.contentUri, row.mediaUri)
        assertEquals("media/photos/2026/09/recovered.jpg", row.remoteKey)
        assertTrue(dao.queuedForUpload(true, true).isEmpty())
    }

    @Test fun failedImportRollsBackAllRecords() = runTest {
        val valid = PortableIndexRecordV1("media/photos/a.jpg", "a.jpg", "image/jpeg", MediaType.PHOTO, 1, 1, null, "2026-09-19T09:00:00.000Z")
        val invalid = valid.copy(remoteKey = "media/photos/b.jpg", filename = "b.jpg", uploadedAt = "not-a-time")
        val index = PortableIndexV1(createdAt = "2026-09-19T10:00:00.000Z", appVersion = "1", deviceId = "d", records = listOf(valid, invalid))
        val failure = runCatching { IndexImporter(database, dao).import(index) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertEquals(0, dao.count())
    }

    @Test fun emptyDiscoveryIsCachedUntilRefreshOrBucketChange() = runTest {
        val storage = MemoryObjectStorage()
        val settings = RecoverySettingsRepository(BackupSettings(
            storage = StorageConfig("https://example.test", "region", "first"),
            deviceId = "new-install", deviceFriendlyName = "New Phone"
        ))
        val manager = RestoreManager(
            storage, settings, credentials, IndexImporter(database, dao),
            BackupScanner(RecoveryMediaRepository(emptyList()), dao)
        )

        assertTrue(manager.discoverDevices().isEmpty())
        assertTrue(manager.discoverDevices().isEmpty())
        assertEquals(1, storage.listPrefixes.size)

        storage.put("app-metadata/devices/prior/latest.json.gz", byteArrayOf(), emptyMap())
        assertEquals("prior", manager.discoverDevices(forceRefresh = true).single().deviceId)
        assertEquals("prior", manager.discoverDevices().single().deviceId)
        assertEquals(2, storage.listPrefixes.size)

        val current = settings.current()
        settings.save(current.copy(storage = current.storage.copy(bucket = "second")))
        manager.discoverDevices()
        assertEquals(3, storage.listPrefixes.size)
    }

    @Test fun rebuildWithoutMetadataSnapshotsPaginatesMediaPrefixAndPublishesFreshIndex() = runTest {
        val storage = MemoryObjectStorage(pageSize = 1).apply {
            putObject("media/photos/2026/09/a.jpg", 120, "image/jpeg", mapOf(
                "original-filename" to URLEncoder.encode("a photo.jpg", "UTF-8"),
                "media-type" to "PHOTO", "original-size" to "120", "date-modified" to "100"
            ))
            putObject("media/videos/2026/09/b.mp4", 240, "video/mp4", mapOf(
                "original-filename" to "b.mp4", "media-type" to "VIDEO", "original-size" to "240", "date-modified" to "200"
            ))
            putObject("unrelated/ignore.txt", 4, "text/plain", emptyMap())
        }
        assertTrue(storage.keys().none { it.startsWith("app-metadata/") })
        val settings = RecoverySettingsRepository(BackupSettings(
            storage = StorageConfig("https://example.test", "region", "bucket"),
            deviceId = "rebuild-device", deviceFriendlyName = "Recovered Phone"
        ))
        val publisher = RecoverySnapshotPublisher()
        val rebuilder = RemoteIndexRebuilder(storage, settings, credentials, IndexImporter(database, dao), publisher)

        val result = rebuilder.rebuild()

        assertEquals(2, result.listedObjects)
        assertEquals(2, result.reconstructedRecords)
        assertEquals(2, dao.count())
        assertEquals(1, publisher.calls)
        assertTrue(storage.listPrefixes.isNotEmpty())
        assertTrue(storage.listPrefixes.all { it == RemoteIndexRebuilder.MEDIA_PREFIX })
        assertNotNull(dao.findByRemoteKey("media/photos/2026/09/a.jpg"))
        assertNotNull(dao.findByRemoteKey("media/videos/2026/09/b.mp4"))
    }

    private fun recoveryMedia(id: Long) = MediaItem(id, "content://current/$id", "one.jpg", "image/jpeg", MediaType.PHOTO, 100, 10, 20, 30, "DCIM/")
}

private data class StoredObject(val bytes: ByteArray, val contentType: String?, val metadata: Map<String, String>, val eTag: String = "etag")

private class MemoryObjectStorage(private val pageSize: Int = Int.MAX_VALUE) : ObjectStorageClient {
    private val objects = linkedMapOf<String, StoredObject>()
    val operations = mutableListOf<String>()
    val listPrefixes = mutableListOf<String>()
    fun keys(): Set<String> = objects.keys
    fun get(key: String) = objects[key]
    fun put(key: String, bytes: ByteArray, metadata: Map<String, String>) { objects[key] = StoredObject(bytes, "application/gzip", metadata) }
    fun putObject(key: String, size: Int, contentType: String, metadata: Map<String, String>) { objects[key] = StoredObject(ByteArray(size), contentType, metadata) }

    override suspend fun testConnection(config: StorageConfig, credentials: Credentials) = StorageTestResult(true, "ok")
    override suspend fun uploadObject(config: StorageConfig, credentials: Credentials, key: String, contentLength: Long, contentType: String?, metadata: Map<String, String>, bodyProvider: suspend () -> InputStream): UploadResult {
        val bytes = bodyProvider().use { it.readBytes() }
        assertEquals(contentLength, bytes.size.toLong())
        objects[key] = StoredObject(bytes, contentType, metadata)
        operations += "upload:$key"
        return UploadResult("etag")
    }
    override suspend fun downloadObject(config: StorageConfig, credentials: Credentials, key: String): DownloadResult {
        val stored = objects[key] ?: throw StorageException(StorageErrorCategory.OBJECT_NOT_FOUND, "missing")
        return DownloadResult(stored.bytes.copyOf(), stored.metadata)
    }
    override suspend fun headObject(config: StorageConfig, credentials: Credentials, key: String): ObjectHead? = objects[key]?.let {
        ObjectHead(key, it.bytes.size.toLong(), it.contentType, it.eTag, it.metadata)
    }
    override suspend fun listObjects(config: StorageConfig, credentials: Credentials, prefix: String, continuationToken: String?): ObjectPage {
        listPrefixes += prefix
        val matching = objects.filterKeys { it.startsWith(prefix) }.entries.sortedBy { it.key }
        val start = continuationToken?.toIntOrNull() ?: 0
        val selected = matching.drop(start).take(pageSize)
        val next = (start + selected.size).takeIf { it < matching.size }?.toString()
        return ObjectPage(selected.map { (key, value) -> RemoteObject(key, value.bytes.size.toLong(), "2026-09-19T10:00:00.000Z", value.eTag) }, next)
    }
    override suspend fun deleteObject(config: StorageConfig, credentials: Credentials, key: String) { objects.remove(key); operations += "delete:$key" }
}

private class RecoverySnapshotPublisher : IndexSnapshotPublisher {
    var calls = 0
    override suspend fun publish(): SnapshotPublishResult {
        calls++
        return SnapshotPublishResult("app-metadata/devices/rebuild-device/history/new.json.gz", calls, "checksum")
    }
}

private class RecoverySettingsRepository(initial: BackupSettings) : SettingsRepository {
    private val state = MutableStateFlow(initial)
    override val settings: Flow<BackupSettings> = state
    override suspend fun current() = state.value
    override suspend fun save(settings: BackupSettings) { state.value = settings }
    override suspend fun updateLastMediaBackup(epochMs: Long) { state.value = state.value.copy(lastMediaBackupEpochMs = epochMs) }
    override suspend fun updateLastIndexSnapshot(epochMs: Long) { state.value = state.value.copy(lastIndexSnapshotEpochMs = epochMs) }
}

private class RecoveryMediaRepository(private val media: List<MediaItem>) : MediaRepository {
    override suspend fun discoverMedia(includePhotos: Boolean, includeVideos: Boolean) = media
}
