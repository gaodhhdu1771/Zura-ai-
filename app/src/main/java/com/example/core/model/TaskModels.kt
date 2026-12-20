package com.example.core.model

data class AutonomousTaskState(
    val id: String,
    val title: String,
    val characterId: CharacterId,
    val progressPercent: Int,
    val currentStepLabel: String,
    val steps: List<String>,
    val completedSteps: Int,
    val isRunning: Boolean,
    val generatedFileName: String? = null,
    val generatedContent: String? = null,
    val error: String? = null
)

data class TranscriptLine(
    val id: Long,
    val speaker: String,
    val text: String,
    val isUser: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

data class LiveCallState(
    val isActive: Boolean = false,
    val isMinimized: Boolean = false,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = true,
    val isAiSpeaking: Boolean = false,
    val isUserSpeaking: Boolean = false,
    val activeCharacter: CharacterId = CharacterId.MAYA,
    val callDurationSec: Int = 0,
    val transcript: List<TranscriptLine> = emptyList(),
    val statusTextBn: String = "কল প্রস্তুত"
)

data class PermissionStatusItem(
    val id: String,
    val titleBn: String,
    val descriptionBn: String,
    val isGranted: Boolean,
    val actionLabelBn: String
)

data class DiagnosticItem(
    val titleBn: String,
    val value: String,
    val isHealthy: Boolean
)

data class TriviaQuestion(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)
