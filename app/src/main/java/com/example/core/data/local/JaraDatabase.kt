package com.example.core.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ChatMessageEntity::class,
        MemoryEntity::class,
        CustomTaskEntity::class,
        MacroEntity::class,
        CharacterConfigEntity::class,
        SavedArtifactEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class JaraDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun memoryDao(): MemoryDao
    abstract fun customTaskDao(): CustomTaskDao
    abstract fun macroDao(): MacroDao
    abstract fun characterConfigDao(): CharacterConfigDao
    abstract fun artifactDao(): ArtifactDao

    companion object {
        @Volatile
        private var instance: JaraDatabase? = null

        fun getInstance(context: Context): JaraDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    JaraDatabase::class.java,
                    "jara_ai_pro_max.db"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
