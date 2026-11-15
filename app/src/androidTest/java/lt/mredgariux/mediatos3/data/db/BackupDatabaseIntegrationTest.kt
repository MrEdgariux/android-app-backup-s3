package lt.mredgariux.mediatos3.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import lt.mredgariux.mediatos3.backup.*
import lt.mredgariux.mediatos3.domain.model.*
import lt.mredgariux.mediatos3.domain.repository.MediaRepository
import lt.mredgariux.mediatos3.domain.repository.SettingsRepository

@RunWith(AndroidJUnit4::class)
class BackupDatabaseIntegrationTest {
    private lateinit var database: AppDatabase
    private lateinit var dao: BackupItemDao

    @Before fun createDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        dao = database.backupItemDao()
    }

    @After fun closeDatabase() = database.close()

    @Test fun repeatedScanDoesNotDuplicateAndChangedMediaRequeues() = runTest {
        val repository = FakeMediaRepository(mutableListOf(media(1), media(2)))
        val scanner = BackupScanner(repository, dao)
        scanner.scan(); scanner.scan()
        assertEquals(2, dao.count())

        val first = requireNotNull(dao.findByMediaStoreKey("PHOTO:1"))
        dao.claimForUpload(first.id, 10)
        dao.markUploaded(first.id, "media/photos/first.jpg", 11, "etag", null)
        repository.items[0] = media(1).copy(sizeBytes = 999, dateModifiedEpochSec = 99)
        scanner.scan()

        val changed = requireNotNull(dao.findByMediaStoreKey("PHOTO:1"))
        assertEquals(BackupStatus.PENDING, changed.status)
        assertNull(changed.remoteKey)
        assertEquals(999, changed.sizeBytes)
    }

    @Test fun disappearedMediaBecomesMissingWithoutLosingRemoteKey() = runTest {
        val repository = FakeMediaRepository(mutableListOf(media(1), media(2)))
        val scanner = BackupScanner(repository, dao)
        scanner.scan()
        val second = requireNotNull(dao.findByMediaStoreKey("PHOTO:2"))
        dao.claimForUpload(second.id, 10)
        dao.markUploaded(second.id, "media/photos/second.jpg", 11, "etag", null)

        repository.items.removeAt(1)
        scanner.scan()
        val missing = requireNotNull(dao.findByMediaStoreKey("PHOTO:2"))
        assertEquals(BackupStatus.MISSING_LOCAL, missing.status)
        assertEquals("media/photos/second.jpg", missing.remoteKey)
        assertNull(missing.mediaUri)
    }

    @Test fun coordinatorContinuesAfterFailureAndNeverReuploadsSuccesses() = runTest {
        val repository = FakeMediaRepository(mutableListOf(media(1), media(2), media(3)))
        val uploader = FakeUploader()
        val settings = FakeSettingsRepository()
        val snapshots = FakeSnapshotPublisher()
        val coordinator = BackupCoordinator(BackupScanner(repository, dao), dao, uploader, settings, snapshots)

        val first = coordinator.runManual()
        assertEquals(3, first.attempted)
        assertEquals(2, first.succeeded)
        assertEquals(1, first.failed)
        assertEquals(listOf(1L, 2L, 3L), uploader.calls)
        assertEquals(1, snapshots.calls)

        val second = coordinator.runManual()
        assertEquals(1, second.attempted)
        assertEquals(1, second.succeeded)
        assertEquals(listOf(1L, 2L, 3L, 2L), uploader.calls)
        assertEquals(2, snapshots.calls)

        val third = coordinator.runManual()
        assertEquals(0, third.attempted)
        assertEquals(4, uploader.calls.size)
        assertEquals(2, snapshots.calls)
    }

    @Test fun manualBackupReusesRecentScanAndFreshScanFindsNewMedia() = runTest {
        val repository = FakeMediaRepository(mutableListOf(media(1)))
        val scanner = BackupScanner(repository, dao)
        val coordinator = BackupCoordinator(scanner, dao, FakeUploader(), FakeSettingsRepository(), FakeSnapshotPublisher())

        scanner.scan()
        repository.items += media(3)
        assertEquals(1, coordinator.runManual().succeeded)
        assertEquals(1, repository.scanCount)
        assertNull(dao.findByMediaStoreKey("PHOTO:3"))

        assertEquals(1, coordinator.runManual(reuseRecentScan = false).succeeded)
        assertEquals(2, repository.scanCount)
        assertEquals(BackupStatus.UPLOADED, dao.findByMediaStoreKey("PHOTO:3")?.status)
    }

    @Test fun galleryAndRecoveryIndexKeepCloudOnlyItemsUntilBackupIsRemoved() = runTest {
        val repository = FakeMediaRepository(mutableListOf(media(1), media(2)))
        val scanner = BackupScanner(repository, dao)
        scanner.scan()
        val first = requireNotNull(dao.findByMediaStoreKey("PHOTO:1"))
        val key = "media/photos/first.jpg"
        dao.claimForUpload(first.id, 10)
        dao.markUploaded(first.id, key, 11, "etag", null)
        repository.items.removeAt(0)
        scanner.scan()

        assertEquals(BackupStatus.MISSING_LOCAL, dao.observeBackedUpMedia().first().single().status)
        assertEquals(key, dao.uploaded().single().remoteKey)
        dao.removeBackup(first.id, key)
        assertTrue(dao.observeBackedUpMedia().first().isEmpty())
        assertTrue(dao.uploaded().isEmpty())
        assertNotNull(dao.findByMediaStoreKey("PHOTO:2"))
    }

    private fun media(id: Long) = MediaItem(
        id, "content://media/$id", "photo-$id.jpg", "image/jpeg", MediaType.PHOTO,
        100 + id, 10 + id, 20 + id, 30 + id, "DCIM/"
    )
}

private class FakeMediaRepository(val items: MutableList<MediaItem>) : MediaRepository {
    var scanCount = 0
        private set

    override suspend fun discoverMedia(includePhotos: Boolean, includeVideos: Boolean): List<MediaItem> {
        scanCount++
        return items.filter {
            (it.mediaType == MediaType.PHOTO && includePhotos) || (it.mediaType == MediaType.VIDEO && includeVideos)
        }
    }
}

private class FakeUploader : MediaUploader {
    val calls = mutableListOf<Long>()
    private var failedOnce = false
    override suspend fun upload(item: MediaItem): MediaUploadResult {
        calls += item.mediaStoreId
        if (item.mediaStoreId == 2L && !failedOnce) { failedOnce = true; throw IOException("temporary") }
        return MediaUploadResult("media/test/${item.mediaStoreId}", UploadResult("etag-${item.mediaStoreId}"))
    }
}

private class FakeSnapshotPublisher : IndexSnapshotPublisher {
    var calls = 0
    override suspend fun publish(): SnapshotPublishResult {
        calls++
        return SnapshotPublishResult("history/$calls.json.gz", calls, "checksum")
    }
}

private class FakeSettingsRepository : SettingsRepository {
    private val state = MutableStateFlow(BackupSettings(deviceId = "test-device", deviceFriendlyName = "Test"))
    override val settings: Flow<BackupSettings> = state
    override suspend fun current() = state.value
    override suspend fun save(settings: BackupSettings) { state.value = settings }
    override suspend fun updateLastMediaBackup(epochMs: Long) { state.value = state.value.copy(lastMediaBackupEpochMs = epochMs) }
    override suspend fun updateLastIndexSnapshot(epochMs: Long) { state.value = state.value.copy(lastIndexSnapshotEpochMs = epochMs) }
}
