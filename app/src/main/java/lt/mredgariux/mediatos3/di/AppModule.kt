package lt.mredgariux.mediatos3.di

import android.content.ContentResolver
import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import lt.mredgariux.mediatos3.data.media.MediaStoreRepositoryImpl
import lt.mredgariux.mediatos3.data.settings.SettingsRepositoryImpl
import lt.mredgariux.mediatos3.data.storage.S3ObjectStorageClient
import lt.mredgariux.mediatos3.domain.repository.*

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds abstract fun mediaRepository(impl: MediaStoreRepositoryImpl): MediaRepository
    @Binds abstract fun settingsRepository(impl: SettingsRepositoryImpl): SettingsRepository
    @Binds abstract fun storageClient(impl: S3ObjectStorageClient): ObjectStorageClient
}

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides fun resolver(@ApplicationContext context: Context): ContentResolver = context.contentResolver
}
