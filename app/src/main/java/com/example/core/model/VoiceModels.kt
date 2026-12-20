package com.example.core.model

enum class ElevenLabsModel(
    val modelId: String,
    val label: String,
    val supportsLanguageCode: Boolean
) {
    ELEVEN_V3("eleven_v3", "Eleven v3 (বাংলা ডিফল্ট)", true),
    MULTILINGUAL_V2("eleven_multilingual_v2", "Multilingual v2", false),
    FLASH_V2_5("eleven_flash_v2_5", "Flash v2.5 (সুপার ফাস্ট)", true),
    TURBO_V2_5("eleven_turbo_v2_5", "Turbo v2.5", true)
}

data class GoogleVoicePreset(
    val id: String,
    val displayName: String,
    val isFemale: Boolean,
    val toneTagBn: String,
    val pitch: Float,
    val rate: Float
)

object GoogleVoiceCatalog {
    val presets: List<GoogleVoicePreset> = listOf(
        // মেয়েদের কণ্ঠ (Female) — Google Gemini Free Prebuilt Voices
        GoogleVoicePreset("Aoede", "Aoede", true, "মিষ্টি ও যত্নশীল (MAYA ডিফল্ট)", 1.12f, 0.96f),
        GoogleVoicePreset("Kore", "Kore", true, "স্পষ্ট ও প্রফেশনাল (FRIDAY ডিফল্ট)", 1.04f, 1.00f),
        GoogleVoicePreset("Leda", "Leda", true, "তরুণী ও প্রাণবন্ত", 1.18f, 1.04f),
        GoogleVoicePreset("Zephyr", "Zephyr", true, "উজ্জ্বল ও প্রশান্ত", 1.08f, 0.94f),
        GoogleVoicePreset("Autonoe", "Autonoe", true, "হাসিখুশি ও সজীব", 1.14f, 1.02f),
        GoogleVoicePreset("Despina", "Despina", true, "মসৃণ ও কোমল", 1.06f, 0.93f),
        // ছেলেদের কণ্ঠ (Male) — Google Gemini Free Prebuilt Voices
        GoogleVoicePreset("Orus", "Orus", false, "দৃঢ় ও বুদ্ধিমান (JARVIS ডিফল্ট)", 0.88f, 0.98f),
        GoogleVoicePreset("Charon", "Charon", false, "গভীর ও বিশ্লেষক (ULTRON ডিফল্ট)", 0.82f, 0.95f),
        GoogleVoicePreset("Fenrir", "Fenrir", false, "বোল্ড ও নাটকীয় (VENOM ডিফল্ট)", 0.74f, 1.02f),
        GoogleVoicePreset("Puck", "Puck", false, "চটপটে ও বন্ধুত্বপূর্ণ", 0.98f, 1.05f),
        GoogleVoicePreset("Algenib", "Algenib", false, "গম্ভীর ও রাগী ভয়েস", 0.72f, 0.96f),
        GoogleVoicePreset("Enceladus", "Enceladus", false, "শান্ত ও গভীর কণ্ঠ", 0.85f, 0.92f)
    )

    val femaleVoices: List<GoogleVoicePreset> get() = presets.filter { it.isFemale }
    val maleVoices: List<GoogleVoicePreset> get() = presets.filter { !it.isFemale }

    fun find(id: String): GoogleVoicePreset =
        presets.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: presets.first()
}

sealed interface VoiceLookupState {
    data object Idle : VoiceLookupState
    data object Searching : VoiceLookupState
    data class Verified(
        val voiceId: String,
        val voiceName: String,
        val sourceLabel: String,
        val locked: Boolean
    ) : VoiceLookupState
    data class Error(val message: String) : VoiceLookupState
}
