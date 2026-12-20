package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.core.model.ArrivalPhase
import com.example.core.model.ArrivalState

/**
 * Full-screen clean character switch arrival experience:
 * Phase 1 (WARNING): Current character delivers playful Bengali warning.
 * Phase 2 (ARRIVING): Pure pulsing glow, concentric energy rings, big Orb, character name & greeting.
 * Phase 3 (LISTENING_READY): Only unlocked AFTER greeting speech completes.
 */
@Composable
fun ArrivalOverlay(
    arrivalState: ArrivalState,
    onDismiss: () -> Unit
) {
    val activeChar = if (arrivalState.phase == ArrivalPhase.WARNING) {
        arrivalState.fromCharacter
    } else {
        arrivalState.toCharacter
    }

    AnimatedVisibility(
        visible = arrivalState.phase != ArrivalPhase.NONE,
        enter = fadeIn() + scaleIn(initialScale = 0.94f),
        exit = fadeOut()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            activeChar.primaryColor.copy(alpha = 0.28f),
                            activeChar.secondaryColor.copy(alpha = 0.16f),
                            Color(0xF5050712)
                        )
                    )
                )
                .padding(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = activeChar.primaryColor.copy(alpha = 0.18f)
                ) {
                    Text(
                        text = when (arrivalState.phase) {
                            ArrivalPhase.WARNING -> "${arrivalState.fromCharacter.displayName} • সতর্কবার্তা"
                            ArrivalPhase.ARRIVING -> "সংযোগ স্থাপন হচ্ছে..."
                            ArrivalPhase.LISTENING_READY -> "গ্রিটিং সম্পন্ন • মাইক চালু"
                            ArrivalPhase.NONE -> ""
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = activeChar.primaryColor,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                Spacer(modifier = Modifier.height(28.dp))

                JaraOrb(
                    primaryColor = activeChar.primaryColor,
                    secondaryColor = activeChar.secondaryColor,
                    isPulsingFast = arrivalState.phase == ArrivalPhase.ARRIVING,
                    ringCount = 4,
                    modifier = Modifier.size(250.dp)
                )

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = activeChar.displayName,
                    style = MaterialTheme.typography.displayLarge,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = activeChar.roleLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = activeChar.primaryColor,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(22.dp))

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xCC11172E),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "“${arrivalState.message}”",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color(0xFFF6F8FF),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)
                    )
                }

                Spacer(modifier = Modifier.height(28.dp))

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = activeChar.primaryColor.copy(alpha = 0.22f),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("arrival_skip_button")
                ) {
                    Text(
                        text = if (arrivalState.greetingCompleted) "কথা বলুন" else "এগিয়ে যান"
                    )
                }
            }
        }
    }
}
