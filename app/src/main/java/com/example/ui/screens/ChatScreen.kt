package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.data.local.ChatMessageEntity
import com.example.core.model.AutonomousTaskState
import com.example.core.model.CharacterId
import com.example.core.model.GoogleVoiceCatalog
import com.example.core.model.VoiceEmotion
import com.example.ui.components.AutonomousProgressCard
import com.example.ui.theme.LocalJaraTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    activeCharacter: CharacterId,
    activeEmotion: VoiceEmotion,
    selectedGoogleVoice: String,
    activeVoiceSource: String,
    messages: List<ChatMessageEntity>,
    isGenerating: Boolean,
    streamingReply: String,
    isListening: Boolean,
    partialTranscript: String,
    chatError: String?,
    autonomousTask: AutonomousTaskState?,
    onSelectCharacter: (CharacterId) -> Unit,
    onSelectEmotion: (VoiceEmotion) -> Unit,
    onSelectGoogleVoice: (String) -> Unit,
    onTestGoogleVoice: (String) -> Unit,
    onSendMessage: (String, Uri?) -> Unit,
    onStartVoice: () -> Unit,
    onStopVoice: () -> Unit,
    onSpeakMessage: (CharacterId, String) -> Unit,
    onSaveMessageFile: (String, String) -> Unit,
    onShareMessage: (String, String) -> Unit,
    onClearChat: () -> Unit,
    onDismissError: () -> Unit,
    onSaveTask: (AutonomousTaskState) -> Unit,
    onShareTask: (AutonomousTaskState) -> Unit
) {
    val tokens = LocalJaraTokens.current
    val charMessages = remember(messages, activeCharacter) {
        messages.filter { it.characterId == activeCharacter.name }
    }
    var inputText by remember { mutableStateOf("") }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var showVoicePickerSheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) selectedImageUri = uri
    }

    LaunchedEffect(charMessages.size, streamingReply.length) {
        if (charMessages.isNotEmpty() || streamingReply.isNotBlank()) {
            val target = (charMessages.size + if (streamingReply.isNotBlank()) 1 else 0).coerceAtLeast(0)
            if (target > 0) listState.animateScrollToItem(target - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Character switcher & clear bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(CharacterId.entries, key = { it.name }) { charId ->
                    val active = charId == activeCharacter
                    Surface(
                        onClick = { onSelectCharacter(charId) },
                        shape = RoundedCornerShape(50),
                        color = if (active) charId.primaryColor.copy(alpha = 0.22f) else tokens.glassSurface,
                        border = BorderStroke(1.dp, if (active) charId.primaryColor else tokens.cardBorder),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        ) {
                            Text(
                                text = charId.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) charId.primaryColor else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
            IconButton(
                onClick = { showVoicePickerSheet = true },
                modifier = Modifier.testTag("chat_voice_picker_button")
            ) {
                Icon(
                    Icons.Rounded.RecordVoiceOver,
                    contentDescription = "Google ভয়েস বাছাই ($selectedGoogleVoice)",
                    tint = activeCharacter.primaryColor
                )
            }
            IconButton(
                onClick = onClearChat,
                modifier = Modifier.testTag("chat_clear_button")
            ) {
                Icon(Icons.Rounded.DeleteSweep, contentDescription = "চ্যাট পরিষ্কার করুন")
            }
        }

        if (activeVoiceSource.isNotBlank()) {
            Text(
                text = "ভয়েস ইঞ্জিন: $activeVoiceSource • ইমোশন: ${activeEmotion.labelBn}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            )
        }

        // Quick 1-tap Emotion Selector Bar
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(VoiceEmotion.entries, key = { it.name }) { emotion ->
                FilterChip(
                    selected = emotion == activeEmotion,
                    onClick = { onSelectEmotion(emotion) },
                    label = { Text(emotion.labelBn, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("chat_emotion_${emotion.name.lowercase()}")
                )
            }
        }

        if (autonomousTask != null) {
            AutonomousProgressCard(
                task = autonomousTask,
                onSave = onSaveTask,
                onShare = onShareTask,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }

        if (!chatError.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = chatError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    AssistChip(onClick = onDismissError, label = { Text("ঠিক আছে") })
                }
            }
        }

        // Messages List
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (charMessages.isEmpty() && streamingReply.isBlank()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = activeCharacter.primaryColor,
                            modifier = Modifier.size(38.dp)
                        )
                        Text(
                            text = "${activeCharacter.bengaliName} (${activeCharacter.displayName})",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = activeCharacter.arrivalLine,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            items(charMessages, key = { it.id }) { msg ->
                ChatBubble(
                    message = msg,
                    character = activeCharacter,
                    onSpeak = { onSpeakMessage(activeCharacter, msg.content) },
                    onSaveFile = {
                        onSaveMessageFile(msg.generatedFileName ?: "${activeCharacter.name.lowercase()}_note.txt", msg.content)
                    },
                    onShare = { onShareMessage(activeCharacter.displayName, msg.content) }
                )
            }

            if (isGenerating || streamingReply.isNotBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = tokens.glassSurface,
                        border = BorderStroke(1.dp, activeCharacter.primaryColor.copy(alpha = 0.4f)),
                        modifier = Modifier.widthIn(max = 320.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (streamingReply.isBlank()) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = activeCharacter.primaryColor
                                )
                                Text("${activeCharacter.bengaliName} লিখছে...", style = MaterialTheme.typography.bodyMedium)
                            } else {
                                Text(streamingReply, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }

        // Attached photo preview
        if (selectedImageUri != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = selectedImageUri,
                    contentDescription = "Selected photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text("ছবি যুক্ত হয়েছে", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                AssistChip(onClick = { selectedImageUri = null }, label = { Text("বাদ দিন") })
            }
        }

        if (isListening || partialTranscript.isNotBlank()) {
            Surface(
                color = activeCharacter.primaryColor.copy(alpha = 0.16f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (partialTranscript.isNotBlank()) "🎤 $partialTranscript" else "🎤 শুনছি... (নীরব মোড)",
                    style = MaterialTheme.typography.bodySmall,
                    color = activeCharacter.primaryColor,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
        }

        if (showVoicePickerSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showVoicePickerSheet = false },
                sheetState = sheetState
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item {
                        Text(
                            text = "${activeCharacter.displayName}-এর Google ফ্রি ভয়েস",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "সব ১৩টি Google Gemini Studio ভয়েস (Auto-Failover সহ)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("মেয়েদের কণ্ঠ (Female)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    items(GoogleVoiceCatalog.femaleVoices, key = { it.id }) { preset ->
                        val selected = preset.id.equals(selectedGoogleVoice, ignoreCase = true)
                        Surface(
                            onClick = { onSelectGoogleVoice(preset.id) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else tokens.glassSurface,
                            border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else tokens.cardBorder),
                            modifier = Modifier.fillMaxWidth()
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
                                FilledTonalButton(onClick = { onTestGoogleVoice(preset.id) }) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Test")
                                }
                            }
                        }
                    }
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("ছেলেদের কণ্ঠ (Male)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                    }
                    items(GoogleVoiceCatalog.maleVoices, key = { it.id }) { preset ->
                        val selected = preset.id.equals(selectedGoogleVoice, ignoreCase = true)
                        Surface(
                            onClick = { onSelectGoogleVoice(preset.id) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else tokens.glassSurface,
                            border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else tokens.cardBorder),
                            modifier = Modifier.fillMaxWidth()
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
                                FilledTonalButton(onClick = { onTestGoogleVoice(preset.id) }) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Test")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Input Composer
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.testTag("chat_attach_photo_button")
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = "গ্যালারি থেকে ছবি দিন")
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("${activeCharacter.bengaliName}-কে লিখুন...") },
                    shape = RoundedCornerShape(24.dp),
                    maxLines = 4,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field")
                )

                Spacer(modifier = Modifier.width(6.dp))

                if (inputText.isBlank() && selectedImageUri == null) {
                    FilledIconButton(
                        onClick = { if (isListening) onStopVoice() else onStartVoice() },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = activeCharacter.primaryColor,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("chat_mic_button")
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = if (isListening) "লিসেনিং থামান" else "ভয়েস ইনপুট"
                        )
                    }
                } else {
                    FilledIconButton(
                        onClick = {
                            onSendMessage(inputText, selectedImageUri)
                            inputText = ""
                            selectedImageUri = null
                        },
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = activeCharacter.primaryColor,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("chat_send_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "পাঠান")
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessageEntity,
    character: CharacterId,
    onSpeak: () -> Unit,
    onSaveFile: () -> Unit,
    onShare: () -> Unit
) {
    val tokens = LocalJaraTokens.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (message.isUser) 20.dp else 6.dp,
                bottomEnd = if (message.isUser) 6.dp else 20.dp
            ),
            color = if (message.isUser) {
                character.primaryColor.copy(alpha = 0.22f)
            } else {
                tokens.glassSurface
            },
            border = BorderStroke(
                1.dp,
                if (message.isUser) character.primaryColor.copy(alpha = 0.48f) else tokens.cardBorder
            ),
            modifier = Modifier.widthIn(max = 325.dp)
        ) {
            Column(modifier = Modifier.padding(13.dp)) {
                if (!message.attachmentUri.isNullOrBlank()) {
                    AsyncImage(
                        model = Uri.parse(message.attachmentUri),
                        contentDescription = "Attached photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                Text(
                    text = if (message.isUser) "YOU" else character.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (message.isUser) character.primaryColor else MaterialTheme.colorScheme.secondary
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (!message.isUser) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(onClick = onSpeak) {
                            Icon(Icons.Rounded.VolumeUp, contentDescription = "পড়ে শোনান", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onSaveFile) {
                            Icon(Icons.Rounded.Save, contentDescription = "ফাইল হিসেবে সেভ করুন", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onShare) {
                            Icon(Icons.Rounded.Share, contentDescription = "শেয়ার করুন", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
