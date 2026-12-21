package com.example.voice

import com.example.core.model.CharacterId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Opt-in wake-word detector ("মায়া" / "হেই মায়া" / "hey maya" / "হেই জার্ভিস" etc.).
 * Also extracts any trailing command spoken right after the wake word so users
 * can say "মায়া ইনটুব খুলে ডিজে গান বাজাও" in a single breath from the background.
 */
class WakeWordMonitor {
    private val _isMonitoring = MutableStateFlow(false)
    val isMonitoring: StateFlow<Boolean> = _isMonitoring.asStateFlow()

    fun setMonitoring(active: Boolean) {
        _isMonitoring.value = active
    }

    fun detectWakeWord(transcript: String): CharacterId? = detectWithCommand(transcript)?.first

    /**
     * Returns (characterId, trailingCommand) when a wake word is detected.
     * Example: "হেই মায়া ইউটিউব খোলো" -> Pair(MAYA, "ইউটিউব খোলো").
     */
    fun detectWithCommand(transcript: String): Pair<CharacterId, String>? {
        val raw = transcript.trim().replace("য়", "য়")
        val lower = raw.lowercase()
        if (lower.isBlank()) return null

        val patterns: List<Pair<CharacterId, Regex>> = listOf(
            CharacterId.MAYA to Regex("^(?:হেই\\s+|হে\\s+|ও\\s+|hey\\s+|hi\\s+|ok\\s+)?(?:মায়া|maya)(?:[,\\s]+(.*))?$", RegexOption.IGNORE_CASE),
            CharacterId.FRIDAY to Regex("^(?:হেই\\s+|হে\\s+|hey\\s+|hi\\s+)?(?:ফ্রাইডে|friday)(?:[,\\s]+(.*))?$", RegexOption.IGNORE_CASE),
            CharacterId.JARVIS to Regex("^(?:হেই\\s+|হে\\s+|hey\\s+|hi\\s+)?(?:জার্ভিস|jarvis)(?:[,\\s]+(.*))?$", RegexOption.IGNORE_CASE),
            CharacterId.ULTRON to Regex("^(?:হেই\\s+|হে\\s+|hey\\s+|hi\\s+)?(?:আল্ট্রন|ultron)(?:[,\\s]+(.*))?$", RegexOption.IGNORE_CASE),
            CharacterId.VENOM to Regex("^(?:হেই\\s+|হে\\s+|hey\\s+|hi\\s+)?(?:ভেনম|venom)(?:[,\\s]+(.*))?$", RegexOption.IGNORE_CASE)
        )

        for ((id, regex) in patterns) {
            val match = regex.find(lower)
            if (match != null) {
                val trailing = match.groupValues.getOrNull(1)?.trim().orEmpty()
                return id to trailing
            }
        }

        // Also match wake phrase anywhere inside a sentence
        return when {
            lower.contains("হেই মায়া") || lower.contains("হে মায়া") || lower.contains("hey maya") || lower.contains("hi maya") ->
                CharacterId.MAYA to lower.substringAfter("মায়া").substringAfter("maya").trim()
            lower.contains("হেই ফ্রাইডে") || lower.contains("hey friday") ->
                CharacterId.FRIDAY to lower.substringAfter("ফ্রাইডে").substringAfter("friday").trim()
            lower.contains("হেই জার্ভিস") || lower.contains("hey jarvis") ->
                CharacterId.JARVIS to lower.substringAfter("জার্ভিস").substringAfter("jarvis").trim()
            lower.contains("হেই আল্ট্রন") || lower.contains("hey ultron") ->
                CharacterId.ULTRON to lower.substringAfter("আল্ট্রন").substringAfter("ultron").trim()
            lower.contains("হেই ভেনম") || lower.contains("hey venom") ->
                CharacterId.VENOM to lower.substringAfter("ভেনম").substringAfter("venom").trim()
            else -> null
        }
    }
}
