package com.example.services

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.core.model.CharacterId
import com.example.voice.WakeWordMonitor
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "WakeWordService"

data class WakeWordEvent(
    val characterId: CharacterId,
    val transcript: String,
    val trailingCommand: String = ""
)

/**
 * User opt-in Foreground Service that listens continuously in the background with a visible
 * ongoing mic notification and one-tap Stop action.
 * Supports single-breath commands ("মায়া ইনটুব খুলে ডিজে গান বাজাও") without losing the trailing
 * command, automatically yields to the foreground mic, and filters out AI speaker echo.
 */
class WakeWordForegroundService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val detector = WakeWordMonitor()
    private var recognizer: SpeechRecognizer? = null
    private var shouldRun = false
    private var lastHandledKey: String = ""
    private var lastHandledTimeMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopServiceCleanly()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_FOR_FG -> {
                destroyRecognizer()
                scheduleNextListen(1200L)
                return START_STICKY
            }
            ACTION_RESUME_AFTER_FG -> {
                if (shouldRun) scheduleNextListen(350L)
                return START_STICKY
            }
        }

        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            stopServiceCleanly()
            return START_NOT_STICKY
        }

        val enteredFg = try {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else 0
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), type)
            true
        } catch (e: Throwable) {
            Log.e(TAG, "Unable to enter foreground for wake word", e)
            false
        }

        if (!enteredFg) {
            stopServiceCleanly()
            return START_NOT_STICKY
        }

        shouldRun = true
        _isRunning.value = true
        scheduleNextListen(200L)
        return START_STICKY
    }

    private fun scheduleNextListen(delayMs: Long) {
        if (!shouldRun) return
        mainHandler.removeCallbacks(listenRunnable)
        mainHandler.postDelayed(listenRunnable, delayMs)
    }

    private val listenRunnable = Runnable {
        if (!shouldRun) return@Runnable
        // Yield cleanly whenever foreground in-app mic / Live Call is actively recording
        if (foregroundMicBusy) {
            scheduleNextListen(900L)
            return@Runnable
        }
        try {
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                scheduleNextListen(3000L)
                return@Runnable
            }
            destroyRecognizer()
            val sr = SpeechRecognizer.createSpeechRecognizer(this)
            recognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit

                override fun onError(error: Int) {
                    val waitMs = when (error) {
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1100L
                        SpeechRecognizer.ERROR_AUDIO -> 1500L
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            stopServiceCleanly()
                            return
                        }
                        else -> 380L
                    }
                    scheduleNextListen(waitMs)
                }

                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull().orEmpty()
                    handleTranscript(text, isPartial = false)
                    scheduleNextListen(300L)
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull().orEmpty()
                    // For bare wake words ("মায়া", "হেই মায়া"), wake instantly on partial result!
                    // For full commands ("মায়া ইনটুব খুলে ..."), wait for final result so we don't cut off the user.
                    val detected = detector.detectWithCommand(partial)
                    if (detected != null && detected.second.isBlank() && partial.length <= 14) {
                        // Only fire early when no command words have started yet; allow 1s grace otherwise
                        return
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD")
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 750L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 500L)
            }
            sr.startListening(intent)
        } catch (e: Throwable) {
            Log.w(TAG, "Wake-word listen cycle error", e)
            scheduleNextListen(1500L)
        }
    }

    private fun handleTranscript(text: String, isPartial: Boolean) {
        val clean = text.trim()
        if (clean.isBlank()) return
        if (isLikelyEcho(clean)) return

        val detected = detector.detectWithCommand(clean) ?: return
        val (target, trailing) = detected

        // Deduplicate rapid repeated callbacks
        val now = System.currentTimeMillis()
        val key = "${target.name}|$trailing"
        if (key == lastHandledKey && now - lastHandledTimeMs < 2000L) return
        lastHandledKey = key
        lastHandledTimeMs = now

        _events.tryEmit(WakeWordEvent(target, clean, trailing))

        // If user ONLY called the wake word ("মায়া" / "হেই মায়া"), bring app up to greet & listen.
        // If user spoke a trailing command right away ("মায়া ইনটুব খুলে ডিজে গান বাজাও"), let the ViewModel execute it directly!
        if (!isPartial && trailing.isBlank()) {
            try {
                val openIntent = Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(FloatingOverlayService.EXTRA_START_VOICE, true)
                    putExtra(EXTRA_WAKE_CHARACTER, target.name)
                }
                startActivity(openIntent)
            } catch (_: Throwable) {
            }
        }
    }

    private fun destroyRecognizer() {
        try {
            recognizer?.stopListening()
        } catch (_: Throwable) {
        }
        try {
            recognizer?.destroy()
        } catch (_: Throwable) {
        }
        recognizer = null
    }

    private fun stopServiceCleanly() {
        shouldRun = false
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        _isRunning.value = false
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Throwable) {
        }
        stopSelf()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "JARA Wake-Word (মাইক চালু)",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "মায়া বা হেই মায়া শুনে জেগে ওঠার ও ব্যাকগ্রাউন্ড কমান্ডের জন্য লিসেনার"
                setShowBadge(false)
            }
            (getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)
                ?.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            200,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPending = PendingIntent.getService(
            this,
            201,
            Intent(this, WakeWordForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("JARA AI সব সময় শুনছে (মায়া / হেই মায়া)")
            .setContentText("ব্যাকগ্রাউন্ডে সরাসরি “মায়া ...” বলে যেকোনো কাজ দিন")
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "বন্ধ করুন", stopPending)
            .build()
    }

    override fun onDestroy() {
        shouldRun = false
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        _isRunning.value = false
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "jara_wake_word_channel"
        const val NOTIFICATION_ID = 4402
        const val ACTION_START = "com.example.action.WAKE_START"
        const val ACTION_STOP = "com.example.action.WAKE_STOP"
        const val ACTION_PAUSE_FOR_FG = "com.example.action.WAKE_PAUSE_FG"
        const val ACTION_RESUME_AFTER_FG = "com.example.action.WAKE_RESUME_FG"
        const val EXTRA_WAKE_CHARACTER = "extra_wake_character"

        @Volatile
        var foregroundMicBusy: Boolean = false

        @Volatile
        var currentAiSpokenText: String = ""

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _events = MutableSharedFlow<WakeWordEvent>(extraBufferCapacity = 8)
        val events: SharedFlow<WakeWordEvent> = _events.asSharedFlow()

        fun isLikelyEcho(candidate: String): Boolean {
            val ai = currentAiSpokenText.lowercase().trim()
            if (ai.isBlank()) return false
            val words = candidate.lowercase().split(Regex("\\s+")).filter { it.length >= 2 }
            if (words.isEmpty()) return false
            val matched = words.count { ai.contains(it) }
            return matched.toFloat() / words.size.toFloat() >= 0.65f
        }

        fun setForegroundMicBusy(context: Context, busy: Boolean) {
            foregroundMicBusy = busy
            if (!_isRunning.value) return
            try {
                val intent = Intent(context, WakeWordForegroundService::class.java).apply {
                    action = if (busy) ACTION_PAUSE_FOR_FG else ACTION_RESUME_AFTER_FG
                }
                context.startService(intent)
            } catch (_: Throwable) {
            }
        }

        fun start(context: Context) {
            try {
                val intent = Intent(context, WakeWordForegroundService::class.java).apply {
                    action = ACTION_START
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Failed to start WakeWordForegroundService", e)
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, WakeWordForegroundService::class.java))
            } catch (_: Throwable) {
            }
        }
    }
}
