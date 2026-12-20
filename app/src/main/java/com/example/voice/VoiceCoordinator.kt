package com.example.voice

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.core.model.CharacterId
import com.example.core.model.ElevenLabsModel
import com.example.core.model.GoogleVoiceCatalog
import com.example.core.model.VoiceEmotion
import com.example.core.security.SecureKeyVault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.UUID

private const val TAG = "VoiceCoordinator"

/**
 * Unified voice engine:
 * 1) ElevenLabs locked voice (when enabled & locked with user key)
 * 2) Google Gemini Free AI Voice (`gemini-3.1-flash-tts-preview`) via Firebase AI Logic —
 *    all 12 prebuilt voices (Aoede, Kore, Leda, Zephyr, Autonoe, Despina, Orus, Charon,
 *    Fenrir, Puck, Algenib, Enceladus) available for EVERY character with zero API key needed
 * 3) On-device Android TextToSpeech fallback (offline / transient error safety)
 * 4) Crash-hardened silent SpeechRecognizer listening with permission check & safe DND handling
 */
class VoiceCoordinator(
    private val context: Context,
    private val vault: SecureKeyVault,
    private val elevenLabsClient: ElevenLabsClient,
    private val geminiTtsClient: GeminiTtsClient
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val notificationManager: NotificationManager? =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var activeSpeechJob: Job? = null

    private var savedNotificationVol: Int? = null
    private var savedSystemVol: Int? = null
    private var savedRingVol: Int? = null

    private val pendingUtteranceCallbacks = mutableMapOf<String, () -> Unit>()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private val _activeVoiceSource = MutableStateFlow("")
    val activeVoiceSource: StateFlow<String> = _activeVoiceSource.asStateFlow()

    init {
        mainHandler.post { initTts() }
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    try {
                        val bnLocale = Locale.forLanguageTag("bn-BD")
                        val res = tts?.setLanguage(bnLocale)
                        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                            tts?.setLanguage(Locale.forLanguageTag("bn-IN"))
                        }
                        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                _isSpeaking.value = true
                            }

                            override fun onDone(utteranceId: String?) {
                                _isSpeaking.value = false
                                val cb = utteranceId?.let { pendingUtteranceCallbacks.remove(it) }
                                if (cb != null) mainHandler.post(cb)
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                _isSpeaking.value = false
                                val cb = utteranceId?.let { pendingUtteranceCallbacks.remove(it) }
                                if (cb != null) mainHandler.post(cb)
                            }
                        })
                        ttsReady = true
                        Log.d(TAG, "Android TTS fallback initialized cleanly")
                    } catch (e: Throwable) {
                        Log.w(TAG, "TTS configuration failed", e)
                        ttsReady = false
                    }
                } else {
                    Log.w(TAG, "TTS init status: $status")
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "TTS engine unavailable on this device", e)
            tts = null
            ttsReady = false
        }
    }

    fun setSpeakerphone(enabled: Boolean) {
        try {
            val am = audioManager ?: return
            am.mode = if (enabled) AudioManager.MODE_NORMAL else AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = enabled
        } catch (e: Throwable) {
            Log.w(TAG, "Speaker toggle failed", e)
        }
    }

    fun stopSpeaking() {
        try {
            activeSpeechJob?.cancel()
        } catch (_: Throwable) {
        }
        activeSpeechJob = null

        try {
            mediaPlayer?.stop()
        } catch (_: Throwable) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Throwable) {
        }
        mediaPlayer = null

        try {
            tts?.stop()
        } catch (_: Throwable) {
        }
        pendingUtteranceCallbacks.clear()
        _isSpeaking.value = false
    }

    /**
     * Speaks text using:
     * 1) ElevenLabs locked voice (if enabled & locked with user key)
     * 2) Google Gemini Free AI TTS (`gemini-3.1-flash-tts-preview`) with chosen prebuilt voice
     * 3) Safe on-device Android TTS fallback
     */
    fun speak(
        characterId: CharacterId,
        text: String,
        googleVoiceId: String,
        emotion: VoiceEmotion,
        useElevenLabs: Boolean,
        elevenModel: ElevenLabsModel,
        useGoogleAiTts: Boolean = true,
        onComplete: (() -> Unit)? = null
    ) {
        stopSpeaking()
        val cleanText = cleanForSpeech(text)
        if (cleanText.isBlank()) {
            onComplete?.invoke()
            return
        }

        val canTryEleven = useElevenLabs && vault.isVoiceLocked(characterId) &&
            vault.getAllElevenLabsKeys(characterId).isNotEmpty()

        when {
            canTryEleven -> {
                _activeVoiceSource.value = "ElevenLabs (${elevenModel.modelId})"
                activeSpeechJob = scope.launch {
                    try {
                        val result = elevenLabsClient.synthesizeToFile(characterId, cleanText, elevenModel, emotion)
                        result.onSuccess { file ->
                            playAudioFile(file, onComplete)
                        }.onFailure { err ->
                            Log.w(TAG, "ElevenLabs failed, trying Google Gemini TTS", err)
                            _voiceError.value = "ElevenLabs: ${err.localizedMessage}"
                            if (useGoogleAiTts) {
                                synthesizeAndPlayGemini(cleanText, googleVoiceId, emotion, onComplete)
                            } else {
                                speakWithAndroidTtsFallback(cleanText, googleVoiceId, emotion, onComplete)
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        Log.e(TAG, "Unexpected ElevenLabs error", e)
                        speakWithAndroidTtsFallback(cleanText, googleVoiceId, emotion, onComplete)
                    }
                }
            }
            useGoogleAiTts -> {
                activeSpeechJob = scope.launch {
                    synthesizeAndPlayGemini(cleanText, googleVoiceId, emotion, onComplete)
                }
            }
            else -> {
                speakWithAndroidTtsFallback(cleanText, googleVoiceId, emotion, onComplete)
            }
        }
    }

    fun speakWithGooglePreset(
        text: String,
        googleVoiceId: String,
        emotion: VoiceEmotion,
        useGoogleAiTts: Boolean = true,
        onComplete: (() -> Unit)? = null
    ) {
        stopSpeaking()
        val cleanText = cleanForSpeech(text)
        if (cleanText.isBlank()) {
            onComplete?.invoke()
            return
        }
        if (useGoogleAiTts) {
            activeSpeechJob = scope.launch {
                synthesizeAndPlayGemini(cleanText, googleVoiceId, emotion, onComplete)
            }
        } else {
            speakWithAndroidTtsFallback(cleanText, googleVoiceId, emotion, onComplete)
        }
    }

    private suspend fun synthesizeAndPlayGemini(
        cleanText: String,
        googleVoiceId: String,
        emotion: VoiceEmotion,
        onComplete: (() -> Unit)?
    ) {
        val preset = GoogleVoiceCatalog.find(googleVoiceId)
        _activeVoiceSource.value = "Google AI • ${preset.displayName}"
        _isSpeaking.value = true
        try {
            val result = geminiTtsClient.synthesizeToPlayableFile(cleanText, preset.id, emotion)
            result.onSuccess { file ->
                playAudioFile(file, onComplete)
            }.onFailure { err ->
                Log.w(TAG, "Gemini TTS failed, falling back to Android TTS", err)
                _activeVoiceSource.value = "Google TTS (ডিভাইস) • ${preset.displayName}"
                speakWithAndroidTtsFallback(cleanText, preset.id, emotion, onComplete)
            }
        } catch (e: CancellationException) {
            _isSpeaking.value = false
            throw e
        } catch (e: Throwable) {
            Log.e(TAG, "Gemini TTS unexpected error", e)
            speakWithAndroidTtsFallback(cleanText, preset.id, emotion, onComplete)
        }
    }

    private fun playAudioFile(file: File, onComplete: (() -> Unit)?) {
        mainHandler.post {
            try {
                try {
                    mediaPlayer?.release()
                } catch (_: Throwable) {
                }
                val mp = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    setDataSource(file.absolutePath)
                    setOnPreparedListener { player ->
                        try {
                            _isSpeaking.value = true
                            player.start()
                        } catch (e: Throwable) {
                            Log.e(TAG, "MediaPlayer start failed", e)
                            _isSpeaking.value = false
                            file.delete()
                            onComplete?.invoke()
                        }
                    }
                    setOnCompletionListener { player ->
                        _isSpeaking.value = false
                        try {
                            player.release()
                        } catch (_: Throwable) {
                        }
                        mediaPlayer = null
                        file.delete()
                        onComplete?.invoke()
                    }
                    setOnErrorListener { player, what, extra ->
                        Log.w(TAG, "MediaPlayer error what=$what extra=$extra")
                        _isSpeaking.value = false
                        try {
                            player.release()
                        } catch (_: Throwable) {
                        }
                        mediaPlayer = null
                        file.delete()
                        onComplete?.invoke()
                        true
                    }
                    prepareAsync()
                }
                mediaPlayer = mp
            } catch (e: Throwable) {
                Log.e(TAG, "MediaPlayer setup failed", e)
                _isSpeaking.value = false
                file.delete()
                onComplete?.invoke()
            }
        }
    }

    private fun speakWithAndroidTtsFallback(
        text: String,
        googleVoiceId: String,
        emotion: VoiceEmotion,
        onComplete: (() -> Unit)? = null
    ) {
        val preset = GoogleVoiceCatalog.find(googleVoiceId)
        _activeVoiceSource.value = "ডিভাইস TTS • ${preset.displayName}"
        val engine = tts
        if (!ttsReady || engine == null) {
            _isSpeaking.value = false
            mainHandler.postDelayed({
                onComplete?.invoke()
            }, (text.length * 36L).coerceIn(1200L, 3600L))
            return
        }

        try {
            val combinedPitch = (preset.pitch * emotion.ttsPitch).coerceIn(0.6f, 1.5f)
            val combinedRate = (preset.rate * emotion.ttsSpeechRate).coerceIn(0.7f, 1.4f)
            engine.setPitch(combinedPitch)
            engine.setSpeechRate(combinedRate)

            val utteranceId = UUID.randomUUID().toString()
            if (onComplete != null) {
                pendingUtteranceCallbacks[utteranceId] = onComplete
            }
            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
            }
            _isSpeaking.value = true
            val res = engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
            if (res != TextToSpeech.SUCCESS) {
                pendingUtteranceCallbacks.remove(utteranceId)
                _isSpeaking.value = false
                mainHandler.postDelayed({ onComplete?.invoke() }, 900L)
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Android TTS speak threw exception", e)
            _isSpeaking.value = false
            mainHandler.postDelayed({ onComplete?.invoke() }, 700L)
        }
    }

    fun startSilentListening(
        silentMute: Boolean = true,
        languageTag: String = "bn-BD",
        onFinalResult: (String) -> Unit,
        onListeningError: ((String) -> Unit)? = null
    ) {
        mainHandler.post {
            try {
                val hasMicPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasMicPermission) {
                    val msg = "মাইক্রোফোন পারমিশন দিন।"
                    _voiceError.value = msg
                    onListeningError?.invoke(msg)
                    return@post
                }

                val available = try {
                    SpeechRecognizer.isRecognitionAvailable(context)
                } catch (e: Throwable) {
                    Log.w(TAG, "SpeechRecognizer availability check failed", e)
                    false
                }
                if (!available) {
                    val msg = "এই ডিভাইসে ভয়েস রিকগনিশন সার্ভিস পাওয়া যায়নি (Google অ্যাপ চালু/আপডেট করুন)।"
                    _voiceError.value = msg
                    onListeningError?.invoke(msg)
                    return@post
                }

                // Interrupt AI speech when user barges in to speak
                if (_isSpeaking.value) stopSpeaking()
                destroyRecognizerImmediate()

                if (silentMute) muteBeepStreamsSafely()

                val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
                speechRecognizer = recognizer
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                        _partialTranscript.value = ""
                    }

                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        _isListening.value = false
                        restoreBeepStreamsSafely()
                    }

                    override fun onError(error: Int) {
                        _isListening.value = false
                        restoreBeepStreamsSafely()
                        val msg = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH -> "কিছু শোনা যায়নি, আবার বলুন।"
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "সময় শেষ, মাইকে ট্যাপ করে আবার বলুন।"
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "মাইক্রোফোন পারমিশন দিন।"
                            SpeechRecognizer.ERROR_NETWORK -> "ভয়েস নেটওয়ার্ক সমস্যা।"
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "নেটওয়ার্ক টাইমআউট, আবার চেষ্টা করুন।"
                            SpeechRecognizer.ERROR_AUDIO -> "মাইক্রোফোন অডিও এরর।"
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "ভয়েস ইঞ্জিন ব্যস্ত, একটু পরে চেষ্টা করুন।"
                            else -> "ভয়েস এরর ($error)"
                        }
                        if (error != SpeechRecognizer.ERROR_CLIENT) {
                            onListeningError?.invoke(msg)
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        restoreBeepStreamsSafely()
                        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull().orEmpty()
                        _partialTranscript.value = ""
                        if (text.isNotBlank()) onFinalResult(text)
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull().orEmpty()
                        _partialTranscript.value = partial
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                }
                recognizer.startListening(intent)
            } catch (e: Throwable) {
                Log.e(TAG, "Failed to start silent listening", e)
                restoreBeepStreamsSafely()
                _isListening.value = false
                val msg = "মাইক্রোফোন চালু করা যায়নি: ${e.localizedMessage ?: "অজানা ত্রুটি"}"
                _voiceError.value = msg
                onListeningError?.invoke(msg)
            }
        }
    }

    private fun destroyRecognizerImmediate() {
        try {
            speechRecognizer?.stopListening()
        } catch (_: Throwable) {
        }
        try {
            speechRecognizer?.destroy()
        } catch (_: Throwable) {
        }
        speechRecognizer = null
        _isListening.value = false
    }

    fun stopListening() {
        mainHandler.post {
            destroyRecognizerImmediate()
            restoreBeepStreamsSafely()
        }
    }

    private fun muteBeepStreamsSafely() {
        val am = audioManager ?: return
        val hasDndPolicy = try {
            notificationManager?.isNotificationPolicyAccessGranted == true
        } catch (_: Throwable) {
            false
        }
        try {
            if (savedSystemVol == null) {
                savedSystemVol = am.getStreamVolume(AudioManager.STREAM_SYSTEM)
                am.setStreamVolume(AudioManager.STREAM_SYSTEM, 0, 0)
            }
        } catch (_: Throwable) {
        }
        try {
            if (savedNotificationVol == null) {
                savedNotificationVol = am.getStreamVolume(AudioManager.STREAM_NOTIFICATION)
                am.setStreamVolume(AudioManager.STREAM_NOTIFICATION, 0, 0)
            }
        } catch (_: Throwable) {
        }
        if (hasDndPolicy) {
            try {
                if (savedRingVol == null) {
                    savedRingVol = am.getStreamVolume(AudioManager.STREAM_RING)
                    am.setStreamVolume(AudioManager.STREAM_RING, 0, 0)
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun restoreBeepStreamsSafely() {
        val am = audioManager ?: return
        mainHandler.postDelayed({
            savedSystemVol?.let {
                try {
                    am.setStreamVolume(AudioManager.STREAM_SYSTEM, it, 0)
                } catch (_: Throwable) {
                }
                savedSystemVol = null
            }
            savedNotificationVol?.let {
                try {
                    am.setStreamVolume(AudioManager.STREAM_NOTIFICATION, it, 0)
                } catch (_: Throwable) {
                }
                savedNotificationVol = null
            }
            savedRingVol?.let {
                try {
                    am.setStreamVolume(AudioManager.STREAM_RING, it, 0)
                } catch (_: Throwable) {
                }
                savedRingVol = null
            }
        }, 250L)
    }

    private fun cleanForSpeech(text: String): String = text
        .replace(Regex("```[\\s\\S]*?```"), " কোড ব্লক স্ক্রিনে দেওয়া হয়েছে। ")
        .replace(Regex("[*_#`]+"), " ")
        .trim()
        .take(900)

    fun clearError() {
        _voiceError.value = null
    }

    fun release() {
        stopSpeaking()
        stopListening()
        try {
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
    }
}
