package com.example.core.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val characterId: String,
    val isUser: Boolean,
    val content: String,
    val emotionTag: String = "CALM",
    val attachmentUri: String? = null,
    val generatedFileName: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val title: String,
    val content: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_tasks")
data class CustomTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val actionType: String, // "APP", "PHONE", "URL", "FLASHLIGHT", "SETTINGS"
    val targetValue: String,
    val note: String = "",
    val runCount: Int = 0,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "macro_routines")
data class MacroEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val triggerPhrase: String,
    val title: String,
    val stepsJson: String, // JSON array of MacroStep strings
    val lastRunMs: Long = 0L
)

@Entity(tableName = "character_configs")
data class CharacterConfigEntity(
    @PrimaryKey val characterId: String,
    val personalityPreset: String,
    val customSystemPrompt: String,
    val selectedGoogleVoice: String,
    val preferredEmotion: String
)

@Entity(tableName = "saved_artifacts")
data class SavedArtifactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val fileName: String,
    val filePath: String,
    val mimeType: String,
    val characterId: String,
    val createdAtMs: Long = System.currentTimeMillis()
)
