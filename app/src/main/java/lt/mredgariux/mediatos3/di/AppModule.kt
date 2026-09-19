package lt.mredgariux.mediatos3.di

import android.content.ContentResolver
import android.content.Context
import androidx.work.WorkManager
import androidx.room.Room
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import lt.mredgariux.mediatos3.data.media.MediaStoreRepositoryImpl
import lt.mredgariux.mediatos3.data.db.AppDatabase
import lt.mredgariux.mediatos3.data.db.BackupItemDao
import lt.mredgariux.mediatos3.data.db.migrations.DatabaseMigrations
import lt.mredgariux.mediatos3.data.settings.SettingsRepositoryImpl
import lt.mredgariux.mediatos3.data.storage.S3ObjectStorageClient
import lt.mredgariux.mediatos3.domain.repository.*
import lt.mredgariux.mediatos3.backup.MediaUploader
import lt.mredgariux.mediatos3.backup.S3Uploader
import lt.mredgariux.mediatos3.backup.IndexSnapshotManager
import lt.mredgariux.mediatos3.backup.IndexSnapshotPublisher
import lt.mredgariux.mediatos3.backup.IndexImporter
import lt.mredgariux.mediatos3.backup.RemoteRecordImporter

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds abstract fun mediaRepository(impl: MediaStoreRepositoryImpl): MediaRepository
    @Binds abstract fun settingsRepository(impl: SettingsRepositoryImpl): SettingsRepository
    @Binds abstract fun storageClient(impl: S3ObjectStorageClient): ObjectStorageClient
    @Binds abstract fun mediaUploader(impl: S3Uploader): MediaUploader
    @Binds abstract fun indexSnapshotPublisher(impl: IndexSnapshotManager): IndexSnapshotPublisher
    @Binds abstract fun remoteRecordImporter(impl: IndexImporter): RemoteRecordImporter
}

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides fun resolver(@ApplicationContext context: Context): ContentResolver = context.contentResolver
    @Provides @Singleton fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "media-backup.db")
            .addMigrations(*DatabaseMigrations.all)
            .build()
    @Provides fun backupItemDao(database: AppDatabase): BackupItemDao = database.backupItemDao()
    @Provides @Singleton fun workManager(@ApplicationContext context: Context): WorkManager = WorkManager.getInstance(context)
}
