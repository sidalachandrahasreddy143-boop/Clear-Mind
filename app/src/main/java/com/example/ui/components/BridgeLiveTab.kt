package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.config.BridgeLanguage
import com.example.config.LiveVoiceMode
import com.example.model.LiveConnectionState
import com.example.model.LiveTranscriptLine
import com.example.ui.theme.LocalBridgeColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BridgeLiveTab(
    selectedMode: LiveVoiceMode,
    targetLanguage: BridgeLanguage,
    connectionState: LiveConnectionState,
    transcripts: List<LiveTranscriptLine>,
    onModeSelected: (LiveVoiceMode) -> Unit,
    onLanguageSelected: (BridgeLanguage) -> Unit,
    onStartLiveClick: () -> Unit,
    onStopLiveClick: () -> Unit,
    onOpenAppSettingsClick: () -> Unit,
    onClearTranscriptsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bridgeColors = LocalBridgeColors.current
    val isActive = connectionState is LiveConnectionState.Active
    val isConnecting = connectionState is LiveConnectionState.Connecting
    val reducedMotion = rememberPrefersReducedMotion()

    val pulseScale = if (isActive && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "live_voice_orb")
        val value by transition.animateFloat(
            initialValue = 0.94f,
            targetValue = 1.08f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "live_voice_scale"
        )
        value
    } else {
        1f
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = bridgeColors.translucentCard,
            tonalElevation = 1.dp,
            shadowElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.2.dp, bridgeColors.cardBorder, MaterialTheme.shapes.large)
                .testTag("live_control_card")
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (selectedMode == LiveVoiceMode.TRANSLATION) {
                            Icons.Outlined.Translate
                        } else {
                            Icons.Outlined.GraphicEq
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Live Voice & Interpreter",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = selectedMode.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Mode chips
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LiveVoiceMode.entries.forEach { mode ->
                        val selected = selectedMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { if (!isActive && !isConnecting) onModeSelected(mode) },
                            enabled = !isActive && !isConnecting,
                            label = { Text(text = mode.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("live_mode_${mode.name.lowercase()}")
                        )
                    }
                }

                // Language selector
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (selectedMode == LiveVoiceMode.TRANSLATION) {
                            "Translate spoken speech into"
                        } else {
                            "Spoken response language"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BridgeLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = targetLanguage == lang,
                                onClick = { if (!isActive && !isConnecting) onLanguageSelected(lang) },
                                enabled = !isActive && !isConnecting,
                                label = { Text(text = lang.displayName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }
                }

                // Visual Strawberry Voice Orb
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .padding(vertical = 8.dp)
                        .size(116.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background(
                            if (isActive) {
                                bridgeColors.strawberryGradient
                            } else {
                                bridgeColors.softBlushGradient
                            }
                        )
                        .border(2.dp, bridgeColors.cardBorder, CircleShape)
                ) {
                    if (isConnecting) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                    } else {
                        Icon(
                            imageVector = if (isActive) Icons.Outlined.GraphicEq else Icons.Outlined.Mic,
                            contentDescription = null,
                            tint = if (isActive) Color.White else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }

                Text(
                    text = when (connectionState) {
                        LiveConnectionState.Idle -> "Tap Start Live Session to talk in real time."
                        LiveConnectionState.Connecting -> "Connecting live Gemini voice session\u2026"
                        is LiveConnectionState.Active -> "Listening live \u2014 speak naturally (${connectionState.targetLanguage.displayName})"
                        is LiveConnectionState.PermissionDenied -> "Microphone access is required for live voice."
                        is LiveConnectionState.Error -> connectionState.message
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (connectionState is LiveConnectionState.Error) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )

                AnimatedVisibility(visible = connectionState is LiveConnectionState.PermissionDenied) {
                    TextButton(
                        onClick = onOpenAppSettingsClick,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(text = "Open App Settings to enable Microphone")
                    }
                }

                if (isActive || isConnecting) {
                    Button(
                        onClick = onStopLiveClick,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("live_stop_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = "End live session")
                    }
                } else {
                    Button(
                        onClick = onStartLiveClick,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Transparent,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(bridgeColors.strawberryGradient)
                            .testTag("live_start_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Mic,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Start Live Session",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        // Live transcripts log
        Surface(
            shape = MaterialTheme.shapes.large,
            color = bridgeColors.translucentCard,
            tonalElevation = 1.dp,
            shadowElevation = 3.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.2.dp, bridgeColors.cardBorder, MaterialTheme.shapes.large)
                .testTag("live_transcript_card")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Live transcript",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (transcripts.isNotEmpty()) {
                        TextButton(onClick = onClearTranscriptsClick) {
                            Text(text = "Clear")
                        }
                    }
                }

                if (transcripts.isEmpty()) {
                    Text(
                        text = "Spoken captions from you and Gemini will appear here during your live session.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    transcripts.forEach { line ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (line.speaker == "You") {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, bridgeColors.cardBorder, MaterialTheme.shapes.small)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = line.speaker,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = line.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
