package com.example.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages ORDER BY timestampMs ASC, id ASC")
    fun observeAllMessages(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE characterId = :characterId ORDER BY timestampMs ASC, id ASC")
    fun observeByCharacter(characterId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE characterId = :characterId ORDER BY timestampMs DESC LIMIT :limit")
    suspend fun getRecentMessages(characterId: String, limit: Int = 16): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: ChatMessageEntity): Long

    @Query("UPDATE chat_messages SET content = :content, generatedFileName = :fileName WHERE id = :id")
    suspend fun updateContent(id: Long, content: String, fileName: String?)

    @Query("DELETE FROM chat_messages WHERE characterId = :characterId")
    suspend fun clearCharacterChat(characterId: String)

    @Query("DELETE FROM chat_messages")
    suspend fun clearAll()
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memories ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories ORDER BY updatedAtMs DESC LIMIT 20")
    suspend fun getTopMemories(): List<MemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(memory: MemoryEntity): Long

    @Update
    suspend fun update(memory: MemoryEntity)

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface CustomTaskDao {
    @Query("SELECT * FROM custom_tasks ORDER BY id DESC")
    fun observeAll(): Flow<List<CustomTaskEntity>>

    @Query("SELECT COUNT(*) FROM custom_tasks")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: CustomTaskEntity): Long

    @Query("UPDATE custom_tasks SET runCount = runCount + 1 WHERE id = :id")
    suspend fun incrementRun(id: Long)

    @Query("DELETE FROM custom_tasks WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface MacroDao {
    @Query("SELECT * FROM macro_routines ORDER BY id ASC")
    fun observeAll(): Flow<List<MacroEntity>>

    @Query("SELECT COUNT(*) FROM macro_routines")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(macro: MacroEntity): Long

    @Query("UPDATE macro_routines SET lastRunMs = :timeMs WHERE id = :id")
    suspend fun markRun(id: Long, timeMs: Long)

    @Query("DELETE FROM macro_routines WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface CharacterConfigDao {
    @Query("SELECT * FROM character_configs")
    fun observeAll(): Flow<List<CharacterConfigEntity>>

    @Query("SELECT * FROM character_configs WHERE characterId = :characterId")
    suspend fun getById(characterId: String): CharacterConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(config: CharacterConfigEntity)
}

@Dao
interface ArtifactDao {
    @Query("SELECT * FROM saved_artifacts ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<SavedArtifactEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(artifact: SavedArtifactEntity): Long

    @Query("DELETE FROM saved_artifacts WHERE id = :id")
    suspend fun deleteById(id: Long)
}
