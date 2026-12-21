package com.example.core.data.repository

import com.example.core.data.local.CharacterConfigEntity
import com.example.core.data.local.ChatMessageEntity
import com.example.core.data.local.CustomTaskEntity
import com.example.core.data.local.JaraDatabase
import com.example.core.data.local.MacroEntity
import com.example.core.data.local.MemoryEntity
import com.example.core.data.local.SavedArtifactEntity
import com.example.core.model.CharacterConfig
import com.example.core.model.CharacterId
import com.example.core.model.VoiceEmotion
import com.example.core.security.SecureKeyVault
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.json.JSONArray

class JaraRepository(
    private val db: JaraDatabase,
    private val vault: SecureKeyVault
) {
    val chatMessages: Flow<List<ChatMessageEntity>> = db.chatDao().observeAllMessages()
    val memories: Flow<List<MemoryEntity>> = db.memoryDao().observeAll()
    val customTasks: Flow<List<CustomTaskEntity>> = db.customTaskDao().observeAll()
    val macros: Flow<List<MacroEntity>> = db.macroDao().observeAll()
    val artifacts: Flow<List<SavedArtifactEntity>> = db.artifactDao().observeAll()

    fun observeCharacterConfigs(): Flow<Map<CharacterId, CharacterConfig>> =
        combine(db.characterConfigDao().observeAll(), vault.changes) { rows, _ ->
            val byId = rows.associateBy { CharacterId.fromId(it.characterId) }
            CharacterId.entries.associateWith { id ->
                val row = byId[id]
                CharacterConfig(
                    characterId = id,
                    personalityPreset = row?.personalityPreset ?: id.personalityPreset,
                    customSystemPrompt = row?.customSystemPrompt ?: id.defaultSystemPrompt,
                    lockedElevenVoiceId = vault.getLockedVoiceId(id),
                    lockedElevenVoiceName = vault.getLockedVoiceName(id),
                    customElevenApiKey = vault.getCharacterElevenKey(id),
                    selectedGoogleVoice = row?.selectedGoogleVoice ?: id.defaultGoogleVoice,
                    preferredEmotion = VoiceEmotion.entries.firstOrNull {
                        it.name == row?.preferredEmotion
                    } ?: id.defaultEmotion
                )
            }
        }

    suspend fun ensureDefaultsSeeded() {
        if (db.customTaskDao().count() == 0) {
            db.customTaskDao().insert(
                CustomTaskEntity(
                    title = "YouTube চালু করো",
                    actionType = "APP",
                    targetValue = "YouTube",
                    note = "দ্রুত YouTube অ্যাপ ওপেন করে"
                )
            )
            db.customTaskDao().insert(
                CustomTaskEntity(
                    title = "ফোনের ক্যামেরা ওপেন",
                    actionType = "APP",
                    targetValue = "Camera",
                    note = "ভিশন বা ছবির জন্য ক্যামেরা"
                )
            )
            db.customTaskDao().insert(
                CustomTaskEntity(
                    title = "WhatsApp খুলুন",
                    actionType = "APP",
                    targetValue = "WhatsApp",
                    note = "চ্যাট ও ভয়েস মেসেজিং"
                )
            )
            db.customTaskDao().insert(
                CustomTaskEntity(
                    title = "ডকুমেন্টেশন ওপেন",
                    actionType = "URL",
                    targetValue = "https://developer.android.com",
                    note = "Android Developer Portal"
                )
            )
        }
        if (db.macroDao().count() == 0) {
            val morningSteps = JSONArray().apply {
                put("WIFI_PANEL")
                put("BRIGHTNESS_50")
                put("READ_MORNING_BRIEF")
            }.toString()
            db.macroDao().insert(
                MacroEntity(
                    triggerPhrase = "গুড মর্নিং",
                    title = "গুড মর্নিং রুটিন",
                    stepsJson = morningSteps
                )
            )
            val focusSteps = JSONArray().apply {
                put("BRIGHTNESS_35")
                put("FLASHLIGHT_OFF")
                put("VOLUME_LOW")
                put("READ_FOCUS_BRIEF")
            }.toString()
            db.macroDao().insert(
                MacroEntity(
                    triggerPhrase = "ফোকাস মোড",
                    title = "ডিপ ফোকাস মোড",
                    stepsJson = focusSteps
                )
            )
        }
    }

    suspend fun addChatMessage(
        characterId: CharacterId,
        isUser: Boolean,
        content: String,
        emotion: VoiceEmotion = VoiceEmotion.CALM,
        attachmentUri: String? = null,
        generatedFileName: String? = null
    ): Long = db.chatDao().insert(
        ChatMessageEntity(
            characterId = characterId.name,
            isUser = isUser,
            content = content,
            emotionTag = emotion.name,
            attachmentUri = attachmentUri,
            generatedFileName = generatedFileName
        )
    )

    suspend fun updateChatMessage(id: Long, content: String, fileName: String? = null) {
        db.chatDao().updateContent(id, content, fileName)
    }

    suspend fun getRecentChatHistory(characterId: CharacterId, limit: Int = 14): List<ChatMessageEntity> =
        db.chatDao().getRecentMessages(characterId.name, limit).reversed()

    suspend fun clearChat(characterId: CharacterId) = db.chatDao().clearCharacterChat(characterId.name)

    suspend fun addMemory(category: String, title: String, content: String) {
        db.memoryDao().insert(
            MemoryEntity(category = category.trim(), title = title.trim(), content = content.trim())
        )
    }

    suspend fun updateMemory(memory: MemoryEntity) {
        db.memoryDao().update(memory.copy(updatedAtMs = System.currentTimeMillis()))
    }

    suspend fun deleteMemory(id: Long) = db.memoryDao().deleteById(id)

    suspend fun getMemoryContextPrompt(): String {
        val list = db.memoryDao().getTopMemories()
        if (list.isEmpty()) return ""
        return buildString {
            appendLine("\n[ইউজারের সংরক্ষিত মেমোরি ও পছন্দ]:")
            list.forEach { appendLine("- (${it.category}) ${it.title}: ${it.content}") }
        }
    }

    suspend fun saveCustomTask(title: String, actionType: String, targetValue: String, note: String) {
        db.customTaskDao().insert(
            CustomTaskEntity(
                title = title.trim(),
                actionType = actionType,
                targetValue = targetValue.trim(),
                note = note.trim()
            )
        )
    }

    suspend fun markTaskRun(id: Long) = db.customTaskDao().incrementRun(id)
    suspend fun deleteCustomTask(id: Long) = db.customTaskDao().deleteById(id)

    suspend fun saveMacro(triggerPhrase: String, title: String, steps: List<String>) {
        val json = JSONArray().apply { steps.forEach { put(it) } }.toString()
        db.macroDao().insert(
            MacroEntity(
                triggerPhrase = triggerPhrase.trim(),
                title = title.trim(),
                stepsJson = json
            )
        )
    }

    suspend fun markMacroRun(id: Long) = db.macroDao().markRun(id, System.currentTimeMillis())
    suspend fun deleteMacro(id: Long) = db.macroDao().deleteById(id)

    suspend fun saveCharacterConfig(
        characterId: CharacterId,
        personalityPreset: String,
        customSystemPrompt: String,
        selectedGoogleVoice: String,
        emotion: VoiceEmotion
    ) {
        db.characterConfigDao().upsert(
            CharacterConfigEntity(
                characterId = characterId.name,
                personalityPreset = personalityPreset.trim(),
                customSystemPrompt = customSystemPrompt.trim(),
                selectedGoogleVoice = selectedGoogleVoice,
                preferredEmotion = emotion.name
            )
        )
    }

    suspend fun saveArtifact(
        title: String,
        fileName: String,
        filePath: String,
        mimeType: String,
        characterId: CharacterId
    ) {
        db.artifactDao().insert(
            SavedArtifactEntity(
                title = title,
                fileName = fileName,
                filePath = filePath,
                mimeType = mimeType,
                characterId = characterId.name
            )
        )
    }

    suspend fun deleteArtifact(id: Long) = db.artifactDao().deleteById(id)
}
