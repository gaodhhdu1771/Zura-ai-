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
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

private const val TAG = "ElevenLabsClient"
private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
private val ELEVEN_URL_ID_REGEX = Regex(
    "(?:voices/|voice-lab/|voice_id=|voiceId=|share/)([A-Za-z0-9_-]{12,36})"
)
private val RAW_VOICE_ID_REGEX = Regex("^[A-Za-z0-9_-]{12,36}$")

data class ElevenKeyQuotaStatus(
    val keyIndex: Int,
    val maskedKey: String,
    val tier: String,
    val used: Long,
    val limit: Long,
    val remaining: Long,
    val isError: Boolean = false,
    val errorText: String = ""
)

class ElevenLabsClient(
    private val context: Context,
    private val vault: SecureKeyVault
) {
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(5, 5, TimeUnit.MINUTES))
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .build()
    }

    private fun cacheDir(): File = File(context.cacheDir, "tts_eleven_cache").apply { mkdirs() }

    /**
     * Accepts raw ElevenLabs voice IDs or full URLs (voices/, voiceId=, voice_id=, share/, voice-lab/).
     */
    fun extractVoiceId(rawInput: String): String {
        val trimmed = rawInput.trim().trim('"', '\'')
        val match = ELEVEN_URL_ID_REGEX.find(trimmed)
        if (match != null) return match.groupValues[1]
        val tail = trimmed.substringBefore("?").substringBefore("#").substringAfterLast("/").trim()
        return tail
    }

    private fun snapStabilityForV3(value: Float): Double = when {
        value <= 0.35f -> 0.0
        value <= 0.70f -> 0.5
        else -> 1.0
    }

    /**
     * Resolves an ElevenLabs Voice ID or URL across ALL saved API keys:
     * 1) /v1/voices/{id}
     * 2) /v1/voices
     * 3) /v2/voices
     * 4) /v1/shared-voices?search=
     * 5) TTS Probe fallback when a key has text_to_speech permission without voices_read (HTTP 403/404).
     */
    suspend fun resolveAndLockVoice(
        characterId: CharacterId,
        rawIdOrUrl: String,
        preferredModel: ElevenLabsModel = ElevenLabsModel.ELEVEN_V3
    ): VoiceLookupState = withContext(Dispatchers.IO) {
        val voiceId = extractVoiceId(rawIdOrUrl)
        if (voiceId.length < 6) {
            return@withContext VoiceLookupState.Error("সঠিক ElevenLabs Voice ID অথবা লিঙ্ক দিন।")
        }

        val allKeys = vault.getAllElevenLabsKeys(characterId)
        if (allKeys.isEmpty()) {
            vault.lockVoiceSync(characterId, voiceId, "Locked ID ($voiceId)")
            return@withContext VoiceLookupState.Verified(
                voiceId = voiceId,
                voiceName = "Locked ID ($voiceId)",
                sourceLabel = "লোকাল লক (API Key দিলে প্লে হবে)",
                locked = true
            )
        }

        var lastHttpInfo = ""
        for ((index, rawKey) in allKeys.withIndex()) {
            val apiKey = rawKey.trim().trim('"', '\'')
            val keyLabel = "Key #${index + 1}"

            // 1. Direct voice endpoint
            val direct = fetchDirectVoice(apiKey, voiceId)
            if (direct.name != null) {
                vault.lockVoiceSync(characterId, voiceId, direct.name)
                return@withContext VoiceLookupState.Verified(
                    voiceId = voiceId,
                    voiceName = direct.name,
                    sourceLabel = "Direct /v1/voices ($keyLabel)",
                    locked = true
                )
            }
            if (direct.error != null) lastHttpInfo = "$keyLabel: ${direct.error}"

            // 2. My Voices list (/v1/voices)
            val libraryMatch = searchVoicesList(apiKey, voiceId, "https://api.elevenlabs.io/v1/voices")
            if (libraryMatch != null) {
                vault.lockVoiceSync(characterId, libraryMatch.first, libraryMatch.second)
                return@withContext VoiceLookupState.Verified(
                    voiceId = libraryMatch.first,
                    voiceName = libraryMatch.second,
                    sourceLabel = "My Voices ($keyLabel)",
                    locked = true
                )
            }

            // 3. v2 Voices list (/v2/voices)
            val v2Match = searchVoicesList(apiKey, voiceId, "https://api.elevenlabs.io/v2/voices?page_size=100")
            if (v2Match != null) {
                vault.lockVoiceSync(characterId, v2Match.first, v2Match.second)
                return@withContext VoiceLookupState.Verified(
                    voiceId = v2Match.first,
                    voiceName = v2Match.second,
                    sourceLabel = "My Voices v2 ($keyLabel)",
                    locked = true
                )
            }

            // 4. Shared Voice Library
            val sharedMatch = searchSharedVoices(apiKey, voiceId)
            if (sharedMatch != null) {
                vault.lockVoiceSync(characterId, sharedMatch.first, sharedMatch.second)
                return@withContext VoiceLookupState.Verified(
                    voiceId = sharedMatch.first,
                    voiceName = sharedMatch.second,
                    sourceLabel = "Shared Library ($keyLabel)",
                    locked = true
                )
            }

            // 5. Fallback TTS probe for restricted keys (missing voices_read scope) or newly added voices
            if (RAW_VOICE_ID_REGEX.matches(voiceId)) {
                val probe = synthesizeProbe(apiKey, voiceId, preferredModel)
                if (probe.isSuccess) {
                    val label = "Voice $voiceId"
                    vault.lockVoiceSync(characterId, voiceId, label)
                    return@withContext VoiceLookupState.Verified(
                        voiceId = voiceId,
                        voiceName = label,
                        sourceLabel = "TTS Probe Verified ($keyLabel)",
                        locked = true
                    )
                } else {
                    lastHttpInfo = "$keyLabel TTS Probe: ${probe.exceptionOrNull()?.localizedMessage}"
                }
            }
        }

        VoiceLookupState.Error(
            if (lastHttpInfo.isNotBlank()) "ভয়েস পাওয়া যায়নি ($lastHttpInfo)"
            else "সব ${allKeys.size}টি API Key চেক করেও ভয়েস যাচাই করা যায়নি।"
        )
    }

    private data class LookupResult(val name: String? = null, val error: String? = null)

    private fun fetchDirectVoice(apiKey: String, voiceId: String): LookupResult {
        return try {
            val req = Request.Builder()
                .url("https://api.elevenlabs.io/v1/voices/$voiceId")
                .addHeader("xi-api-key", apiKey)
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return LookupResult(error = "HTTP ${res.code} ${extractError(body)}")
                }
                val json = JSONObject(body)
                val name = json.optString("name").takeIf { it.isNotBlank() }
                LookupResult(name = name)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Direct voice lookup failed", e)
            LookupResult(error = e.localizedMessage)
        }
    }

    private fun searchVoicesList(apiKey: String, query: String, url: String): Pair<String, String>? {
        return try {
            val req = Request.Builder()
                .url(url)
                .addHeader("xi-api-key", apiKey)
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("voices") ?: return null
                for (i in 0 until arr.length()) {
                    val item = arr.getJSONObject(i)
                    val id = item.optString("voice_id")
                    val name = item.optString("name", id)
                    if (id.equals(query, ignoreCase = true) || name.equals(query, ignoreCase = true) ||
                        name.contains(query, ignoreCase = true)
                    ) {
                        return id to name
                    }
                }
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Voices list search failed: $url", e)
            null
        }
    }

    private fun searchSharedVoices(apiKey: String, query: String): Pair<String, String>? {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val req = Request.Builder()
                .url("https://api.elevenlabs.io/v1/shared-voices?search=$encoded&page_size=20")
                .addHeader("xi-api-key", apiKey)
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("voices") ?: return null
                for (i in 0 until arr.length()) {
                    val item = arr.getJSONObject(i)
                    val id = item.optString("voice_id")
                    val name = item.optString("name", id)
                    if (id.equals(query, ignoreCase = true) || name.contains(query, ignoreCase = true)) {
                        return id to name
                    }
                }
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Shared voices search failed", e)
            null
        }
    }

    private fun synthesizeProbe(apiKey: String, voiceId: String, model: ElevenLabsModel): Result<Unit> {
        val attempts = listOf(
            model.modelId to false,
            "eleven_multilingual_v2" to false
        )
        var lastErr = "Unknown error"
        for ((modelId, useLang) in attempts) {
            try {
                val payload = buildPayload("হ্যালো", modelId, useLang, VoiceEmotion.CALM)
                val req = Request.Builder()
                    .url("https://api.elevenlabs.io/v1/text-to-speech/$voiceId?output_format=mp3_22050_32")
                    .addHeader("xi-api-key", apiKey)
                    .addHeader("Accept", "audio/mpeg")
                    .post(payload.toString().toRequestBody(JSON_MEDIA))
                    .build()
                client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val bytes = res.body?.bytes()
                        if (bytes != null && bytes.isNotEmpty()) {
                            return Result.success(Unit)
                        }
                    } else {
                        lastErr = "HTTP ${res.code}: ${extractError(res.body?.string().orEmpty())}"
                    }
                }
            } catch (e: Exception) {
                lastErr = e.localizedMessage ?: "Probe failed"
            }
        }
        return Result.failure(IllegalStateException(lastErr))
    }

    private fun buildPayload(
        text: String,
        modelId: String,
        includeBengaliLangCode: Boolean,
        emotion: VoiceEmotion
    ): JSONObject {
        val isV3 = modelId == "eleven_v3"
        return JSONObject().apply {
            put("text", text.take(2500))
            put("model_id", modelId)
            if (includeBengaliLangCode) {
                put("language_code", "bn")
            }
            put("voice_settings", JSONObject().apply {
                if (isV3) {
                    put("stability", snapStabilityForV3(emotion.elevenStability))
                    put("similarity_boost", emotion.elevenSimilarity.toDouble())
                } else {
                    put("stability", emotion.elevenStability.toDouble())
                    put("similarity_boost", emotion.elevenSimilarity.toDouble())
                    put("style", emotion.elevenStyle.toDouble())
                    put("use_speaker_boost", true)
                }
            })
        }
    }

    /**
     * Synthesizes speech with persistent disk caching and automatic model/language_code fallback
     * so `eleven_v3`, `flash_v2_5`, `turbo_v2_5`, and `multilingual_v2` never fail silently.
     */
    suspend fun synthesizeToFile(
        characterId: CharacterId,
        text: String,
        model: ElevenLabsModel,
        emotion: VoiceEmotion
    ): Result<File> = withContext(Dispatchers.IO) {
        val voiceId = vault.getLockedVoiceId(characterId).trim()
        if (voiceId.isBlank()) {
            return@withContext Result.failure(IllegalStateException("এই ক্যারেক্টারের জন্য কোনো ElevenLabs Voice ID লক করা নেই।"))
        }
        val keys = vault.getAllElevenLabsKeys(characterId)
        if (keys.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("ElevenLabs API Key সেট করা নেই।"))
        }

        val cleanText = text.trim().take(2500)
        val cacheFile = File(cacheDir(), "${sha256("el|$voiceId|${model.modelId}|${emotion.name}|$cleanText")}.mp3")
        if (cacheFile.exists() && cacheFile.length() > 512L) {
            return@withContext Result.success(cacheFile)
        }

        // Fallback chain handles strict model/language_code rejections automatically
        val attemptConfigs = buildList {
            if (model.supportsLanguageCode) add(model.modelId to true)
            add(model.modelId to false)
            if (model.modelId != "eleven_multilingual_v2") {
                add("eleven_multilingual_v2" to false)
            }
        }.distinct()

        var lastError: Exception = IllegalStateException("ElevenLabs synthesis failed")
        val keyErrors = mutableListOf<String>()
        for ((idx, rawKey) in keys.withIndex()) {
            val apiKey = rawKey.trim().trim('"', '\'')
            for ((modelId, useLang) in attemptConfigs) {
                try {
                    val payload = buildPayload(cleanText, modelId, useLang, emotion)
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
                            if (bytes.size > 256) {
                                cacheFile.writeBytes(bytes)
                                return@withContext Result.success(cacheFile)
                            }
                        } else {
                            val err = extractError(res.body?.string().orEmpty())
                            lastError = IllegalStateException("Key #${idx + 1} (HTTP ${res.code}): $err")
                            if (res.code == 401 || res.code == 403) {
                                keyErrors.add("Key #${idx + 1}: $err")
                                break
                            }
                        }
                    }
                } catch (e: Exception) {
                    lastError = e
                }
            }
        }
        val finalMsg = if (keyErrors.isNotEmpty()) keyErrors.joinToString(" | ") else lastError.localizedMessage.orEmpty()
        Result.failure(IllegalStateException(finalMsg))
    }

    /**
     * Checks live remaining credit quota on every saved ElevenLabs API key using /v1/user/subscription
     * so users can instantly verify which key is full vs empty.
     */
    suspend fun checkAllKeysQuota(preferredCharacter: CharacterId? = null): List<ElevenKeyQuotaStatus> =
        withContext(Dispatchers.IO) {
            val keys = vault.getAllElevenLabsKeys(preferredCharacter)
            keys.mapIndexed { idx, rawKey ->
                val apiKey = rawKey.trim().trim('"', '\'')
                val masked = if (apiKey.length >= 10) "${apiKey.take(5)}…${apiKey.takeLast(4)}" else "****"
                try {
                    val req = Request.Builder()
                        .url("https://api.elevenlabs.io/v1/user/subscription")
                        .addHeader("xi-api-key", apiKey)
                        .get()
                        .build()
                    client.newCall(req).execute().use { res ->
                        val body = res.body?.string().orEmpty()
                        if (!res.isSuccessful) {
                            val msg = extractError(body)
                            ElevenKeyQuotaStatus(idx + 1, masked, "error", 0, 0, 0, isError = true, errorText = "HTTP ${res.code}: $msg")
                        } else {
                            val json = JSONObject(body)
                            val tier = json.optString("tier", "unknown")
                            val used = json.optLong("character_count", 0L)
                            val limit = json.optLong("character_limit", 0L)
                            val rem = (limit - used).coerceAtLeast(0L)
                            ElevenKeyQuotaStatus(idx + 1, masked, tier, used, limit, rem)
                        }
                    }
                } catch (e: Exception) {
                    ElevenKeyQuotaStatus(idx + 1, masked, "error", 0, 0, 0, isError = true, errorText = e.localizedMessage ?: "Network error")
                }
            }
        }

    private fun extractError(body: String): String {
        val raw = try {
            val json = JSONObject(body)
            val detail = json.opt("detail")
            when (detail) {
                is JSONObject -> detail.optString("message", body.take(160))
                is String -> detail.take(160)
                else -> body.take(160)
            }
        } catch (_: Exception) {
            body.take(160)
        }
        val lower = raw.lowercase()
        return when {
            "quota" in lower || "credits remaining" in lower || "exceeds your quota" in lower ->
                "ক্রেডিট শেষ (0 বাকি)! অন্য Key দিন বা Quota চেক করুন।"
            "invalid_api_key" in lower || "unauthorized" in lower ->
                "API Key সঠিক নয় বা পারমিশন নেই।"
            else -> raw
        }
    }

    private fun sha256(input: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(24)
    }
}
