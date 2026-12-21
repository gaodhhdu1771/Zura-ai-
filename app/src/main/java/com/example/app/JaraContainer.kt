package com.example.app

import android.content.Context
import com.example.ai.AiThemeWallpaperGenerator
import com.example.ai.MultiProviderAiClient
import com.example.core.data.local.JaraDatabase
import com.example.core.data.prefs.JaraPreferences
import com.example.core.data.repository.JaraRepository
import com.example.core.security.SecureKeyVault
import com.example.phone.DeviceActionController
import com.example.phone.InstalledAppCache
import com.example.voice.ElevenLabsClient
import com.example.voice.GeminiTtsClient
import com.example.voice.VoiceCoordinator
import com.example.voice.WakeWordMonitor

/**
 * Simple manual Constructor Injection container for clean separation of layers.
 */
class JaraContainer(context: Context) {
    private val appContext = context.applicationContext

    val vault = SecureKeyVault(appContext)
    val prefs = JaraPreferences(appContext)
    val database = JaraDatabase.getInstance(appContext)
    val repository = JaraRepository(database, vault)

    val aiClient = MultiProviderAiClient(appContext, vault)
    val themeGenerator = AiThemeWallpaperGenerator(aiClient)

    val elevenLabsClient = ElevenLabsClient(appContext, vault)
    val geminiTtsClient = GeminiTtsClient(appContext)
    val voiceCoordinator = VoiceCoordinator(appContext, vault, elevenLabsClient, geminiTtsClient)
    val wakeWordMonitor = WakeWordMonitor()

    val appCache = InstalledAppCache(appContext)
    val deviceActions = DeviceActionController(appContext, appCache)
}
