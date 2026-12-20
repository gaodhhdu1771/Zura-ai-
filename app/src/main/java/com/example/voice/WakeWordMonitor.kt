package com.example.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.example.core.model.CharacterId

/**
 * Opt-in wake-word monitor helper ("হেই মায়া" / "হেই জার্ভিস" / "hey maya" / "hey jarvis").
 * Uses clear active-listening indicator and triggers VoiceCoordinator safely without background stealth capture.
 */
class WakeWordMonitor {
    private val _isMonitoring = MutableStateFlow(false)
    val isMonitoring: StateFlow<Boolean> = _isMonitoring.asStateFlow()

    fun setMonitoring(active: Boolean) {
        _isMonitoring.value = active
    }

    fun detectWakeWord(transcript: String): CharacterId? {
        val lower = transcript.lowercase().trim()
        return when {
            lower.contains("হেই মায়া") || lower.contains("হে মায়া") || lower.contains("hey maya") -> CharacterId.MAYA
            lower.contains("হেই ফ্রাইডে") || lower.contains("hey friday") -> CharacterId.FRIDAY
            lower.contains("হেই জার্ভিস") || lower.contains("hey jarvis") -> CharacterId.JARVIS
            lower.contains("হেই আল্ট্রন") || lower.contains("hey ultron") -> CharacterId.ULTRON
            lower.contains("হেই ভেনম") || lower.contains("hey venom") -> CharacterId.VENOM
            else -> null
        }
    }
}
