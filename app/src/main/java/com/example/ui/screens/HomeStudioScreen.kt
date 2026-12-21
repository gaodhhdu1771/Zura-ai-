package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.data.local.MacroEntity
import com.example.core.model.AutonomousTaskState
import com.example.core.model.CharacterId
import com.example.phone.CachedApp
import com.example.ui.components.AutonomousProgressCard
import com.example.ui.components.GlassCard
import com.example.ui.components.JaraOrb
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalJaraTokens

@Composable
fun HomeStudioScreen(
    activeCharacter: CharacterId,
    activeProviderLabel: String,
    isListening: Boolean,
    isSpeaking: Boolean,
    audioLevel: Float = 0f,
    wakeWordActive: Boolean,
    autonomousTask: AutonomousTaskState?,
    macros: List<MacroEntity>,
    cachedApps: List<CachedApp>,
    onSelectCharacter: (CharacterId) -> Unit,
    onStartVoice: () -> Unit,
    onStartLiveCall: () -> Unit,
    onOpenVision: () -> Unit,
    onOpenLockScreen: () -> Unit,
    onQuickAction: (String) -> Unit,
    onRunMacro: (MacroEntity) -> Unit,
    onLaunchApp: (String) -> Unit,
    onSaveTask: (AutonomousTaskState) -> Unit,
    onShareTask: (AutonomousTaskState) -> Unit,
    onGoToChat: () -> Unit
) {
    val tokens = LocalJaraTokens.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Atmospheric Hero Orb Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color(0xFF0A0F22))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_aurora_orb),
                    contentDescription = "Jara AI aurora hero background",
                    contentScale = ContentScale.Crop,
                    alpha = 0.72f,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    activeCharacter.primaryColor.copy(alpha = if (isListening || isSpeaking) 0.34f else 0.20f),
                                    activeCharacter.secondaryColor.copy(alpha = 0.14f),
                                    Color(0xD8060A18)
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "JARA AI PRO MAX",
                                style = MaterialTheme.typography.labelMedium,
                                color = activeCharacter.primaryColor
                            )
                            Text(
                                text = activeCharacter.bengaliName + " প্রস্তুত",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )
                        }
                        StatusPill(
                            text = if (wakeWordActive) "Wake ON" else "Online",
                            isPositive = true
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Box(
                        modifier = Modifier
                            .size(214.dp)
                            .clickable(onClick = onStartVoice)
                            .testTag("home_orb_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        JaraOrb(
                            primaryColor = activeCharacter.primaryColor,
                            secondaryColor = activeCharacter.secondaryColor,
                            isPulsingFast = isListening || isSpeaking,
                            audioLevel = audioLevel,
                            ringCount = 4,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Text(
                        text = when {
                            isListening -> "শুনছি... কথা বলুন"
                            isSpeaking -> "${activeCharacter.displayName} কথা বলছে..."
                            else -> "“${activeCharacter.arrivalLine}”"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xE8FFFFFF),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = activeProviderLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xAAFFFFFF)
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = onStartVoice,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = activeCharacter.primaryColor,
                                contentColor = Color(0xFF070A16)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("home_voice_button")
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ভয়েস")
                        }
                        Button(
                            onClick = onStartLiveCall,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0x33FFFFFF),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("home_live_call_button")
                        ) {
                            Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("লাইভ কল")
                        }
                    }
                }
            }
        }

        // Autonomous task progress card (when active or recently finished)
        if (autonomousTask != null) {
            item {
                AutonomousProgressCard(
                    task = autonomousTask,
                    onSave = onSaveTask,
                    onShare = onShareTask
                )
            }
        }

        // 5 AI Characters selector rail
        item {
            SectionHeader(
                title = "AI ক্যারেক্টার নির্বাচন",
                subtitle = "ট্যাপ করলে সতর্কবার্তা ও অ্যানিমেটেড অ্যারাইভাল সহ পরিবর্তন হবে"
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(CharacterId.entries, key = { it.name }) { charId ->
                    val isSelected = charId == activeCharacter
                    Surface(
                        onClick = { onSelectCharacter(charId) },
                        shape = RoundedCornerShape(20.dp),
                        color = if (isSelected) charId.primaryColor.copy(alpha = 0.22f) else tokens.glassSurface,
                        border = BorderStroke(
                            width = if (isSelected) 1.8.dp else 1.dp,
                            color = if (isSelected) charId.primaryColor else tokens.cardBorder
                        ),
                        modifier = Modifier
                            .width(138.dp)
                            .testTag("character_card_${charId.name.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .background(
                                            Brush.linearGradient(listOf(charId.primaryColor, charId.secondaryColor)),
                                            CircleShape
                                        )
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = charId.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) charId.primaryColor else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = charId.bengaliName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = charId.roleLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Quick Phone Control Grid
        item {
            SectionHeader(
                title = "কুইক ফোন কন্ট্রোল",
                subtitle = "এক ট্যাপে সিস্টেম ও স্মার্ট অ্যাকশন"
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                QuickTile(Icons.Rounded.FlashlightOn, "টর্চ", Modifier.weight(1f)) { onQuickAction("FLASHLIGHT") }
                QuickTile(Icons.Rounded.Wifi, "Wi-Fi", Modifier.weight(1f)) { onQuickAction("WIFI") }
                QuickTile(Icons.Rounded.Bluetooth, "ব্লুটুথ", Modifier.weight(1f)) { onQuickAction("BT") }
                QuickTile(Icons.Rounded.NotificationsActive, "মেসেজ", Modifier.weight(1f)) { onQuickAction("READ_NOTIFS") }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                QuickTile(Icons.Rounded.CameraAlt, "ভিশন স্ক্যান", Modifier.weight(1f), onOpenVision)
                QuickTile(Icons.Rounded.Lock, "লক মোড", Modifier.weight(1f), onOpenLockScreen)
                QuickTile(Icons.Rounded.Bolt, "চ্যাট করুন", Modifier.weight(1f), onGoToChat)
            }
        }

        // Macro Routine Shortcuts
        if (macros.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "মাল্টি-অ্যাকশন রুটিন",
                    subtitle = "এক কমান্ডে একাধিক কাজ পরপর চালান"
                )
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    macros.take(3).forEach { macro ->
                        GlassCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(macro.title, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "ট্রিগার: “${macro.triggerPhrase}”",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { onRunMacro(macro) },
                                    modifier = Modifier.testTag("home_macro_run_${macro.id}")
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Run")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Instant App Cache chips
        if (cachedApps.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "ইনস্ট্যান্ট অ্যাপ লঞ্চার",
                    subtitle = "${cachedApps.size}টি অ্যাপ মেমোরি-ক্যাশড (মিলিসেকেন্ডে ওপেন)"
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(cachedApps.take(12), key = { it.packageName }) { app ->
                        Surface(
                            onClick = { onLaunchApp(app.label) },
                            shape = RoundedCornerShape(14.dp),
                            color = tokens.glassSurface,
                            border = BorderStroke(1.dp, tokens.cardBorder),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.RocketLaunch,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = app.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun QuickTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tokens = LocalJaraTokens.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = tokens.glassSurface,
        border = BorderStroke(1.dp, tokens.cardBorder),
        modifier = modifier.height(74.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(8.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
