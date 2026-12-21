package com.example.services

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Opt-in Floating AI Bubble + Live Task Progress Overlay shown over other apps
 * when SYSTEM_ALERT_WINDOW is granted. Displays exact live % completion (0%-100%)
 * while multi-step tasks run across YouTube, Facebook, bKash, etc.
 */
class FloatingOverlayService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var bubbleView: View? = null
    private var progressView: LinearLayout? = null
    private var progressTitleView: TextView? = null
    private var progressBar: ProgressBar? = null
    private var hideProgressRunnable: Runnable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        addBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_UPDATE_PROGRESS) {
            val label = intent.getStringExtra(EXTRA_PROGRESS_LABEL).orEmpty()
            val percent = intent.getIntExtra(EXTRA_PROGRESS_PERCENT, 0).coerceIn(0, 100)
            val visible = intent.getBooleanExtra(EXTRA_PROGRESS_VISIBLE, true)
            showOrUpdateProgressPill(label, percent, visible)
        }
        return START_STICKY
    }

    private fun addBubble() {
        val sizePx = dp(56)
        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(12)
            y = dp(150)
        }

        val bg = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#FF5CA8"), Color.parseColor("#7B61FF"))
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke(4, Color.parseColor("#CC7CE8FF"))
        }

        val bubble = ImageView(this).apply {
            background = bg
            setImageResource(R.mipmap.ic_launcher_round)
            setPadding(8, 8, 8, 8)
            contentDescription = "Jara AI floating bubble"
            elevation = 16f
        }

        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        bubble.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (touchX - event.rawX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (kotlin.math.abs(dx) > 8 || kotlin.math.abs(dy) > 8) moved = true
                    params.x = initX + dx
                    params.y = initY + dy
                    try {
                        windowManager?.updateViewLayout(bubble, params)
                    } catch (_: Exception) {
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val open = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            putExtra(EXTRA_START_VOICE, true)
                        }
                        startActivity(open)
                    }
                    true
                }
                else -> false
            }
        }

        bubbleView = bubble
        try {
            windowManager?.addView(bubble, params)
            _isRunning.value = true
        } catch (_: Exception) {
            stopSelf()
        }
    }

    private fun showOrUpdateProgressPill(label: String, percent: Int, visible: Boolean) {
        mainHandler.post {
            hideProgressRunnable?.let { mainHandler.removeCallbacks(it) }
            if (!visible) {
                removeProgressPill()
                return@post
            }
            if (progressView == null) {
                val cardBg = GradientDrawable().apply {
                    setColor(Color.parseColor("#E60B1024"))
                    cornerRadius = dp(18).toFloat()
                    setStroke(dp(1), Color.parseColor("#AA7CE8FF"))
                }
                val title = TextView(this).apply {
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    maxLines = 2
                }
                val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 100
                    isIndeterminate = false
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(6)
                    ).apply { topMargin = dp(6) }
                }
                val container = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = cardBg
                    setPadding(dp(14), dp(10), dp(14), dp(10))
                    elevation = 20f
                    addView(title)
                    addView(bar)
                }
                val params = WindowManager.LayoutParams(
                    dp(250),
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    overlayWindowType(),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    y = dp(48)
                }
                try {
                    windowManager?.addView(container, params)
                    progressView = container
                    progressTitleView = title
                    progressBar = bar
                } catch (_: Exception) {
                    return@post
                }
            }

            progressTitleView?.text = "⚡ $percent% • $label"
            progressBar?.progress = percent

            if (percent >= 100) {
                val hide = Runnable { removeProgressPill() }
                hideProgressRunnable = hide
                mainHandler.postDelayed(hide, 3800L)
            }
        }
    }

    private fun removeProgressPill() {
        progressView?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Exception) {
            }
        }
        progressView = null
        progressTitleView = null
        progressBar = null
    }

    private fun overlayWindowType(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        super.onDestroy()
        hideProgressRunnable?.let { mainHandler.removeCallbacks(it) }
        removeProgressPill()
        bubbleView?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Exception) {
            }
        }
        bubbleView = null
        _isRunning.value = false
    }

    companion object {
        const val EXTRA_START_VOICE = "extra_start_voice_from_bubble"
        const val ACTION_UPDATE_PROGRESS = "com.example.action.OVERLAY_PROGRESS"
        const val EXTRA_PROGRESS_LABEL = "extra_progress_label"
        const val EXTRA_PROGRESS_PERCENT = "extra_progress_percent"
        const val EXTRA_PROGRESS_VISIBLE = "extra_progress_visible"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context) {
            if (Settings.canDrawOverlays(context)) {
                context.startService(Intent(context, FloatingOverlayService::class.java))
            }
        }

        fun updateTaskProgress(context: Context, label: String, percent: Int, visible: Boolean = true) {
            if (!Settings.canDrawOverlays(context)) return
            try {
                val intent = Intent(context, FloatingOverlayService::class.java).apply {
                    action = ACTION_UPDATE_PROGRESS
                    putExtra(EXTRA_PROGRESS_LABEL, label)
                    putExtra(EXTRA_PROGRESS_PERCENT, percent)
                    putExtra(EXTRA_PROGRESS_VISIBLE, visible)
                }
                context.startService(intent)
            } catch (_: Exception) {
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingOverlayService::class.java))
        }
    }
}
