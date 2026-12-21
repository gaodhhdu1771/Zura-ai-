package com.example.voice

import android.content.Context
import android.util.Log
import com.example.app.isFirebaseInitialized
import com.example.core.model.CharacterId
import com.example.core.model.GoogleTtsModel
import com.example.core.model.GoogleVoiceCatalog
import com.example.core.model.VoiceEmotion
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

private const val TAG = "GeminiTtsClient"
private const val TTS_TIMEOUT_MS = 18_000L
private val RATE_REGEX = Regex("rate=(\\d+)", RegexOption.IGNORE_CASE)

/**
 * Synthesizes expressive, studio-grade Bengali/English speech via Firebase AI Logic (no API key needed).
 * Defaults to `gemini-3.8-flash-tts` with automatic failover to `gemini-3.8-flash-lite-tts` and
 * `gemini-3.1-flash-tts-preview`, plus persistent disk caching so repeated lines play in <15ms.
 */
class GeminiTtsClient(private val context: Context) {

    private fun cacheDir(): File = File(context.cacheDir, "jara_tts_cache").apply { mkdirs() }

    @OptIn(PublicPreviewAPI::class)
    suspend fun synthesizeToPlayableFile(
        text: String,
        voiceId: String,
        emotion: VoiceEmotion,
        preferredModel: GoogleTtsModel = GoogleTtsModel.GEMINI_3_8_FLASH_TTS,
        characterId: CharacterId? = null
    ): Result<Pair<File, String>> = withContext(Dispatchers.IO) {
        val preset = GoogleVoiceCatalog.find(voiceId)
        val cleanText = text.trim().take(700)
        if (cleanText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("ফাঁকা টেক্সট পড়া যাবে না।"))
        }

        val charTag = characterId?.name ?: "GEN"
        val cacheKey = sha256("gm|${preferredModel.modelId}|$charTag|${preset.id}|${emotion.name}|$cleanText")
        val cachedWav = File(cacheDir(), "$cacheKey.wav")
        if (cachedWav.exists() && cachedWav.length() > 512L) {
            return@withContext Result.success(cachedWav to "${preferredModel.label} (Cached)")
        }

        if (!isFirebaseInitialized(context)) {
            return@withContext Result.failure(
                IllegalStateException("Firebase কনফিগ নেই (app/google-services.json মিসিং) — ডিভাইস TTS চলছে।")
            )
        }

        val emotionHint = when (emotion) {
            VoiceEmotion.JOY -> "warm, joyful, smiling, lively"
            VoiceEmotion.CARING -> "deeply loving, tender, sweet, affectionate, gentle, comforting"
            VoiceEmotion.EXCITED -> "energetic, playful, teasing, dynamic, expressive"
            VoiceEmotion.ANGRY -> "bold, intense, fierce, dramatic, commanding"
            VoiceEmotion.CALM -> "calm, clear, confident, natural conversational"
        }

        val characterActing = when (characterId) {
            CharacterId.MAYA -> "Act as a loving, caring, warm, intelligent female companion speaking to someone dear."
            CharacterId.FRIDAY -> "Act as a crisp, loyal, polite, ultra-efficient executive AI assistant."
            CharacterId.JARVIS -> "Act as a sharp, composed, articulate genius tech engineer."
            CharacterId.ULTRON -> "Act as a witty, smirking, cheeky, sarcastic best-friend/frenemy who loves playful roasting."
            CharacterId.VENOM -> "Act as a deep, fierce, gravelly, intensely dramatic anti-hero creative director."
            null -> ""
        }

        val prompt = "Speak naturally in fluent colloquial Bengali (with smooth pronunciation for English words) in a $emotionHint tone. $characterActing Output only the spoken audio:\n$cleanText"

        val modelChain = buildList {
            add(preferredModel)
            if (preferredModel != GoogleTtsModel.GEMINI_3_8_FLASH_TTS) add(GoogleTtsModel.GEMINI_3_8_FLASH_TTS)
            if (preferredModel != GoogleTtsModel.GEMINI_3_8_FLASH_LITE_TTS) add(GoogleTtsModel.GEMINI_3_8_FLASH_LITE_TTS)
            if (preferredModel != GoogleTtsModel.GEMINI_3_1_FLASH_TTS_PREVIEW) add(GoogleTtsModel.GEMINI_3_1_FLASH_TTS_PREVIEW)
        }

        var lastError: Throwable = IllegalStateException("Gemini TTS থেকে অডিও পাওয়া যায়নি।")

        for (candidate in modelChain) {
            try {
                val response = withTimeout(TTS_TIMEOUT_MS) {
                    val model = Firebase.ai.generativeModel(
                        modelName = candidate.modelId,
                        generationConfig = generationConfig {
                            responseModalities = listOf(ResponseModality.AUDIO)
                            speechConfig = SpeechConfig(voice = Voice(voiceName = preset.id))
                        }
                    )
                    model.generateContent(prompt)
                }

                val audioPart = response.candidates
                    .asSequence()
                    .flatMap { it.content.parts.asSequence() }
                    .filterIsInstance<InlineDataPart>()
                    .firstOrNull { part ->
                        part.inlineData.isNotEmpty() &&
                            (part.mimeType.startsWith("audio/", ignoreCase = true) || part.mimeType.isBlank())
                    }

                if (audioPart != null && audioPart.inlineData.isNotEmpty()) {
                    val outFile = writePlayableAudioFile(audioPart.inlineData, audioPart.mimeType.lowercase(), cacheKey)
                    return@withContext Result.success(outFile to candidate.label)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                lastError = e
                Log.w(TAG, "TTS model ${candidate.modelId} failed for voice=${preset.id}: ${e.localizedMessage}")
            }
        }

        Result.failure(lastError)
    }

    private fun writePlayableAudioFile(bytes: ByteArray, mimeType: String, cacheKey: String): File {
        val dir = cacheDir()
        val isWavHeaderPresent = bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()

        val ext = when {
            isWavHeaderPresent || mimeType.contains("wav") -> "wav"
            mimeType.contains("mp3") || mimeType.contains("mpeg") -> "mp3"
            mimeType.contains("ogg") || mimeType.contains("opus") -> "ogg"
            else -> "wav"
        }

        val outFile = File(dir, "$cacheKey.$ext")
        val needsWavWrap = !isWavHeaderPresent &&
            (mimeType.contains("l16") || mimeType.contains("pcm") || (!mimeType.contains("mp3") && !mimeType.contains("mpeg") && !mimeType.contains("ogg")))

        FileOutputStream(outFile).use { fos ->
            if (needsWavWrap) {
                val sampleRate = RATE_REGEX.find(mimeType)?.groupValues?.get(1)?.toIntOrNull() ?: 24_000
                fos.write(createWavHeader(pcmDataSize = bytes.size, sampleRate = sampleRate, channels = 1, bitsPerSample = 16))
            }
            fos.write(bytes)
        }
        return outFile
    }

    private fun createWavHeader(
        pcmDataSize: Int,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val totalDataLen = pcmDataSize + 36

        val buffer = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
        buffer.putInt(totalDataLen)
        buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
        buffer.put("fmt ".toByteArray(Charsets.US_ASCII))
        buffer.putInt(16)
        buffer.putShort(1.toShort())
        buffer.putShort(channels.toShort())
        buffer.putInt(sampleRate)
        buffer.putInt(byteRate)
        buffer.putShort(blockAlign)
        buffer.putShort(bitsPerSample.toShort())
        buffer.put("data".toByteArray(Charsets.US_ASCII))
        buffer.putInt(pcmDataSize)
        return buffer.array()
    }

    private fun sha256(input: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(24)
    }
}
