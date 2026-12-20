package com.example.voice

import android.content.Context
import android.util.Log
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

private const val TAG = "GeminiTtsClient"
private const val GEMINI_TTS_MODEL = "gemini-3.1-flash-tts-preview"
private const val TTS_TIMEOUT_MS = 20_000L
private val RATE_REGEX = Regex("rate=(\\d+)", RegexOption.IGNORE_CASE)

/**
 * Synthesizes natural Bengali/English speech via Firebase AI Logic (free tier, no API key needed)
 * using `gemini-3.1-flash-tts-preview` and Google's prebuilt voices (Aoede, Kore, Puck, Charon,
 * Fenrir, Orus, Leda, Zephyr, Autonoe, Despina, Algenib, Enceladus).
 */
class GeminiTtsClient(private val context: Context) {

    @OptIn(PublicPreviewAPI::class)
    suspend fun synthesizeToPlayableFile(
        text: String,
        voiceId: String,
        emotion: VoiceEmotion
    ): Result<File> = withContext(Dispatchers.IO) {
        val preset = GoogleVoiceCatalog.find(voiceId)
        val cleanText = text.trim().take(700)
        if (cleanText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("ফাঁকা টেক্সট পড়া যাবে না।"))
        }

        val emotionHint = when (emotion) {
            VoiceEmotion.JOY -> "happy, cheerful, warm"
            VoiceEmotion.CARING -> "gentle, caring, affectionate, soothing"
            VoiceEmotion.EXCITED -> "energetic, playful, expressive"
            VoiceEmotion.ANGRY -> "dramatic, intense, bold, deep"
            VoiceEmotion.CALM -> "calm, clear, confident, natural"
        }

        val prompt = "Read the following text aloud naturally in Bengali/English with a $emotionHint tone. Output only speech without adding extra words:\n$cleanText"

        try {
            val response = withTimeout(TTS_TIMEOUT_MS) {
                val model = Firebase.ai.generativeModel(
                    modelName = GEMINI_TTS_MODEL,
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

            if (audioPart == null || audioPart.inlineData.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("Gemini TTS থেকে অডিও ডেটা পাওয়া যায়নি।")
                )
            }

            val mime = audioPart.mimeType.lowercase()
            val rawBytes = audioPart.inlineData
            val outFile = writePlayableAudioFile(rawBytes, mime)
            Result.success(outFile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.e(TAG, "Gemini TTS failed for voice=${preset.id}", e)
            Result.failure(e)
        }
    }

    private fun writePlayableAudioFile(bytes: ByteArray, mimeType: String): File {
        val dir = File(context.cacheDir, "jara_tts").apply { mkdirs() }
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

        val outFile = File(dir, "gemini_${System.currentTimeMillis()}.$ext")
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
        buffer.putInt(16) // PCM chunk size
        buffer.putShort(1.toShort()) // Audio format = PCM
        buffer.putShort(channels.toShort())
        buffer.putInt(sampleRate)
        buffer.putInt(byteRate)
        buffer.putShort(blockAlign)
        buffer.putShort(bitsPerSample.toShort())
        buffer.put("data".toByteArray(Charsets.US_ASCII))
        buffer.putInt(pcmDataSize)
        return buffer.array()
    }
}
