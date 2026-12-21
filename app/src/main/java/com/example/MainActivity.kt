package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.app.JaraContainer
import com.example.app.JaraRoute
import com.example.app.configureAppCheck
import com.example.core.model.CharacterId
import com.example.services.FloatingOverlayService
import com.example.services.LiveCallForegroundService
import com.example.services.WakeWordForegroundService
import com.example.ui.components.ArrivalOverlay
import com.example.ui.components.LockScreenOverlay
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.HomeStudioScreen
import com.example.ui.screens.LabScreen
import com.example.ui.screens.LiveCallScreen
import com.example.ui.screens.MinimizedCallBanner
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.theme.JaraAiTheme
import com.example.ui.viewmodel.JaraMainViewModel
import com.example.ui.viewmodel.JaraViewModelFactory
import java.io.File

class MainActivity : ComponentActivity() {

    private lateinit var container: JaraContainer
    private var voiceTriggerFromIntent by mutableStateOf(false)
    private var wakeCharFromIntent by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        container = JaraContainer(applicationContext)
        voiceTriggerFromIntent = intent?.getBooleanExtra(FloatingOverlayService.EXTRA_START_VOICE, false) == true
        wakeCharFromIntent = intent?.getStringExtra(WakeWordForegroundService.EXTRA_WAKE_CHARACTER)

        setContent {
            val vm: JaraMainViewModel = viewModel(
                factory = JaraViewModelFactory(applicationContext, container)
            )
            val prefs by vm.prefsSnapshot.collectAsStateWithLifecycle()

            LaunchedEffect(prefs.lockScreenModeEnabled) {
                applyLockScreenFlags(prefs.lockScreenModeEnabled)
            }

            JaraAiTheme(
                selectedTheme = prefs.activeTheme,
                darkModeOverride = prefs.darkModeOverride,
                autoTimeMoodTheme = prefs.autoTimeMoodTheme,
                customPalette = prefs.customPalette
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    JaraRootApp(
                        activity = this,
                        viewModel = vm,
                        initialVoiceTrigger = voiceTriggerFromIntent,
                        initialWakeCharacter = wakeCharFromIntent,
                        onVoiceTriggerConsumed = {
                            voiceTriggerFromIntent = false
                            wakeCharFromIntent = null
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(FloatingOverlayService.EXTRA_START_VOICE, false)) {
            voiceTriggerFromIntent = true
        }
        intent.getStringExtra(WakeWordForegroundService.EXTRA_WAKE_CHARACTER)?.let {
            wakeCharFromIntent = it
        }
    }

    override fun onResume() {
        super.onResume()
        com.example.services.JaraNotificationListenerService.ensureReboundIfEnabled(applicationContext)
    }

    private fun applyLockScreenFlags(enabled: Boolean) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(enabled)
                setTurnScreenOn(enabled)
            } else {
                @Suppress("DEPRECATION")
                if (enabled) {
                    window.addFlags(
                        WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                    )
                } else {
                    window.clearFlags(
                        WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                    )
                }
            }
        } catch (_: Exception) {
        }
    }
}

@Composable
private fun JaraRootApp(
    activity: ComponentActivity,
    viewModel: JaraMainViewModel,
    initialVoiceTrigger: Boolean,
    initialWakeCharacter: String?,
    onVoiceTriggerConsumed: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: JaraRoute.HOME.route
    val snackbarHostState = remember { SnackbarHostState() }

    val prefs by viewModel.prefsSnapshot.collectAsStateWithLifecycle()
    val characterConfigs by viewModel.characterConfigs.collectAsStateWithLifecycle()
    val providerConfigs by viewModel.providerConfigs.collectAsStateWithLifecycle()
    val voiceLookupStates by viewModel.voiceLookupStates.collectAsStateWithLifecycle()
    val elevenPrimary by viewModel.elevenPrimaryKey.collectAsStateWithLifecycle()
    val elevenSecondary by viewModel.elevenSecondaryKey.collectAsStateWithLifecycle()
    val elevenQuotaList by viewModel.elevenQuotaList.collectAsStateWithLifecycle()
    val elevenQuotaChecking by viewModel.elevenQuotaChecking.collectAsStateWithLifecycle()
    val messages by viewModel.allMessages.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val customTasks by viewModel.customTasks.collectAsStateWithLifecycle()
    val macros by viewModel.macros.collectAsStateWithLifecycle()
    val artifacts by viewModel.artifacts.collectAsStateWithLifecycle()
    val cachedApps by viewModel.cachedApps.collectAsStateWithLifecycle()
    val arrivalState by viewModel.arrivalState.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isChatGenerating.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val chatError by viewModel.chatError.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val audioLevel by viewModel.audioLevel.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val wakeWordActive by viewModel.wakeWordActive.collectAsStateWithLifecycle()
    val autonomousTask by viewModel.autonomousTask.collectAsStateWithLifecycle()
    val liveCallState by viewModel.liveCallState.collectAsStateWithLifecycle()
    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val themeGenState by viewModel.themeGenState.collectAsStateWithLifecycle()
    val triviaState by viewModel.triviaState.collectAsStateWithLifecycle()
    val visionLoading by viewModel.visionLoading.collectAsStateWithLifecycle()
    val visionResult by viewModel.visionResult.collectAsStateWithLifecycle()
    val accessibilityConnected by viewModel.accessibilityConnected.collectAsStateWithLifecycle()
    val notificationConnected by viewModel.notificationConnected.collectAsStateWithLifecycle()
    val recentNotifications by viewModel.recentNotifications.collectAsStateWithLifecycle()
    val overlayRunning by viewModel.overlayRunning.collectAsStateWithLifecycle()
    val lockScreenVisible by viewModel.lockScreenOverlayVisible.collectAsStateWithLifecycle()
    val pendingUnlock by viewModel.pendingUnlockRequest.collectAsStateWithLifecycle()

    var labInitialTab by remember { mutableIntStateOf(0) }

    var micGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var cameraGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var notifGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }

    val activeVoiceSource by viewModel.activeVoiceSource.collectAsStateWithLifecycle()
    var pendingMicAction by remember { mutableStateOf("chat") }

    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        micGranted = ok
        if (ok) {
            if (pendingMicAction == "live_call") {
                viewModel.startLiveCall()
            } else {
                viewModel.startVoiceInputForChat()
            }
        } else {
            viewModel.showMessage("মাইক্রোফোন পারমিশন ছাড়া ভয়েস চালু হবে না।")
        }
        pendingMicAction = "chat"
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        cameraGranted = ok
        if (!ok) viewModel.showMessage("ক্যামেরা পারমিশন প্রয়োজন।")
    }
    val notifPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        notifGranted = ok
    }

    fun requestVoiceWithPermission() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        micGranted = granted
        if (granted) {
            viewModel.startVoiceInputForChat()
        } else {
            pendingMicAction = "chat"
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun requestLiveCallWithPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifGranted) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        micGranted = granted
        if (granted) {
            viewModel.startLiveCall()
        } else {
            pendingMicAction = "live_call"
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(snackbarMsg) {
        val msg = snackbarMsg
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    LaunchedEffect(pendingUnlock) {
        if (pendingUnlock) {
            viewModel.consumeUnlockRequest()
            viewModel.triggerSecureUnlock(activity)
        }
    }

    LaunchedEffect(initialVoiceTrigger, initialWakeCharacter) {
        if (initialVoiceTrigger || initialWakeCharacter != null) {
            val targetChar = initialWakeCharacter?.let { name ->
                CharacterId.entries.firstOrNull { it.name == name }
            }
            onVoiceTriggerConsumed()
            if (targetChar != null && targetChar != prefs.activeCharacter) {
                viewModel.switchCharacter(targetChar, autoListenAfterGreeting = micGranted)
            } else if (initialVoiceTrigger) {
                requestVoiceWithPermission()
            }
        }
    }

    LaunchedEffect(Unit) {
        if (activity.intent?.getBooleanExtra(LiveCallForegroundService.EXTRA_OPEN_CALL, false) == true && liveCallState.isActive) {
            viewModel.setLiveCallMinimized(false)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavRail && !liveCallState.isActive.and(!liveCallState.isMinimized)) {
                    Column {
                        if (liveCallState.isActive && liveCallState.isMinimized) {
                            MinimizedCallBanner(
                                callState = liveCallState,
                                onExpand = { viewModel.setLiveCallMinimized(false) },
                                onEndCall = viewModel::endLiveCall
                            )
                        }
                        NavigationBar(
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            JaraRoute.entries.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(dest.route) {
                                            popUpTo(JaraRoute.HOME.route) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.labelBn
                                        )
                                    },
                                    label = { Text(dest.labelBn, maxLines = 1) },
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        JaraRoute.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(JaraRoute.HOME.route) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.labelBn
                                    )
                                },
                                label = { Text(dest.labelBn) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = JaraRoute.HOME.route
                    ) {
                        composable(JaraRoute.HOME.route) {
                            HomeStudioScreen(
                                activeCharacter = prefs.activeCharacter,
                                activeProviderLabel = prefs.activeProvider.label,
                                isListening = isListening,
                                isSpeaking = isSpeaking,
                                audioLevel = audioLevel,
                                wakeWordActive = wakeWordActive,
                                autonomousTask = autonomousTask,
                                macros = macros,
                                cachedApps = cachedApps,
                                onSelectCharacter = { target -> viewModel.switchCharacter(target, autoListenAfterGreeting = micGranted) },
                                onStartVoice = ::requestVoiceWithPermission,
                                onStartLiveCall = ::requestLiveCallWithPermission,
                                onOpenVision = {
                                    labInitialTab = 1
                                    navController.navigate(JaraRoute.LAB.route)
                                },
                                onOpenLockScreen = { viewModel.openLockScreenPreview() },
                                onQuickAction = viewModel::executeQuickAction,
                                onRunMacro = viewModel::runMacro,
                                onLaunchApp = viewModel::launchInstalledApp,
                                onSaveTask = viewModel::saveTaskOutput,
                                onShareTask = viewModel::shareTaskOutput,
                                onGoToChat = { navController.navigate(JaraRoute.CHAT.route) }
                            )
                        }

                        composable(JaraRoute.CHAT.route) {
                            val activeCfg = characterConfigs[prefs.activeCharacter]
                            ChatScreen(
                                activeCharacter = prefs.activeCharacter,
                                activeEmotion = activeCfg?.preferredEmotion ?: prefs.activeCharacter.defaultEmotion,
                                selectedGoogleVoice = activeCfg?.selectedGoogleVoice ?: prefs.activeCharacter.defaultGoogleVoice,
                                activeVoiceSource = activeVoiceSource,
                                messages = messages,
                                isGenerating = isGenerating,
                                streamingReply = streamingReply,
                                isListening = isListening,
                                partialTranscript = partialTranscript,
                                chatError = chatError,
                                autonomousTask = autonomousTask,
                                onSelectCharacter = { target -> viewModel.switchCharacter(target, autoListenAfterGreeting = micGranted) },
                                onSelectEmotion = { emotion -> viewModel.setCharacterEmotion(prefs.activeCharacter, emotion) },
                                onSelectGoogleVoice = { voiceId -> viewModel.assignGoogleVoiceToCharacter(prefs.activeCharacter, voiceId) },
                                onTestGoogleVoice = { voiceId ->
                                    viewModel.testGoogleVoice(voiceId, activeCfg?.preferredEmotion ?: prefs.activeCharacter.defaultEmotion)
                                },
                                onSendMessage = viewModel::sendChatMessage,
                                onStartVoice = ::requestVoiceWithPermission,
                                onStopVoice = viewModel::stopListening,
                                onSpeakMessage = viewModel::speakForCharacter,
                                onSaveMessageFile = viewModel::saveMessageAsFile,
                                onShareMessage = viewModel::shareMessageText,
                                onClearChat = viewModel::clearCurrentCharacterChat,
                                onDismissError = viewModel::clearChatError,
                                onSaveTask = viewModel::saveTaskOutput,
                                onShareTask = viewModel::shareTaskOutput
                            )
                        }

                        composable(JaraRoute.TASKS.route) {
                            TasksScreen(
                                autonomousTask = autonomousTask,
                                customTasks = customTasks,
                                macros = macros,
                                artifacts = artifacts,
                                onStartAutonomousTask = viewModel::runAutonomousTask,
                                onSaveTaskOutput = viewModel::saveTaskOutput,
                                onShareTaskOutput = viewModel::shareTaskOutput,
                                onAddCustomTask = viewModel::addCustomTask,
                                onRunCustomTask = viewModel::runCustomTask,
                                onDeleteCustomTask = viewModel::deleteCustomTask,
                                onAddMacro = viewModel::addMacro,
                                onRunMacro = viewModel::runMacro,
                                onDeleteMacro = viewModel::deleteMacro,
                                onShareArtifact = { art ->
                                    val file = File(art.filePath)
                                    if (file.exists()) viewModel.shareMessageText(art.title, file.readText())
                                    else viewModel.showMessage("ফাইলটি পাওয়া যায়নি।")
                                }
                            )
                        }

                        composable(JaraRoute.LAB.route) {
                            LabScreen(
                                initialTab = labInitialTab,
                                activeTheme = prefs.activeTheme,
                                themeGenState = themeGenState,
                                memories = memories,
                                visionLoading = visionLoading,
                                visionResult = visionResult,
                                triviaState = triviaState,
                                onSelectTheme = viewModel::selectBuiltInTheme,
                                onGenerateTheme = viewModel::generateAiTheme,
                                onApplyGeneratedWallpaper = viewModel::applyGeneratedWallpaper,
                                onApplyBundledWallpaper = viewModel::applyBundledWallpaper,
                                onDecodeUri = viewModel::loadBitmapSafely,
                                onAnalyzeImage = viewModel::analyzeVisionImage,
                                onAddMemory = viewModel::addMemory,
                                onUpdateMemory = viewModel::updateMemory,
                                onDeleteMemory = viewModel::deleteMemory,
                                onLoadTrivia = viewModel::loadTriviaQuiz
                            )
                        }

                        composable(JaraRoute.SETTINGS.route) {
                            SettingsScreen(
                                prefs = prefs,
                                providerConfigs = providerConfigs,
                                characterConfigs = characterConfigs,
                                voiceLookupStates = voiceLookupStates,
                                elevenPrimaryKey = elevenPrimary,
                                elevenSecondaryKey = elevenSecondary,
                                elevenQuotaList = elevenQuotaList,
                                elevenQuotaChecking = elevenQuotaChecking,
                                accessibilityConnected = accessibilityConnected,
                                notificationConnected = notificationConnected,
                                recentNotifications = recentNotifications,
                                overlayRunning = overlayRunning,
                                isFirebaseReady = viewModel.isFirebaseReady,
                                permissions = viewModel.getPermissionStatuses(micGranted, cameraGranted, notifGranted),
                                diagnostics = viewModel.getDiagnostics(),
                                onSelectProvider = viewModel::selectProvider,
                                onSaveProviderConfig = viewModel::saveProviderConfig,
                                onTestProvider = viewModel::testProviderConnection,
                                onToggleElevenLabs = viewModel::setElevenLabsEnabled,
                                onToggleGoogleAiTts = viewModel::setUseGoogleAiTts,
                                onToggleFemaleAssistantVoice = viewModel::setFemaleAssistantVoice,
                                onOpenTtsSettings = viewModel::openTtsSettings,
                                onInstallTtsData = viewModel::openInstallTtsData,
                                onSelectGoogleTtsModel = viewModel::setGoogleTtsModel,
                                onToggleFastVoiceMode = viewModel::setFastVoiceMode,
                                onSelectElevenModel = viewModel::setElevenLabsModel,
                                onSaveElevenGlobalKeys = viewModel::saveElevenGlobalKeys,
                                onCheckElevenQuota = viewModel::checkElevenLabsQuota,
                                onSaveCharElevenKey = viewModel::saveCharacterElevenKey,
                                onResolveAndLockVoice = viewModel::resolveAndLockElevenVoice,
                                onTestElevenLabsVoice = viewModel::testElevenLabsVoice,
                                onUnlockVoice = viewModel::unlockElevenVoice,
                                onAssignGoogleVoice = viewModel::assignGoogleVoiceToCharacter,
                                onTestGoogleVoice = viewModel::testGoogleVoice,
                                onSaveCharacterPrompt = viewModel::updateCharacterPrompt,
                                onSetDarkMode = viewModel::setDarkModeOverride,
                                onSetAutoTimeTheme = viewModel::setAutoTimeMoodTheme,
                                onSetLockScreenMode = viewModel::setLockScreenMode,
                                onSetWakeWord = viewModel::setWakeWordEnabled,
                                onSetAutoSpeak = viewModel::setAutoSpeakReplies,
                                onSetSilentMute = viewModel::setSilentBeepMute,
                                onOpenLockPreview = viewModel::openLockScreenPreview,
                                onToggleFloatingBubble = viewModel::toggleFloatingBubble,
                                onRunAccessibilityAction = viewModel::runAccessibilityGlobal,
                                onReplyNotification = viewModel::replyToNotification,
                                onRefreshNotifications = viewModel::refreshNotificationsNow,
                                onRefreshAppCache = {
                                    viewModel.refreshInstalledApps()
                                    viewModel.showMessage("ইন-মেমোরি অ্যাপ ক্যাশ রিফ্রেশ হয়েছে।")
                                },
                                onOpenBatterySettings = viewModel::openBatteryOptimizationSettings,
                                onPermissionAction = { id ->
                                    when (id) {
                                        "mic" -> micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        "camera" -> cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                        "post_notif" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                        "accessibility" -> viewModel.openAccessibilitySettings()
                                        "notif_listener" -> viewModel.openNotificationListenerSettings()
                                        "overlay" -> viewModel.openOverlaySettings()
                                        else -> viewModel.openAppSettings()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        // Fullscreen Live Background Voice Call Studio
        if (liveCallState.isActive && !liveCallState.isMinimized) {
            LiveCallScreen(
                callState = liveCallState,
                partialTranscript = partialTranscript,
                audioLevel = audioLevel,
                onToggleMute = viewModel::toggleCallMute,
                onToggleSpeaker = viewModel::toggleCallSpeaker,
                onInterrupt = viewModel::interruptLiveCallSpeech,
                onListenNow = viewModel::listenInLiveCall,
                onMinimize = { viewModel.setLiveCallMinimized(true) },
                onEndCall = viewModel::endLiveCall
            )
        }

        // Glowing Lock-Screen Assistant Overlay
        if (lockScreenVisible) {
            LockScreenOverlay(
                character = prefs.activeCharacter,
                isListening = isListening,
                audioLevel = audioLevel,
                statusText = if (isListening) "শুনছি..." else "কুইক ভয়েস বা আনলক নির্বাচন করুন",
                wakeWordActive = wakeWordActive,
                onVoiceTap = ::requestVoiceWithPermission,
                onFlashlightTap = { viewModel.executeQuickAction("FLASHLIGHT") },
                onCameraTap = { viewModel.executeQuickAction("CAMERA") },
                onTimerTap = { viewModel.executeQuickAction("TIMER") },
                onSecureUnlockTap = { viewModel.triggerSecureUnlock(activity) },
                onOpenSecuritySettings = viewModel::openSecuritySettings,
                onClose = { viewModel.closeLockScreenOverlay() }
            )
        }

        // Pure Pulsing Glow Animated Character Arrival Overlay
        ArrivalOverlay(
            arrivalState = arrivalState,
            onDismiss = { viewModel.dismissArrivalAndListen() }
        )
    }
}
