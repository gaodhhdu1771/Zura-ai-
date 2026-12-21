package com.example.phone

/**
 * Structured representation of a parsed Bengali / Banglish / English command step.
 * Separating compound clauses cleanly prevents garbage action words like
 * "বাজিয়ে সেটা ডাউনলোড করে শেয়ার করো" from leaking into YouTube search queries.
 */
sealed interface ParsedWorkflowStep {
    data class PlayYouTubeSong(val query: String) : ParsedWorkflowStep
    data object OpenYouTube : ParsedWorkflowStep
    data object UnsupportedYouTubeDownload : ParsedWorkflowStep
    data object ShareCurrentScreen : ParsedWorkflowStep
    data object GoHome : ParsedWorkflowStep
    data object GoBack : ParsedWorkflowStep
    data object OpenRecents : ParsedWorkflowStep
    data object OpenFacebookReels : ParsedWorkflowStep
    data object OpenFacebookStory : ParsedWorkflowStep
    data class AnalyzeScreen(val openFacebookFirst: Boolean = false) : ParsedWorkflowStep
    data object BringJaraToFront : ParsedWorkflowStep
    data class OpenPaymentApp(val alias: String, val displayLabel: String) : ParsedWorkflowStep
    data class OpenAppByName(val alias: String) : ParsedWorkflowStep
    data object TakeScreenshot : ParsedWorkflowStep
    data class Scroll(val direction: String) : ParsedWorkflowStep
    data class LongPress(val target: String) : ParsedWorkflowStep
    data class UninstallApp(val target: String) : ParsedWorkflowStep
    data class OpenTermux(val command: String) : ParsedWorkflowStep
    data class ToggleFlashlight(val turnOn: Boolean?) : ParsedWorkflowStep
    data object OpenCamera : ParsedWorkflowStep
    data object OpenWifi : ParsedWorkflowStep
    data object OpenBluetooth : ParsedWorkflowStep
    data object ReadNotifications : ParsedWorkflowStep
    data object UnlockPhone : ParsedWorkflowStep
    data class StartTimer(val seconds: Int) : ParsedWorkflowStep
    data class RawFallback(val rawText: String) : ParsedWorkflowStep
}

object BengaliCommandParser {

    /**
     * Normalizes common Bengali/Banglish Speech-to-Text typos and spelling variants
     * (e.g. "ইনটুব", "ইন্টুব", "ইউটুব", "youtuvr" -> "youtube").
     */
    fun normalize(raw: String): String {
        var s = raw.lowercase().trim()
        // Normalize Bengali vowel/ya variants for consistent matching
        s = s
            .replace("য়", "য়")
            .replace("ড়", "ড়")
            .replace("ঢ়", "ঢ়")

        // Normalize common STT mishearings of app & action words
        val replacements = listOf(
            Regex("\\b(?:you\\s*tube|youtuvr?|ytube|utube|yutub)\\b") to "youtube",
            Regex("ইনটুব|ইন্টুব|ইউটিউবে?|ইউটুব|ইয়ুটুব|উইটিউব|উইটুব|ইউটিউপ") to "youtube",
            Regex("ফেইসবুক|ফেসবুকে?|ফেইজবুক|ফেজবুক") to "facebook",
            Regex("\\b(?:facbook|face\\s*book|fbook)\\b") to "facebook",
            Regex("বিকাশে?|বিকাসে?") to "bkash",
            Regex("\\bb\\s*kash\\b") to "bkash",
            Regex("নগদে?") to "nagad",
            Regex("টার্মাক্স|টারমাক্স") to "termux",
            Regex("\\bturmax\\b") to "termux",
            Regex("ডাওনলোড|ডাউনলোডে?|ডাউলোড") to "download",
            Regex("\\b(?:dawounlod|downlod|dowlod|dawnload)\\b") to "download",
            Regex("শেয়ার|সিয়ার") to "share",
            Regex("\\b(?:sier|shere|shair|sear)\\b") to "share",
            Regex("অ্যানালাইসিস|এনালাইসিস|অ্যানালিসিস|এনালিসিস") to "analysis",
            Regex("\\b(?:analicish|analic|analis|analish)\\b") to "analysis",
            Regex("স্টোরি|ইস্টোরি") to "story",
            Regex("রিলসে?|রীলস") to "reels",
            Regex("\\b(?:reals|rils)\\b") to "reels",
            Regex("সার্চ|সারচ") to "search",
            Regex("\\b(?:sarch|serch)\\b") to "search",
            Regex("তুমার অ্যাপ|তোমার অ্যাপ|তুমি অ্যাপে|তুমার এপে") to "jara_app",
            Regex("\\b(?:tumar\\s*app|tomar\\s*app)\\b") to "jara_app"
        )
        for ((regex, repl) in replacements) {
            s = s.replace(regex, repl)
        }
        return s.replace(Regex("\\s+"), " ").trim()
    }

    /**
     * Parses a single OR multi-step Bengali/Banglish/English command into ordered executable steps.
     * Returns an empty list if the utterance looks like normal conversation (not a device command).
     */
    fun parseWorkflow(rawInput: String): List<ParsedWorkflowStep> {
        val norm = normalize(rawInput)
        if (norm.isBlank()) return emptyList()

        // Split on explicit connectors AND Bengali participle chains ("খুলে", "বাজিয়ে", "চালিয়ে", "করে", "দিয়ে", "গিয়ে")
        val splitRegex = Regex(
            "\\s*(?:" +
                "তারপরে?|তাপরে?|এরপর|তার\\s*পর|দিয়ে|গিয়ে|" +
                "tarpor(?:e)?|erpor|diye|giye|and\\s+then|then|->|→|,|" +
                "(?<=\\S)\\s+খুলে(?=\\s|$)|" +
                "(?<=\\S)\\s+khule(?=\\s|$)|" +
                "(?<=\\S)\\s+বাজিয়ে(?=\\s|$)|" +
                "(?<=\\S)\\s+bajiye(?=\\s|$)|" +
                "(?<=\\S)\\s+চালিয়ে(?=\\s|$)|" +
                "(?<=\\S)\\s+chaliye(?=\\s|$)|" +
                "(?<=\\S)\\s+দেখে(?=\\s|$)" +
                ")\\s*",
            RegexOption.IGNORE_CASE
        )

        // First split on participle/temporal markers, then further split clauses joined by "করে"/"kore"
        // when another action keyword follows (e.g. "download করে share করো" -> ["download", "share করো"]).
        val roughParts = norm.split(splitRegex)
            .flatMap { splitKoreActions(it) }
            .flatMap { splitCompoundTrailingActions(it) }
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val rawSteps = mutableListOf<ParsedWorkflowStep>()
        var pendingYouTube = false
        var pendingFacebook = false

        for (part in roughParts) {
            // Merge bare "youtube খুলে" / "youtube" opener with immediately following song/search clause
            val isBareYouTube = isBareAppOpener(part, "youtube")
            if (isBareYouTube) {
                if (pendingYouTube) rawSteps.add(ParsedWorkflowStep.OpenYouTube)
                pendingYouTube = true
                pendingFacebook = false
                continue
            }

            val isBareFacebook = isBareAppOpener(part, "facebook")
            if (isBareFacebook) {
                if (pendingFacebook) rawSteps.add(ParsedWorkflowStep.OpenAppByName("facebook"))
                pendingFacebook = true
                pendingYouTube = false
                continue
            }

            val step = parseSingleClause(part, contextYouTube = pendingYouTube, contextFacebook = pendingFacebook)
            if (step == null) {
                // Check if this bare clause is just a song title right after "youtube খুলে"
                if (pendingYouTube) {
                    val cleanedQuery = cleanYouTubeQuery(part)
                    if (cleanedQuery.isNotBlank()) {
                        rawSteps.add(ParsedWorkflowStep.PlayYouTubeSong(cleanedQuery))
                        pendingYouTube = false
                        continue
                    }
                }
                continue
            }

            // Consume pending context if the step used it
            if (pendingYouTube && step is ParsedWorkflowStep.PlayYouTubeSong) {
                pendingYouTube = false
            } else if (pendingYouTube) {
                rawSteps.add(ParsedWorkflowStep.OpenYouTube)
                pendingYouTube = false
            }

            if (pendingFacebook && (step is ParsedWorkflowStep.OpenFacebookReels ||
                    step is ParsedWorkflowStep.OpenFacebookStory ||
                    step is ParsedWorkflowStep.AnalyzeScreen)
            ) {
                pendingFacebook = false
            } else if (pendingFacebook) {
                rawSteps.add(ParsedWorkflowStep.OpenAppByName("facebook"))
                pendingFacebook = false
            }

            // Avoid duplicating identical adjacent steps
            if (rawSteps.lastOrNull() != step) {
                rawSteps.add(step)
            }
        }

        if (pendingYouTube) rawSteps.add(ParsedWorkflowStep.OpenYouTube)
        if (pendingFacebook) rawSteps.add(ParsedWorkflowStep.OpenAppByName("facebook"))

        return rawSteps
    }

    /**
     * Splits phrases like "download করে share করো" or "open করে গান search" where
     * "করে"/"kore" separates two distinct verbs/intents.
     */
    private fun splitKoreActions(segment: String): List<String> {
        val parts = segment.split(Regex("\\s+(?:করে|kore|koro\\s+kore)\\s+", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (parts.size <= 1) return listOf(segment)
        // Only keep the split if at least two parts contain recognizable actions/targets
        val recognizedCount = parts.count { hasActionHint(it) }
        return if (recognizedCount >= 2 || parts.any { isBareAppOpener(it, "youtube") || isBareAppOpener(it, "facebook") }) {
            parts
        } else {
            listOf(segment)
        }
    }

    /**
     * Handles single clauses that pack multiple action keywords without a connector,
     * e.g. "ডিজেগান বাজিয়ে সেটা download share করো" or "facebook এর analysis মানে দেখো আর একটা story দাও".
     */
    private fun splitCompoundTrailingActions(segment: String): List<String> {
        var s = segment
        // Insert a separator before known standalone follow-up actions if preceded by text
        val markers = listOf("download", "share", "story", "analysis", "reels", "home jaw", "হোমে যাও", "হোম যাও", "bkash", "nagad", "jara_app")
        for (marker in markers) {
            val idx = s.indexOf(marker)
            if (idx > 0) {
                val before = s.substring(0, idx).trim()
                val after = s.substring(idx).trim()
                if (before.isNotBlank() && hasActionHint(before) &&
                    !(marker == "analysis" && before.endsWith("facebook এর")) &&
                    !(marker == "analysis" && before.endsWith("facebook er")) &&
                    !(marker == "analysis" && before.endsWith("facebook"))
                ) {
                    s = "$before ||| $after"
                }
            }
        }
        // Also split right AFTER "home jaw" / "হোমে যাও" / "হোম যাও" if another action follows (e.g. "home jaw facebook analysis")
        s = s.replace(Regex("(home\\s+jaw|হোমে\\s+যাও|হোম\\s+যাও)\\s+(?=\\S)", RegexOption.IGNORE_CASE), "$1 ||| ")
        return s.split("|||").map { it.trim() }.filter { it.isNotBlank() }
    }

    private fun hasActionHint(s: String): Boolean {
        val hints = listOf(
            "youtube", "facebook", "bkash", "nagad", "termux", "jara_app",
            "গান", "gan", "song", "music", "বাজা", "বাজি", "search", "play",
            "download", "share", "story", "analysis", "reels", "home", "হোম",
            "back", "ব্যাক", "পিছনে", "রিসেন্ট", "recents", "স্ক্রিনশট", "screenshot",
            "স্ক্রল", "scroll", "টর্চ", "torch", "flashlight", "ফ্ল্যাশ",
            "ক্যামেরা", "camera", "wifi", "ওয়াইফাই", "bluetooth", "ব্লুটুথ",
            "টাইমার", "timer", "ডিলিট", "uninstall", "আনইনস্টল", "আনলক", "unlock",
            "নোটিফিকেশন", "notification", "স্ক্রিন পড়", "স্ক্রিন দেখ", "read screen",
            "খোলো", "খুলো", "খুলে", "open", "launch"
        )
        return hints.any { s.contains(it) }
    }

    private fun isBareAppOpener(part: String, appWord: String): Boolean {
        if (!part.contains(appWord)) return false
        val remainder = part
            .replace(appWord, " ")
            .replace(Regex("\\b(?:open|launch|start|koro|kore|khulo|kholo|khule|tao|e|er|er)\\b"), " ")
            .replace(Regex("খোলো|খুলো|খুলে|খুল|ওপেন|চালাও|চালু|করো|করে|দাও|দেও|একটা|আমার|তুমি|টা|টি|প্লিজ"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return remainder.isBlank()
    }

    private fun parseSingleClause(
        part: String,
        contextYouTube: Boolean,
        contextFacebook: Boolean
    ): ParsedWorkflowStep? {
        val hasOpenVerb = listOf(
            "খোলো", "খুলো", "খুল", "খুলে", "খুলে দাও", "খুলে দে", "ওপেন", "চালাও", "চালু করো",
            "open", "launch", "start"
        ).any { it in part }

        return when {
            part.contains("ফোন আনলক") || part.contains("লক খোল") || part.contains("আনলক কর") || part.contains("unlock phone") ->
                ParsedWorkflowStep.UnlockPhone

            part.contains("download") ->
                ParsedWorkflowStep.UnsupportedYouTubeDownload

            part.contains("share") ->
                ParsedWorkflowStep.ShareCurrentScreen

            part.contains("story") ->
                ParsedWorkflowStep.OpenFacebookStory

            part.contains("analysis") ->
                ParsedWorkflowStep.AnalyzeScreen(openFacebookFirst = part.contains("facebook") || contextFacebook)

            part.contains("reels") ->
                ParsedWorkflowStep.OpenFacebookReels

            part.contains("jara_app") ->
                ParsedWorkflowStep.BringJaraToFront

            part.contains("bkash") ->
                ParsedWorkflowStep.OpenPaymentApp("bkash", "bKash")

            part.contains("nagad") ->
                ParsedWorkflowStep.OpenPaymentApp("nagad", "Nagad")

            part.contains("স্ক্রিনশট") || part.contains("screen shot") || part.contains("screenshot") ->
                ParsedWorkflowStep.TakeScreenshot

            part.contains("স্ক্রল নিচ") || part.contains("scroll down") || part.contains("নিচে যাও") ->
                ParsedWorkflowStep.Scroll("DOWN")

            part.contains("স্ক্রল উপর") || part.contains("scroll up") || part.contains("উপরে যাও") ->
                ParsedWorkflowStep.Scroll("UP")

            part.contains("চাপ দিয়ে ধর") || part.contains("চাপে ধর") || part.contains("long press") -> {
                val target = part
                    .replace(Regex("চাপ দিয়ে ধরো?|চাপে ধরো?|long press|কে|এ|ওই|বাটন|অ্যাপ"), " ")
                    .trim()
                ParsedWorkflowStep.LongPress(target)
            }

            part.contains("ডিলিট") || part.contains("আনইনস্টল") || part.contains("uninstall") || part.contains("delete app") -> {
                val target = part
                    .replace(Regex("অ্যাপ|app|ডিলিট|আনইনস্টল|করো|করে|দাও|delete|uninstall|সব"), " ")
                    .trim()
                ParsedWorkflowStep.UninstallApp(target)
            }

            part.contains("termux") -> {
                val cmd = part.replace(Regex("termux|খোলো|খুলে|ওপেন|চালাও|open"), " ").trim()
                ParsedWorkflowStep.OpenTermux(cmd)
            }

            part.contains("টর্চ") || part.contains("ফ্ল্যাশলাইট") || part.contains("flashlight") || part.contains("torch") -> {
                val turnOn = when {
                    part.contains("বন্ধ") || part.contains("অফ") || part.contains("off") -> false
                    part.contains("চালু") || part.contains("অন") || part.contains("জ্বালা") || part.contains("on") -> true
                    else -> null
                }
                ParsedWorkflowStep.ToggleFlashlight(turnOn)
            }

            part.contains("ক্যামেরা") || part.contains("camera") -> {
                if (hasOpenVerb || part.length <= 14) ParsedWorkflowStep.OpenCamera else null
            }

            part.contains("wifi") || part.contains("ওয়াইফাই") ->
                ParsedWorkflowStep.OpenWifi

            part.contains("bluetooth") || part.contains("ব্লুটুথ") ->
                ParsedWorkflowStep.OpenBluetooth

            part.contains("ব্যাক যাও") || part.contains("go back") || part.contains("পিছনে যাও") || part == "back" ->
                ParsedWorkflowStep.GoBack

            part.contains("হোমে যাও") || part.contains("হোম যাও") || part.contains("হোম স্ক্রিন") ||
                part.contains("go home") || part.contains("home jaw") || part == "home" ->
                ParsedWorkflowStep.GoHome

            part.contains("রিসেন্ট") || part.contains("recent apps") || part == "recents" ->
                ParsedWorkflowStep.OpenRecents

            part.contains("স্ক্রিন পড়") || part.contains("স্ক্রিন দেখ") || part.contains("read screen") ->
                ParsedWorkflowStep.AnalyzeScreen(openFacebookFirst = false)

            part.contains("নোটিফিকেশন পড়") || part.contains("নোটিফিকেশন দেখ") ||
                part.contains("read notifications") || part.contains("মেসেজ পড়") ->
                ParsedWorkflowStep.ReadNotifications

            part.contains("টাইমার") || part.contains("timer") -> {
                val num = Regex("\\d+").find(part)?.value?.toIntOrNull() ?: 5
                val seconds = if (part.contains("সেকেন্ড") || part.contains("sec")) num else num * 60
                ParsedWorkflowStep.StartTimer(seconds)
            }

            contextYouTube || part.contains("youtube") ||
                part.contains("গান") || part.contains("gan") ||
                part.contains("song") || part.contains("music") ||
                part.contains("বাজাও") || part.contains("বাজিয়ে") ||
                part.contains("search") -> {
                val q = cleanYouTubeQuery(part)
                if (q.isNotBlank() || part.contains("গান") || part.contains("gan") || part.contains("song") || part.contains("search")) {
                    ParsedWorkflowStep.PlayYouTubeSong(q.ifBlank { "bangla hit song" })
                } else if (part.contains("youtube")) {
                    ParsedWorkflowStep.OpenYouTube
                } else null
            }

            part.contains("facebook") ->
                ParsedWorkflowStep.OpenAppByName("facebook")

            hasOpenVerb -> {
                val cleaned = part
                    .replace(Regex("তুমি|আমার|টা|টি|একটু|তো|প্লিজ|দয়া করে|অ্যাপ|app|ওপেন|খোলো|খুলো|খুলে|খুল|দাও|দেও|চালাও|চালু|করো|করে|open|launch|start"), " ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                if (cleaned.isNotBlank()) ParsedWorkflowStep.OpenAppByName(cleaned) else null
            }

            else -> null
        }
    }

    /**
     * Strips all Bengali/Banglish/English action verbs and filler pronouns so
     * "ডিজেগান বাজিয়ে সেটা download করে share করো" becomes purely "ডিজেগান".
     */
    fun cleanYouTubeQuery(raw: String): String {
        val norm = normalize(raw)
        val stopPatterns = listOf(
            Regex("\\b(?:youtube|open|launch|play|song|music|search|listen|please|koro|kore|khulo|kholo|khule|dew|dao|seta|ota|eta|oto|ekta|ar|mane|bajiye|bajao|chaliye|chalao|download|share|story|analysis|reels|home|jaw|bkash|nagad|jara_app|facebook|er|e)\\b"),
            Regex("ওপেন|খোলো|খুলো|খুলে|খুল|বাজিয়ে|বাজাও|বাজান|চালিয়ে|চালাও|চালু|সার্চ|দেও|দাও|করো|করে|একটা|একটি|সেটা|ওটা|এটা|তাহলে|তারপর|তারপরে|তাপরে|এরপর|দিয়ে|গিয়ে|প্লিজ|দয়া|আমার|তুমি|তোমার|মানে|দেখো|দেখে|আর")
        )
        var q = norm
        for (p in stopPatterns) {
            q = q.replace(p, " ")
        }
        // Only strip standalone "গান"/"gan" if there are other words before/after it
        val stripped = q.replace(Regex("\\s+"), " ").trim()
        if (stripped == "গান" || stripped == "gan" || stripped == "song" || stripped == "music") {
            return "bangla hit song"
        }
        return stripped
    }
}
