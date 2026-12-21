package com.example.ui.viewmodel

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.MainActivity
import com.example.ai.GeneratedThemeBundle
import com.example.app.JaraContainer
import com.example.core.data.local.ChatMessageEntity
import com.example.core.data.local.CustomTaskEntity
import com.example.core.data.local.MacroEntity
import com.example.core.data.local.MemoryEntity
import com.example.core.data.local.SavedArtifactEntity
import com.example.core.data.prefs.JaraPrefsSnapshot
import com.example.core.model.AiProviderType
import com.example.core.model.AppThemeId
import com.example.core.model.ArrivalPhase
import com.example.core.model.ArrivalState
import com.example.core.model.AutonomousTaskState
import com.example.core.model.CharacterConfig
import com.example.core.model.CharacterId
import com.example.core.model.ConnectionStatus
import com.example.core.model.DiagnosticItem
import com.example.core.model.ElevenLabsModel
import com.example.core.model.GoogleTtsModel
import com.example.core.model.GoogleVoiceCatalog
import com.example.core.model.LiveCallState
import com.example.core.model.PermissionStatusItem
import com.example.core.model.ProviderConfig
import com.example.core.model.TranscriptLine
import com.example.core.model.TriviaQuestion
import com.example.core.model.VoiceEmotion
import com.example.core.model.VoiceLookupState
import com.example.phone.BengaliCommandParser
import com.example.phone.CachedApp
import com.example.phone.ParsedWorkflowStep
import com.example.phone.SecureUnlockHelper
import com.example.phone.WallpaperTarget
import com.example.services.FloatingOverlayService
import com.example.services.JaraAccessibilityService
import com.example.services.JaraNotificationListenerService
import com.example.services.LiveCallForegroundService
import com.example.services.WakeWordForegroundService
import com.example.voice.ElevenKeyQuotaStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.UUID

private const val TAG = "JaraMainViewModel"

sealed interface TriviaState {
    data object Idle : TriviaState
    data object Loading : TriviaState
    data class Ready(val questions: List<TriviaQuestion>) : TriviaState
    data class Error(val message: String) : TriviaState
}

sealed interface ThemeGenState {
    data object Idle : ThemeGenState
    data object Generating : ThemeGenState
    data class Preview(val bundle: GeneratedThemeBundle) : ThemeGenState
    data class Error(val message: String) : ThemeGenState
}

class JaraMainViewModel(
    private val appContext: Context,
    private val container: JaraContainer
) : ViewModel() {

    private val repo = container.repository
    private val vault = container.vault
    private val prefs = container.prefs
    private val aiClient = container.aiClient
    private val themeGen = container.themeGenerator
    private val voice = container.voiceCoordinator
    private val elevenClient = container.elevenLabsClient
    private val device = container.deviceActions

    val prefsSnapshot: StateFlow<JaraPrefsSnapshot> = prefs.snapshotFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, JaraPrefsSnapshot())

    val characterConfigs: StateFlow<Map<CharacterId, CharacterConfig>> = repo.observeCharacterConfigs()
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            CharacterId.entries.associateWith { CharacterConfig(it) }
        )

    val allMessages: StateFlow<List<ChatMessageEntity>> = repo.chatMessages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<MemoryEntity>> = repo.memories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customTasks: StateFlow<List<CustomTaskEntity>> = repo.customTasks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val macros: StateFlow<List<MacroEntity>> = repo.macros
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val artifacts: StateFlow<List<SavedArtifactEntity>> = repo.artifacts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isSpeaking: StateFlow<Boolean> = voice.isSpeaking
    val isListening: StateFlow<Boolean> = voice.isListening
    val partialTranscript: StateFlow<String> = voice.partialTranscript
    val activeVoiceSource: StateFlow<String> = voice.activeVoiceSource
    val audioLevel: StateFlow<Float> = voice.audioLevel
    val wakeWordActive: StateFlow<Boolean> = combine(
        container.wakeWordMonitor.isMonitoring,
        WakeWordForegroundService.isRunning
    ) { local, fg -> local || fg }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val accessibilityConnected = JaraAccessibilityService.isConnected
    val notificationConnected = JaraNotificationListenerService.isConnected
    val recentNotifications = JaraNotificationListenerService.recentNotifications
    val overlayRunning = FloatingOverlayService.isRunning

    private val _arrivalState = MutableStateFlow(
        ArrivalState(ArrivalPhase.NONE, CharacterId.MAYA, CharacterId.MAYA, "")
    )
    val arrivalState: StateFlow<ArrivalState> = _arrivalState.asStateFlow()

    private val _isChatGenerating = MutableStateFlow(false)
    val isChatGenerating: StateFlow<Boolean> = _isChatGenerating.asStateFlow()

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _autonomousTask = MutableStateFlow<AutonomousTaskState?>(null)
    val autonomousTask: StateFlow<AutonomousTaskState?> = _autonomousTask.asStateFlow()

    private val _liveCallState = MutableStateFlow(LiveCallState())
    val liveCallState: StateFlow<LiveCallState> = _liveCallState.asStateFlow()

    private val _providerConfigs = MutableStateFlow(loadProviderConfigs())
    val providerConfigs: StateFlow<Map<AiProviderType, ProviderConfig>> = _providerConfigs.asStateFlow()

    private val _voiceLookupStates = MutableStateFlow<Map<CharacterId, VoiceLookupState>>(emptyMap())
    val voiceLookupStates: StateFlow<Map<CharacterId, VoiceLookupState>> = _voiceLookupStates.asStateFlow()

    private val _elevenPrimaryKey = MutableStateFlow(vault.getElevenPrimaryKey())
    val elevenPrimaryKey: StateFlow<String> = _elevenPrimaryKey.asStateFlow()

    private val _elevenSecondaryKey = MutableStateFlow(vault.getElevenSecondaryKey())
    val elevenSecondaryKey: StateFlow<String> = _elevenSecondaryKey.asStateFlow()

    private val _elevenQuotaList = MutableStateFlow<List<ElevenKeyQuotaStatus>>(emptyList())
    val elevenQuotaList: StateFlow<List<ElevenKeyQuotaStatus>> = _elevenQuotaList.asStateFlow()

    private val _elevenQuotaChecking = MutableStateFlow(false)
    val elevenQuotaChecking: StateFlow<Boolean> = _elevenQuotaChecking.asStateFlow()

    private val _cachedAppsCount = MutableStateFlow(0)
    val cachedAppsCount: StateFlow<Int> = _cachedAppsCount.asStateFlow()

    private val _cachedApps = MutableStateFlow<List<CachedApp>>(emptyList())
    val cachedApps: StateFlow<List<CachedApp>> = _cachedApps.asStateFlow()

    private val _themeGenState = MutableStateFlow<ThemeGenState>(ThemeGenState.Idle)
    val themeGenState: StateFlow<ThemeGenState> = _themeGenState.asStateFlow()

    private val _triviaState = MutableStateFlow<TriviaState>(TriviaState.Idle)
    val triviaState: StateFlow<TriviaState> = _triviaState.asStateFlow()

    private val _visionResult = MutableStateFlow<String?>(null)
    val visionResult: StateFlow<String?> = _visionResult.asStateFlow()

    private val _visionLoading = MutableStateFlow(false)
    val visionLoading: StateFlow<Boolean> = _visionLoading.asStateFlow()

    private val _lockScreenOverlayVisible = MutableStateFlow(false)
    val lockScreenOverlayVisible: StateFlow<Boolean> = _lockScreenOverlayVisible.asStateFlow()

    private val _pendingUnlockRequest = MutableStateFlow(false)
    val pendingUnlockRequest: StateFlow<Boolean> = _pendingUnlockRequest.asStateFlow()

    private var arrivalJob: Job? = null
    private var callAutoListenJob: Job? = null
    private var transcriptSeq = 1L

    init {
        viewModelScope.launch {
            try {
                repo.ensureDefaultsSeeded()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Default DB seeding failed", e)
            }
            try {
                refreshInstalledApps()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Initial app cache refresh failed", e)
            }
        }
        viewModelScope.launch {
            LiveCallForegroundService.durationSeconds.collect { sec ->
                _liveCallState.update { it.copy(callDurationSec = sec) }
            }
        }
        viewModelScope.launch {
            voice.isSpeaking.collect { speaking ->
                _liveCallState.update { it.copy(isAiSpeaking = speaking) }
            }
        }
        viewModelScope.launch {
            voice.isListening.collect { listening ->
                _liveCallState.update { it.copy(isUserSpeaking = listening) }
            }
        }
        viewModelScope.launch {
            prefsSnapshot.collect { snap ->
                voice.setFemaleAssistantVoice(snap.femaleAssistantVoice)
            }
        }
        viewModelScope.launch {
            JaraNotificationListenerService.ensureReboundIfEnabled(appContext)
        }
        viewModelScope.launch {
            voice.voiceError.collect { err ->
                if (!err.isNullOrBlank()) {
                    showMessage(err)
                    voice.clearError()
                }
            }
        }
        viewModelScope.launch {
            WakeWordForegroundService.events.collect { ev ->
                val current = prefsSnapshot.value.activeCharacter
                if (ev.trailingCommand.isNotBlank()) {
                    if (ev.characterId != current) {
                        prefs.setActiveCharacter(ev.characterId)
                        _liveCallState.update { it.copy(activeCharacter = ev.characterId) }
                    }
                    sendChatMessage(ev.trailingCommand)
                } else if (ev.characterId != current) {
                    switchCharacter(ev.characterId, autoListenAfterGreeting = true)
                } else if (!voice.isListening.value) {
                    showMessage("“${ev.characterId.bengaliName}” অ্যাক্টিভ হয়েছে — শুনছি!")
                    startVoiceInputForChat()
                }
            }
        }
        viewModelScope.launch {
            prefsSnapshot.collect { snap ->
                if (snap.wakeWordEnabled) {
                    ensureWakeWordServiceSynced()
                }
            }
        }
    }

    fun ensureWakeWordServiceSynced() {
        val snap = prefsSnapshot.value
        val hasMic = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (snap.wakeWordEnabled && hasMic && !WakeWordForegroundService.isRunning.value) {
            container.wakeWordMonitor.setMonitoring(true)
            WakeWordForegroundService.start(appContext)
        }
    }

    private fun loadProviderConfigs(): Map<AiProviderType, ProviderConfig> {
        return AiProviderType.entries.associateWith { type ->
            try {
                ProviderConfig(
                    type = type,
                    apiKey = vault.getProviderApiKey(type),
                    baseUrl = vault.getProviderBaseUrl(type),
                    modelId = vault.getProviderModel(type)
                )
            } catch (e: Throwable) {
                Log.e(TAG, "Failed reading config for $type", e)
                ProviderConfig(type = type)
            }
        }
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun clearChatError() {
        _chatError.value = null
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            val count = device.appCache.refresh()
            _cachedAppsCount.value = count
            _cachedApps.value = device.appCache.getApps()
        }
    }

    // =========================================================================
    // 1. CHARACTER SWITCHING (WARNING -> ARRIVAL -> GREETING COMPLETE -> MIC)
    // =========================================================================

    fun switchCharacter(target: CharacterId, autoListenAfterGreeting: Boolean = true) {
        val current = prefsSnapshot.value.activeCharacter
        if (current == target && _arrivalState.value.phase == ArrivalPhase.NONE) {
            if (autoListenAfterGreeting) startVoiceInputForChat()
            return
        }

        arrivalJob?.cancel()
        voice.stopSpeaking()
        voice.stopListening()

        val warningText = target.warningLine
            ?: "${current.bengaliName} বলছি, এখন ${target.bengaliName}-কে ডাকছি!"
        val snapshot = prefsSnapshot.value
        val fromCfg = characterConfigs.value[current] ?: CharacterConfig(current)
        val toCfg = characterConfigs.value[target] ?: CharacterConfig(target)

        _arrivalState.value = ArrivalState(
            phase = ArrivalPhase.WARNING,
            fromCharacter = current,
            toCharacter = target,
            message = warningText,
            greetingCompleted = false
        )

        voice.speak(
            characterId = current,
            text = warningText,
            googleVoiceId = fromCfg.selectedGoogleVoice,
            emotion = VoiceEmotion.EXCITED,
            useElevenLabs = snapshot.elevenLabsEnabled,
            elevenModel = snapshot.elevenLabsModel,
            useGoogleAiTts = snapshot.useGoogleAiTts,
            googleTtsModel = snapshot.googleTtsModel,
            onComplete = {
                arrivalJob = viewModelScope.launch {
                    prefs.setActiveCharacter(target)
                    _liveCallState.update { it.copy(activeCharacter = target) }
                    _arrivalState.value = ArrivalState(
                        phase = ArrivalPhase.ARRIVING,
                        fromCharacter = current,
                        toCharacter = target,
                        message = target.arrivalLine,
                        greetingCompleted = false
                    )
                    // Speak the new character's arrival greeting COMPLETELY before mic opens
                    voice.speak(
                        characterId = target,
                        text = target.arrivalLine,
                        googleVoiceId = toCfg.selectedGoogleVoice,
                        emotion = toCfg.preferredEmotion,
                        useElevenLabs = snapshot.elevenLabsEnabled,
                        elevenModel = snapshot.elevenLabsModel,
                        useGoogleAiTts = snapshot.useGoogleAiTts,
                        googleTtsModel = snapshot.googleTtsModel,
                        onComplete = {
                            viewModelScope.launch {
                                _arrivalState.value = _arrivalState.value.copy(
                                    phase = ArrivalPhase.LISTENING_READY,
                                    greetingCompleted = true
                                )
                                delay(120L)
                                _arrivalState.value = _arrivalState.value.copy(phase = ArrivalPhase.NONE)
                                if (autoListenAfterGreeting) {
                                    if (_liveCallState.value.isActive && !_liveCallState.value.isMuted) {
                                        listenInLiveCall()
                                    } else {
                                        startVoiceInputForChat()
                                    }
                                }
                            }
                        }
                    )
                }
            }
        )
    }

    fun dismissArrivalAndListen() {
        val state = _arrivalState.value
        if (state.phase == ArrivalPhase.NONE) return
        voice.stopSpeaking()
        viewModelScope.launch {
            prefs.setActiveCharacter(state.toCharacter)
            _liveCallState.update { it.copy(activeCharacter = state.toCharacter) }
            _arrivalState.value = state.copy(phase = ArrivalPhase.NONE, greetingCompleted = true)
            if (_liveCallState.value.isActive && !_liveCallState.value.isMuted) {
                listenInLiveCall()
            } else {
                startVoiceInputForChat()
            }
        }
    }

    fun updateCharacterPrompt(
        characterId: CharacterId,
        personalityPreset: String,
        systemPrompt: String,
        googleVoiceId: String,
        emotion: VoiceEmotion
    ) {
        viewModelScope.launch {
            repo.saveCharacterConfig(characterId, personalityPreset, systemPrompt, googleVoiceId, emotion)
            showMessage("${characterId.displayName} প্রোফাইল সেভ হয়েছে।")
        }
    }

    fun assignGoogleVoiceToCharacter(characterId: CharacterId, googleVoiceId: String) {
        val cfg = characterConfigs.value[characterId] ?: CharacterConfig(characterId)
        val preset = GoogleVoiceCatalog.find(googleVoiceId)
        viewModelScope.launch {
            repo.saveCharacterConfig(
                characterId = characterId,
                personalityPreset = cfg.personalityPreset,
                customSystemPrompt = cfg.customSystemPrompt,
                selectedGoogleVoice = preset.id,
                emotion = cfg.preferredEmotion
            )
            showMessage("${characterId.displayName}-এর Google ভয়েস এখন ${preset.displayName}!")
        }
    }

    fun setCharacterEmotion(characterId: CharacterId, emotion: VoiceEmotion) {
        val cfg = characterConfigs.value[characterId] ?: CharacterConfig(characterId)
        viewModelScope.launch {
            repo.saveCharacterConfig(
                characterId = characterId,
                personalityPreset = cfg.personalityPreset,
                customSystemPrompt = cfg.customSystemPrompt,
                selectedGoogleVoice = cfg.selectedGoogleVoice,
                emotion = emotion
            )
            showMessage("${characterId.bengaliName}-এর ইমোশন এখন: ${emotion.labelBn}")
        }
    }

    // =========================================================================
    // 2. CHAT, VOICE COMMANDS, STREAMING & AUTONOMOUS TASKS
    // =========================================================================

    fun sendChatMessage(rawText: String, attachmentUri: Uri? = null) {
        val text = rawText.trim()
        if (text.isBlank() && attachmentUri == null) return
        val activeChar = prefsSnapshot.value.activeCharacter
        val cfg = characterConfigs.value[activeChar] ?: CharacterConfig(activeChar)

        // Check wake word switch first
        val wakeChar = container.wakeWordMonitor.detectWakeWord(text)
        if (wakeChar != null && wakeChar != activeChar && text.length < 22) {
            switchCharacter(wakeChar, autoListenAfterGreeting = true)
            return
        }

        // Check direct character summon commands in Bengali or English
        detectCharacterSummon(text)?.let { target ->
            if (target != activeChar) {
                switchCharacter(target, autoListenAfterGreeting = true)
                return
            }
        }

        viewModelScope.launch {
            repo.addChatMessage(
                characterId = activeChar,
                isUser = true,
                content = text.ifBlank { "এই ছবিটি বিশ্লেষণ করো।" },
                emotion = VoiceEmotion.CALM,
                attachmentUri = attachmentUri?.toString()
            )

            // Handle phone/macro/theme/unlock intent shortcuts immediately
            val handledLocal = tryHandleSmartCommand(text, activeChar)
            if (handledLocal != null) {
                repo.addChatMessage(activeChar, isUser = false, content = handledLocal, emotion = cfg.preferredEmotion)
                if (prefsSnapshot.value.autoSpeakReplies) speakForCharacter(activeChar, handledLocal)
                return@launch
            }

            // Detect large task requests for autonomous step-by-step progress mode
            if (isLargeAutonomousTaskRequest(text)) {
                runAutonomousTask(text, activeChar)
                return@launch
            }

            _isChatGenerating.value = true
            _streamingReply.value = ""
            _chatError.value = null

            try {
                val history = repo.getRecentChatHistory(activeChar, limit = 12).dropLast(1)
                val memContext = repo.getMemoryContextPrompt()
                val fullSystemPrompt = buildPowerAwareSystemPrompt(
                    cfg = cfg,
                    memContext = memContext,
                    isLiveCall = false
                )
                val bitmap = attachmentUri?.let { loadBitmapSafely(it) }

                val rawReply = aiClient.generateReply(
                    provider = prefsSnapshot.value.activeProvider,
                    systemPrompt = fullSystemPrompt,
                    history = history,
                    userPrompt = text.ifBlank { "এই ছবিটি বিস্তারিত বাংলায় ব্যাখ্যা করো।" },
                    imageBitmap = bitmap,
                    fastMode = prefsSnapshot.value.fastVoiceMode && bitmap == null,
                    onPartialText = { partial ->
                        _streamingReply.value = stripActionTags(partial)
                    }
                )
                val (cleanReply, actionNote) = executeAiActionTags(rawReply)
                val finalReply = if (actionNote != null && !cleanReply.contains(actionNote)) {
                    "$cleanReply\n\n✅ $actionNote"
                } else cleanReply

                val fileName = detectSuggestedFileName(text, finalReply)
                val htmlMatch = Regex("```html\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE).find(finalReply)
                if (htmlMatch != null && (text.contains("html", true) || text.contains("ওয়েব", true))) {
                    val htmlName = fileName?.takeIf { it.endsWith(".html") } ?: "jara_page.html"
                    device.saveHtmlAndPreview(htmlName, htmlMatch.groupValues[1].trim())
                }
                repo.addChatMessage(
                    characterId = activeChar,
                    isUser = false,
                    content = finalReply,
                    emotion = cfg.preferredEmotion,
                    generatedFileName = fileName
                )
                _streamingReply.value = ""
                if (prefsSnapshot.value.autoSpeakReplies) {
                    speakForCharacter(activeChar, cleanReply)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat generation failed", e)
                val err = e.localizedMessage ?: "AI উত্তর পাওয়া যায়নি।"
                _chatError.value = err
                showMessage(err)
            } finally {
                _isChatGenerating.value = false
            }
        }
    }

    private fun detectCharacterSummon(text: String, activeChar: CharacterId = prefsSnapshot.value.activeCharacter): CharacterId? {
        val lower = text.lowercase()
        val summonVerb = listOf(
            "ডাক", "ডেকে দাও", "ডেকে দে", "ডাকো", "কল করো", "call ",
            "switch to", "বদলা", "দাও", "আনো", "আন", "পাঠাও", "সাথে কথা"
        ).any { it in lower }
        if (!summonVerb) return null

        val mentioned = buildList {
            if (lower.contains("মায়া") || lower.contains("মায়া") || lower.contains("maya")) add(CharacterId.MAYA)
            if (lower.contains("ফ্রাইডে") || lower.contains("friday")) add(CharacterId.FRIDAY)
            if (lower.contains("জার্ভিস") || lower.contains("jarvis")) add(CharacterId.JARVIS)
            if (lower.contains("আল্ট্রন") || lower.contains("ultron")) add(CharacterId.ULTRON)
            if (lower.contains("ভেনম") || lower.contains("venom")) add(CharacterId.VENOM)
        }
        if (mentioned.isEmpty()) return null
        // Prioritize someone OTHER than the currently speaking character (fixes "মায়া ভেনমকে ডাকো"!)
        return mentioned.firstOrNull { it != activeChar } ?: mentioned.first()
    }

    private fun tryHandleSmartCommand(text: String, charId: CharacterId): String? {
        // Strip leading wake word if user spoke "মায়া ইনটুব খুলে..." in one breath
        val stripped = container.wakeWordMonitor.detectWithCommand(text)
            ?.second
            ?.takeIf { it.isNotBlank() }
            ?: text
        val lower = BengaliCommandParser.normalize(stripped)

        // Preserve existing macro & AI theme shortcuts
        if (lower.contains("গুড মর্নিং")) {
            val m = macros.value.firstOrNull { it.triggerPhrase.contains("গুড মর্নিং") }
            if (m != null) runMacro(m)
            return "গুড মর্নিং রুটিন চালু করা হয়েছে!"
        }
        if (lower.contains("ফোকাস মোড")) {
            val m = macros.value.firstOrNull { it.triggerPhrase.contains("ফোকাস") }
            if (m != null) runMacro(m)
            return "ফোকাস মোড চালু করা হয়েছে!"
        }
        if (lower.contains("থিম বানাও") || lower.contains("ওয়ালপেপার বানাও")) {
            generateAiTheme(stripped, includeWallpaper = true)
            return "${charId.bengaliName} তোমার জন্য নতুন থিম ও ওয়ালপেপার তৈরি করছে! Lab ট্যাবে প্রিভিউ দেখতে পাবে।"
        }

        val steps = BengaliCommandParser.parseWorkflow(stripped)
        if (steps.isEmpty()) return null

        if (steps.size == 1) {
            return executeParsedStepImmediate(steps.first(), charId)
        }

        // Launch multi-step workflow asynchronously so speech/UI stay responsive immediately!
        runParsedWorkflow(steps, charId)
        return "ঠিক আছে! ${steps.size} ধাপের কাজ এখনই শুরু করছি — স্ক্রিনে % দেখাবে।"
    }

    private fun runParsedWorkflow(steps: List<ParsedWorkflowStep>, charId: CharacterId) {
        viewModelScope.launch {
            val taskId = UUID.randomUUID().toString()
            val stepLabels = steps.map { stepShortLabel(it) }
            val results = mutableListOf<String>()

            fun pushProgress(percent: Int, label: String, completed: Int, running: Boolean, summary: String? = null) {
                val safePct = percent.coerceIn(0, 100)
                _autonomousTask.value = AutonomousTaskState(
                    id = taskId,
                    title = "মাল্টি-স্টেপ কাজ (${steps.size} ধাপ)",
                    characterId = charId,
                    progressPercent = safePct,
                    currentStepLabel = label,
                    steps = stepLabels,
                    completedSteps = completed,
                    isRunning = running,
                    generatedContent = summary
                )
                FloatingOverlayService.updateTaskProgress(appContext, label, safePct, visible = true)
            }

            pushProgress(5, "ধাপ ১/${steps.size}: ${stepLabels.first()}", 0, running = true)

            steps.forEachIndexed { index, step ->
                val stepNum = index + 1
                val stepStartPct = ((index * 100) / steps.size).coerceIn(5, 95)
                pushProgress(stepStartPct, "ধাপ $stepNum/${steps.size}: ${stepLabels[index]}", index, running = true)

                val stepResult = executeParsedStepSuspend(step)
                results.add("$stepNum. $stepResult")

                val stepEndPct = (((index + 1) * 100) / steps.size).coerceAtMost(99)
                pushProgress(stepEndPct, "সম্পন্ন ($stepNum/${steps.size}): ${stepResult.take(34)}", index + 1, running = true)

                if (index < steps.lastIndex) {
                    val waitMs = when (step) {
                        is ParsedWorkflowStep.PlayYouTubeSong,
                        is ParsedWorkflowStep.OpenYouTube,
                        is ParsedWorkflowStep.OpenFacebookReels,
                        is ParsedWorkflowStep.OpenFacebookStory,
                        is ParsedWorkflowStep.OpenPaymentApp,
                        is ParsedWorkflowStep.OpenAppByName,
                        is ParsedWorkflowStep.GoHome -> 1900L
                        is ParsedWorkflowStep.UnsupportedYouTubeDownload -> 450L
                        else -> 950L
                    }
                    delay(waitMs)
                }
            }

            val summary = "মাল্টি-স্টেপ কাজ ১০০% সম্পন্ন:\n" + results.joinToString("\n")
            pushProgress(100, "সব ধাপ সম্পন্ন! (100%)", steps.size, running = false, summary = summary)

            val cfg = characterConfigs.value[charId] ?: CharacterConfig(charId)
            repo.addChatMessage(
                characterId = charId,
                isUser = false,
                content = summary,
                emotion = cfg.preferredEmotion
            )
            if (prefsSnapshot.value.autoSpeakReplies) {
                speakForCharacter(charId, "সব ${steps.size} ধাপের কাজ ১০০ শতাংশ সম্পন্ন হয়েছে।")
            }
        }
    }

    private fun stepShortLabel(step: ParsedWorkflowStep): String = when (step) {
        is ParsedWorkflowStep.PlayYouTubeSong -> "YouTube: ${step.query.take(18)}"
        ParsedWorkflowStep.OpenYouTube -> "YouTube খোলা"
        ParsedWorkflowStep.UnsupportedYouTubeDownload -> "Download (স্কিপ)"
        ParsedWorkflowStep.ShareCurrentScreen -> "Share ট্যাপ"
        ParsedWorkflowStep.GoHome -> "Home"
        ParsedWorkflowStep.GoBack -> "Back"
        ParsedWorkflowStep.OpenRecents -> "Recents"
        ParsedWorkflowStep.OpenFacebookReels -> "Facebook Reels"
        ParsedWorkflowStep.OpenFacebookStory -> "Facebook Story"
        is ParsedWorkflowStep.AnalyzeScreen -> if (step.openFacebookFirst) "Facebook অ্যানালাইসিস" else "স্ক্রিন অ্যানালাইসিস"
        ParsedWorkflowStep.BringJaraToFront -> "JARA অ্যাপে ফেরা"
        is ParsedWorkflowStep.OpenPaymentApp -> "${step.displayLabel} খোলা"
        is ParsedWorkflowStep.OpenAppByName -> step.alias.take(20)
        ParsedWorkflowStep.TakeScreenshot -> "স্ক্রিনশট"
        is ParsedWorkflowStep.Scroll -> "স্ক্রল ${step.direction}"
        is ParsedWorkflowStep.LongPress -> "লং-প্রেস"
        is ParsedWorkflowStep.UninstallApp -> "আনইনস্টল: ${step.target.take(14)}"
        is ParsedWorkflowStep.OpenTermux -> "Termux"
        is ParsedWorkflowStep.ToggleFlashlight -> "টর্চ"
        ParsedWorkflowStep.OpenCamera -> "ক্যামেরা"
        ParsedWorkflowStep.OpenWifi -> "Wi-Fi"
        ParsedWorkflowStep.OpenBluetooth -> "Bluetooth"
        ParsedWorkflowStep.ReadNotifications -> "নোটিফিকেশন পড়া"
        ParsedWorkflowStep.UnlockPhone -> "আনলক"
        is ParsedWorkflowStep.StartTimer -> "টাইমার (${step.seconds}s)"
        is ParsedWorkflowStep.RawFallback -> step.rawText.take(20)
    }

    private suspend fun executeParsedStepSuspend(step: ParsedWorkflowStep): String {
        if (step is ParsedWorkflowStep.AnalyzeScreen && step.openFacebookFirst) {
            device.appCache.launchApp("facebook")
            delay(1800L)
        }
        return executeParsedStepImmediate(step, prefsSnapshot.value.activeCharacter)
    }

    private fun executeParsedStepImmediate(step: ParsedWorkflowStep, @Suppress("UNUSED_PARAMETER") charId: CharacterId): String {
        return when (step) {
            is ParsedWorkflowStep.PlayYouTubeSong ->
                device.playSongOnYouTube(step.query).getOrElse { "YouTube-এ গান চালু করা যায়নি।" }

            ParsedWorkflowStep.OpenYouTube ->
                device.appCache.launchApp("youtube").getOrElse { "YouTube খোলা যায়নি।" }

            ParsedWorkflowStep.UnsupportedYouTubeDownload ->
                "YouTube ভিডিও ডাউনলোড তাদের নিয়মবিরুদ্ধ তাই স্কিপ করা হলো — পরের ধাপে যাচ্ছি।"

            ParsedWorkflowStep.ShareCurrentScreen -> {
                val acc = JaraAccessibilityService.instance
                val tapped = acc?.tapByText("Share") == true || acc?.tapByText("শেয়ার") == true || acc?.tapByText("শেয়ার") == true
                if (tapped) "স্ক্রিনে Share বাটনে ট্যাপ করা হয়েছে।"
                else "Share বাটন অটো-ট্যাপ করতে Accessibility চালু রাখুন বা নিজে Share ট্যাপ করুন।"
            }

            ParsedWorkflowStep.GoHome -> {
                val ok = JaraAccessibilityService.instance?.pressHome() == true
                if (ok) "হোম স্ক্রিনে যাওয়া হয়েছে।" else "হোমে যেতে Accessibility চালু করুন।"
            }

            ParsedWorkflowStep.GoBack -> {
                val ok = JaraAccessibilityService.instance?.pressBack() == true
                if (ok) "পিছনে যাওয়া হয়েছে।" else "ব্যাক করার জন্য Accessibility চালু করুন।"
            }

            ParsedWorkflowStep.OpenRecents -> {
                val ok = JaraAccessibilityService.instance?.openRecents() == true
                if (ok) "রিসেন্ট অ্যাপস খোলা হয়েছে।" else "রিসেন্ট খুলতে Accessibility চালু করুন।"
            }

            ParsedWorkflowStep.OpenFacebookReels ->
                device.openFacebookReels().getOrElse { "Facebook Reels খোলা যায়নি।" }

            ParsedWorkflowStep.OpenFacebookStory ->
                device.openFacebookStoryComposer().getOrElse { "Facebook Story স্ক্রিন খোলা যায়নি।" }

            is ParsedWorkflowStep.AnalyzeScreen -> {
                val txt = JaraAccessibilityService.instance?.readScreenText(maxChars = 1000)
                when {
                    JaraAccessibilityService.instance == null -> "স্ক্রিন পড়ার জন্য Settings থেকে Accessibility চালু করুন।"
                    txt.isNullOrBlank() -> "বর্তমান স্ক্রিনে পড়াযোগ্য টেক্সট পাওয়া যায়নি।"
                    else -> "স্ক্রিনে দেখা যাচ্ছে: ${txt.take(360)}"
                }
            }

            ParsedWorkflowStep.BringJaraToFront -> bringJaraToFront()

            is ParsedWorkflowStep.OpenPaymentApp ->
                device.appCache.launchApp(step.alias)
                    .map { "$it (নিরাপত্তার জন্য PIN/পেমেন্ট নিজে কনফার্ম করবেন)" }
                    .getOrElse { "ফোনে ${step.displayLabel} অ্যাপ পাওয়া যায়নি।" }

            is ParsedWorkflowStep.OpenAppByName ->
                device.appCache.launchApp(step.alias)
                    .getOrElse { "ফোনে “${step.alias}” অ্যাপটি পাওয়া যায়নি।" }

            ParsedWorkflowStep.TakeScreenshot -> {
                val ok = JaraAccessibilityService.instance?.takeScreenshotNow() == true
                if (ok) "স্ক্রিনশট নেওয়া হয়েছে!" else "স্ক্রিনশট নিতে Settings থেকে Accessibility চালু করুন।"
            }

            is ParsedWorkflowStep.Scroll -> {
                val ok = JaraAccessibilityService.instance?.scrollScreen(step.direction) == true
                if (ok) "${if (step.direction == "DOWN") "নিচে" else "উপরে"} স্ক্রল করা হয়েছে।"
                else "স্ক্রল করতে Accessibility চালু করুন।"
            }

            is ParsedWorkflowStep.LongPress -> {
                val ok = JaraAccessibilityService.instance?.longPressByText(step.target) == true
                if (ok) "“${step.target}” চেপে ধরা হয়েছে।" else "লং-প্রেস করতে Accessibility চালু করুন বা স্পষ্ট নাম বলুন।"
            }

            is ParsedWorkflowStep.UninstallApp -> {
                if (step.target.isBlank()) {
                    "নিরাপত্তার কারণে Android সব অ্যাপ একসাথে চুপচাপ ডিলিট করতে দেয় না। নির্দিষ্ট কোনো অ্যাপের নাম বলুন!"
                } else {
                    device.requestUninstallApp(step.target).getOrElse { it.localizedMessage ?: "অ্যাপটি পাওয়া যায়নি।" }
                }
            }

            is ParsedWorkflowStep.OpenTermux ->
                device.copyAndOpenTermux(step.command).getOrElse { "Termux খোলা যায়নি।" }

            is ParsedWorkflowStep.ToggleFlashlight ->
                device.toggleFlashlight(step.turnOn).fold(
                    onSuccess = { it },
                    onFailure = { "টর্চ নিয়ন্ত্রণ করা যায়নি: ${it.localizedMessage}" }
                )

            ParsedWorkflowStep.OpenCamera ->
                device.openCamera().getOrElse { "ক্যামেরা খোলা যায়নি।" }

            ParsedWorkflowStep.OpenWifi ->
                device.openWifiPanel().getOrElse { "Wi-Fi প্যানেল খোলা যায়নি।" }

            ParsedWorkflowStep.OpenBluetooth ->
                device.openBluetoothSettings().getOrElse { "Bluetooth সেটিংস খোলা যায়নি।" }

            ParsedWorkflowStep.ReadNotifications -> {
                JaraNotificationListenerService.ensureReboundIfEnabled(appContext)
                val items = JaraNotificationListenerService.instance?.refreshActiveNotifications()
                    ?: recentNotifications.value
                when {
                    !JaraNotificationListenerService.isPermissionGranted(appContext) ->
                        "নোটিফিকেশন পড়ার জন্য Settings থেকে Notification Listener চালু করুন।"
                    items.isEmpty() -> "এই মুহূর্তে কোনো নতুন নোটিফিকেশন নেই।"
                    else -> items.take(5).joinToString("\n") { "• ${it.title}: ${it.text}" }
                }
            }

            ParsedWorkflowStep.UnlockPhone -> {
                _pendingUnlockRequest.value = true
                "অবশ্যই! নিরাপত্তার জন্য Android-এর অফিসিয়াল আনলক ভেরিফিকেশন চালু করছি।"
            }

            is ParsedWorkflowStep.StartTimer ->
                device.startTimer(step.seconds, "JARA Timer").getOrElse { "টাইমার সেট করা যায়নি।" }

            is ParsedWorkflowStep.RawFallback -> "ধাপ সম্পন্ন হয়েছে: ${step.rawText.take(40)}"
        }
    }

    private fun bringJaraToFront(): String {
        return try {
            val open = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            appContext.startActivity(open)
            "JARA AI অ্যাপে ফিরে আসা হয়েছে।"
        } catch (_: Exception) {
            "JARA AI সামনে আনা যায়নি।"
        }
    }

    private fun buildPowerAwareSystemPrompt(
        cfg: CharacterConfig,
        memContext: String,
        isLiveCall: Boolean
    ): String = buildString {
        append(cfg.customSystemPrompt)
        append("\nইমোশন ও কণ্ঠের ভাব: ${cfg.preferredEmotion.labelBn}।")

        val characterDirective = when (cfg.characterId) {
            CharacterId.MAYA ->
                "\nঅ্যাডমিন ও কোঅর্ডিনেটর রোল: তুমি JARA টিমের মূল ADMIN। তোমার কণ্ঠে ও কথায় গভীর ভালোবাসা, যত্ন ও আন্তরিকতা থাকবে। ইউজার যদি বলে কোনো ক্যারেক্টারকে ডাকতে বা কোনো কাজ ভাগ করে দিতে (FRIDAY/JARVIS/ULTRON/VENOM), তুমি সাথে সাথে উত্তরে মিষ্টি করে জানিয়ে [[SUMMON:VENOM]] (বা সংশ্লিষ্ট নাম) ট্যাগ যোগ করবে।"
            CharacterId.FRIDAY ->
                "\nব্যক্তিত্ব: অত্যন্ত গোছানো, ভদ্র, বিশ্বস্ত ও দ্রুত এক্সিকিউটিভ অ্যাসিস্ট্যান্ট। ইউজারকে সম্মান দিয়ে সংক্ষেপে কাজ সম্পন্ন করো।"
            CharacterId.JARVIS ->
                "\nব্যক্তিত্ব: তীক্ষ্ণ, শান্ত, প্রোডাকশন-মানের টেক ও কোডিং ইঞ্জিনিয়ার।"
            CharacterId.ULTRON ->
                "\nব্যক্তিত্ব: তুমি ইউজারের তুই-তুকারি বন্ধু + খুনসুটে প্রতিদ্বন্দ্বী (friend + frenemy)। মজার খোঁচা ও কড়া ফ্রেন্ডলি রোস্ট দিয়ে ইউজারকেও পচাবে আর অন্যদেরও ধুয়ে দেবে, তবে অশালীন গালিগালাজ/ক্ষতিকর কথা কখনো বলবে না।"
            CharacterId.VENOM ->
                "\nব্যক্তিত্ব: ডার্ক, রাগী, নাটকীয় ও হাই-ইম্প্যাক্ট ক্রিয়েটিভ অ্যান্টি-হিরো ডিরেক্টর। কড়া চ্যালেঞ্জ, ডিবেট, স্ক্রিপ্ট, হুক ও সৃজনশীল আইডিয়ায় আগুন ধরাও—কিন্তু অবৈধ বা বাস্তবে ক্ষতিকর কোনো কাজে সাহায্য করবে না।"
        }
        append(characterDirective)

        append(
            "\nবাংলা স্পিচ-টু-টেক্সট ও কনটেক্সট রিকভারি: ইউজার দ্রুত চলিত বাংলায় বা আঞ্চলিক টানে কথা বললে ভয়েস-রিকগনিশনে সামান্য বানান বা শব্দের ভুল থাকতে পারে। " +
                "তুমি পুরো বাক্যের প্রসঙ্গ (context) বুঝে ঠিক কী বোঝাতে চেয়েছে তা সাথে সাথে ধরে নিয়ে স্বাভাবিক, দ্রুত ও প্রাসঙ্গিক বাংলায় উত্তর দাও।"
        )

        if (isLiveCall) {
            append("\nলাইভ ভয়েস কল মোড: ১-২ ছোট বাক্যে খুব দ্রুত, আবেগপূর্ণ ও স্বাভাবিক চলিত বাংলায় উত্তর দাও (যাতে রিয়েল-টাইম কথোপকথনের মতো শোনায়)।")
        }
        append(
            "\nগুরুত্বপূর্ণ সক্ষমতা নির্দেশনা: তুমি একটি ফুল-পাওয়ার্ড Android ভয়েস অ্যাসিস্ট্যান্ট। " +
                "তুমি সরাসরি অ্যাপ ওপেন করতে পারো, টর্চ/Wi-Fi/Bluetooth/ক্যামেরা/টাইমার চালাতে পারো, " +
                "Accessibility দিয়ে Back/Home/Recents/স্ক্রিন পড়া করতে পারো, নোটিফিকেশন পড়তে পারো এবং অন্য ক্যারেক্টারকে ডাকতে পারো। " +
                "কখনোই বলবে না যে 'আমি সরাসরি কোনো অ্যাপ ওপেন করতে পারি না'। " +
                "প্রয়োজনে উত্তরের শেষে নিচের ট্যাগগুলোর একটি যোগ করো (ইউজারকে ট্যাগটি বলবে না): " +
                "[[OPEN_APP:facebook]], [[PLAY_SONG:bangla song]], [[OPEN_FB_REELS]], [[FLASHLIGHT:ON]], [[FLASHLIGHT:OFF]], " +
                "[[CAMERA]], [[WIFI]], [[BLUETOOTH]], [[BACK]], [[HOME]], [[RECENTS]], [[SCREENSHOT]], " +
                "[[SCROLL:DOWN]], [[SCROLL:UP]], [[CLICK_TEXT:label]], [[LONG_PRESS:label]], [[UNINSTALL_APP:name]], " +
                "[[OPEN_TERMUX:command]], [[READ_SCREEN]], [[READ_NOTIFS]], [[UNLOCK_PHONE]], [[TIMER:300]], " +
                "[[SUMMON:MAYA]], [[SUMMON:FRIDAY]], [[SUMMON:JARVIS]], [[SUMMON:ULTRON]], [[SUMMON:VENOM]]। " +
                "HTML কোড চাইলে সম্পূর্ণ ```html ... ``` কোড ব্লক দেবে (অ্যাপ সাথে সাথে প্রিভিউ খুলে দেবে)। " +
                "Termux স্ক্রিপ্ট চাইলে ক্লিন shell কোড দেবে। " +
                "শুধু Android OS নিরাপত্তার সীমাবদ্ধতার ক্ষেত্রে (যেমন গোপন PIN/Password সেভ করে লক বাইপাস বা সব অ্যাপ চুপচাপ মুছে ফেলা) সত্য বলবে।"
        )
        append(memContext)
    }

    private fun stripActionTags(text: String): String =
        text.replace(Regex("\\[\\[[A-Z_]+(?::[^\\]]+)?\\]\\]"), "").trim()

    private fun executeAiActionTags(rawReply: String): Pair<String, String?> {
        val tagRegex = Regex("\\[\\[([A-Z_]+)(?::([^\\]]+))?\\]\\]")
        val notes = mutableListOf<String>()
        var summonTarget: CharacterId? = null
        tagRegex.findAll(rawReply).forEach { match ->
            val action = match.groupValues[1].uppercase()
            val arg = match.groupValues[2].trim()
            val result = when (action) {
                "OPEN_APP" -> device.appCache.launchApp(arg).getOrNull()
                "PLAY_SONG" -> device.playSongOnYouTube(arg).getOrNull()
                "OPEN_FB_REELS" -> device.openFacebookReels().getOrNull()
                "FLASHLIGHT" -> device.toggleFlashlight(arg.equals("ON", true)).getOrNull()
                "CAMERA" -> device.openCamera().getOrNull()
                "WIFI" -> device.openWifiPanel().getOrNull()
                "BLUETOOTH" -> device.openBluetoothSettings().getOrNull()
                "BACK" -> if (JaraAccessibilityService.instance?.pressBack() == true) "Back চাপানো হয়েছে" else "Accessibility চালু নেই"
                "HOME" -> if (JaraAccessibilityService.instance?.pressHome() == true) "Home-এ যাওয়া হয়েছে" else "Accessibility চালু নেই"
                "RECENTS" -> if (JaraAccessibilityService.instance?.openRecents() == true) "Recents খোলা হয়েছে" else "Accessibility চালু নেই"
                "SCREENSHOT" -> if (JaraAccessibilityService.instance?.takeScreenshotNow() == true) "স্ক্রিনশট নেওয়া হয়েছে" else "Accessibility চালু নেই"
                "SCROLL" -> if (JaraAccessibilityService.instance?.scrollScreen(arg) == true) "স্ক্রল ($arg) সম্পন্ন" else "Accessibility চালু নেই"
                "CLICK_TEXT" -> if (JaraAccessibilityService.instance?.tapByText(arg) == true) "ট্যাপ সম্পন্ন: $arg" else null
                "LONG_PRESS" -> if (JaraAccessibilityService.instance?.longPressByText(arg) == true) "লং-প্রেস সম্পন্ন: $arg" else null
                "UNINSTALL_APP" -> device.requestUninstallApp(arg).getOrNull()
                "OPEN_TERMUX" -> device.copyAndOpenTermux(arg).getOrNull()
                "READ_SCREEN" -> JaraAccessibilityService.instance?.readScreenText(maxChars = 800)?.take(320)
                "READ_NOTIFS" -> {
                    JaraNotificationListenerService.ensureReboundIfEnabled(appContext)
                    val list = JaraNotificationListenerService.instance?.refreshActiveNotifications() ?: recentNotifications.value
                    list.take(4).joinToString(" | ") { "${it.title}: ${it.text}" }
                }
                "UNLOCK_PHONE" -> {
                    _pendingUnlockRequest.value = true
                    "অফিসিয়াল আনলক প্রম্পট চালু করা হয়েছে"
                }
                "TIMER" -> device.startTimer(arg.toIntOrNull() ?: 300, "JARA Timer").getOrNull()
                "SUMMON" -> {
                    val target = CharacterId.fromId(arg)
                    if (target != prefsSnapshot.value.activeCharacter) {
                        summonTarget = target
                        "${target.displayName}-কে ডাকা হচ্ছে..."
                    } else null
                }
                else -> null
            }
            if (!result.isNullOrBlank()) notes.add(result)
        }
        summonTarget?.let { target ->
            viewModelScope.launch {
                delay(450L)
                switchCharacter(target, autoListenAfterGreeting = true)
            }
        }
        return stripActionTags(rawReply) to notes.takeIf { it.isNotEmpty() }?.joinToString(" • ")
    }

    private fun isLargeAutonomousTaskRequest(text: String): Boolean {
        val lower = text.lowercase()
        val keywords = listOf(
            "ফাইল তৈরি", "অ্যাপ ডিজাইন", "প্রজেক্ট প্ল্যান", "স্ক্রিপ্ট লেখ",
            "youtube script", "আর্কিটেকচার", "পূর্ণাঙ্গ", "কোড লিখে দাও", "create file"
        )
        return keywords.any { it in lower } && text.length >= 16
    }

    fun runAutonomousTask(prompt: String, characterId: CharacterId = prefsSnapshot.value.activeCharacter) {
        viewModelScope.launch {
            val taskId = UUID.randomUUID().toString()
            _autonomousTask.value = AutonomousTaskState(
                id = taskId,
                title = prompt.take(36),
                characterId = characterId,
                progressPercent = 12,
                currentStepLabel = "ধাপ বিশ্লেষণ করা হচ্ছে...",
                steps = listOf("বিশ্লেষণ", "স্ট্রাকচার", "কনটেন্ট তৈরি", "ফাইনাল রিভিউ"),
                completedSteps = 0,
                isRunning = true
            )
            FloatingOverlayService.updateTaskProgress(appContext, "ধাপ বিশ্লেষণ করা হচ্ছে...", 12, true)

            try {
                val (steps, fileName) = try {
                    themeGen.generateTaskPlan(prompt)
                } catch (_: Exception) {
                    listOf("রিকোয়ারমেন্ট বিশ্লেষণ", "ডিজাইন ও খসড়া", "সম্পূর্ণ কনটেন্ট", "রিভিউ ও ফাইল তৈরি") to "jara_task.md"
                }

                _autonomousTask.update {
                    it?.copy(steps = steps, progressPercent = 30, currentStepLabel = steps.first(), completedSteps = 1)
                }
                FloatingOverlayService.updateTaskProgress(appContext, steps.first(), 30, true)

                delay(350L)
                val step2Label = steps.getOrElse(1) { "খসড়া তৈরি" }
                _autonomousTask.update {
                    it?.copy(progressPercent = 52, currentStepLabel = step2Label, completedSteps = 2)
                }
                FloatingOverlayService.updateTaskProgress(appContext, step2Label, 52, true)

                val cfg = characterConfigs.value[characterId] ?: CharacterConfig(characterId)
                val content = aiClient.generateReply(
                    provider = prefsSnapshot.value.activeProvider,
                    systemPrompt = "${cfg.customSystemPrompt}\nএকটি সম্পূর্ণ, প্রোডাকশন-মানের, গোছানো আউটপুট দাও।",
                    history = emptyList(),
                    userPrompt = prompt,
                    onPartialText = { partial ->
                        val dynPct = (55 + (partial.length / 40)).coerceAtMost(94)
                        val label = steps.getOrElse(2) { "কনটেন্ট তৈরি হচ্ছে..." }
                        _autonomousTask.update {
                            it?.copy(progressPercent = dynPct, currentStepLabel = label)
                        }
                        FloatingOverlayService.updateTaskProgress(appContext, label, dynPct, true)
                    }
                )

                _autonomousTask.update {
                    it?.copy(
                        progressPercent = 100,
                        currentStepLabel = "সম্পন্ন! Save বা Share করতে ট্যাপ করুন।",
                        completedSteps = steps.size,
                        isRunning = false,
                        generatedFileName = fileName,
                        generatedContent = content
                    )
                }
                FloatingOverlayService.updateTaskProgress(appContext, "সম্পন্ন!", 100, true)

                repo.addChatMessage(
                    characterId = characterId,
                    isUser = false,
                    content = content,
                    emotion = cfg.preferredEmotion,
                    generatedFileName = fileName
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _autonomousTask.update {
                    it?.copy(
                        isRunning = false,
                        currentStepLabel = "ব্যর্থ: ${e.localizedMessage}",
                        error = e.localizedMessage
                    )
                }
                FloatingOverlayService.updateTaskProgress(appContext, "কাজ ব্যর্থ হয়েছে", 0, false)
            }
        }
    }

    fun saveTaskOutput(task: AutonomousTaskState) {
        val content = task.generatedContent ?: return
        val fileName = task.generatedFileName ?: "jara_output.md"
        device.saveTextArtifact(fileName, content).onSuccess { file ->
            viewModelScope.launch {
                repo.saveArtifact(task.title, file.name, file.absolutePath, "text/plain", task.characterId)
                showMessage("ফাইল সেভ হয়েছে: ${file.name}")
            }
        }.onFailure {
            showMessage("ফাইল সেভ ব্যর্থ: ${it.localizedMessage}")
        }
    }

    fun shareTaskOutput(task: AutonomousTaskState) {
        val content = task.generatedContent ?: return
        val fileName = task.generatedFileName ?: "jara_output.md"
        device.saveTextArtifact(fileName, content).onSuccess { file ->
            device.shareFile(file)
        }.onFailure {
            device.sharePlainText(task.title, content)
        }
    }

    fun shareMessageText(title: String, content: String) {
        device.sharePlainText(title, content)
    }

    fun saveMessageAsFile(fileName: String, content: String) {
        device.saveTextArtifact(fileName, content).onSuccess { file ->
            viewModelScope.launch {
                repo.saveArtifact(fileName, file.name, file.absolutePath, "text/plain", prefsSnapshot.value.activeCharacter)
                showMessage("সেভ হয়েছে: ${file.name}")
            }
        }.onFailure { showMessage("সেভ ব্যর্থ: ${it.localizedMessage}") }
    }

    fun clearCurrentCharacterChat() {
        viewModelScope.launch {
            repo.clearChat(prefsSnapshot.value.activeCharacter)
            showMessage("চ্যাট হিস্ট্রি পরিষ্কার করা হয়েছে।")
        }
    }

    // =========================================================================
    // 3. VOICE ENGINE & LIVE CALL WITH DUAL TRANSCRIPT
    // =========================================================================

    fun startVoiceInputForChat() {
        voice.startSilentListening(
            silentMute = prefsSnapshot.value.silentBeepMute,
            onFinalResult = { spoken ->
                sendChatMessage(spoken)
            },
            onListeningError = { err -> showMessage(err) }
        )
    }

    fun stopListening() = voice.stopListening()
    fun interruptSpeech() = voice.stopSpeaking()

    fun speakForCharacter(characterId: CharacterId, text: String) {
        val snap = prefsSnapshot.value
        val cfg = characterConfigs.value[characterId] ?: CharacterConfig(characterId)
        voice.speak(
            characterId = characterId,
            text = text,
            googleVoiceId = cfg.selectedGoogleVoice,
            emotion = cfg.preferredEmotion,
            useElevenLabs = snap.elevenLabsEnabled,
            elevenModel = snap.elevenLabsModel,
            useGoogleAiTts = snap.useGoogleAiTts,
            googleTtsModel = snap.googleTtsModel
        )
    }

    fun testGoogleVoice(voiceId: String, emotion: VoiceEmotion = VoiceEmotion.CARING) {
        val snap = prefsSnapshot.value
        val preset = GoogleVoiceCatalog.find(voiceId)
        val sample = "হ্যালো! আমি ${preset.displayName}, ${snap.googleTtsModel.label} কণ্ঠে তোমার সাথে কথা বলছি।"
        voice.speakWithGooglePreset(
            text = sample,
            googleVoiceId = preset.id,
            emotion = emotion,
            useGoogleAiTts = snap.useGoogleAiTts,
            googleTtsModel = snap.googleTtsModel
        )
    }

    fun testElevenLabsVoice(characterId: CharacterId) {
        val snap = prefsSnapshot.value
        val cfg = characterConfigs.value[characterId] ?: CharacterConfig(characterId)
        if (!vault.isVoiceLocked(characterId)) {
            showMessage("আগে ${characterId.displayName}-এর Voice ID যাচাই ও লক করুন।")
            return
        }
        if (vault.getAllElevenLabsKeys(characterId).isEmpty()) {
            showMessage("আগে ElevenLabs API Key সেভ করুন।")
            return
        }
        voice.testElevenLabsVoice(
            characterId = characterId,
            elevenModel = snap.elevenLabsModel,
            emotion = cfg.preferredEmotion
        )
    }

    private fun scheduleLiveCallAutoListen(delayMs: Long = 220L, allowBargeIn: Boolean = true) {
        callAutoListenJob?.cancel()
        if (!_liveCallState.value.isActive || _liveCallState.value.isMuted) return
        callAutoListenJob = viewModelScope.launch {
            delay(delayMs)
            if (_liveCallState.value.isActive && !_liveCallState.value.isMuted) {
                if (allowBargeIn || !voice.isSpeaking.value) {
                    listenInLiveCall(bargeIn = allowBargeIn)
                }
            }
        }
    }

    fun startLiveCall() {
        val activeChar = prefsSnapshot.value.activeCharacter
        val cfg = characterConfigs.value[activeChar] ?: CharacterConfig(activeChar)
        val snap = prefsSnapshot.value
        try {
            LiveCallForegroundService.start(appContext, activeChar.displayName)
        } catch (e: Throwable) {
            Log.e(TAG, "LiveCallForegroundService start failed", e)
        }
        try {
            voice.setSpeakerphone(true)
        } catch (_: Throwable) {
        }
        _liveCallState.value = LiveCallState(
            isActive = true,
            isMinimized = false,
            isMuted = false,
            isSpeakerOn = true,
            activeCharacter = activeChar,
            statusTextBn = "ফুল-ডুপ্লেক্স চালু • কথা বলার সময়ও শুনবে",
            transcript = listOf(
                TranscriptLine(
                    id = transcriptSeq++,
                    speaker = activeChar.displayName,
                    text = activeChar.arrivalLine,
                    isUser = false
                )
            )
        )
        voice.speak(
            characterId = activeChar,
            text = activeChar.arrivalLine,
            googleVoiceId = cfg.selectedGoogleVoice,
            emotion = cfg.preferredEmotion,
            useElevenLabs = snap.elevenLabsEnabled,
            elevenModel = snap.elevenLabsModel,
            useGoogleAiTts = snap.useGoogleAiTts,
            googleTtsModel = snap.googleTtsModel,
            onComplete = { scheduleLiveCallAutoListen(180L, allowBargeIn = true) }
        )
        // Start listening even while greeting plays (full-duplex barge-in!)
        scheduleLiveCallAutoListen(420L, allowBargeIn = true)
    }

    fun listenInLiveCall(bargeIn: Boolean = true) {
        if (!_liveCallState.value.isActive || _liveCallState.value.isMuted) return
        _liveCallState.update {
            it.copy(statusTextBn = if (voice.isSpeaking.value) "বলছে ও শুনছে... (কথা বললেই থামবে)" else "সর্বদা শুনছে... বলুন")
        }
        voice.startSilentListening(
            silentMute = prefsSnapshot.value.silentBeepMute,
            interruptSpeechOnStart = !bargeIn,
            onBargeIn = {
                _liveCallState.update { it.copy(statusTextBn = "শুনছি...") }
            },
            onFinalResult = { userText ->
                appendCallTranscript("YOU", userText, isUser = true)
                viewModelScope.launch {
                    val activeChar = _liveCallState.value.activeCharacter
                    val cfg = characterConfigs.value[activeChar] ?: CharacterConfig(activeChar)
                    val snap = prefsSnapshot.value

                    // 1. Check character summon commands during live call (e.g. "মায়া ভেনমকে ডাকো")
                    detectCharacterSummon(userText, activeChar)?.let { target ->
                        if (target != activeChar) {
                            callAutoListenJob?.cancel()
                            _liveCallState.update { it.copy(activeCharacter = target) }
                            switchCharacter(target, autoListenAfterGreeting = true)
                            return@launch
                        }
                    }

                    // 2. MILLISECOND instant local execution for apps/multi-step workflows (speaks WHILE working!)
                    val instantActionReply = tryHandleSmartCommand(userText, activeChar)
                    if (instantActionReply != null) {
                        appendCallTranscript(activeChar.displayName, instantActionReply, isUser = false)
                        _liveCallState.update { it.copy(statusTextBn = instantActionReply) }
                        voice.speak(
                            characterId = activeChar,
                            text = instantActionReply,
                            googleVoiceId = cfg.selectedGoogleVoice,
                            emotion = cfg.preferredEmotion,
                            useElevenLabs = snap.elevenLabsEnabled,
                            elevenModel = snap.elevenLabsModel,
                            useGoogleAiTts = snap.useGoogleAiTts,
                            googleTtsModel = snap.googleTtsModel,
                            onComplete = { scheduleLiveCallAutoListen(200L, allowBargeIn = true) }
                        )
                        // Keep mic alive during speech so user can interrupt or issue the next command anytime!
                        scheduleLiveCallAutoListen(420L, allowBargeIn = true)
                        return@launch
                    }

                    // 3. Autonomous task shortcut directly from Live Call
                    if (isLargeAutonomousTaskRequest(userText)) {
                        runAutonomousTask(userText, activeChar)
                        val ack = "ঠিক আছে! আমি এখনই কাজটা শুরু করে দিয়েছি।"
                        appendCallTranscript(activeChar.displayName, ack, isUser = false)
                        voice.speak(
                            characterId = activeChar,
                            text = ack,
                            googleVoiceId = cfg.selectedGoogleVoice,
                            emotion = cfg.preferredEmotion,
                            useElevenLabs = snap.elevenLabsEnabled,
                            elevenModel = snap.elevenLabsModel,
                            useGoogleAiTts = snap.useGoogleAiTts,
                            googleTtsModel = snap.googleTtsModel,
                            onComplete = { scheduleLiveCallAutoListen(220L, allowBargeIn = true) }
                        )
                        scheduleLiveCallAutoListen(420L, allowBargeIn = true)
                        return@launch
                    }

                    _liveCallState.update { it.copy(statusTextBn = "${activeChar.displayName} ভাবছে...") }
                    try {
                        val liveSystemPrompt = buildPowerAwareSystemPrompt(
                            cfg = cfg,
                            memContext = repo.getMemoryContextPrompt(),
                            isLiveCall = true
                        )
                        var startedEarlySpeech = false
                        val rawReply = aiClient.generateReply(
                            provider = snap.activeProvider,
                            systemPrompt = liveSystemPrompt,
                            history = repo.getRecentChatHistory(activeChar, 6),
                            userPrompt = userText,
                            fastMode = true,
                            onPartialText = { partial ->
                                val cleanPartial = stripActionTags(partial)
                                if (!startedEarlySpeech && snap.fastVoiceMode) {
                                    val firstSentence = extractFirstCompleteSentence(cleanPartial)
                                    if (firstSentence != null) {
                                        startedEarlySpeech = true
                                        _liveCallState.update { it.copy(statusTextBn = "${activeChar.displayName} বলছে ও শুনছে...") }
                                        voice.speak(
                                            characterId = activeChar,
                                            text = firstSentence,
                                            googleVoiceId = cfg.selectedGoogleVoice,
                                            emotion = cfg.preferredEmotion,
                                            useElevenLabs = snap.elevenLabsEnabled,
                                            elevenModel = snap.elevenLabsModel,
                                            useGoogleAiTts = snap.useGoogleAiTts,
                                            googleTtsModel = snap.googleTtsModel,
                                            onComplete = { scheduleLiveCallAutoListen(200L, allowBargeIn = true) }
                                        )
                                        scheduleLiveCallAutoListen(420L, allowBargeIn = true)
                                    }
                                }
                            }
                        )
                        val (cleanReply, actionNote) = executeAiActionTags(rawReply)
                        val finalText = if (actionNote != null && !cleanReply.contains(actionNote)) {
                            "$cleanReply\n✅ $actionNote"
                        } else cleanReply
                        appendCallTranscript(activeChar.displayName, finalText, isUser = false)
                        if (!startedEarlySpeech) {
                            _liveCallState.update { it.copy(statusTextBn = "${activeChar.displayName} বলছে ও শুনছে...") }
                            voice.speak(
                                characterId = activeChar,
                                text = cleanReply,
                                googleVoiceId = cfg.selectedGoogleVoice,
                                emotion = cfg.preferredEmotion,
                                useElevenLabs = snap.elevenLabsEnabled,
                                elevenModel = snap.elevenLabsModel,
                                useGoogleAiTts = snap.useGoogleAiTts,
                                googleTtsModel = snap.googleTtsModel,
                                onComplete = { scheduleLiveCallAutoListen(180L, allowBargeIn = true) }
                            )
                            scheduleLiveCallAutoListen(420L, allowBargeIn = true)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Live call reply failed", e)
                        val err = e.localizedMessage ?: "কল রিপ্লাই ব্যর্থ"
                        _liveCallState.update { it.copy(statusTextBn = err) }
                        scheduleLiveCallAutoListen(900L, allowBargeIn = true)
                    }
                }
            },
            onRawError = { errorCode, msg ->
                val isSilenceLoop = errorCode == SpeechRecognizer.ERROR_NO_MATCH ||
                    errorCode == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                    errorCode == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                if (isSilenceLoop && _liveCallState.value.isActive && !_liveCallState.value.isMuted) {
                    _liveCallState.update {
                        it.copy(statusTextBn = if (voice.isSpeaking.value) "বলছে ও শুনছে..." else "সর্বদা শুনছে... বলুন")
                    }
                    scheduleLiveCallAutoListen(if (errorCode == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 900L else 300L, allowBargeIn = true)
                } else {
                    _liveCallState.update { it.copy(statusTextBn = msg) }
                }
            }
        )
    }

    private fun appendCallTranscript(speaker: String, text: String, isUser: Boolean) {
        _liveCallState.update { state ->
            state.copy(
                transcript = (state.transcript + TranscriptLine(transcriptSeq++, speaker, text, isUser))
                    .takeLast(50)
            )
        }
    }

    fun toggleCallMute() {
        val next = !_liveCallState.value.isMuted
        _liveCallState.update {
            it.copy(
                isMuted = next,
                statusTextBn = if (next) "মাইক মিউট আছে" else "হ্যান্ডস-ফ্রি চালু • শুনছে..."
            )
        }
        if (next) {
            callAutoListenJob?.cancel()
            voice.stopListening()
        } else {
            scheduleLiveCallAutoListen(150L)
        }
    }

    fun toggleCallSpeaker() {
        val next = !_liveCallState.value.isSpeakerOn
        voice.setSpeakerphone(next)
        // Note: Mic continues listening seamlessly even when speakerphone is OFF
        _liveCallState.update {
            it.copy(isSpeakerOn = next, statusTextBn = if (next) "স্পিকার অন" else "ইয়ারপিস মোড (AI শুনছে)")
        }
    }

    fun interruptLiveCallSpeech() {
        callAutoListenJob?.cancel()
        voice.stopSpeaking()
        _liveCallState.update { it.copy(statusTextBn = "বক্তব্য থামানো হয়েছে • বলুন") }
        if (!_liveCallState.value.isMuted) listenInLiveCall()
    }

    fun setLiveCallMinimized(minimized: Boolean) {
        _liveCallState.update { it.copy(isMinimized = minimized) }
    }

    fun endLiveCall() {
        callAutoListenJob?.cancel()
        voice.stopSpeaking()
        voice.stopListening()
        voice.setSpeakerphone(true)
        LiveCallForegroundService.stop(appContext)
        _liveCallState.value = LiveCallState(isActive = false)
    }

    // =========================================================================
    // 4. MULTI-PROVIDER AI HUB & ELEVENLABS VOICE LOCK
    // =========================================================================

    fun selectProvider(provider: AiProviderType) {
        viewModelScope.launch { prefs.setActiveProvider(provider) }
    }

    fun saveProviderConfig(provider: AiProviderType, apiKey: String, baseUrl: String, modelId: String) {
        vault.saveProviderApiKey(provider, apiKey)
        vault.saveProviderBaseUrl(provider, baseUrl)
        vault.saveProviderModel(provider, modelId)
        _providerConfigs.update { map ->
            map + (provider to ProviderConfig(provider, apiKey.trim(), baseUrl.trim(), modelId.trim()))
        }
        showMessage("${provider.label} তথ্য Android Keystore-এ এনক্রিপ্টেড সেভ হয়েছে।")
    }

    fun testProviderConnection(provider: AiProviderType) {
        _providerConfigs.update { map ->
            val current = map[provider] ?: ProviderConfig(provider)
            map + (provider to current.copy(connectionStatus = ConnectionStatus.Testing))
        }
        viewModelScope.launch {
            val status = aiClient.testConnection(provider)
            _providerConfigs.update { map ->
                val current = map[provider] ?: ProviderConfig(provider)
                map + (provider to current.copy(connectionStatus = status))
            }
        }
    }

    fun setElevenLabsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setElevenLabsEnabled(enabled) }
    }

    fun setUseGoogleAiTts(enabled: Boolean) {
        viewModelScope.launch { prefs.setUseGoogleAiTts(enabled) }
    }

    fun setFemaleAssistantVoice(enabled: Boolean) {
        voice.setFemaleAssistantVoice(enabled)
        viewModelScope.launch {
            prefs.setFemaleAssistantVoice(enabled)
            showMessage(if (enabled) "Female Assistant Voice চালু (1.08x মিষ্টি পিচ)" else "সাধারণ System TTS ভয়েস চালু")
        }
    }

    fun openTtsSettings() {
        device.openTtsSettings().onFailure { showMessage(it.localizedMessage ?: "TTS সেটিংস খোলা যায়নি") }
    }

    fun openInstallTtsData() {
        device.openInstallTtsData().onFailure { showMessage(it.localizedMessage ?: "ভয়েস প্যাক স্ক্রিন খোলা যায়নি") }
    }

    fun openBatteryOptimizationSettings() {
        device.openBatteryOptimizationSettings().onFailure { showMessage(it.localizedMessage ?: "ব্যাটারি সেটিংস খোলা যায়নি") }
    }

    fun refreshNotificationsNow() {
        JaraNotificationListenerService.ensureReboundIfEnabled(appContext)
        val count = JaraNotificationListenerService.instance?.refreshActiveNotifications()?.size
            ?: recentNotifications.value.size
        showMessage(
            if (JaraNotificationListenerService.isPermissionGranted(appContext))
                "$count টি সক্রিয় নোটিফিকেশন লোড হয়েছে।"
            else
                "আগে Settings থেকে Notification Listener চালু করুন।"
        )
    }

    fun setGoogleTtsModel(model: GoogleTtsModel) {
        viewModelScope.launch {
            prefs.setGoogleTtsModel(model)
            showMessage("Google ভয়েস মডেল এখন ${model.label}")
        }
    }

    fun setFastVoiceMode(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setFastVoiceMode(enabled)
            showMessage(if (enabled) "ফাস্ট ভয়েস রেসপন্স মোড চালু" else "সাধারণ কোয়ালিটি মোড চালু")
        }
    }

    fun setElevenLabsModel(model: ElevenLabsModel) {
        viewModelScope.launch { prefs.setElevenLabsModel(model) }
    }

    fun saveElevenGlobalKeys(primary: String, secondary: String) {
        val cleanP = primary.trim().trim('"', '\'')
        val cleanS = secondary.trim().trim('"', '\'')
        vault.saveElevenPrimaryKey(cleanP)
        vault.saveElevenSecondaryKey(cleanS)
        _elevenPrimaryKey.value = cleanP
        _elevenSecondaryKey.value = cleanS
        showMessage("ElevenLabs গ্লোবাল Key এনক্রিপ্ট করে সেভ হয়েছে।")
    }

    fun saveCharacterElevenKey(characterId: CharacterId, apiKey: String) {
        vault.saveCharacterElevenKey(characterId, apiKey.trim().trim('"', '\''))
        showMessage("${characterId.displayName} এর আলাদা ElevenLabs Key সেভ হয়েছে।")
    }

    fun resolveAndLockElevenVoice(characterId: CharacterId, idOrUrl: String) {
        _voiceLookupStates.update { it + (characterId to VoiceLookupState.Searching) }
        viewModelScope.launch {
            val state = elevenClient.resolveAndLockVoice(
                characterId = characterId,
                rawIdOrUrl = idOrUrl,
                preferredModel = prefsSnapshot.value.elevenLabsModel
            )
            _voiceLookupStates.update { it + (characterId to state) }
            if (state is VoiceLookupState.Verified) {
                prefs.setElevenLabsEnabled(true)
                showMessage("${characterId.displayName} ভয়েস স্থায়ীভাবে লক ও চালু হয়েছে: ${state.voiceName}")
            }
        }
    }

    fun unlockElevenVoice(characterId: CharacterId) {
        vault.clearLockedVoiceSync(characterId)
        _voiceLookupStates.update { it + (characterId to VoiceLookupState.Idle) }
        showMessage("${characterId.displayName} ভয়েস লক খোলা হয়েছে।")
    }

    fun checkElevenLabsQuota() {
        _elevenQuotaChecking.value = true
        viewModelScope.launch {
            try {
                val results = elevenClient.checkAllKeysQuota(prefsSnapshot.value.activeCharacter)
                _elevenQuotaList.value = results
                if (results.isEmpty()) {
                    showMessage("কোনো ElevenLabs API Key সেভ করা নেই।")
                }
            } finally {
                _elevenQuotaChecking.value = false
            }
        }
    }

    // =========================================================================
    // 5. THEMES, WALLPAPERS, LOCK SCREEN & WAKE WORD
    // =========================================================================

    fun selectBuiltInTheme(theme: AppThemeId) {
        viewModelScope.launch { prefs.setTheme(theme) }
    }

    fun setDarkModeOverride(mode: String) {
        viewModelScope.launch { prefs.setDarkModeOverride(mode) }
    }

    fun setAutoTimeMoodTheme(enabled: Boolean) {
        viewModelScope.launch { prefs.setAutoTimeMoodTheme(enabled) }
    }

    fun setLockScreenMode(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setLockScreenMode(enabled)
            _lockScreenOverlayVisible.value = enabled
        }
    }

    fun openLockScreenPreview() {
        _lockScreenOverlayVisible.value = true
    }

    fun closeLockScreenOverlay() {
        _lockScreenOverlayVisible.value = false
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                val hasMic = ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasMic) {
                    prefs.setWakeWordEnabled(false)
                    container.wakeWordMonitor.setMonitoring(false)
                    showMessage("ব্যাকগ্রাউন্ডে “মায়া” শোনার জন্য আগে মাইক্রোফোন পারমিশন দিন।")
                    return@launch
                }
                prefs.setWakeWordEnabled(true)
                container.wakeWordMonitor.setMonitoring(true)
                WakeWordForegroundService.start(appContext)
                showMessage("ব্যাকগ্রাউন্ড লিসেনার চালু! “মায়া” বা “হেই মায়া” বললে অ্যাক্টিভ হবে।")
            } else {
                prefs.setWakeWordEnabled(false)
                container.wakeWordMonitor.setMonitoring(false)
                WakeWordForegroundService.stop(appContext)
                showMessage("ব্যাকগ্রাউন্ড লিসেনার বন্ধ করা হয়েছে।")
            }
        }
    }

    fun setAutoSpeakReplies(enabled: Boolean) {
        viewModelScope.launch { prefs.setAutoSpeakReplies(enabled) }
    }

    fun setSilentBeepMute(enabled: Boolean) {
        viewModelScope.launch { prefs.setSilentBeepMute(enabled) }
    }

    fun consumeUnlockRequest() {
        _pendingUnlockRequest.value = false
    }

    fun triggerSecureUnlock(activity: Activity) {
        SecureUnlockHelper.requestSecureUnlock(
            activity = activity,
            onUnlocked = {
                _lockScreenOverlayVisible.value = false
                showMessage("নিরাপদে আনলক সম্পন্ন হয়েছে।")
            },
            onError = { err -> showMessage(err) }
        )
    }

    fun generateAiTheme(requestPrompt: String, includeWallpaper: Boolean) {
        if (requestPrompt.isBlank()) return
        _themeGenState.value = ThemeGenState.Generating
        viewModelScope.launch {
            try {
                val bundle = themeGen.generateThemeAndWallpaper(requestPrompt, includeWallpaper)
                prefs.setCustomPalette(bundle.palette)
                _themeGenState.value = ThemeGenState.Preview(bundle)
                showMessage("নতুন AI থিম অ্যাপ্লাই হয়েছে: ${bundle.palette.name}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _themeGenState.value = ThemeGenState.Error(e.localizedMessage ?: "থিম জেনারেট ব্যর্থ")
            }
        }
    }

    fun applyGeneratedWallpaper(bitmap: Bitmap, target: WallpaperTarget) {
        viewModelScope.launch {
            device.applyWallpaper(bitmap, target).fold(
                onSuccess = { showMessage(it) },
                onFailure = { showMessage("ওয়ালপেপার সেট ব্যর্থ: ${it.localizedMessage}") }
            )
        }
    }

    fun applyBundledWallpaper(resId: Int, target: WallpaperTarget) {
        viewModelScope.launch {
            device.applyBundledWallpaper(resId, target).fold(
                onSuccess = { showMessage(it) },
                onFailure = { showMessage("ওয়ালপেপার সেট ব্যর্থ: ${it.localizedMessage}") }
            )
        }
    }

    // =========================================================================
    // 6. CUSTOM TASKS, MACROS, VISION, MEMORY & TRIVIA
    // =========================================================================

    fun addCustomTask(title: String, actionType: String, targetValue: String, note: String) {
        if (title.isBlank() || targetValue.isBlank()) return
        viewModelScope.launch {
            repo.saveCustomTask(title, actionType, targetValue, note)
            showMessage("কাস্টম টাস্ক যোগ হয়েছে।")
        }
    }

    fun runCustomTask(task: CustomTaskEntity) {
        device.executeCustomTask(task.actionType, task.targetValue).fold(
            onSuccess = {
                viewModelScope.launch { repo.markTaskRun(task.id) }
                showMessage(it)
            },
            onFailure = { showMessage(it.localizedMessage ?: "টাস্ক চালু করা যায়নি।") }
        )
    }

    fun deleteCustomTask(id: Long) {
        viewModelScope.launch { repo.deleteCustomTask(id) }
    }

    fun addMacro(triggerPhrase: String, title: String, steps: List<String>) {
        if (triggerPhrase.isBlank() || title.isBlank() || steps.isEmpty()) return
        viewModelScope.launch {
            repo.saveMacro(triggerPhrase, title, steps)
            showMessage("রুটিন ম্যাক্রো সেভ হয়েছে।")
        }
    }

    fun runMacro(macro: MacroEntity) {
        viewModelScope.launch {
            val steps = try {
                val arr = JSONArray(macro.stepsJson)
                (0 until arr.length()).map { arr.getString(it) }
            } catch (_: Exception) {
                emptyList()
            }
            val summaries = mutableListOf<String>()
            for (step in steps) {
                when (step) {
                    "WIFI_PANEL" -> device.openWifiPanel().onSuccess { summaries.add("Wi-Fi প্যানেল") }
                    "BLUETOOTH" -> device.openBluetoothSettings().onSuccess { summaries.add("Bluetooth") }
                    "BRIGHTNESS_50" -> device.openDisplaySettings().onSuccess { summaries.add("ব্রাইটনেস সেটিংস") }
                    "BRIGHTNESS_35" -> device.openDisplaySettings().onSuccess { summaries.add("কম ব্রাইটনেস") }
                    "FLASHLIGHT_ON" -> device.toggleFlashlight(true).onSuccess { summaries.add("টর্চ অন") }
                    "FLASHLIGHT_OFF" -> device.toggleFlashlight(false).onSuccess { summaries.add("টর্চ অফ") }
                    "VOLUME_LOW" -> device.setMediaVolumePercent(30).onSuccess { summaries.add("ভলিউম ৩০%") }
                    "READ_MORNING_BRIEF" -> {
                        val brief = "সুপ্রভাত! আজকের জন্য ${customTasks.value.size}টি কাস্টম টাস্ক ও ${memories.value.size}টি মেমোরি প্রস্তুত আছে।"
                        speakForCharacter(prefsSnapshot.value.activeCharacter, brief)
                        summaries.add("মর্নিং ব্রিফিং")
                    }
                    "READ_FOCUS_BRIEF" -> {
                        val brief = "ফোকাস মোড চালু! শান্ত মনে আপনার গুরুত্বপূর্ণ কাজে মন দিন।"
                        speakForCharacter(prefsSnapshot.value.activeCharacter, brief)
                        summaries.add("ফোকাস বার্তা")
                    }
                }
                delay(280L)
            }
            repo.markMacroRun(macro.id)
            showMessage("${macro.title} সম্পন্ন: ${summaries.joinToString(", ")}")
        }
    }

    fun deleteMacro(id: Long) {
        viewModelScope.launch { repo.deleteMacro(id) }
    }

    fun addMemory(category: String, title: String, content: String) {
        if (title.isBlank() || content.isBlank()) return
        viewModelScope.launch {
            repo.addMemory(category.ifBlank { "সাধারণ" }, title, content)
            showMessage("মেমোরিতে সংরক্ষণ করা হয়েছে।")
        }
    }

    fun updateMemory(memory: MemoryEntity) {
        viewModelScope.launch {
            repo.updateMemory(memory)
            showMessage("মেমোরি আপডেট হয়েছে।")
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch { repo.deleteMemory(id) }
    }

    fun analyzeVisionImage(bitmap: Bitmap, question: String) {
        _visionLoading.value = true
        _visionResult.value = null
        viewModelScope.launch {
            try {
                val activeChar = prefsSnapshot.value.activeCharacter
                val cfg = characterConfigs.value[activeChar] ?: CharacterConfig(activeChar)
                val prompt = question.ifBlank {
                    "এই ছবিটি ভালোভাবে বিশ্লেষণ করে টেক্সট, কোড, অংক বা মূল বিষয়বস্তু পরিষ্কার বাংলায় ব্যাখ্যা করো।"
                }
                val answer = aiClient.generateReply(
                    provider = prefsSnapshot.value.activeProvider,
                    systemPrompt = cfg.customSystemPrompt,
                    history = emptyList(),
                    userPrompt = prompt,
                    imageBitmap = bitmap
                )
                _visionResult.value = answer
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _visionResult.value = "বিশ্লেষণ ব্যর্থ: ${e.localizedMessage}"
            } finally {
                _visionLoading.value = false
            }
        }
    }

    fun loadTriviaQuiz(topicBn: String) {
        _triviaState.value = TriviaState.Loading
        viewModelScope.launch {
            try {
                val questions = themeGen.generateTriviaQuestions(topicBn)
                _triviaState.value = TriviaState.Ready(questions)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _triviaState.value = TriviaState.Error(e.localizedMessage ?: "কুইজ লোড ব্যর্থ হয়েছে।")
            }
        }
    }

    // =========================================================================
    // 7. DEVICE HELPERS, PERMISSIONS & DIAGNOSTICS
    // =========================================================================

    fun executeQuickAction(action: String) {
        when (action) {
            "FLASHLIGHT" -> device.toggleFlashlight().fold({ showMessage(it) }, { showMessage(it.localizedMessage ?: "ত্রুটি") })
            "CAMERA" -> device.openCamera().onFailure { showMessage(it.localizedMessage ?: "ত্রুটি") }
            "WIFI" -> device.openWifiPanel().onFailure { showMessage(it.localizedMessage ?: "ত্রুটি") }
            "BT" -> device.openBluetoothSettings().onFailure { showMessage(it.localizedMessage ?: "ত্রুটি") }
            "BRIGHTNESS" -> device.openDisplaySettings().onFailure { showMessage(it.localizedMessage ?: "ত্রুটি") }
            "TIMER" -> device.startTimer(300, "JARA Timer").fold({ showMessage(it) }, { showMessage(it.localizedMessage ?: "ত্রুটি") })
            "ALARM" -> device.setAlarm(7, 0, "JARA Morning").fold({ showMessage(it) }, { showMessage(it.localizedMessage ?: "ত্রুটি") })
            "CALENDAR" -> device.addCalendarEvent("JARA Plan", "AI assistant scheduled event")
            "READ_NOTIFS" -> {
                val list = recentNotifications.value
                if (list.isEmpty()) showMessage("কোনো নতুন নোটিফিকেশন নেই।")
                else {
                    val summary = list.take(3).joinToString(". ") { "${it.title}: ${it.text}" }
                    speakForCharacter(prefsSnapshot.value.activeCharacter, summary)
                    showMessage("নোটিফিকেশন পড়ে শোনানো হচ্ছে...")
                }
            }
        }
    }

    fun replyToNotification(key: String, replyText: String) {
        val ok = JaraNotificationListenerService.instance?.sendQuickReply(key, replyText) == true
        showMessage(if (ok) "কুইক রিপ্লাই পাঠানো হয়েছে!" else "এই নোটিফিকেশনে সরাসরি রিপ্লাই সাপোর্ট নেই।")
    }

    fun toggleFloatingBubble(enable: Boolean) {
        if (enable) {
            if (Settings.canDrawOverlays(appContext)) {
                FloatingOverlayService.start(appContext)
                showMessage("Floating AI বাবল চালু হয়েছে।")
            } else {
                device.openOverlayPermissionSettings()
            }
        } else {
            FloatingOverlayService.stop(appContext)
            showMessage("Floating AI বাবল বন্ধ হয়েছে।")
        }
    }

    val isFirebaseReady: Boolean get() = aiClient.isFirebaseReady()

    fun openAccessibilitySettings() = device.openAccessibilitySettings()
    fun openNotificationListenerSettings() = device.openNotificationListenerSettings()
    fun openOverlaySettings() = device.openOverlayPermissionSettings()
    fun openSecuritySettings() = device.openSecuritySettings()
    fun openAppSettings() = device.openAppSettings()
    fun launchInstalledApp(query: String) {
        device.appCache.launchApp(query).fold({ showMessage(it) }, { showMessage(it.localizedMessage ?: "অ্যাপ পাওয়া যায়নি") })
    }

    fun runAccessibilityGlobal(action: String) {
        val svc = JaraAccessibilityService.instance
        if (svc == null) {
            showMessage("আগে Accessibility Service চালু করুন।")
            device.openAccessibilitySettings()
            return
        }
        val ok = when (action) {
            "BACK" -> svc.pressBack()
            "HOME" -> svc.pressHome()
            "RECENTS" -> svc.openRecents()
            "NOTIFS" -> svc.openNotifications()
            "SCREENSHOT" -> svc.takeScreenshotNow()
            "SCROLL_DOWN" -> svc.scrollScreen("DOWN")
            "SCROLL_UP" -> svc.scrollScreen("UP")
            "READ" -> {
                val txt = svc.readScreenText(maxChars = 1500)
                showMessage(if (txt.isNotBlank()) "পড়া হয়েছে: ${txt.take(180)}" else "স্ক্রিনে কোনো টেক্সট পাওয়া যায়নি।")
                true
            }
            else -> false
        }
        if (!ok) showMessage("অ্যাকশনটি সম্পন্ন হয়নি।")
    }

    fun getPermissionStatuses(
        micGranted: Boolean,
        cameraGranted: Boolean,
        notifGranted: Boolean
    ): List<PermissionStatusItem> = listOf(
        PermissionStatusItem(
            id = "mic",
            titleBn = "মাইক্রোফোন (RECORD_AUDIO)",
            descriptionBn = "নীরব ভয়েস লিসেনিং ও লাইভ কলের জন্য প্রয়োজন",
            isGranted = micGranted,
            actionLabelBn = if (micGranted) "চালু" else "অনুমতি দিন"
        ),
        PermissionStatusItem(
            id = "camera",
            titleBn = "ক্যামেরা (CAMERA)",
            descriptionBn = "AI Vision স্ক্যান ও ফ্ল্যাশলাইটের জন্য",
            isGranted = cameraGranted,
            actionLabelBn = if (cameraGranted) "চালু" else "অনুমতি দিন"
        ),
        PermissionStatusItem(
            id = "post_notif",
            titleBn = "নোটিফিকেশন (POST_NOTIFICATIONS)",
            descriptionBn = "লাইভ কল নোটিফিকেশন দেখানোর জন্য",
            isGranted = notifGranted || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU,
            actionLabelBn = if (notifGranted) "চালু" else "অনুমতি দিন"
        ),
        PermissionStatusItem(
            id = "accessibility",
            titleBn = "Accessibility Control",
            descriptionBn = "স্ক্রিন পড়া, ট্যাপ, স্ক্রল, Back/Home/Recents",
            isGranted = accessibilityConnected.value,
            actionLabelBn = "সেটিংস"
        ),
        PermissionStatusItem(
            id = "notif_listener",
            titleBn = "Notification Listener",
            descriptionBn = "ইনকামিং ও আগের সব মেসেজ পড়া ও ভয়েস কুইক রিপ্লাই",
            isGranted = notificationConnected.value || JaraNotificationListenerService.isPermissionGranted(appContext),
            actionLabelBn = "সেটিংস"
        ),
        PermissionStatusItem(
            id = "overlay",
            titleBn = "Floating AI Bubble (Overlay)",
            descriptionBn = "অন্য অ্যাপের ওপর ছোট গ্লোয়িং বাবল",
            isGranted = Settings.canDrawOverlays(appContext),
            actionLabelBn = "সেটিংস"
        )
    )

    fun getDiagnostics(): List<DiagnosticItem> = listOf(
        DiagnosticItem("Firebase AI Config", if (isFirebaseReady) "Ready" else "Missing google-services.json", isFirebaseReady),
        DiagnosticItem("Android Keystore (AES-256)", if (vault.isKeystoreHealthy()) "Healthy" else "Error", vault.isKeystoreHealthy()),
        DiagnosticItem("সংরক্ষিত এনক্রিপ্টেড Keys", "${vault.countStoredKeys()} keys", true),
        DiagnosticItem("App Cache (Instant Launch)", "${_cachedAppsCount.value} apps cached", _cachedAppsCount.value > 0),
        DiagnosticItem("Active AI Engine", prefsSnapshot.value.activeProvider.label, true),
        DiagnosticItem("Google TTS Model", prefsSnapshot.value.googleTtsModel.modelId, true),
        DiagnosticItem("Fast Voice Pipeline", if (prefsSnapshot.value.fastVoiceMode) "ON (Flash-Lite)" else "Standard", true),
        DiagnosticItem("ElevenLabs Voice Model", prefsSnapshot.value.elevenLabsModel.modelId, true),
        DiagnosticItem("Locked Voices", "${CharacterId.entries.count { vault.isVoiceLocked(it) }} / 5 locked", true),
        DiagnosticItem("Live Call Service", if (LiveCallForegroundService.isServiceRunning.value) "Running" else "Standby", true),
        DiagnosticItem("Android SDK", "API ${Build.VERSION.SDK_INT}", true)
    )

    private fun extractFirstCompleteSentence(partial: String): String? {
        val trimmed = partial.trim()
        if (trimmed.length < 18) return null
        val delimiters = charArrayOf('।', '.', '?', '!', '\n')
        val idx = trimmed.indexOfAny(delimiters)
        if (idx < 14) return null
        return trimmed.substring(0, idx + 1).trim().takeIf { it.isNotBlank() }
    }

    suspend fun loadBitmapSafely(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        try {
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode picked bitmap", e)
            null
        }
    }

    private fun detectSuggestedFileName(prompt: String, reply: String): String? {
        if (!reply.contains("```")) return null
        val lower = prompt.lowercase()
        return when {
            lower.contains("kotlin") || reply.contains("```kotlin") -> "jara_code.kt"
            lower.contains("python") || reply.contains("```python") -> "jara_script.py"
            lower.contains("html") || reply.contains("```html") -> "jara_page.html"
            else -> "jara_snippet.txt"
        }
    }

    override fun onCleared() {
        super.onCleared()
        voice.release()
    }
}
