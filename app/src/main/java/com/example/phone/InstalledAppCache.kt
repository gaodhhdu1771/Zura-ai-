package com.example.phone

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CachedApp(
    val label: String,
    val packageName: String,
    val normalizedLabel: String
)

/**
 * In-memory cache of installed launcher apps for near-instant millisecond lookup and launch.
 */
class InstalledAppCache(private val context: Context) {
    @Volatile
    private var cachedApps: List<CachedApp> = emptyList()

    @Volatile
    var lastRefreshMs: Long = 0L
        private set

    fun getApps(): List<CachedApp> {
        if (cachedApps.isEmpty()) refreshSync()
        return cachedApps
    }

    suspend fun refresh(): Int = withContext(Dispatchers.IO) {
        refreshSync()
    }

    private fun refreshSync(): Int {
        val pm = context.packageManager
        val launchIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = try {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launchIntent, PackageManager.MATCH_DEFAULT_ONLY)
        } catch (_: Exception) {
            emptyList()
        }
        val list = resolved.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
            if (label.isBlank()) return@mapNotNull null
            CachedApp(label = label, packageName = pkg, normalizedLabel = label.lowercase())
        }.distinctBy { it.packageName }.sortedBy { it.normalizedLabel }

        cachedApps = list
        lastRefreshMs = System.currentTimeMillis()
        return list.size
    }

    fun launchApp(query: String): Result<String> {
        val apps = getApps()
        val norm = query.trim().lowercase()
        val aliasPkg = when {
            norm.contains("youtube") || norm.contains("ইউটিউব") -> "com.google.android.youtube"
            norm.contains("whatsapp") || norm.contains("হোয়াটসঅ্যাপ") -> "com.whatsapp"
            norm.contains("facebook") || norm.contains("ফেসবুক") -> "com.facebook.katana"
            norm.contains("chrome") || norm.contains("ক্রোম") -> "com.android.chrome"
            norm.contains("instagram") -> "com.instagram.android"
            norm.contains("telegram") -> "org.telegram.messenger"
            norm.contains("maps") || norm.contains("ম্যাপ") -> "com.google.android.apps.maps"
            norm.contains("settings") || norm.contains("সেটিংস") -> "com.android.settings"
            else -> null
        }

        val targetPkg = aliasPkg?.takeIf { pkg ->
            context.packageManager.getLaunchIntentForPackage(pkg) != null
        } ?: apps.firstOrNull {
            it.normalizedLabel == norm
        }?.packageName ?: apps.firstOrNull {
            it.normalizedLabel.contains(norm) || it.packageName.lowercase().contains(norm)
        }?.packageName

        if (targetPkg != null) {
            val intent = context.packageManager.getLaunchIntentForPackage(targetPkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent != null) {
                context.startActivity(intent)
                val label = apps.firstOrNull { it.packageName == targetPkg }?.label ?: query
                return Result.success("$label চালু করা হয়েছে।")
            }
        }
        return Result.failure(IllegalStateException("'$query' অ্যাপটি ফোনে খুঁজে পাওয়া যায়নি।"))
    }
}
