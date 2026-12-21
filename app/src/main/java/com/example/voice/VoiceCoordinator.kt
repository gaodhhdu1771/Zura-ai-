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
import com.example.app.isFirebaseInitialized
import com.example.core.model.CharacterId
import com.example.core.model.ElevenLabsModel
import com.example.core.model.GoogleTtsModel
import com.example.core.model.GoogleVoiceCatalog
import com.example.core.model.VoiceEmotion
import com.example.core.security.SecureKeyVault
import com.example.services.WakeWordForegroundService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sin
import java.io.File
import java.util.Locale
import java.util.UUID

private const val TAG = "VoiceCoordinator"

/**
 * Ultra-fast unified voice coordinator:
 * 1) ElevenLabs locked voice (cached, with automatic eleven_v3 -> multilingual_v2 fallback)
 * 2) Google Gemini Studio TTS (`gemini-3.8-flash-tts` / `gemini-3.8-flash-lite-tts` / preview failover + disk cache)
 * 3) Safe on-device Android TTS fallback (never crashes)
 * 4) Snappy silent SpeechRecognizer tuned for fast end-of-speech handoff
 * 5) Note: Cached audio files are NEVER deleted after playback so repeat phrases play in <15ms.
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

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    @Volatile
    private var femaleAssistantVoiceEnabled: Boolean = true

    @Volatile
    private var currentSpokenText: String = ""

    private var speakPulseJob: Job? = null

    fun setFemaleAssistantVoice(enabled: Boolean) {
        femaleAssistantVoiceEnabled = enabled
    }

    init {
        mainHandler.post { initTts() }
        scope.launch {
            _isSpeaking.collect { speaking ->
                if (speaking) {
                    startSpeakingPulse()
                } else {
                    stopSpeakingPulse()
                }
            }
        }
    }

    private fun startSpeakingPulse() {
        speakPulseJob?.cancel()
        speakPulseJob = scope.launch {
            var t = 0.0
            while (isActive && _isSpeaking.value) {
                val wave = (0.50 + 0.34 * sin(t) + 0.16 * sin(t * 2.7)).toFloat().coerceIn(0.18f, 1.0f)
                _audioLevel.value = wave
                t += 0.58
                delay(75L)
            }
        }
    }

    private fun stopSpeakingPulse() {
        speakPulseJob?.cancel()
        speakPulseJob = null
        if (!_isListening.value) _audioLevel.value = 0f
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
                                currentSpokenText = ""
                                WakeWordForegroundService.currentAiSpokenText = ""
                                _isSpeaking.value = false
                                val cb = utteranceId?.let { pendingUtteranceCallbacks.remove(it) }
                                if (cb != null) mainHandler.post(cb)
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                currentSpokenText = ""
                                WakeWordForegroundService.currentAiSpokenText = ""
                                _isSpeaking.value = false
                                val cb = utteranceId?.let { pendingUtteranceCallbacks.remove(it) }
                                if (cb != null) mainHandler.post(cb)
                            }
                        })
                        ttsReady = true
                    } catch (e: Throwable) {
                        Log.w(TAG, "TTS configuration failed", e)
                        ttsReady = false
                    }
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
        currentSpokenText = ""
        WakeWordForegroundService.currentAiSpokenText = ""
        _isSpeaking.value = false
    }

    fun speak(
        characterId: CharacterId,
        text: String,
        googleVoiceId: String,
        emotion: VoiceEmotion,
        useElevenLabs: Boolean,
        elevenModel: ElevenLabsModel,
        useGoogleAiTts: Boolean = true,
        googleTtsModel: GoogleTtsModel = GoogleTtsModel.GEMINI_3_8_FLASH_TTS,
        onComplete: (() -> Unit)? = null
    ) {
        stopSpeaking()
        val cleanText = cleanForSpeech(text)
        if (cleanText.isBlank()) {
            onComplete?.invoke()
            return
        }
        currentSpokenText = cleanText.lowercase()
        WakeWordForegroundService.currentAiSpokenText = currentSpokenText

        val canTryEleven = useElevenLabs && vault.isVoiceLocked(characterId) &&
            vault.getAllElevenLabsKeys(characterId).isNotEmpty()

        when {
            canTryEleven -> {
                _activeVoiceSource.value = "ElevenLabs • ${elevenModel.modelId}"
                activeSpeechJob = scope.launch {
                    try {
                        val result = elevenLabsClient.synthesizeToFile(characterId, cleanText, elevenModel, emotion)
                        result.onSuccess { file ->
                            playAudioFile(file, deleteAfterPlay = false, onComplete = onComplete)
                        }.onFailure { err ->
                            Log.w(TAG, "ElevenLabs failed, falling back", err)
                            _voiceError.value = "ElevenLabs: ${err.localizedMessage}"
                            if (useGoogleAiTts && isFirebaseInitialized(context)) {
                                synthesizeAndPlayGemini(cleanText, googleVoiceId, emotion, googleTtsModel, characterId, onComplete)
                            } else {
                                _activeVoiceSource.value = "ডিভাইস TTS ফলব্যাক"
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
                    synthesizeAndPlayGemini(cleanText, googleVoiceId, emotion, googleTtsModel, characterId, onComplete)
                }
            }
            else -> {
                speakWithAndroidTtsFallback(cleanText, googleVoiceId, emotion, onComplete)
            }
        }
    }

    fun testElevenLabsVoice(
        characterId: CharacterId,
        elevenModel: ElevenLabsModel,
        emotion: VoiceEmotion
    ) {
        stopSpeaking()
        val sample = "হ্যালো! আমি ${characterId.bengaliName}, এখন তোমার লক করা ElevenLabs ভয়েসে কথা বলছি।"
        _activeVoiceSource.value = "ElevenLabs Test • ${elevenModel.modelId}"
        activeSpeechJob = scope.launch {
            val result = elevenLabsClient.synthesizeToFile(characterId, sample, elevenModel, emotion)
            result.onSuccess { file ->
                playAudioFile(file, deleteAfterPlay = false, onComplete = null)
            }.onFailure { err ->
                _voiceError.value = "ElevenLabs টেস্ট ব্যর্থ: ${err.localizedMessage}"
            }
        }
    }

    fun speakWithGooglePreset(
        text: String,
        googleVoiceId: String,
        emotion: VoiceEmotion,
        useGoogleAiTts: Boolean = true,
        googleTtsModel: GoogleTtsModel = GoogleTtsModel.GEMINI_3_8_FLASH_TTS,
        onComplete: (() -> Unit)? = null
    ) {
        stopSpeaking()
        val cleanText = cleanForSpeech(text)
        if (cleanText.isBlank()) {
            onComplete?.invoke()
            return
        }
        if (useGoogleAiTts && isFirebaseInitialized(context)) {
            activeSpeechJob = scope.launch {
                synthesizeAndPlayGemini(cleanText, googleVoiceId, emotion, googleTtsModel, null, onComplete)
            }
        } else {
            _activeVoiceSource.value = "ডিভাইস TTS (${GoogleVoiceCatalog.find(googleVoiceId).displayName})"
            speakWithAndroidTtsFallback(cleanText, googleVoiceId, emotion, onComplete)
        }
    }

    private suspend fun synthesizeAndPlayGemini(
        cleanText: String,
        googleVoiceId: String,
        emotion: VoiceEmotion,
        googleTtsModel: GoogleTtsModel,
        characterId: CharacterId? = null,
        onComplete: (() -> Unit)?
    ) {
        val preset = GoogleVoiceCatalog.find(googleVoiceId)
        _activeVoiceSource.value = "${googleTtsModel.label} • ${preset.displayName}"
        _isSpeaking.value = true
        try {
            val result = geminiTtsClient.synthesizeToPlayableFile(cleanText, preset.id, emotion, googleTtsModel, characterId)
            result.onSuccess { (file, usedLabel) ->
                _activeVoiceSource.value = "$usedLabel • ${preset.displayName}"
                playAudioFile(file, deleteAfterPlay = false, onComplete = onComplete)
            }.onFailure { err ->
                Log.w(TAG, "Gemini TTS failed, falling back to device TTS", err)
                _activeVoiceSource.value = "ডিভাইস TTS ফলব্যাক • ${preset.displayName}"
                _voiceError.value = "Google AI Voice (${err.localizedMessage?.take(90) ?: "ত্রুটি"}) — ডিভাইস TTS চলছে।"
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

    private fun playAudioFile(file: File, deleteAfterPlay: Boolean, onComplete: (() -> Unit)?) {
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
                            if (deleteAfterPlay) file.delete()
                            onComplete?.invoke()
                        }
                    }
                    setOnCompletionListener { player ->
                        currentSpokenText = ""
                        WakeWordForegroundService.currentAiSpokenText = ""
                        _isSpeaking.value = false
                        try {
                            player.release()
                        } catch (_: Throwable) {
                        }
                        mediaPlayer = null
                        if (deleteAfterPlay) file.delete()
                        onComplete?.invoke()
                    }
                    setOnErrorListener { player, what, extra ->
                        Log.w(TAG, "MediaPlayer error what=$what extra=$extra")
                        currentSpokenText = ""
                        WakeWordForegroundService.currentAiSpokenText = ""
                        _isSpeaking.value = false
                        try {
                            player.release()
                        } catch (_: Throwable) {
                        }
                        mediaPlayer = null
                        if (deleteAfterPlay) file.delete()
                        onComplete?.invoke()
                        true
                    }
                    prepareAsync()
                }
                mediaPlayer = mp
            } catch (e: Throwable) {
                Log.e(TAG, "MediaPlayer setup failed", e)
                _isSpeaking.value = false
                if (deleteAfterPlay) file.delete()
                onComplete?.invoke()
            }
        }
    }

    private fun speakWithAndroidTtsFallback(
        text: String,
        googleVoiceId: String,
        emotion: VoiceEmotion,
        onComplete: (() -> Unit)? = null,
        retryCount: Int = 0
    ) {
        val preset = GoogleVoiceCatalog.find(googleVoiceId)
        val engine = tts
        if (!ttsReady || engine == null) {
            if (retryCount < 2) {
                if (engine == null) initTts()
                mainHandler.postDelayed(
                    { speakWithAndroidTtsFallback(text, googleVoiceId, emotion, onComplete, retryCount + 1) },
                    450L
                )
                return
            }
            _isSpeaking.value = false
            _voiceError.value = "ডিভাইস TTS এখনো প্রস্তুত হয়নি (Google Speech Services চালু করুন)।"
            mainHandler.postDelayed({ onComplete?.invoke() }, 450L)
            return
        }

        try {
            if (femaleAssistantVoiceEnabled) {
                selectBestFemaleSystemVoice(engine)
            } else {
                val bnLocale = Locale.forLanguageTag("bn-IN")
                val res = engine.setLanguage(bnLocale)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(Locale.forLanguageTag("bn-BD"))
                }
            }

            val baseFemaleBoost = if (femaleAssistantVoiceEnabled) 1.08f else 1.0f
            val combinedPitch = (preset.pitch * emotion.ttsPitch * baseFemaleBoost).coerceIn(0.65f, 1.45f)
            val combinedRate = (preset.rate * emotion.ttsSpeechRate).coerceIn(0.75f, 1.35f)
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
            if (_activeVoiceSource.value.isBlank() || _activeVoiceSource.value.startsWith("ডিভাইস")) {
                val voiceTag = if (femaleAssistantVoiceEnabled) "Female 1.08x" else "Standard"
                _activeVoiceSource.value = "System TTS ($voiceTag)"
            }
            val res = engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
            if (res != TextToSpeech.SUCCESS) {
                pendingUtteranceCallbacks.remove(utteranceId)
                _isSpeaking.value = false
                mainHandler.postDelayed({ onComplete?.invoke() }, 300L)
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Android TTS speak threw exception", e)
            _isSpeaking.value = false
            mainHandler.postDelayed({ onComplete?.invoke() }, 250L)
        }
    }

    private fun selectBestFemaleSystemVoice(engine: TextToSpeech) {
        try {
            val allVoices = engine.voices.orEmpty()
            val preferredTags = listOf("bn-in", "bn-bd", "hi-in", "en-us")
            val femaleHints = listOf(
                "female", "woman", "sfg", "iob", "iog", "iod", "bn-in-x-bnf", "bn-in-x-bna",
                "bn-bd-x-ban", "hi-in-x-hia", "hi-in-x-hid", "hi-in-x-hie", "en-us-x-sfg",
                "en-us-x-tpf", "en-us-x-iob", "en-us-x-iog", "en-us-x-iol"
            )
            for (tag in preferredTags) {
                val localeVoices = allVoices.filter { v ->
                    val vTag = v.locale.toLanguageTag().lowercase()
                    vTag == tag || vTag.startsWith(tag.substringBefore('-'))
                }
                if (localeVoices.isEmpty()) continue
                val bestFemale = localeVoices.firstOrNull { v ->
                    val n = v.name.lowercase()
                    val feat = v.features.orEmpty().joinToString(" ").lowercase()
                    femaleHints.any { n.contains(it) || feat.contains(it) } ||
                        (!n.contains("male") && !n.contains("man"))
                } ?: localeVoices.first()
                engine.voice = bestFemale
                return
            }
            val fallback = engine.setLanguage(Locale.forLanguageTag("bn-IN"))
            if (fallback == TextToSpeech.LANG_MISSING_DATA || fallback == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.forLanguageTag("hi-IN"))
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Female voice auto-select skipped", e)
        }
    }

    fun startSilentListening(
        silentMute: Boolean = true,
        languageTag: String = "bn-BD",
        interruptSpeechOnStart: Boolean = true,
        onFinalResult: (String) -> Unit,
        onListeningError: ((String) -> Unit)? = null,
        onRawError: ((Int, String) -> Unit)? = null,
        onBargeIn: (() -> Unit)? = null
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
                } catch (_: Throwable) {
                    false
                }
                if (!available) {
                    val msg = "এই ডিভাইসে ভয়েস রিকগনিশন সার্ভিস পাওয়া যায়নি (Google অ্যাপ চালু/আপডেট করুন)।"
                    _voiceError.value = msg
                    onListeningError?.invoke(msg)
                    return@post
                }

                if (interruptSpeechOnStart && _isSpeaking.value) stopSpeaking()
                destroyRecognizerImmediate()
                WakeWordForegroundService.setForegroundMicBusy(context, true)

                if (silentMute && !_isSpeaking.value) muteBeepStreamsSafely()

                val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
                speechRecognizer = recognizer
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                        _partialTranscript.value = ""
                    }

                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 10f).coerceIn(0f, 1f)
                        _audioLevel.value = _audioLevel.value * 0.32f + normalized * 0.68f
                    }
                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        _isListening.value = false
                        _audioLevel.value = 0f
                        restoreBeepStreamsSafely()
                    }

                    override fun onError(error: Int) {
                        _isListening.value = false
                        _audioLevel.value = 0f
                        WakeWordForegroundService.setForegroundMicBusy(context, false)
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
                            onRawError?.invoke(error, msg)
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        WakeWordForegroundService.setForegroundMicBusy(context, false)
                        restoreBeepStreamsSafely()
                        val candidates = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        val text = candidates.firstOrNull { it.isNotBlank() }.orEmpty()
                        _partialTranscript.value = ""
                        if (text.isBlank()) return
                        // Ignore AI speaker self-echo when listening in barge-in mode
                        if (_isSpeaking.value && isLikelyEcho(text)) return
                        if (_isSpeaking.value) {
                            stopSpeaking()
                            onBargeIn?.invoke()
                        }
                        // Zero-delay handoff directly to AI/command pipeline
                        onFinalResult(text)
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull().orEmpty()
                        if (partial.isBlank()) return
                        if (_isSpeaking.value) {
                            // Barge-in instantly when real non-echo user speech is detected while AI is speaking!
                            if (partial.length >= 4 && !isLikelyEcho(partial)) {
                                stopSpeaking()
                                onBargeIn?.invoke()
                            } else {
                                return
                            }
                        }
                        _partialTranscript.value = partial
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })

                // Tuned for fast colloquial Bengali (online acoustic model + low-latency end-of-speech)
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 650L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 420L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 700L)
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

    private fun isLikelyEcho(candidate: String): Boolean {
        val ai = currentSpokenText
        if (ai.isBlank()) return false
        val words = candidate.lowercase().split(Regex("\\s+")).filter { it.length >= 2 }
        if (words.isEmpty()) return false
        val matched = words.count { ai.contains(it) }
        return matched.toFloat() / words.size.toFloat() >= 0.65f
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
        WakeWordForegroundService.setForegroundMicBusy(context, false)
        if (!_isSpeaking.value) _audioLevel.value = 0f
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
        }, 120L)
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
