package com.example.phone

import android.app.WallpaperManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URLEncoder

private const val TAG = "DeviceActionController"

enum class WallpaperTarget {
    HOME,
    LOCK,
    BOTH
}

class DeviceActionController(
    private val context: Context,
    val appCache: InstalledAppCache
) {
    private var flashlightOn = false

    fun toggleFlashlight(turnOn: Boolean? = null): Result<String> {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return Result.failure(IllegalStateException("এই ডিভাইসে ফ্ল্যাশলাইট নেই।"))
            val next = turnOn ?: !flashlightOn
            cm.setTorchMode(cameraId, next)
            flashlightOn = next
            Result.success(if (next) "ফ্ল্যাশলাইট চালু হয়েছে।" else "ফ্ল্যাশলাইট বন্ধ হয়েছে।")
        } catch (e: Exception) {
            Log.e(TAG, "Flashlight error", e)
            Result.failure(e)
        }
    }

    fun isFlashlightOn(): Boolean = flashlightOn

    fun openCamera(): Result<String> = launchSafe(
        Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        "ক্যামেরা ওপেন হয়েছে।"
    )

    fun setMediaVolumePercent(percent: Int): Result<String> {
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val target = ((percent.coerceIn(0, 100) / 100f) * max).toInt()
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
            Result.success("ভলিউম $percent% করা হয়েছে।")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun openWifiPanel(): Result<String> {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_WIFI)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchSafe(intent, "Wi-Fi প্যানেল খোলা হয়েছে।")
    }

    fun openBluetoothSettings(): Result<String> =
        launchSafe(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), "Bluetooth সেটিংস খোলা হয়েছে।")

    fun openDisplaySettings(): Result<String> =
        launchSafe(Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), "ব্রাইটনেস/ডিসপ্লে সেটিংস খোলা হয়েছে।")

    fun openSecuritySettings(): Result<String> =
        launchSafe(Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), "নিরাপত্তা ও Extend Unlock সেটিংস খোলা হয়েছে।")

    fun openAppSettings(): Result<String> = launchSafe(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
        "অ্যাপ সেটিংস খোলা হয়েছে।"
    )

    fun openAccessibilitySettings(): Result<String> =
        launchSafe(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), "Accessibility সেটিংস খোলা হয়েছে।")

    fun openNotificationListenerSettings(): Result<String> =
        launchSafe(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), "Notification Listener সেটিংস খোলা হয়েছে।")

    fun openOverlayPermissionSettings(): Result<String> = launchSafe(
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        "Floating Bubble পারমিশন পেজ খোলা হয়েছে।"
    )

    fun openTtsSettings(): Result<String> = launchSafe(
        Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        "System TTS সেটিংস খোলা হয়েছে (এখান থেকে বাংলা ভয়েস প্যাক ডাউনলোড করুন)।"
    )

    fun openInstallTtsData(): Result<String> = launchSafe(
        Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        "TTS ভয়েস প্যাক ডাউনলোড স্ক্রিন খোলা হয়েছে।"
    ).recoverCatching {
        openTtsSettings().getOrThrow()
    }

    fun openBatteryOptimizationSettings(): Result<String> = launchSafe(
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        "ব্যাটারি অপটিমাইজেশন সেটিংস খোলা হয়েছে — JARA AI-কে Unrestricted করুন।"
    )

    fun playSongOnYouTube(query: String): Result<String> {
        val cleanQuery = query.trim().ifBlank { "bangla popular song" }
        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
        // Try YouTube app direct search first, then browser fallback
        val ytAppIntent = Intent(Intent.ACTION_SEARCH).apply {
            `package` = "com.google.android.youtube"
            putExtra("query", cleanQuery)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val ytRes = launchSafe(ytAppIntent, "YouTube-এ গান চালু হচ্ছে: $cleanQuery")
        if (ytRes.isSuccess) return ytRes
        return launchSafe(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            "YouTube-এ খোঁজা হচ্ছে: $cleanQuery"
        )
    }

    fun openFacebookReels(): Result<String> {
        val fbReelsIntent = Intent(Intent.ACTION_VIEW, Uri.parse("fb://reels")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val res = launchSafe(fbReelsIntent, "Facebook Reels খোলা হয়েছে।")
        if (res.isSuccess) return res
        val appRes = appCache.launchApp("facebook")
        if (appRes.isSuccess) return Result.success("Facebook খোলা হয়েছে — Reels ট্যাবে যেতে পারেন।")
        return openUrl("https://www.facebook.com/reel/")
    }

    fun openFacebookStoryComposer(): Result<String> {
        val storyIntent = Intent(Intent.ACTION_VIEW, Uri.parse("fb://story/create")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val res = launchSafe(storyIntent, "Facebook Story তৈরির স্ক্রিন খোলা হয়েছে — পোস্টটি নিজে কনফার্ম করুন।")
        if (res.isSuccess) return res
        val appRes = appCache.launchApp("facebook")
        if (appRes.isSuccess) return Result.success("Facebook খোলা হয়েছে — Create Story-তে ট্যাপ করুন।")
        return openUrl("https://www.facebook.com/stories/create/")
    }

    fun requestUninstallApp(appQuery: String): Result<String> {
        val (pkg, label) = appCache.findBestPackageMatch(appQuery)
            ?: return Result.failure(IllegalStateException("“$appQuery” অ্যাপটি ফোনে পাওয়া যায়নি।"))
        if (pkg == context.packageName) {
            return Result.failure(IllegalStateException("নিজের অ্যাপ এভাবে আনইনস্টল করা যাবে না।"))
        }
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchSafe(intent, "Android আনইনস্টল কনফার্মেশন ডায়ালগ খোলা হয়েছে ($label)।")
    }

    fun copyToClipboard(label: String, text: String) {
        try {
            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cb?.setPrimaryClip(ClipData.newPlainText(label, text))
        } catch (_: Exception) {
        }
    }

    fun saveHtmlAndPreview(fileName: String, htmlContent: String): Result<String> {
        val safeName = if (fileName.endsWith(".html", ignoreCase = true)) fileName else "$fileName.html"
        val file = saveTextArtifact(safeName, htmlContent).getOrElse { return Result.failure(it) }
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "text/html")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Result.success("HTML ফাইল সেভ ও ব্রাউজারে ওপেন হয়েছে: ${file.name}")
        } catch (_: Exception) {
            shareFile(file, "text/html")
            Result.success("HTML ফাইল সেভ হয়েছে (${file.name}) — খোলার অ্যাপ বেছে নিন।")
        }
    }

    fun copyAndOpenTermux(commandOrScript: String): Result<String> {
        if (commandOrScript.isNotBlank()) {
            copyToClipboard("JARA Termux Command", commandOrScript)
        }
        val launchIntent = context.packageManager.getLaunchIntentForPackage("com.termux")
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (launchIntent != null) {
            launchSafe(launchIntent, "কোড ক্লিপবোর্ডে কপি করে Termux খোলা হয়েছে — পেস্ট করে এন্টার দিন!")
        } else {
            Result.success("Termux ইনস্টল নেই — কোড ক্লিপবোর্ডে কপি হয়েছে (F-Droid থেকে Termux ইনস্টল করুন)।")
        }
    }

    fun setAlarm(hour: Int, minute: Int, label: String): Result<String> = launchSafe(
        Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
        "অ্যালার্ম ($hour:$minute) সেট করা হচ্ছে।"
    )

    fun startTimer(seconds: Int, label: String): Result<String> = launchSafe(
        Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(1))
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
        "$seconds সেকেন্ডের টাইমার চালু হচ্ছে।"
    )

    fun addCalendarEvent(title: String, description: String): Result<String> = launchSafe(
        Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.Events.DESCRIPTION, description)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
        "ক্যালেন্ডার ইভেন্ট তৈরি প্যানেল খোলা হয়েছে।"
    )

    fun dialPhone(number: String): Result<String> = launchSafe(
        Intent(Intent.ACTION_DIAL, Uri.parse("tel:${number.trim()}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        "ডায়ালার ওপেন হয়েছে: $number"
    )

    fun composeSms(number: String, body: String): Result<String> = launchSafe(
        Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${number.trim()}")).apply {
            putExtra("sms_body", body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
        "SMS কম্পোজ খোলা হয়েছে।"
    )

    fun openUrl(url: String): Result<String> {
        val safeUrl = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        return launchSafe(
            Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            "ব্রাউজার খোলা হয়েছে।"
        )
    }

    fun executeCustomTask(actionType: String, target: String): Result<String> {
        return when (actionType.uppercase()) {
            "APP" -> if (target.equals("Camera", true)) openCamera() else appCache.launchApp(target)
            "PHONE" -> dialPhone(target)
            "URL" -> openUrl(target)
            "FLASHLIGHT" -> toggleFlashlight()
            "SMS" -> composeSms(target, "")
            "SETTINGS" -> openWifiPanel()
            else -> appCache.launchApp(target)
        }
    }

    suspend fun applyWallpaper(bitmap: Bitmap, target: WallpaperTarget): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val wm = WallpaperManager.getInstance(context)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    val flags = when (target) {
                        WallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
                        WallpaperTarget.LOCK -> WallpaperManager.FLAG_LOCK
                        WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                    }
                    wm.setBitmap(bitmap, null, true, flags)
                } else {
                    wm.setBitmap(bitmap)
                }
                val label = when (target) {
                    WallpaperTarget.HOME -> "হোম স্ক্রিন ওয়ালপেপার সেট হয়েছে!"
                    WallpaperTarget.LOCK -> "লক স্ক্রিন ওয়ালপেপার সেট হয়েছে!"
                    WallpaperTarget.BOTH -> "হোম ও লক স্ক্রিন উভয় ওয়ালপেপার সেট হয়েছে!"
                }
                Result.success(label)
            } catch (e: Exception) {
                Log.e(TAG, "Wallpaper apply failed", e)
                Result.failure(e)
            }
        }

    suspend fun applyBundledWallpaper(resId: Int, target: WallpaperTarget): Result<String> =
        withContext(Dispatchers.IO) {
            val bitmap = BitmapFactory.decodeResource(context.resources, resId)
                ?: return@withContext Result.failure(IllegalStateException("ওয়ালপেপার ইমেজ লোড করা যায়নি।"))
            applyWallpaper(bitmap, target)
        }

    fun saveTextArtifact(fileName: String, content: String): Result<File> {
        return try {
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "jara_output.txt" }
            val dir = File(context.filesDir, "outputs").apply { mkdirs() }
            val file = File(dir, safeName)
            file.writeText(content, Charsets.UTF_8)
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun shareFile(file: File, mimeType: String = "text/plain"): Result<Unit> {
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "শেয়ার করুন").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun sharePlainText(title: String, content: String): Result<Unit> {
        return try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, content)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "শেয়ার করুন").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun launchSafe(intent: Intent, successMsg: String): Result<String> {
        return try {
            context.startActivity(intent)
            Result.success(successMsg)
        } catch (e: Exception) {
            Log.e(TAG, "Intent launch failed", e)
            Result.failure(IllegalStateException("এই অ্যাকশনটি চালু করা যায়নি: ${e.localizedMessage}"))
        }
    }
}
