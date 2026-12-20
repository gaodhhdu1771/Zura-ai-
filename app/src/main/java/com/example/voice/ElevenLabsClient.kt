package com.example.voice

import android.content.Context
import android.util.Log
import com.example.core.model.CharacterId
import com.example.core.model.ElevenLabsModel
import com.example.core.model.VoiceEmotion
import com.example.core.model.VoiceLookupState
import com.example.core.security.SecureKeyVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

private const val TAG = "ElevenLabsClient"
private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
private val ELEVEN_URL_ID_REGEX = Regex(
    "(?:voices/|voiceId=|share/)([A-Za-z0-9]{15,30})"
)

class ElevenLabsClient(
    private val context: Context,
    private val vault: SecureKeyVault
) {
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Accepts a raw ElevenLabs voice ID or full ElevenLabs link/URL and extracts the clean ID.
     */
    fun extractVoiceId(rawInput: String): String {
        val trimmed = rawInput.trim()
        val match = ELEVEN_URL_ID_REGEX.find(trimmed)
        if (match != null) return match.groupValues[1]
        return trimmed.substringBefore("?").substringAfterLast("/").trim()
    }

    /**
     * Searches across ALL saved ElevenLabs API keys (character-specific + global primary/secondary),
     * checking direct `/v1/voices/{id}`, `/v1/voices`, and `/v1/shared-voices`.
     * When found, locks the voice ID synchronously into local persistent storage.
     */
    suspend fun resolveAndLockVoice(
        characterId: CharacterId,
        rawIdOrUrl: String
    ): VoiceLookupState = withContext(Dispatchers.IO) {
        val voiceId = extractVoiceId(rawIdOrUrl)
        if (voiceId.length < 8) {
            return@withContext VoiceLookupState.Error("সঠিক Voice ID অথবা ElevenLabs URL দিন।")
        }

        val allKeys = vault.getAllElevenLabsKeys(characterId)
        if (allKeys.isEmpty()) {
            // Still allow synchronous offline lock so the user's explicit ID is never lost
            vault.lockVoiceSync(characterId, voiceId, "Locked ID ($voiceId)")
            return@withContext VoiceLookupState.Verified(
                voiceId = voiceId,
                voiceName = "Locked ID ($voiceId)",
                sourceLabel = "লোকাল লক (API Key যোগ করলে যাচাই হবে)",
                locked = true
            )
        }

        var lastError = "কোনো সেভ করা API Key-তে এই Voice ID পাওয়া যায়নি।"
        for ((index, apiKey) in allKeys.withIndex()) {
            val keyLabel = "Key #${index + 1}"

            // 1. Direct voice endpoint
            val direct = fetchDirectVoice(apiKey, voiceId)
            if (direct != null) {
                vault.lockVoiceSync(characterId, voiceId, direct)
                return@withContext VoiceLookupState.Verified(
                    voiceId = voiceId,
                    voiceName = direct,
                    sourceLabel = "Direct /v1/voices ($keyLabel)",
                    locked = true
                )
            }

            // 2. User voices library list
            val libraryMatch = searchVoicesList(apiKey, voiceId)
            if (libraryMatch != null) {
                vault.lockVoiceSync(characterId, voiceId, libraryMatch)
                return@withContext VoiceLookupState.Verified(
                    voiceId = voiceId,
                    voiceName = libraryMatch,
                    sourceLabel = "My Voices ($keyLabel)",
                    locked = true
                )
            }

            // 3. Shared voice library
            val sharedMatch = searchSharedVoices(apiKey, voiceId)
            if (sharedMatch != null) {
                vault.lockVoiceSync(characterId, voiceId, sharedMatch)
                return@withContext VoiceLookupState.Verified(
                    voiceId = voiceId,
                    voiceName = sharedMatch,
                    sourceLabel = "Shared Library ($keyLabel)",
                    locked = true
                )
            }
            lastError = "সব ${allKeys.size}টি API Key, /v1/voices ও Shared Library চেক করেও Voice পাওয়া যায়নি।"
        }

        VoiceLookupState.Error(lastError)
    }

    private fun fetchDirectVoice(apiKey: String, voiceId: String): String? {
        return try {
            val req = Request.Builder()
                .url("https://api.elevenlabs.io/v1/voices/$voiceId")
                .addHeader("xi-api-key", apiKey)
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                val json = JSONObject(res.body?.string().orEmpty())
                json.optString("name").takeIf { it.isNotBlank() }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Direct voice lookup failed", e)
            null
        }
    }

    private fun searchVoicesList(apiKey: String, voiceId: String): String? {
        return try {
            val req = Request.Builder()
                .url("https://api.elevenlabs.io/v1/voices")
                .addHeader("xi-api-key", apiKey)
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("voices") ?: return null
                for (i in 0 until arr.length()) {
                    val item = arr.getJSONObject(i)
                    if (item.optString("voice_id").equals(voiceId, ignoreCase = true) ||
                        item.optString("name").contains(voiceId, ignoreCase = true)
                    ) {
                        return item.optString("name", voiceId)
                    }
                }
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Voices list search failed", e)
            null
        }
    }

    private fun searchSharedVoices(apiKey: String, voiceId: String): String? {
        return try {
            val req = Request.Builder()
                .url("https://api.elevenlabs.io/v1/shared-voices?search=$voiceId&page_size=20")
                .addHeader("xi-api-key", apiKey)
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("voices") ?: return null
                for (i in 0 until arr.length()) {
                    val item = arr.getJSONObject(i)
                    if (item.optString("voice_id").equals(voiceId, ignoreCase = true)) {
                        return item.optString("name", voiceId)
                    }
                }
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Shared voices search failed", e)
            null
        }
    }

    /**
     * Synthesizes speech into a cached MP3 file using the locked voice ID, emotion dynamics,
     * and selected model (defaults to eleven_v3 with language_code: "bn").
     */
    suspend fun synthesizeToFile(
        characterId: CharacterId,
        text: String,
        model: ElevenLabsModel,
        emotion: VoiceEmotion
    ): Result<File> = withContext(Dispatchers.IO) {
        val voiceId = vault.getLockedVoiceId(characterId)
        if (voiceId.isBlank()) {
            return@withContext Result.failure(IllegalStateException("এই ক্যারেক্টারের জন্য কোনো ElevenLabs Voice ID লক করা নেই।"))
        }
        val keys = vault.getAllElevenLabsKeys(characterId)
        if (keys.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("ElevenLabs API Key সেট করা নেই।"))
        }

        val payload = JSONObject().apply {
            put("text", text.take(2500))
            put("model_id", model.modelId)
            if (model.supportsLanguageCode) {
                put("language_code", "bn")
            }
            put("voice_settings", JSONObject().apply {
                put("stability", emotion.elevenStability)
                put("similarity_boost", emotion.elevenSimilarity)
                put("style", emotion.elevenStyle)
                put("use_speaker_boost", true)
            })
        }

        var lastError: Exception = IllegalStateException("ElevenLabs synthesis failed")
        for (apiKey in keys) {
            try {
                val req = Request.Builder()
                    .url("https://api.elevenlabs.io/v1/text-to-speech/$voiceId?output_format=mp3_44100_128")
                    .addHeader("xi-api-key", apiKey)
                    .addHeader("Accept", "audio/mpeg")
                    .post(payload.toString().toRequestBody(JSON_MEDIA))
                    .build()

                client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val bytes = res.body?.bytes()
                            ?: return@withContext Result.failure(IllegalStateException("খালি অডিও পাওয়া গেছে।"))
                        val outDir = File(context.cacheDir, "tts").apply { mkdirs() }
                        val outFile = File(outDir, "eleven_${characterId.name}_${System.currentTimeMillis()}.mp3")
                        outFile.writeBytes(bytes)
                        return@withContext Result.success(outFile)
                    } else {
                        val err = res.body?.string().orEmpty().take(160)
                        lastError = IllegalStateException("HTTP ${res.code}: $err")
                    }
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        Result.failure(lastError)
    }
}
