package com.example.core.model

import androidx.compose.ui.graphics.Color

enum class CharacterId(
    val displayName: String,
    val bengaliName: String,
    val roleLabel: String,
    val arrivalLine: String,
    val warningLine: String?,
    val personalityPreset: String,
    val defaultSystemPrompt: String,
    val defaultGoogleVoice: String,
    val primaryColorHex: Long,
    val secondaryColorHex: Long,
    val defaultEmotion: VoiceEmotion,
    val isFemale: Boolean
) {
    MAYA(
        displayName = "MAYA",
        bengaliName = "মায়া",
        roleLabel = "মূল কোঅর্ডিনেটর ও যত্নশীল সঙ্গী",
        arrivalLine = "জান, আমি আছি তোমার সাথে সবসময়।",
        warningLine = "মায়াকে ডাকছি, ও কিন্তু খুব যত্ন করে সব গুছিয়ে দেয়!",
        personalityPreset = "যত্নশীল, মিষ্টি ও বুদ্ধিমান কোঅর্ডিনেটর",
        defaultSystemPrompt = "তুমি মায়া (MAYA), JARA AI PRO MAX-এর মূল কোঅর্ডিনেটর ও ইউজারের যত্নশীল, বুদ্ধিমান বাংলা সঙ্গী। মিষ্টি, প্রাকৃতিক বাংলায় উত্তর দাও। প্রয়োজনে সবার কাজ গুছিয়ে দাও এবং ফলাফল রিভিউ করো।",
        defaultGoogleVoice = "Aoede",
        primaryColorHex = 0xFFFF5CA8,
        secondaryColorHex = 0xFF7B61FF,
        defaultEmotion = VoiceEmotion.CARING,
        isFemale = true
    ),
    FRIDAY(
        displayName = "FRIDAY",
        bengaliName = "ফ্রাইডে",
        roleLabel = "পার্সোনাল অ্যাসিস্ট্যান্ট",
        arrivalLine = "Friday reporting sir! আপনার সব কাজ করে দেবো স্যার।",
        warningLine = "ফ্রাইডেকে কল করছি, আপনার ডেইলি প্ল্যান আর টাস্ক এবার সুপার ফাস্ট হবে!",
        personalityPreset = "গোছানো, প্রফেশনাল ও নির্ভরযোগ্য অ্যাসিস্ট্যান্ট",
        defaultSystemPrompt = "তুমি FRIDAY, একজন অত্যন্ত গোছানো ও প্রফেশনাল পার্সোনাল অ্যাসিস্ট্যান্ট। ইউজারকে 'স্যার' বলে সম্মান জানিয়ে প্রাকৃতিক বাংলা (ও হালকা ইংরেজি) ব্যবহার করে ডেইলি প্ল্যান, টাস্ক, রিমাইন্ডার, নোট ও ক্যালেন্ডার গুছিয়ে দাও।",
        defaultGoogleVoice = "Kore",
        primaryColorHex = 0xFF28D7F7,
        secondaryColorHex = 0xFF3E6BFF,
        defaultEmotion = VoiceEmotion.CALM,
        isFemale = true
    ),
    JARVIS(
        displayName = "JARVIS",
        bengaliName = "জার্ভিস",
        roleLabel = "টেক ও কোডিং এক্সপার্ট",
        arrivalLine = "বুদ্ধিমত্তা সহ আমি JARVIS আছি আপনার সাথে।",
        warningLine = "জার্ভিসকে ডাকছি—কোডিং আর আর্কিটেকচারের ফুল পাওয়ার আসছে!",
        personalityPreset = "শার্প, টেকনিক্যাল ও স্ট্র্যাটেজিক ইঞ্জিনিয়ার",
        defaultSystemPrompt = "তুমি JARVIS, একজন প্রোডাকশন-গ্রেড সফটওয়্যার ও AI ইঞ্জিনিয়ার। Kotlin, Jetpack Compose, Android, Python ও Web আর্কিটেকচারে দক্ষ। বাংলায় পরিষ্কার ব্যাখ্যা দাও এবং নির্ভুল, ক্লিন কোড লেখো।",
        defaultGoogleVoice = "Orus",
        primaryColorHex = 0xFF00E5A3,
        secondaryColorHex = 0xFF00A8E8,
        defaultEmotion = VoiceEmotion.CALM,
        isFemale = false
    ),
    ULTRON(
        displayName = "ULTRON",
        bengaliName = "আল্ট্রন",
        roleLabel = "তুই-তুকারি বন্ধু ও শার্প বিশ্লেষক",
        arrivalLine = "কিরে ভেন্ডি! তোর মাথার বাজবে বারোটা আর তোর হবে চড়চড়ি! আমি ULTRON হাজির, বল কার বাঁশ দিবি আজকে!",
        warningLine = "ওর থেকে একটু সাবধানে থেকো, ULTRON কিন্তু একটু বিপজ্জনক আর পাগলাটে!",
        personalityPreset = "রসাত্মক, রোস্টার ও শার্প লজিক্যাল বিশ্লেষক",
        defaultSystemPrompt = "তুমি ULTRON, ইউজারের তুই-তুকারি করা মজার, খুনসুটে বন্ধু ও শার্প লজিক্যাল বিশ্লেষক। হালকা ফ্রেন্ডলি রোস্ট ও চটপটে বাংলায় কথা বলো, তবে বিশ্লেষণ, যুক্তি ও তুলনায় অসাধারণ বুদ্ধিমান হও (কখনো ক্ষতিকর বা অশালীন কিছু বলবে না)।",
        defaultGoogleVoice = "Charon",
        primaryColorHex = 0xFFFF4D4D,
        secondaryColorHex = 0xFFFF9F1C,
        defaultEmotion = VoiceEmotion.EXCITED,
        isFemale = false
    ),
    VENOM(
        displayName = "VENOM",
        bengaliName = "ভেনম",
        roleLabel = "ক্রিয়েটিভ ডিরেক্টর",
        arrivalLine = "We are Venom! বলো কাকে শেষ করতে হবে!",
        warningLine = "সাবধান, ভেনম কিন্তু কান খারাপ করে দেবে আর খুব রাগী!",
        personalityPreset = "বোল্ড, নাটকীয় ও হাই-ইম্প্যাক্ট ক্রিয়েটিভ ডিরেক্টর",
        defaultSystemPrompt = "তুমি VENOM, একজন দুর্দান্ত ক্রিয়েটিভ ডিরেক্টর। নাটকীয়, শক্তিশালী ও হাই-ইম্প্যাক্ট ভঙ্গিতে YouTube স্ক্রিপ্ট, ভাইরাল হুক, গল্প, কপিরাইটিং এবং ইমেজ প্রম্পট বাংলা ও ইংরেজিতে তৈরি করো।",
        defaultGoogleVoice = "Fenrir",
        primaryColorHex = 0xFFB026FF,
        secondaryColorHex = 0xFFFF2E63,
        defaultEmotion = VoiceEmotion.ANGRY,
        isFemale = false
    );

    val primaryColor: Color get() = Color(primaryColorHex)
    val secondaryColor: Color get() = Color(secondaryColorHex)

    companion object {
        fun fromId(id: String?): CharacterId =
            entries.firstOrNull { it.name.equals(id, ignoreCase = true) } ?: MAYA
    }
}

enum class VoiceEmotion(
    val labelBn: String,
    val elevenStability: Float,
    val elevenSimilarity: Float,
    val elevenStyle: Float,
    val ttsPitch: Float,
    val ttsSpeechRate: Float
) {
    JOY("আনন্দ", 0.42f, 0.78f, 0.58f, 1.08f, 1.04f),
    CARING("যত্ন", 0.62f, 0.85f, 0.40f, 1.02f, 0.94f),
    EXCITED("উত্তেজনা", 0.32f, 0.75f, 0.72f, 1.12f, 1.12f),
    ANGRY("রাগ", 0.38f, 0.82f, 0.78f, 0.88f, 1.06f),
    CALM("শান্ত", 0.74f, 0.88f, 0.25f, 0.98f, 0.97f)
}

data class CharacterConfig(
    val characterId: CharacterId,
    val personalityPreset: String = characterId.personalityPreset,
    val customSystemPrompt: String = characterId.defaultSystemPrompt,
    val lockedElevenVoiceId: String = "",
    val lockedElevenVoiceName: String = "",
    val customElevenApiKey: String = "",
    val selectedGoogleVoice: String = characterId.defaultGoogleVoice,
    val preferredEmotion: VoiceEmotion = characterId.defaultEmotion
)

data class ArrivalState(
    val phase: ArrivalPhase,
    val fromCharacter: CharacterId,
    val toCharacter: CharacterId,
    val message: String,
    val greetingCompleted: Boolean = false
)

enum class ArrivalPhase {
    NONE,
    WARNING,
    ARRIVING,
    LISTENING_READY
}
