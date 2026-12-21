package com.example.ui.components

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.model.CharacterId
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LockScreenOverlay(
    character: CharacterId,
    isListening: Boolean,
    audioLevel: Float = 0f,
    statusText: String,
    wakeWordActive: Boolean,
    onVoiceTap: () -> Unit,
    onFlashlightTap: () -> Unit,
    onCameraTap: () -> Unit,
    onTimerTap: () -> Unit,
    onSecureUnlockTap: () -> Unit,
    onOpenSecuritySettings: () -> Unit = {},
    onClose: () -> Unit
) {
    var timeText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val tf = SimpleDateFormat("hh:mm", Locale.getDefault())
        val df = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault())
        while (true) {
            val now = Date()
            timeText = tf.format(now)
            dateText = df.format(now)
            delay(15_000L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050712))
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_hero_aurora_orb),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = 0.45f,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xB0050712), Color(0xCC070B1A), Color(0xF5050712))
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (wakeWordActive) character.primaryColor.copy(alpha = 0.25f) else Color(0x33FFFFFF)
                ) {
                    Text(
                        text = if (wakeWordActive) "● Wake-Word Active" else "Lock Screen Mode",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("lock_overlay_close")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close lock screen mode", tint = Color.White)
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 62.sp),
                    color = Color.White
                )
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xCCFFFFFF)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                JaraOrb(
                    primaryColor = character.primaryColor,
                    secondaryColor = character.secondaryColor,
                    isPulsingFast = isListening,
                    audioLevel = audioLevel,
                    ringCount = 4,
                    modifier = Modifier.size(210.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = character.displayName,
                    style = MaterialTheme.typography.displaySmall,
                    color = Color.White
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = character.primaryColor
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // Quick-access actions allowed without unlocking
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    QuickRoundAction(Icons.Rounded.FlashlightOn, "টর্চ", onFlashlightTap)
                    QuickRoundAction(Icons.Rounded.Mic, "ভয়েস", onVoiceTap, highlightColor = character.primaryColor)
                    QuickRoundAction(Icons.Rounded.CameraAlt, "ক্যামেরা", onCameraTap)
                    QuickRoundAction(Icons.Rounded.Timer, "টাইমার", onTimerTap)
                }

                Button(
                    onClick = onSecureUnlockTap,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF0A0D1A)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("secure_unlock_button")
                ) {
                    Icon(Icons.Rounded.LockOpen, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("নিরাপদে ফোন আনলক করুন")
                }

                Text(
                    text = "নিরাপত্তার কারণে Android কোনো অ্যাপকে PIN সেভ করে নিজে থেকে লক খুলতে দেয় না — Fingerprint/Face বা অফিসিয়াল Extend Unlock ব্যবহার করুন।",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xB8FFFFFF)
                )
                TextButton(onClick = onOpenSecuritySettings) {
                    Text("Smart / Extend Unlock সেটিংস", color = character.primaryColor)
                }
            }
        }
    }
}

@Composable
private fun QuickRoundAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    highlightColor: Color = Color(0x33FFFFFF)
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = highlightColor,
            modifier = Modifier.size(56.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = Color(0xDDFFFFFF))
    }
}
