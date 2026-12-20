package app.eddy.browser.data.database

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class Converters {
    @TypeConverter fun toStatus(value: String): DownloadStatus = DownloadStatus.valueOf(value)
    @TypeConverter fun fromStatus(status: DownloadStatus): String = status.name
}

@Database(
    entities = [
        HistoryEntry::class, Bookmark::class, BookmarkFolder::class, DownloadEntity::class, SiteSettings::class,
        LoginEntity::class, LoginBlock::class, AiChatSessionEntity::class, AiChatMessageEntity::class,
        DecisionMatrixEntity::class, DecisionCandidateEntity::class, AnalyzedDocumentEntity::class,
        StarkProjectEntity::class, StarkWorkSessionEntity::class, StarkWorkMessageEntity::class,
        StarkArtifactEntity::class, StarkTerminalEntryEntity::class,
        StarkJobExecutionEntity::class, StarkArtifactLinkEntity::class,
        StarkRagChunkEntity::class, StarkRagCacheEntity::class,
    ],
    version = 12,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 10),
        AutoMigration(from = 10, to = 11),
        AutoMigration(from = 11, to = 12),
    ],
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class EddyDatabase : RoomDatabase() {
    abstract fun history(): HistoryDao
    abstract fun bookmarks(): BookmarkDao
    abstract fun downloads(): DownloadDao
    abstract fun sites(): SiteSettingsDao
    abstract fun logins(): LoginDao
    abstract fun aiChats(): AiChatDao
    abstract fun decisions(): DecisionDao
    abstract fun analyzedDocs(): AnalyzedDocumentDao
    abstract fun starkWorkspace(): StarkWorkspaceDao

    companion object {
        fun create(context: Context): EddyDatabase =
            Room.databaseBuilder(context, EddyDatabase::class.java, "eddy.db").build()
    }
}
