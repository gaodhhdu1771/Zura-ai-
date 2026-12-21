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
 * Supports natural Bengali & English app names and multi-word voice commands.
 */
class InstalledAppCache(private val context: Context) {
    @Volatile
    private var cachedApps: List<CachedApp> = emptyList()

    @Volatile
    var lastRefreshMs: Long = 0L
        private set

    private val aliasEntries: List<Pair<List<String>, List<String>>> = listOf(
        listOf("facebook", "fb", "ফেসবুক", "ফেচবুক") to listOf("com.facebook.katana", "com.facebook.lite"),
        listOf("messenger", "মেসেঞ্জার", "ম্যাসেঞ্জার") to listOf("com.facebook.orca", "com.facebook.mlite"),
        listOf("youtube", "ইউটিউব", "ইউ টুব") to listOf("com.google.android.youtube"),
        listOf("whatsapp", "হোয়াটসঅ্যাপ", "হোয়াটসঅ্যাপ", "হোয়াটস অ্যাপ", "হোয়াটস অ্যাপ", "ওয়াটসঅ্যাপ") to listOf("com.whatsapp", "com.whatsapp.w4b"),
        listOf("instagram", "insta", "ইন্সটাগ্রাম", "ইনস্টাগ্রাম", "ইন্সটা", "ইনস্টা") to listOf("com.instagram.android"),
        listOf("telegram", "টেলিগ্রাম") to listOf("org.telegram.messenger", "org.telegram.plus"),
        listOf("chrome", "ক্রোম", "ব্রাউজার") to listOf("com.android.chrome"),
        listOf("gmail", "জিমেইল", "ইমেইল") to listOf("com.google.android.gm"),
        listOf("maps", "google maps", "ম্যাপ", "ম্যাপস") to listOf("com.google.android.apps.maps"),
        listOf("play store", "playstore", "প্লে স্টোর", "প্লেস্টোর") to listOf("com.android.vending"),
        listOf("settings", "সেটিং", "সেটিংস") to listOf("com.android.settings"),
        listOf("calculator", "ক্যালকুলেটর") to listOf("com.google.android.calculator", "com.android.calculator2"),
        listOf("calendar", "ক্যালেন্ডার") to listOf("com.google.android.calendar", "com.android.calendar"),
        listOf("photos", "gallery", "গ্যালারি", "ফটো", "ফটোজ") to listOf("com.google.android.apps.photos"),
        listOf("tiktok", "টিকটক") to listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
        listOf("twitter", "x ", "টুইটার", "এক্স") to listOf("com.twitter.android"),
        listOf("spotify", "স্পটিফাই") to listOf("com.spotify.music"),
        listOf("free fire", "freefire", "ফ্রি ফায়ার", "ফ্রি ফায়ার") to listOf("com.dts.freefireth", "com.dts.freefiremax"),
        listOf("bgmi", "pubg", "পাবজি") to listOf("com.pubg.imobile", "com.tencent.ig"),
        listOf("capcut", "ক্যাপকাট") to listOf("com.lemon.lvoverseas"),
        listOf("snapseed", "স্ন্যাপসিড") to listOf("com.niksoftware.snapseed"),
        listOf("chatgpt", "চ্যাটজিপিটি") to listOf("com.openai.chatgpt"),
        listOf("phone", "dialer", "ডায়ালার", "কল অ্যাপ") to listOf("com.google.android.dialer", "com.android.dialer"),
        listOf("clock", "alarm", "ঘড়ি", "ঘড়ি", "ক্লক") to listOf("com.google.android.deskclock", "com.android.deskclock"),
        listOf("bkash", "b kash", "বিকাশ", "বিকাস") to listOf("com.bKash.customerapp"),
        listOf("nagad", "নগদ") to listOf("com.konasl.nagad"),
        listOf("rocket", "রকেট") to listOf("com.dbbl.mbs.apps.main"),
        listOf("upay", "উপায়", "উপায়") to listOf("bd.com.upay.customer"),
        listOf("termux", "টার্মাক্স", "টারমাক্স") to listOf("com.termux")
    )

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

    /**
     * Matches an app from either a bare app name or a full natural Bengali/English voice sentence.
     * Returns null if no installed app matches confidently (so normal chat messages aren't hijacked).
     */
    fun findBestPackageMatch(rawQuery: String): Pair<String, String>? {
        val norm = rawQuery.trim().lowercase()
        if (norm.isBlank()) return null
        val pm = context.packageManager
        val apps = getApps()

        // 1. Check Bengali/English well-known aliases first (millisecond direct lookup)
        for ((keywords, packages) in aliasEntries) {
            if (keywords.any { kw -> norm.contains(kw) }) {
                for (pkg in packages) {
                    if (pm.getLaunchIntentForPackage(pkg) != null) {
                        val label = apps.firstOrNull { it.packageName == pkg }?.label ?: keywords.first()
                        return pkg to label
                    }
                }
                // Fallback: search cached app labels by English keyword
                val firstEng = keywords.first()
                val match = apps.firstOrNull {
                    it.normalizedLabel.contains(firstEng) || it.packageName.lowercase().contains(firstEng)
                }
                if (match != null) return match.packageName to match.label
            }
        }

        // 2. Exact match on installed app label
        apps.firstOrNull { it.normalizedLabel == norm }?.let {
            return it.packageName to it.label
        }

        // 3. Longest installed app label contained inside the query
        val contained = apps.filter { it.normalizedLabel.length >= 3 && norm.contains(it.normalizedLabel) }
            .maxByOrNull { it.normalizedLabel.length }
        if (contained != null) return contained.packageName to contained.label

        // 4. Reverse substring (short app name query like "whats")
        if (norm.length >= 3) {
            apps.firstOrNull {
                it.normalizedLabel.contains(norm) || it.packageName.lowercase().contains(norm)
            }?.let { return it.packageName to it.label }
        }
        return null
    }

    fun launchApp(query: String): Result<String> {
        val match = findBestPackageMatch(query)
        if (match != null) {
            val (targetPkg, label) = match
            val intent = context.packageManager.getLaunchIntentForPackage(targetPkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            if (intent != null) {
                return try {
                    context.startActivity(intent)
                    Result.success("$label চালু করা হয়েছে!")
                } catch (e: Exception) {
                    Result.failure(IllegalStateException("$label খোলা যায়নি: ${e.localizedMessage}"))
                }
            }
        }
        return Result.failure(IllegalStateException("'$query' অ্যাপটি ফোনে খুঁজে পাওয়া যায়নি।"))
    }
}
