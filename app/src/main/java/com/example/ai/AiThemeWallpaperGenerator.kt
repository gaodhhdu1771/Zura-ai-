package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.app.FIREBASE_MISSING_GUIDE_BN
import com.example.core.model.CustomPaletteOverride
import com.example.core.model.TriviaQuestion
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiThemeWallpaperGen"

data class GeneratedThemeBundle(
    val palette: CustomPaletteOverride,
    val wallpaperPrompt: String,
    val wallpaperBitmap: Bitmap? = null,
    val wallpaperError: String? = null
)

class AiThemeWallpaperGenerator(
    private val aiClient: MultiProviderAiClient
) {
    private val themeSchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string("Short attractive theme name"),
            "isDark" to Schema.boolean("Whether this is a dark theme"),
            "primaryHex" to Schema.string("Primary accent hex color like #00F0FF"),
            "secondaryHex" to Schema.string("Secondary accent hex color like #B026FF"),
            "tertiaryHex" to Schema.string("Tertiary accent hex color like #FF5CA8"),
            "backgroundHex" to Schema.string("Main background hex color with high contrast"),
            "surfaceHex" to Schema.string("Card surface hex color slightly lifted from background"),
            "wallpaperPrompt" to Schema.string("Detailed portrait mobile wallpaper prompt without text")
        )
    )

    private val triviaSchema = Schema.obj(
        properties = mapOf(
            "questions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "question" to Schema.string("Question in natural Bengali"),
                        "options" to Schema.array(Schema.string("Option text"), "Exactly 4 answer options"),
                        "correctIndex" to Schema.integer("Zero-based index 0 to 3"),
                        "explanation" to Schema.string("Short Bengali explanation")
                    )
                ),
                description = "5 fun trivia questions"
            )
        )
    )

    private val planSchema = Schema.obj(
        properties = mapOf(
            "steps" to Schema.array(
                items = Schema.string("Short Bengali step label"),
                description = "4 concise execution steps"
            ),
            "fileName" to Schema.string("Suggested output filename e.g. plan.md or code.kt")
        )
    )

    private fun themeModel(modelName: String, level: ThinkingLevel) = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = themeSchema
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig { thinkingLevel = level }
        }
    )

    private fun triviaModel(modelName: String, level: ThinkingLevel) = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = triviaSchema
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig { thinkingLevel = level }
        }
    )

    private fun planModel(modelName: String, level: ThinkingLevel) = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = planSchema
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig { thinkingLevel = level }
        }
    )

    private val primaryThemeModel by lazy { themeModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
    private val fallbackThemeModel by lazy { themeModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

    private val primaryTriviaModel by lazy { triviaModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
    private val fallbackTriviaModel by lazy { triviaModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

    private val primaryPlanModel by lazy { planModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
    private val fallbackPlanModel by lazy { planModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

    private val wallpaperImageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(AspectRatio.PORTRAIT_9x16)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )
    }

    suspend fun generateThemeAndWallpaper(userRequest: String, includeWallpaper: Boolean): GeneratedThemeBundle {
        if (!aiClient.isFirebaseReady()) {
            throw IllegalStateException(FIREBASE_MISSING_GUIDE_BN)
        }
        val jsonText = aiClient.runFirebaseWithFallback(primaryThemeModel, fallbackThemeModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(
                "Create a cohesive, high-contrast Android Material 3 theme palette and a stunning portrait phone wallpaper prompt for this user request: $userRequest"
            ).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }

        val obj = JSONObject(jsonText)
        val palette = CustomPaletteOverride(
            name = obj.optString("name", "AI Custom Theme"),
            primaryHex = parseHexColor(obj.optString("primaryHex"), 0xFF7CE8FF),
            secondaryHex = parseHexColor(obj.optString("secondaryHex"), 0xFFB088FF),
            tertiaryHex = parseHexColor(obj.optString("tertiaryHex"), 0xFFFF9BD2),
            backgroundHex = parseHexColor(obj.optString("backgroundHex"), 0xFF0A0F1F),
            surfaceHex = parseHexColor(obj.optString("surfaceHex"), 0xFF141B30),
            isDark = obj.optBoolean("isDark", true)
        )
        val prompt = obj.optString("wallpaperPrompt", "Abstract cosmic aurora wallpaper, $userRequest, no text")

        if (!includeWallpaper) {
            return GeneratedThemeBundle(palette = palette, wallpaperPrompt = prompt)
        }

        return try {
            val bitmap = withTimeout(60_000L) {
                val response = wallpaperImageModel.generateContent(prompt)
                response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()?.image
            }
            if (bitmap != null) {
                GeneratedThemeBundle(palette, prompt, wallpaperBitmap = bitmap)
            } else {
                GeneratedThemeBundle(palette, prompt, wallpaperError = "ইমেজ মডেল কোনো ওয়ালপেপার রিটার্ন করেনি।")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Wallpaper generation failed", e)
            GeneratedThemeBundle(
                palette = palette,
                wallpaperPrompt = prompt,
                wallpaperError = e.localizedMessage ?: "ওয়ালপেপার জেনারেট করতে সমস্যা হয়েছে।"
            )
        }
    }

    suspend fun generateTriviaQuestions(topicBn: String): List<TriviaQuestion> {
        if (!aiClient.isFirebaseReady()) {
            throw IllegalStateException(FIREBASE_MISSING_GUIDE_BN)
        }
        val jsonText = aiClient.runFirebaseWithFallback(primaryTriviaModel, fallbackTriviaModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(
                "Generate 5 engaging multiple-choice trivia questions in natural Bengali about: $topicBn. Each question must have exactly 4 options."
            ).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }

        val root = JSONObject(jsonText)
        val arr = root.getJSONArray("questions")
        return (0 until arr.length()).map { idx ->
            val q = arr.getJSONObject(idx)
            val optsArr = q.getJSONArray("options")
            val opts = (0 until optsArr.length()).map { optsArr.getString(it) }
            TriviaQuestion(
                question = q.getString("question"),
                options = opts,
                correctIndex = q.optInt("correctIndex", 0).coerceIn(0, (opts.size - 1).coerceAtLeast(0)),
                explanation = q.optString("explanation", "")
            )
        }
    }

    suspend fun generateTaskPlan(taskPrompt: String): Pair<List<String>, String> {
        if (!aiClient.isFirebaseReady()) {
            throw IllegalStateException(FIREBASE_MISSING_GUIDE_BN)
        }
        val jsonText = aiClient.runFirebaseWithFallback(primaryPlanModel, fallbackPlanModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(
                "Break this task into 4 crisp sequential step titles in Bengali and choose a clean output filename: $taskPrompt"
            ).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        val root = JSONObject(jsonText)
        val arr = root.getJSONArray("steps")
        val steps = (0 until arr.length()).map { arr.getString(it) }
            .ifEmpty { listOf("রিকোয়ারমেন্ট বিশ্লেষণ", "ডিজাইন ও খসড়া তৈরি", "বিস্তারিত লেখা", "ফাইনাল রিভিউ") }
        val fileName = root.optString("fileName", "jara_output.md").replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return steps to fileName
    }

    private fun parseHexColor(hex: String?, fallback: Long): Long {
        if (hex.isNullOrBlank()) return fallback
        val clean = hex.trim().removePrefix("#")
        return try {
            when (clean.length) {
                6 -> ("FF$clean").toLong(16)
                8 -> clean.toLong(16)
                else -> fallback
            }
        } catch (_: Exception) {
            fallback
        }
    }
}
