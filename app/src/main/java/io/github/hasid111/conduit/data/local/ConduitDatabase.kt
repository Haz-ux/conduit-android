package io.github.hasid111.conduit.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ChatSessionEntity::class,
        ChatMessageEntity::class,
        BotProfileEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class ConduitDatabase : RoomDatabase() {
    abstract fun conduitDao(): ConduitDao

    companion object {
        fun create(context: Context): ConduitDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                ConduitDatabase::class.java,
                "conduit_cache.db",
            )
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
