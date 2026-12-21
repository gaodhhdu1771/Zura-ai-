package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.app.FIREBASE_MISSING_GUIDE_BN
import com.example.app.isFirebaseInitialized
import com.example.core.data.local.ChatMessageEntity
import com.example.core.model.AiProviderType
import com.example.core.model.ConnectionStatus
import com.example.core.security.SecureKeyVault
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

private const val TAG = "MultiProviderAiClient"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

class MultiProviderAiClient(
    private val appContext: Context,
    private val vault: SecureKeyVault
) {
    fun isFirebaseReady(): Boolean = isFirebaseInitialized(appContext)

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(okhttp3.ConnectionPool(5, 5, TimeUnit.MINUTES))
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private fun buildFirebaseModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: String? = null
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig { thinkingLevel = level }
        },
        systemInstruction = systemInstruction?.takeIf { it.isNotBlank() }?.let {
            content { text(it) }
        }
    )

    private val defaultPrimaryFirebase by lazy {
        buildFirebaseModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val defaultFallbackFirebase by lazy {
        buildFirebaseModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    suspend fun <T> runFirebaseWithFallback(
        primary: GenerativeModel = defaultPrimaryFirebase,
        fallback: GenerativeModel = defaultFallbackFirebase,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Firebase model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary Firebase model transient failure; failing over to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateReply(
        provider: AiProviderType,
        systemPrompt: String,
        history: List<ChatMessageEntity>,
        userPrompt: String,
        imageBitmap: Bitmap? = null,
        fastMode: Boolean = false,
        onPartialText: ((String) -> Unit)? = null
    ): String {
        val effectiveProvider = if (provider == AiProviderType.GEMINI_FIREBASE && !isFirebaseReady()) {
            findFirstConfiguredCustomProvider() ?: run {
                throw IllegalStateException(FIREBASE_MISSING_GUIDE_BN)
            }
        } else {
            provider
        }

        return when (effectiveProvider) {
            AiProviderType.GEMINI_FIREBASE -> generateViaFirebase(
                systemPrompt = systemPrompt,
                history = history,
                userPrompt = userPrompt,
                imageBitmap = imageBitmap,
                fastMode = fastMode,
                onPartialText = onPartialText
            )
            AiProviderType.GEMINI_CUSTOM -> generateViaGeminiCustomKey(
                systemPrompt = systemPrompt,
                history = history,
                userPrompt = userPrompt,
                imageBitmap = imageBitmap
            ).also { onPartialText?.invoke(it) }
            AiProviderType.CLAUDE -> generateViaClaude(
                systemPrompt = systemPrompt,
                history = history,
                userPrompt = userPrompt,
                imageBitmap = imageBitmap
            ).also { onPartialText?.invoke(it) }
            AiProviderType.OPENAI, AiProviderType.GROK, AiProviderType.CUSTOM_OPENAI -> {
                generateViaOpenAiCompatible(
                    provider = effectiveProvider,
                    systemPrompt = systemPrompt,
                    history = history,
                    userPrompt = userPrompt,
                    imageBitmap = imageBitmap
                ).also { onPartialText?.invoke(it) }
            }
        }
    }

    private fun findFirstConfiguredCustomProvider(): AiProviderType? {
        val candidates = listOf(
            AiProviderType.GEMINI_CUSTOM,
            AiProviderType.OPENAI,
            AiProviderType.GROK,
            AiProviderType.CLAUDE,
            AiProviderType.CUSTOM_OPENAI
        )
        return candidates.firstOrNull { vault.getProviderApiKey(it).isNotBlank() }
    }

    private suspend fun generateViaFirebase(
        systemPrompt: String,
        history: List<ChatMessageEntity>,
        userPrompt: String,
        imageBitmap: Bitmap?,
        fastMode: Boolean,
        onPartialText: ((String) -> Unit)?
    ): String {
        val primary = if (fastMode && imageBitmap == null) {
            buildFirebaseModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, systemPrompt)
        } else {
            buildFirebaseModel("gemini-4-hydrogen", ThinkingLevel.LOW, systemPrompt)
        }
        val fallback = if (fastMode && imageBitmap == null) {
            buildFirebaseModel("gemini-4-hydrogen", ThinkingLevel.LOW, systemPrompt)
        } else {
            buildFirebaseModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, systemPrompt)
        }

        val chatHistory: List<Content> = history.takeLast(12).map { msg ->
            content(role = if (msg.isUser) "user" else "model") {
                text(msg.content)
            }
        }

        val inputContent = content("user") {
            if (imageBitmap != null) {
                image(imageBitmap)
            }
            text(userPrompt)
        }

        return runFirebaseWithFallback(primary, fallback) { model ->
            val accumulated = StringBuilder()
            val stream = if (chatHistory.isEmpty() || imageBitmap != null) {
                model.generateContentStream(inputContent)
            } else {
                val chat = model.startChat(history = chatHistory)
                chat.sendMessageStream(userPrompt)
            }
            stream.collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onPartialText?.invoke(accumulated.toString())
                }
            }
            accumulated.toString().ifBlank {
                throw IllegalStateException("AI মডেল খালি উত্তর দিয়েছে।")
            }
        }
    }

    private suspend fun generateViaGeminiCustomKey(
        systemPrompt: String,
        history: List<ChatMessageEntity>,
        userPrompt: String,
        imageBitmap: Bitmap?
    ): String = withContext(Dispatchers.IO) {
        val apiKey = vault.getProviderApiKey(AiProviderType.GEMINI_CUSTOM)
        if (apiKey.isBlank()) throw IllegalStateException("Gemini Custom API Key সেট করা হয়নি। Settings-এ গিয়ে Key দিন।")
        val modelId = vault.getProviderModel(AiProviderType.GEMINI_CUSTOM)
        val baseUrl = vault.getProviderBaseUrl(AiProviderType.GEMINI_CUSTOM).trimEnd('/')
        val url = "$baseUrl/v1beta/models/$modelId:generateContent?key=$apiKey"

        val contents = JSONArray()
        history.takeLast(10).forEach { msg ->
            contents.put(JSONObject().apply {
                put("role", if (msg.isUser) "user" else "model")
                put("parts", JSONArray().put(JSONObject().put("text", msg.content)))
            })
        }
        val userParts = JSONArray().apply {
            if (imageBitmap != null) {
                put(JSONObject().put("inline_data", JSONObject().apply {
                    put("mime_type", "image/jpeg")
                    put("data", bitmapToBase64Jpeg(imageBitmap))
                }))
            }
            put(JSONObject().put("text", userPrompt))
        }
        contents.put(JSONObject().apply {
            put("role", "user")
            put("parts", userParts)
        })

        val body = JSONObject().apply {
            put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            put("contents", contents)
        }

        val req = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()

        httpClient.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw IllegalStateException("HTTP ${res.code}: ${extractErrorMessage(text)}")
            }
            val json = JSONObject(text)
            json.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                ?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Gemini থেকে কোনো উত্তর পাওয়া যায়নি।")
        }
    }

    private suspend fun generateViaOpenAiCompatible(
        provider: AiProviderType,
        systemPrompt: String,
        history: List<ChatMessageEntity>,
        userPrompt: String,
        imageBitmap: Bitmap?
    ): String = withContext(Dispatchers.IO) {
        val apiKey = vault.getProviderApiKey(provider)
        if (apiKey.isBlank()) throw IllegalStateException("${provider.label} API Key সেট করা হয়নি।")
        val baseUrl = vault.getProviderBaseUrl(provider).trimEnd('/')
        val modelId = vault.getProviderModel(provider)
        val url = if (baseUrl.endsWith("/chat/completions")) baseUrl else "$baseUrl/chat/completions"

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            history.takeLast(10).forEach { msg ->
                put(JSONObject().put("role", if (msg.isUser) "user" else "assistant").put("content", msg.content))
            }
            if (imageBitmap != null) {
                val contentArr = JSONArray().apply {
                    put(JSONObject().put("type", "text").put("text", userPrompt))
                    put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put(
                        "url", "data:image/jpeg;base64,${bitmapToBase64Jpeg(imageBitmap)}"
                    )))
                }
                put(JSONObject().put("role", "user").put("content", contentArr))
            } else {
                put(JSONObject().put("role", "user").put("content", userPrompt))
            }
        }

        val payload = JSONObject().apply {
            put("model", modelId)
            put("messages", messages)
            put("temperature", 0.7)
        }

        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        httpClient.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw IllegalStateException("HTTP ${res.code}: ${extractErrorMessage(raw)}")
            }
            val json = JSONObject(raw)
            json.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("${provider.label} থেকে খালি উত্তর এসেছে।")
        }
    }

    private suspend fun generateViaClaude(
        systemPrompt: String,
        history: List<ChatMessageEntity>,
        userPrompt: String,
        imageBitmap: Bitmap?
    ): String = withContext(Dispatchers.IO) {
        val apiKey = vault.getProviderApiKey(AiProviderType.CLAUDE)
        if (apiKey.isBlank()) throw IllegalStateException("Claude API Key সেট করা হয়নি।")
        val baseUrl = vault.getProviderBaseUrl(AiProviderType.CLAUDE).trimEnd('/')
        val modelId = vault.getProviderModel(AiProviderType.CLAUDE)
        val url = if (baseUrl.endsWith("/messages")) baseUrl else "$baseUrl/messages"

        val messages = JSONArray().apply {
            history.takeLast(10).forEach { msg ->
                put(JSONObject().put("role", if (msg.isUser) "user" else "assistant").put("content", msg.content))
            }
            if (imageBitmap != null) {
                val contentArr = JSONArray().apply {
                    put(JSONObject().apply {
                        put("type", "image")
                        put("source", JSONObject().apply {
                            put("type", "base64")
                            put("media_type", "image/jpeg")
                            put("data", bitmapToBase64Jpeg(imageBitmap))
                        })
                    })
                    put(JSONObject().put("type", "text").put("text", userPrompt))
                }
                put(JSONObject().put("role", "user").put("content", contentArr))
            } else {
                put(JSONObject().put("role", "user").put("content", userPrompt))
            }
        }

        val payload = JSONObject().apply {
            put("model", modelId)
            put("max_tokens", 2048)
            put("system", systemPrompt)
            put("messages", messages)
        }

        val req = Request.Builder()
            .url(url)
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        httpClient.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw IllegalStateException("HTTP ${res.code}: ${extractErrorMessage(raw)}")
            }
            val json = JSONObject(raw)
            json.optJSONArray("content")
                ?.optJSONObject(0)
                ?.optString("text")
                ?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Claude থেকে খালি উত্তর এসেছে।")
        }
    }

    suspend fun testConnection(provider: AiProviderType): ConnectionStatus {
        val start = System.currentTimeMillis()
        if (provider == AiProviderType.GEMINI_FIREBASE && !isFirebaseReady()) {
            return ConnectionStatus.Failed(FIREBASE_MISSING_GUIDE_BN)
        }
        return try {
            val reply = generateReply(
                provider = provider,
                systemPrompt = "Respond briefly with OK.",
                history = emptyList(),
                userPrompt = "Ping"
            )
            val latency = System.currentTimeMillis() - start
            ConnectionStatus.Connected(
                latencyMs = latency,
                detail = "${provider.label} • ${reply.take(24)}"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Connection test failed for $provider", e)
            ConnectionStatus.Failed(e.localizedMessage ?: "কানেকশন ব্যর্থ হয়েছে।")
        }
    }

    private fun extractErrorMessage(raw: String): String {
        return try {
            val json = JSONObject(raw)
            when {
                json.has("error") -> {
                    val err = json.get("error")
                    if (err is JSONObject) err.optString("message", raw.take(180)) else err.toString().take(180)
                }
                json.has("message") -> json.optString("message", raw.take(180))
                else -> raw.take(180)
            }
        } catch (_: Exception) {
            raw.take(180).ifBlank { "অজানা সার্ভার ত্রুটি" }
        }
    }

    private fun bitmapToBase64Jpeg(bitmap: Bitmap): String {
        val maxDim = 1280
        val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            val ratio = minOf(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * ratio).toInt().coerceAtLeast(1),
                (bitmap.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else bitmap
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
