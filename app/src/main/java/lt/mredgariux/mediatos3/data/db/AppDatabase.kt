package lt.mredgariux.mediatos3.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import lt.mredgariux.mediatos3.domain.model.BackupStatus
import lt.mredgariux.mediatos3.domain.model.MediaType

class DatabaseConverters {
    @TypeConverter fun mediaType(value: MediaType): String = value.name
    @TypeConverter fun mediaType(value: String): MediaType = MediaType.valueOf(value)
    @TypeConverter fun backupStatus(value: BackupStatus): String = value.name
    @TypeConverter fun backupStatus(value: String): BackupStatus = BackupStatus.valueOf(value)
}

@Database(entities = [BackupItemEntity::class], version = 1, exportSchema = true)
@TypeConverters(DatabaseConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun backupItemDao(): BackupItemDao
}
