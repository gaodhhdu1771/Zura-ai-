package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.runtime.getValue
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
 * Full-screen luminous character arrival experience:
 * Phase 1 (WARNING): Current character delivers playful Bengali warning.
 * Phase 2 (ARRIVING): Breathing volumetric glow backdrop, multi-layer pulsing Orb, name & greeting.
 * Phase 3 (LISTENING_READY): Unlocked immediately AFTER greeting completes.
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
    val glowAnim = rememberInfiniteTransition(label = "arrival_glow")
    val auraAlpha by glowAnim.animateFloat(
        initialValue = 0.24f,
        targetValue = 0.44f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "arrival_aura_alpha"
    )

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
                            activeChar.primaryColor.copy(alpha = auraAlpha),
                            activeChar.secondaryColor.copy(alpha = auraAlpha * 0.65f),
                            Color(0xF6040611)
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
                    color = activeChar.primaryColor.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, activeChar.primaryColor.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = when (arrivalState.phase) {
                            ArrivalPhase.WARNING -> "${arrivalState.fromCharacter.displayName} • সতর্কবার্তা"
                            ArrivalPhase.ARRIVING -> "সংযোগ স্থাপন হচ্ছে..."
                            ArrivalPhase.LISTENING_READY -> "গ্রিটিং সম্পন্ন • মাইক চালু"
                            ArrivalPhase.NONE -> ""
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 7.dp)
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                JaraOrb(
                    primaryColor = activeChar.primaryColor,
                    secondaryColor = activeChar.secondaryColor,
                    isPulsingFast = arrivalState.phase == ArrivalPhase.ARRIVING || arrivalState.phase == ArrivalPhase.LISTENING_READY,
                    ringCount = 5,
                    modifier = Modifier.size(278.dp)
                )

                Spacer(modifier = Modifier.height(20.dp))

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
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xCC0D1328),
                    border = BorderStroke(1.dp, activeChar.primaryColor.copy(alpha = 0.42f)),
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

                Spacer(modifier = Modifier.height(26.dp))

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = activeChar.primaryColor.copy(alpha = 0.28f),
                        contentColor = Color.White
                    ),
                    border = BorderStroke(1.dp, activeChar.primaryColor.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("arrival_skip_button")
                ) {
                    Text(
                        text = if (arrivalState.greetingCompleted) "কথা বলুন" else "এগিয়ে যান"
                    )
                }
            }
        }
    }
}
