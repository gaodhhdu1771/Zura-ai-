package com.example.core.model

enum class AiProviderType(
    val label: String,
    val shortLabel: String,
    val subtitleBn: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val requiresCustomKey: Boolean
) {
    GEMINI_FIREBASE(
        label = "Gemini (Firebase AI Logic)",
        shortLabel = "Gemini Free",
        subtitleBn = "কোনো API Key ছাড়াই বিল্ট-ইন ও App Check সুরক্ষিত (google-services.json প্রয়োজন)",
        defaultBaseUrl = "",
        defaultModel = "gemini-4-hydrogen",
        requiresCustomKey = false
    ),
    GEMINI_CUSTOM(
        label = "Gemini (Custom API Key)",
        shortLabel = "Gemini Key",
        subtitleBn = "নিজের Google AI Studio API Key ব্যবহার করুন (ফ্রি টিয়ারে কাজ করে)",
        defaultBaseUrl = "https://generativelanguage.googleapis.com",
        defaultModel = "gemini-2.5-flash",
        requiresCustomKey = true
    ),
    OPENAI(
        label = "OpenAI",
        shortLabel = "OpenAI",
        subtitleBn = "GPT-4o / o3-mini সরাসরি API",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        requiresCustomKey = true
    ),
    GROK(
        label = "Grok (xAI)",
        shortLabel = "Grok",
        subtitleBn = "xAI Grok চ্যাট API",
        defaultBaseUrl = "https://api.x.ai/v1",
        defaultModel = "grok-2-latest",
        requiresCustomKey = true
    ),
    CLAUDE(
        label = "Claude (Anthropic)",
        shortLabel = "Claude",
        subtitleBn = "Anthropic Messages API",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultModel = "claude-3-5-sonnet-latest",
        requiresCustomKey = true
    ),
    CUSTOM_OPENAI(
        label = "Custom OpenAI-Compatible",
        shortLabel = "Custom URL",
        subtitleBn = "যেকোনো URL + Model ID (Groq, DeepSeek, Ollama ইত্যাদি)",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultModel = "llama-3.3-70b-versatile",
        requiresCustomKey = true
    )
}

data class ProviderConfig(
    val type: AiProviderType,
    val apiKey: String = "",
    val baseUrl: String = type.defaultBaseUrl,
    val modelId: String = type.defaultModel,
    val connectionStatus: ConnectionStatus = ConnectionStatus.Idle
)

sealed interface ConnectionStatus {
    data object Idle : ConnectionStatus
    data object Testing : ConnectionStatus
    data class Connected(val latencyMs: Long, val detail: String) : ConnectionStatus
    data class Failed(val reason: String) : ConnectionStatus
}
