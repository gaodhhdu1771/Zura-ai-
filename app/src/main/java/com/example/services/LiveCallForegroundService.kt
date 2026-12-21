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
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val TAG = "LiveCallService"

/**
 * Foreground Service keeping Live Voice Calls alive across minimize & screen lock.
 * Uses ServiceCompat.startForeground with explicit Android 14+ foregroundServiceType
 * and permission checks so it never crashes with SecurityException.
 */
class LiveCallForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timerJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_END -> {
                stopCall()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val charName = intent.getStringExtra(EXTRA_CHARACTER_NAME) ?: "MAYA"
                acquireWakeLock()
                val started = startForegroundSafely(charName)
                if (started) {
                    _isServiceRunning.value = true
                    startTimer(charName)
                } else {
                    releaseWakeLock()
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
            null -> {
                acquireWakeLock()
                val started = startForegroundSafely("MAYA")
                if (started) {
                    _isServiceRunning.value = true
                    startTimer("MAYA")
                } else {
                    releaseWakeLock()
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
        }
        return START_STICKY
    }

    private fun startForegroundSafely(charName: String): Boolean {
        return try {
            val notification = buildNotification(charName, 0)
            val hasMic = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (hasMic) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                }
            } else {
                0
            }

            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            true
        } catch (e: Throwable) {
            Log.e(TAG, "Unable to enter foreground for live call", e)
            false
        }
    }

    private fun startTimer(charName: String) {
        timerJob?.cancel()
        _durationSeconds.value = 0
        timerJob = serviceScope.launch {
            while (true) {
                delay(1000L)
                val next = _durationSeconds.value + 1
                _durationSeconds.value = next
                if (next % 5 == 0) {
                    try {
                        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                        nm?.notify(NOTIFICATION_ID, buildNotification(charName, next))
                    } catch (_: Throwable) {
                    }
                }
            }
        }
    }

    private fun stopCall() {
        timerJob?.cancel()
        releaseWakeLock()
        _isServiceRunning.value = false
        _durationSeconds.value = 0
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Throwable) {
        }
        try {
            stopSelf()
        } catch (_: Throwable) {
        }
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock?.isHeld == true) return
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "JaraAI::LiveCallWakeLock").apply {
                acquire(30 * 60 * 1000L) // 30-min safety cap
            }
        } catch (e: Throwable) {
            Log.w(TAG, "WakeLock unavailable", e)
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Throwable) {
        }
        wakeLock = null
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.call_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.call_channel_description)
                    setShowBadge(false)
                }
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.createNotificationChannel(channel)
            } catch (e: Throwable) {
                Log.w(TAG, "Notification channel creation failed", e)
            }
        }
    }

    private fun buildNotification(charName: String, seconds: Int): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_CALL, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val endIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, LiveCallForegroundService::class.java).apply { action = ACTION_END },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val min = seconds / 60
        val sec = seconds % 60
        val timeText = String.format("%02d:%02d", min, sec)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("$charName • লাইভ ভয়েস কল")
            .setContentText("কল চালু আছে • $timeText")
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.action_end_call),
                endIntent
            )
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .build()
    }

    override fun onDestroy() {
        timerJob?.cancel()
        releaseWakeLock()
        _isServiceRunning.value = false
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "jara_live_call_channel"
        const val NOTIFICATION_ID = 4401
        const val ACTION_START = "com.example.action.CALL_START"
        const val ACTION_END = "com.example.action.CALL_END"
        const val EXTRA_CHARACTER_NAME = "extra_character_name"
        const val EXTRA_OPEN_CALL = "extra_open_call"

        private val _isServiceRunning = MutableStateFlow(false)
        val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

        private val _durationSeconds = MutableStateFlow(0)
        val durationSeconds: StateFlow<Int> = _durationSeconds.asStateFlow()

        fun start(context: Context, characterName: String) {
            try {
                val intent = Intent(context, LiveCallForegroundService::class.java).apply {
                    action = ACTION_START
                    putExtra(EXTRA_CHARACTER_NAME, characterName)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Failed to start LiveCallForegroundService", e)
            }
        }

        fun stop(context: Context) {
            try {
                val intent = Intent(context, LiveCallForegroundService::class.java).apply {
                    action = ACTION_END
                }
                context.stopService(intent)
            } catch (e: Throwable) {
                Log.w(TAG, "Failed to stop LiveCallForegroundService", e)
            }
        }
    }
}
