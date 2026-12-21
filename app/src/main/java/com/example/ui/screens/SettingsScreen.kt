package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.data.prefs.JaraPrefsSnapshot
import com.example.core.model.AiProviderType
import com.example.core.model.CharacterConfig
import com.example.core.model.CharacterId
import com.example.core.model.ConnectionStatus
import com.example.core.model.DiagnosticItem
import com.example.core.model.ElevenLabsModel
import com.example.core.model.GoogleTtsModel
import com.example.core.model.GoogleVoiceCatalog
import com.example.core.model.PermissionStatusItem
import com.example.core.model.ProviderConfig
import com.example.core.model.VoiceEmotion
import com.example.core.model.VoiceLookupState
import com.example.services.CapturedNotification
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.JaraDangerRed
import com.example.ui.theme.JaraSuccessGreen
import com.example.ui.theme.LocalJaraTokens
import com.example.voice.ElevenKeyQuotaStatus

@Composable
fun SettingsScreen(
    prefs: JaraPrefsSnapshot,
    providerConfigs: Map<AiProviderType, ProviderConfig>,
    characterConfigs: Map<CharacterId, CharacterConfig>,
    voiceLookupStates: Map<CharacterId, VoiceLookupState>,
    elevenPrimaryKey: String,
    elevenSecondaryKey: String,
    elevenQuotaList: List<ElevenKeyQuotaStatus>,
    elevenQuotaChecking: Boolean,
    accessibilityConnected: Boolean,
    notificationConnected: Boolean,
    recentNotifications: List<CapturedNotification>,
    overlayRunning: Boolean,
    isFirebaseReady: Boolean,
    permissions: List<PermissionStatusItem>,
    diagnostics: List<DiagnosticItem>,
    onSelectProvider: (AiProviderType) -> Unit,
    onSaveProviderConfig: (AiProviderType, String, String, String) -> Unit,
    onTestProvider: (AiProviderType) -> Unit,
    onToggleElevenLabs: (Boolean) -> Unit,
    onToggleGoogleAiTts: (Boolean) -> Unit,
    onToggleFemaleAssistantVoice: (Boolean) -> Unit,
    onOpenTtsSettings: () -> Unit,
    onInstallTtsData: () -> Unit,
    onSelectGoogleTtsModel: (GoogleTtsModel) -> Unit,
    onToggleFastVoiceMode: (Boolean) -> Unit,
    onSelectElevenModel: (ElevenLabsModel) -> Unit,
    onSaveElevenGlobalKeys: (String, String) -> Unit,
    onCheckElevenQuota: () -> Unit,
    onSaveCharElevenKey: (CharacterId, String) -> Unit,
    onResolveAndLockVoice: (CharacterId, String) -> Unit,
    onTestElevenLabsVoice: (CharacterId) -> Unit,
    onUnlockVoice: (CharacterId) -> Unit,
    onAssignGoogleVoice: (CharacterId, String) -> Unit,
    onTestGoogleVoice: (String, VoiceEmotion) -> Unit,
    onSaveCharacterPrompt: (CharacterId, String, String, String, VoiceEmotion) -> Unit,
    onSetDarkMode: (String) -> Unit,
    onSetAutoTimeTheme: (Boolean) -> Unit,
    onSetLockScreenMode: (Boolean) -> Unit,
    onSetWakeWord: (Boolean) -> Unit,
    onSetAutoSpeak: (Boolean) -> Unit,
    onSetSilentMute: (Boolean) -> Unit,
    onOpenLockPreview: () -> Unit,
    onToggleFloatingBubble: (Boolean) -> Unit,
    onRunAccessibilityAction: (String) -> Unit,
    onReplyNotification: (String, String) -> Unit,
    onRefreshNotifications: () -> Unit,
    onRefreshAppCache: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onPermissionAction: (String) -> Unit
) {
    var selectedSection by remember { mutableIntStateOf(0) }
    val sections = listOf("AI & Voice", "থিম ও অভিজ্ঞতা", "স্মার্ট টুলস", "পারমিশন", "ডায়াগনস্টিকস")

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(sections.size) { idx ->
                FilterChip(
                    selected = selectedSection == idx,
                    onClick = { selectedSection = idx },
                    label = { Text(sections[idx]) },
                    modifier = Modifier.testTag("settings_tab_$idx")
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (selectedSection) {
                0 -> item {
                    AiAndVoiceSettingsSection(
                        prefs = prefs,
                        providerConfigs = providerConfigs,
                        characterConfigs = characterConfigs,
                        voiceLookupStates = voiceLookupStates,
                        elevenPrimaryKey = elevenPrimaryKey,
                        elevenSecondaryKey = elevenSecondaryKey,
                        elevenQuotaList = elevenQuotaList,
                        elevenQuotaChecking = elevenQuotaChecking,
                        isFirebaseReady = isFirebaseReady,
                        onSelectProvider = onSelectProvider,
                        onSaveProviderConfig = onSaveProviderConfig,
                        onTestProvider = onTestProvider,
                        onToggleElevenLabs = onToggleElevenLabs,
                        onToggleGoogleAiTts = onToggleGoogleAiTts,
                        onToggleFemaleAssistantVoice = onToggleFemaleAssistantVoice,
                        onOpenTtsSettings = onOpenTtsSettings,
                        onInstallTtsData = onInstallTtsData,
                        onSelectGoogleTtsModel = onSelectGoogleTtsModel,
                        onToggleFastVoiceMode = onToggleFastVoiceMode,
                        onSelectElevenModel = onSelectElevenModel,
                        onSaveElevenGlobalKeys = onSaveElevenGlobalKeys,
                        onCheckElevenQuota = onCheckElevenQuota,
                        onSaveCharElevenKey = onSaveCharElevenKey,
                        onResolveAndLockVoice = onResolveAndLockVoice,
                        onTestElevenLabsVoice = onTestElevenLabsVoice,
                        onUnlockVoice = onUnlockVoice,
                        onAssignGoogleVoice = onAssignGoogleVoice,
                        onTestGoogleVoice = onTestGoogleVoice,
                        onSaveCharacterPrompt = onSaveCharacterPrompt
                    )
                }
                1 -> item {
                    ThemeAndExperienceSection(
                        prefs = prefs,
                        onSetDarkMode = onSetDarkMode,
                        onSetAutoTimeTheme = onSetAutoTimeTheme,
                        onSetLockScreenMode = onSetLockScreenMode,
                        onSetWakeWord = onSetWakeWord,
                        onSetAutoSpeak = onSetAutoSpeak,
                        onSetSilentMute = onSetSilentMute,
                        onOpenLockPreview = onOpenLockPreview
                    )
                }
                2 -> item {
                    SmartToolsSection(
                        accessibilityConnected = accessibilityConnected,
                        notificationConnected = notificationConnected,
                        recentNotifications = recentNotifications,
                        overlayRunning = overlayRunning,
                        onToggleFloatingBubble = onToggleFloatingBubble,
                        onRunAccessibilityAction = onRunAccessibilityAction,
                        onReplyNotification = onReplyNotification,
                        onRefreshNotifications = onRefreshNotifications,
                        onRefreshAppCache = onRefreshAppCache,
                        onOpenBatterySettings = onOpenBatterySettings,
                        onOpenAccessibilitySettings = { onPermissionAction("accessibility") },
                        onOpenNotificationSettings = { onPermissionAction("notif_listener") }
                    )
                }
                3 -> item {
                    PermissionsDashboardSection(
                        permissions = permissions,
                        onPermissionAction = onPermissionAction
                    )
                }
                4 -> item {
                    DiagnosticsSection(diagnostics = diagnostics)
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun AiAndVoiceSettingsSection(
    prefs: JaraPrefsSnapshot,
    providerConfigs: Map<AiProviderType, ProviderConfig>,
    characterConfigs: Map<CharacterId, CharacterConfig>,
    voiceLookupStates: Map<CharacterId, VoiceLookupState>,
    elevenPrimaryKey: String,
    elevenSecondaryKey: String,
    elevenQuotaList: List<ElevenKeyQuotaStatus>,
    elevenQuotaChecking: Boolean,
    isFirebaseReady: Boolean,
    onSelectProvider: (AiProviderType) -> Unit,
    onSaveProviderConfig: (AiProviderType, String, String, String) -> Unit,
    onTestProvider: (AiProviderType) -> Unit,
    onToggleElevenLabs: (Boolean) -> Unit,
    onToggleGoogleAiTts: (Boolean) -> Unit,
    onToggleFemaleAssistantVoice: (Boolean) -> Unit,
    onOpenTtsSettings: () -> Unit,
    onInstallTtsData: () -> Unit,
    onSelectGoogleTtsModel: (GoogleTtsModel) -> Unit,
    onToggleFastVoiceMode: (Boolean) -> Unit,
    onSelectElevenModel: (ElevenLabsModel) -> Unit,
    onSaveElevenGlobalKeys: (String, String) -> Unit,
    onCheckElevenQuota: () -> Unit,
    onSaveCharElevenKey: (CharacterId, String) -> Unit,
    onResolveAndLockVoice: (CharacterId, String) -> Unit,
    onTestElevenLabsVoice: (CharacterId) -> Unit,
    onUnlockVoice: (CharacterId) -> Unit,
    onAssignGoogleVoice: (CharacterId, String) -> Unit,
    onTestGoogleVoice: (String, VoiceEmotion) -> Unit,
    onSaveCharacterPrompt: (CharacterId, String, String, String, VoiceEmotion) -> Unit
) {
    val tokens = LocalJaraTokens.current
    var editingProvider by remember { mutableStateOf(prefs.activeProvider) }
    val pCfg = providerConfigs[editingProvider] ?: ProviderConfig(editingProvider)
    var pApiKey by remember(editingProvider, pCfg.apiKey) { mutableStateOf(pCfg.apiKey) }
    var pBaseUrl by remember(editingProvider, pCfg.baseUrl) { mutableStateOf(pCfg.baseUrl) }
    var pModelId by remember(editingProvider, pCfg.modelId) { mutableStateOf(pCfg.modelId) }

    var globalPrimary by remember(elevenPrimaryKey) { mutableStateOf(elevenPrimaryKey) }
    var globalSecondary by remember(elevenSecondaryKey) { mutableStateOf(elevenSecondaryKey) }

    var selectedChar by remember { mutableStateOf(prefs.activeCharacter) }
    val cCfg = characterConfigs[selectedChar] ?: CharacterConfig(selectedChar)
    var charKey by remember(selectedChar, cCfg.customElevenApiKey) { mutableStateOf(cCfg.customElevenApiKey) }
    var charVoiceInput by remember(selectedChar, cCfg.lockedElevenVoiceId) { mutableStateOf(cCfg.lockedElevenVoiceId) }
    var charPreset by remember(selectedChar, cCfg.personalityPreset) { mutableStateOf(cCfg.personalityPreset) }
    var charPrompt by remember(selectedChar, cCfg.customSystemPrompt) { mutableStateOf(cCfg.customSystemPrompt) }
    var charGoogleVoice by remember(selectedChar, cCfg.selectedGoogleVoice) { mutableStateOf(cCfg.selectedGoogleVoice) }
    var charEmotion by remember(selectedChar, cCfg.preferredEmotion) { mutableStateOf(cCfg.preferredEmotion) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Multi-Provider AI Hub
        GlassCard {
            SectionHeader(
                title = "Multi-Provider AI Hub",
                subtitle = "সব API key Android Keystore (AES-GCM 256-bit) দ্বারা এনক্রিপ্টেড",
                icon = Icons.Rounded.Key
            )
            Spacer(modifier = Modifier.height(10.dp))
            if (!isFirebaseReady) {
                Surface(
                    color = JaraDangerRed.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "এই APK-তে app/google-services.json নেই! বিল্ট-ইন Gemini চালাতে GitHub-এ ফাইলটি দিন, অথবা নিচ থেকে “Gemini Key” / “Custom URL” (Groq) বেছে API Key দিন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = JaraDangerRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(AiProviderType.entries.size) { i ->
                    val type = AiProviderType.entries[i]
                    FilterChip(
                        selected = editingProvider == type,
                        onClick = {
                            editingProvider = type
                            onSelectProvider(type)
                        },
                        label = { Text(type.shortLabel) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(editingProvider.subtitleBn, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(8.dp))

            if (editingProvider.requiresCustomKey) {
                OutlinedTextField(
                    value = pApiKey,
                    onValueChange = { pApiKey = it },
                    label = { Text("API Key (এনক্রিপ্টেড সেভ)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = pBaseUrl,
                    onValueChange = { pBaseUrl = it },
                    label = { Text("Endpoint URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = pModelId,
                    onValueChange = { pModelId = it },
                    label = { Text("Model ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (editingProvider.requiresCustomKey) {
                    Button(
                        onClick = { onSaveProviderConfig(editingProvider, pApiKey, pBaseUrl, pModelId) },
                        modifier = Modifier.weight(1f)
                    ) { Text("সেভ করুন") }
                }
                FilledTonalButton(
                    onClick = {
                        if (editingProvider.requiresCustomKey) {
                            onSaveProviderConfig(editingProvider, pApiKey, pBaseUrl, pModelId)
                        }
                        onTestProvider(editingProvider)
                    },
                    modifier = Modifier.weight(1f).testTag("test_ai_connection_btn")
                ) { Text("কানেকশন টেস্ট") }
            }

            Spacer(modifier = Modifier.height(8.dp))
            when (val st = pCfg.connectionStatus) {
                ConnectionStatus.Idle -> Unit
                ConnectionStatus.Testing -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text("লাইভ টেস্ট চলছে...", style = MaterialTheme.typography.bodySmall)
                }
                is ConnectionStatus.Connected -> {
                    Surface(
                        color = JaraSuccessGreen.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = JaraSuccessGreen, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Connected (${st.latencyMs}ms) • ${st.detail}", style = MaterialTheme.typography.bodySmall, color = JaraSuccessGreen)
                        }
                    }
                }
                is ConnectionStatus.Failed -> {
                    Surface(
                        color = JaraDangerRed.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(st.reason, style = MaterialTheme.typography.bodySmall, color = JaraDangerRed, modifier = Modifier.padding(10.dp))
                    }
                }
            }
        }

        // Android System TTS (Free Default) + Female Assistant Voice
        GlassCard {
            SectionHeader(
                title = "Android System TTS (ফ্রি, ডিফল্ট)",
                subtitle = "Google/Android ইঞ্জিন • বাংলা (bn-IN), হিন্দি (hi-IN) বা ইংরেজি (en-US) Female ভয়েস",
                icon = Icons.Rounded.RecordVoiceOver
            )
            Spacer(modifier = Modifier.height(6.dp))
            SettingToggleRow(
                title = "Female Assistant Voice (1.08x মিষ্টি পিচ)",
                subtitle = "চালু থাকলে bn-IN / hi-IN / en-US Female ভয়েস অটো-সিলেক্ট করে ও সামান্য মিষ্টি পিচ দেয়",
                checked = prefs.femaleAssistantVoice,
                onCheckedChange = onToggleFemaleAssistantVoice
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(
                    onClick = onOpenTtsSettings,
                    modifier = Modifier.weight(1f).testTag("open_system_tts_btn")
                ) { Text("System TTS") }
                OutlinedButton(
                    onClick = onInstallTtsData,
                    modifier = Modifier.weight(1f).testTag("download_tts_pack_btn")
                ) { Text("বাংলা প্যাক ডাউনলোড") }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "বাংলা ভয়েস না থাকলে System TTS বাটন দিয়ে বাংলা ভয়েস প্যাক ডাউনলোড করে নিলেই হবে।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // ElevenLabs Global & Permanent Voice Lock
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(
                    title = "ElevenLabs স্থায়ী Voice Lock",
                    subtitle = "মডেল: ${prefs.elevenLabsModel.modelId} (বাংলার জন্য Flash v2.5 ডিফল্ট)",
                    icon = Icons.Rounded.RecordVoiceOver,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = prefs.elevenLabsEnabled, onCheckedChange = onToggleElevenLabs)
            }
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(ElevenLabsModel.entries.size) { i ->
                    val m = ElevenLabsModel.entries[i]
                    FilterChip(
                        selected = prefs.elevenLabsModel == m,
                        onClick = { onSelectElevenModel(m) },
                        label = { Text(m.label) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = globalPrimary,
                onValueChange = { globalPrimary = it },
                label = { Text("Global Primary ElevenLabs Key") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = globalSecondary,
                onValueChange = { globalSecondary = it },
                label = { Text("Global Secondary ElevenLabs Key") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = { onSaveElevenGlobalKeys(globalPrimary, globalSecondary) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("গ্লোবাল Keys সেভ করুন") }
            Spacer(modifier = Modifier.height(6.dp))
            FilledTonalButton(
                onClick = {
                    if (globalPrimary.isNotBlank() || globalSecondary.isNotBlank()) {
                        onSaveElevenGlobalKeys(globalPrimary, globalSecondary)
                    }
                    onCheckElevenQuota()
                },
                enabled = !elevenQuotaChecking,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("check_eleven_quota_btn")
            ) {
                if (elevenQuotaChecking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("ক্রেডিট চেক হচ্ছে...")
                } else {
                    Text("লাইভ ক্রেডিট / Quota চেক করুন")
                }
            }
            if (elevenQuotaList.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    elevenQuotaList.forEach { q ->
                        val isHealthy = !q.isError && q.remaining > 0
                        val bgColor = if (isHealthy) JaraSuccessGreen.copy(alpha = 0.14f) else JaraDangerRed.copy(alpha = 0.14f)
                        val fgColor = if (isHealthy) JaraSuccessGreen else JaraDangerRed
                        Surface(
                            color = bgColor,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (q.isError) {
                                    "Key #${q.keyIndex} (${q.maskedKey}): ${q.errorText}"
                                } else {
                                    "Key #${q.keyIndex} (${q.maskedKey}): ${q.remaining} / ${q.limit} বাকি • tier: ${q.tier}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = fgColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Key-এর ক্রেডিট শেষ হলে চ্যাট/কলে অটোমেটিক পরের Key বা Google/ডিভাইস ভয়েসে সুইচ হবে।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Character Voice Lock & Personality Prompt Editor
        GlassCard {
            Text("ক্যারেক্টার ভয়েস লক ও প্রম্পট এডিটর", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(CharacterId.entries.size) { i ->
                    val cid = CharacterId.entries[i]
                    FilterChip(selected = selectedChar == cid, onClick = { selectedChar = cid }, label = { Text(cid.displayName) })
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = charKey,
                onValueChange = { charKey = it },
                label = { Text("${selectedChar.displayName}-এর আলাদা ElevenLabs Key") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = charVoiceInput,
                onValueChange = { charVoiceInput = it },
                label = { Text("Voice ID বা ElevenLabs লিঙ্ক পেস্ট করুন") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("eleven_voice_id_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        if (globalPrimary.isNotBlank() || globalSecondary.isNotBlank()) {
                            onSaveElevenGlobalKeys(globalPrimary, globalSecondary)
                        }
                        if (charKey.isNotBlank()) onSaveCharElevenKey(selectedChar, charKey)
                        onResolveAndLockVoice(selectedChar, charVoiceInput)
                    },
                    modifier = Modifier.weight(1f).testTag("verify_lock_voice_btn")
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("যাচাই ও স্থায়ী লক")
                }
                if (cCfg.lockedElevenVoiceId.isNotBlank()) {
                    IconButton(onClick = { onUnlockVoice(selectedChar) }) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = "লক খুলুন")
                    }
                }
            }

            if (cCfg.lockedElevenVoiceId.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill("Locked: ${cCfg.lockedElevenVoiceName.ifBlank { cCfg.lockedElevenVoiceId }}", isPositive = true)
                    FilledTonalButton(
                        onClick = { onTestElevenLabsVoice(selectedChar) },
                        modifier = Modifier.testTag("test_eleven_voice_btn")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Test")
                    }
                }
            }

            when (val lookup = voiceLookupStates[selectedChar]) {
                VoiceLookupState.Searching -> Text("সব Key ও shared library খুঁজে দেখা হচ্ছে...", style = MaterialTheme.typography.bodySmall)
                is VoiceLookupState.Verified -> Text("✔ ${lookup.voiceName} (${lookup.sourceLabel})", color = JaraSuccessGreen, style = MaterialTheme.typography.bodySmall)
                is VoiceLookupState.Error -> Text(lookup.message, color = JaraDangerRed, style = MaterialTheme.typography.bodySmall)
                else -> Unit
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("ইমোশন ডাইনামিক্স", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(VoiceEmotion.entries.size) { i ->
                    val em = VoiceEmotion.entries[i]
                    FilterChip(selected = charEmotion == em, onClick = { charEmotion = em }, label = { Text(em.labelBn) })
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = charPreset,
                onValueChange = { charPreset = it },
                label = { Text("Personality Preset") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = charPrompt,
                onValueChange = { charPrompt = it },
                label = { Text("Custom System Prompt") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = { onSaveCharacterPrompt(selectedChar, charPreset, charPrompt, charGoogleVoice, charEmotion) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("${selectedChar.displayName} প্রোফাইল সেভ করুন")
            }
        }

        // Google Gemini Studio AI Voices (13 prebuilt voices + model switcher)
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(
                    title = "Google AI স্টুডিও ভয়েস (১৩টি)",
                    subtitle = "${prefs.googleTtsModel.modelId} • অটো-ফেইলওভার ও ডিস্ক ক্যাশ",
                    icon = Icons.Rounded.RecordVoiceOver,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = prefs.useGoogleAiTts,
                    onCheckedChange = onToggleGoogleAiTts,
                    modifier = Modifier.testTag("toggle_google_ai_tts")
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text("Google ভয়েস মডেল বেছে নিন", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(4.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(GoogleTtsModel.entries.size) { i ->
                    val model = GoogleTtsModel.entries[i]
                    FilterChip(
                        selected = prefs.googleTtsModel == model,
                        onClick = { onSelectGoogleTtsModel(model) },
                        label = { Text(model.label) },
                        modifier = Modifier.testTag("google_tts_model_${model.name.lowercase()}")
                    )
                }
            }
            Text(
                text = prefs.googleTtsModel.badgeBn,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            SettingToggleRow(
                title = "আল্ট্রা-ফাস্ট ভয়েস রেসপন্স মোড",
                subtitle = "Flash-Lite + প্রথম বাক্য থেকেই তাৎক্ষণিক কথা বলা শুরু (ক্যাশড প্লেব্যাক <15ms)",
                checked = prefs.fastVoiceMode,
                onCheckedChange = onToggleFastVoiceMode
            )
            Spacer(modifier = Modifier.height(6.dp))
            StatusPill(
                text = "${selectedChar.displayName} → $charGoogleVoice",
                isPositive = true
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text("মেয়েদের কণ্ঠ (Female • ৭টি)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(6.dp))
            GoogleVoiceCatalog.femaleVoices.forEach { preset ->
                VoicePresetRow(
                    preset = preset,
                    isSelected = charGoogleVoice == preset.id,
                    onSelect = {
                        charGoogleVoice = preset.id
                        onAssignGoogleVoice(selectedChar, preset.id)
                    },
                    onTest = { onTestGoogleVoice(preset.id, charEmotion) }
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text("ছেলেদের কণ্ঠ (Male • ৬টি)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
            Spacer(modifier = Modifier.height(6.dp))
            GoogleVoiceCatalog.maleVoices.forEach { preset ->
                VoicePresetRow(
                    preset = preset,
                    isSelected = charGoogleVoice == preset.id,
                    onSelect = {
                        charGoogleVoice = preset.id
                        onAssignGoogleVoice(selectedChar, preset.id)
                    },
                    onTest = { onTestGoogleVoice(preset.id, charEmotion) }
                )
            }
        }
    }
}

@Composable
private fun VoicePresetRow(
    preset: com.example.core.model.GoogleVoicePreset,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onTest: () -> Unit
) {
    val tokens = LocalJaraTokens.current
    Surface(
        onClick = onSelect,
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else tokens.glassSurface,
        border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else tokens.cardBorder),
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(preset.displayName, style = MaterialTheme.typography.titleSmall)
                Text(preset.toneTagBn, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalButton(onClick = onTest) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Test")
            }
        }
    }
}

@Composable
private fun ThemeAndExperienceSection(
    prefs: JaraPrefsSnapshot,
    onSetDarkMode: (String) -> Unit,
    onSetAutoTimeTheme: (Boolean) -> Unit,
    onSetLockScreenMode: (Boolean) -> Unit,
    onSetWakeWord: (Boolean) -> Unit,
    onSetAutoSpeak: (Boolean) -> Unit,
    onSetSilentMute: (Boolean) -> Unit,
    onOpenLockPreview: () -> Unit
) {
    GlassCard {
        SectionHeader("থিম ও অভিজ্ঞতা", "ডার্ক/লাইট, লক-স্ক্রিন ও ওয়েক-ওয়ার্ড", Icons.Rounded.Palette)
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("AUTO" to "অটো", "DARK" to "ডার্ক", "LIGHT" to "লাইট").forEach { (code, label) ->
                FilterChip(selected = prefs.darkModeOverride == code, onClick = { onSetDarkMode(code) }, label = { Text(label) })
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        SettingToggleRow("টাইম ও মুড-বেসড অটো থিম", "সকালে লাইট, রাতে ডার্ক/অ্যামোলেড", prefs.autoTimeMoodTheme, onSetAutoTimeTheme)
        SettingToggleRow("Lock Screen Assistant Mode", "লক থাকা অবস্থাতেও গ্লোয়িং কল UI দেখাবে", prefs.lockScreenModeEnabled, onSetLockScreenMode)
        OutlinedButton(onClick = onOpenLockPreview, modifier = Modifier.fillMaxWidth()) {
            Text("Lock Screen Mode প্রিভিউ দেখুন")
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Android নিরাপত্তার কারণে কোনো অ্যাপ ফোনের আসল PIN/প্যাটার্ন সেভ বা বাইপাস করতে পারে না। “আনলক করো” বললে অফিসিয়াল Fingerprint/Face/PIN প্রম্পট ও Smart/Extend Unlock সেটিংস ওপেন হবে।",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))
        SettingToggleRow("Always-On Wake-Word (অপ্ট-ইন)", "“হেই মায়া” বা “হেই জার্ভিস” সাপোর্ট (মাইক ইন্ডিকেটরসহ)", prefs.wakeWordEnabled, onSetWakeWord)
        SettingToggleRow("অটো ভয়েস রিপ্লাই", "AI-এর উত্তর সাথে সাথে পড়ে শোনাবে", prefs.autoSpeakReplies, onSetAutoSpeak)
        SettingToggleRow("নীরব লিসেনিং (বিপ মিউট)", "মাইক চালুর সময় টু-টু শব্দ মিউট ও পরে রিস্টোর", prefs.silentBeepMute, onSetSilentMute)
    }
}

@Composable
private fun SmartToolsSection(
    accessibilityConnected: Boolean,
    notificationConnected: Boolean,
    recentNotifications: List<CapturedNotification>,
    overlayRunning: Boolean,
    onToggleFloatingBubble: (Boolean) -> Unit,
    onRunAccessibilityAction: (String) -> Unit,
    onReplyNotification: (String, String) -> Unit,
    onRefreshNotifications: () -> Unit,
    onRefreshAppCache: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit
) {
    var quickReplyText by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassCard {
            SectionHeader("Accessibility ও Full-Phone Control", "স্ক্রিন পড়া, স্ক্রিনশট, স্ক্রল, লং-প্রেস ও ব্যাকগ্রাউন্ড কন্ট্রোল", Icons.Rounded.AccessibilityNew)
            Spacer(modifier = Modifier.height(8.dp))
            StatusPill(if (accessibilityConnected) "Connected" else "Permission Off", accessibilityConnected)
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { onRunAccessibilityAction("BACK") }, modifier = Modifier.weight(1f)) { Text("Back") }
                OutlinedButton(onClick = { onRunAccessibilityAction("HOME") }, modifier = Modifier.weight(1f)) { Text("Home") }
                OutlinedButton(onClick = { onRunAccessibilityAction("RECENTS") }, modifier = Modifier.weight(1f)) { Text("Recents") }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { onRunAccessibilityAction("SCREENSHOT") }, modifier = Modifier.weight(1f)) { Text("স্ক্রিনশট") }
                OutlinedButton(onClick = { onRunAccessibilityAction("SCROLL_DOWN") }, modifier = Modifier.weight(1f)) { Text("স্ক্রল ↓") }
                OutlinedButton(onClick = { onRunAccessibilityAction("SCROLL_UP") }, modifier = Modifier.weight(1f)) { Text("স্ক্রল ↑") }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalButton(onClick = { onRunAccessibilityAction("READ") }, modifier = Modifier.weight(1f)) { Text("স্ক্রিন পড়ো") }
                Button(onClick = onOpenAccessibilitySettings, modifier = Modifier.weight(1f)) { Text("সেটিংস") }
            }
            Spacer(modifier = Modifier.height(10.dp))
            SettingToggleRow("Floating AI Bubble (Overlay)", "অ্যাপ কেটে দিলেও ব্যাকগ্রাউন্ডে ভাসমান থাকবে", overlayRunning, onToggleFloatingBubble)
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(onClick = onOpenBatterySettings, modifier = Modifier.fillMaxWidth()) {
                Text("ব্যাকগ্রাউন্ড চালু রাখতে Battery Unrestricted করুন")
            }
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(onClick = onRefreshAppCache, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("ইন-মেমোরি অ্যাপ ক্যাশ রিফ্রেশ")
            }
        }

        GlassCard {
            SectionHeader("Notification Listener ও কুইক রিপ্লাই", "ইনকামিং মেসেজ পড়ে শোনান ও রিপ্লাই পাঠান", Icons.Rounded.NotificationsActive)
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                StatusPill(if (notificationConnected) "Active" else "Off", notificationConnected)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onRefreshNotifications) { Text("রিফ্রেশ") }
                    TextButton(onClick = onOpenNotificationSettings) { Text("সেটিংস") }
                }
            }
            if (recentNotifications.isNotEmpty()) {
                OutlinedTextField(
                    value = quickReplyText,
                    onValueChange = { quickReplyText = it },
                    label = { Text("রিপ্লাই মেসেজ লিখুন") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                recentNotifications.take(3).forEach { n ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(n.title, style = MaterialTheme.typography.titleSmall)
                            Text(n.text, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                        if (n.canReply) {
                            FilledTonalButton(onClick = {
                                onReplyNotification(n.key, quickReplyText.ifBlank { "আমি একটু পরে কল করছি।" })
                                quickReplyText = ""
                            }) { Text("Reply") }
                        }
                    }
                }
            } else {
                Text("কোনো নতুন নোটিফিকেশন এখনো ধরা পড়েনি।", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PermissionsDashboardSection(
    permissions: List<PermissionStatusItem>,
    onPermissionAction: (String) -> Unit
) {
    GlassCard {
        SectionHeader("Privacy & Permissions", "সব পারমিশনের লাইভ স্ট্যাটাস ও এক-ট্যাপ সেটিংস", Icons.Rounded.Security)
        Spacer(modifier = Modifier.height(10.dp))
        permissions.forEach { p ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(p.titleBn, style = MaterialTheme.typography.titleSmall)
                    Text(p.descriptionBn, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.width(8.dp))
                if (p.isGranted) {
                    StatusPill("ON", true)
                } else {
                    FilledTonalButton(onClick = { onPermissionAction(p.id) }) {
                        Text(p.actionLabelBn)
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsSection(diagnostics: List<DiagnosticItem>) {
    GlassCard {
        SectionHeader("System & Diagnostics", "অ্যাপ ইঞ্জিন, Keystore ও ভয়েস লক হেলথ চেক", Icons.Rounded.Memory)
        Spacer(modifier = Modifier.height(10.dp))
        diagnostics.forEach { d ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(d.titleBn, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                StatusPill(d.value, d.isHealthy)
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
