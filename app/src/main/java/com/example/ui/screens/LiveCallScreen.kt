package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.model.LiveCallState
import com.example.ui.components.JaraOrb
import com.example.ui.theme.JaraDangerRed

@Composable
fun LiveCallScreen(
    callState: LiveCallState,
    partialTranscript: String,
    audioLevel: Float = 0f,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onInterrupt: () -> Unit,
    onListenNow: () -> Unit,
    onMinimize: () -> Unit,
    onEndCall: () -> Unit
) {
    val ch = callState.activeCharacter
    val listState = rememberLazyListState()
    LaunchedEffect(callState.transcript.size) {
        if (callState.transcript.isNotEmpty()) {
            listState.animateScrollToItem(callState.transcript.lastIndex)
        }
    }

    val min = callState.callDurationSec / 60
    val sec = callState.callDurationSec % 60
    val timerLabel = String.format("%02d:%02d", min, sec)

    val isVoiceActive = callState.isAiSpeaking || callState.isUserSpeaking
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050712))
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        ch.primaryColor.copy(alpha = if (isVoiceActive) (0.34f + audioLevel * 0.16f) else 0.18f),
                        ch.secondaryColor.copy(alpha = if (isVoiceActive) 0.22f else 0.11f),
                        Color(0xFF04060F)
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "LIVE VOICE CALL • $timerLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = ch.primaryColor
                    )
                    Text(
                        text = "${ch.displayName} (${ch.bengaliName})",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White
                    )
                }
                IconButton(
                    onClick = onMinimize,
                    modifier = Modifier.testTag("call_minimize_button")
                ) {
                    Icon(Icons.Rounded.CloseFullscreen, contentDescription = "মিনিমাইজ", tint = Color.White)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            JaraOrb(
                primaryColor = ch.primaryColor,
                secondaryColor = ch.secondaryColor,
                isPulsingFast = isVoiceActive,
                audioLevel = audioLevel,
                ringCount = 5,
                modifier = Modifier.size(216.dp)
            )

            Text(
                text = callState.statusTextBn,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xDDFFFFFF)
            )
            if (!callState.isMuted) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = ch.primaryColor.copy(alpha = if (callState.isUserSpeaking) 0.28f else 0.14f),
                    border = BorderStroke(1.dp, ch.primaryColor.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = when {
                            callState.isUserSpeaking && callState.isAiSpeaking -> "● বলছে ও শুনছে (কথা বললেই থামবে)"
                            callState.isUserSpeaking -> "● এখন শুনছে (বাংলা অ্যাকুস্টিক মোড)"
                            callState.isAiSpeaking -> "● লাইভ ফুল-ডুপ্লেক্স • কথা বললেই শুনবে"
                            else -> "● হ্যান্ডস-ফ্রি • সর্বদা শুনতে প্রস্তুত"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = ch.primaryColor,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
            if (partialTranscript.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "YOU: $partialTranscript",
                    style = MaterialTheme.typography.bodySmall,
                    color = ch.primaryColor
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Dual Live Transcript Panel (YOU + Character)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xB80E1428),
                border = BorderStroke(1.dp, ch.primaryColor.copy(alpha = 0.25f)),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = ch.primaryColor, modifier = Modifier.size(16.dp))
                        Text(
                            text = "ডুয়াল লাইভ ট্রান্সক্রিপ্ট",
                            style = MaterialTheme.typography.labelMedium,
                            color = ch.primaryColor
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(callState.transcript, key = { it.id }) { line ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = line.speaker,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (line.isUser) Color(0xFF7CE8FF) else ch.primaryColor
                                )
                                Text(
                                    text = line.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFFF3F6FF)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Call Controls Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CallControlCircle(
                    icon = if (callState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    label = if (callState.isMuted) "Unmute" else "Mute",
                    bgColor = if (callState.isMuted) Color(0x66FF4D67) else Color(0x33FFFFFF),
                    onClick = onToggleMute,
                    testTag = "call_mute_button"
                )
                CallControlCircle(
                    icon = if (callState.isSpeakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                    label = if (callState.isSpeakerOn) "Speaker" else "Earpiece",
                    bgColor = if (callState.isSpeakerOn) ch.primaryColor.copy(alpha = 0.35f) else Color(0x33FFFFFF),
                    onClick = onToggleSpeaker,
                    testTag = "call_speaker_button"
                )
                CallControlCircle(
                    icon = if (callState.isAiSpeaking) Icons.Rounded.Pause else Icons.Rounded.Mic,
                    label = if (callState.isAiSpeaking) "Interrupt" else "Speak",
                    bgColor = ch.primaryColor.copy(alpha = 0.45f),
                    onClick = { if (callState.isAiSpeaking) onInterrupt() else onListenNow() },
                    testTag = "call_interrupt_button"
                )
                CallControlCircle(
                    icon = Icons.Rounded.CallEnd,
                    label = "End",
                    bgColor = JaraDangerRed,
                    onClick = onEndCall,
                    testTag = "call_end_button"
                )
            }
        }
    }
}

@Composable
private fun CallControlCircle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    bgColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = bgColor,
            modifier = Modifier
                .size(58.dp)
                .testTag(testTag)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = Color(0xCCFFFFFF))
    }
}

@Composable
fun MinimizedCallBanner(
    callState: LiveCallState,
    onExpand: () -> Unit,
    onEndCall: () -> Unit
) {
    val ch = callState.activeCharacter
    val min = callState.callDurationSec / 60
    val sec = callState.callDurationSec % 60
    Surface(
        onClick = onExpand,
        color = ch.primaryColor.copy(alpha = 0.2f),
        border = BorderStroke(1.dp, ch.primaryColor.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = ch.primaryColor)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${ch.displayName} • ${String.format("%02d:%02d", min, sec)}",
                    style = MaterialTheme.typography.labelLarge
                )
            }
            IconButton(onClick = onEndCall) {
                Icon(Icons.Rounded.CallEnd, contentDescription = "End call", tint = JaraDangerRed)
            }
        }
    }
}
