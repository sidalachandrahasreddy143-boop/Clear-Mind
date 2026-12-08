package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.config.BridgeConfig
import com.example.config.BridgeLanguage
import com.example.config.ClarityMode
import com.example.media.AttachmentValidator
import com.example.model.AudioAttachment
import com.example.model.CameraUiState
import com.example.model.DocumentAttachment
import com.example.model.ImageAttachment
import com.example.model.RecordingUiState
import com.example.ui.BridgeUiState
import com.example.ui.theme.LocalBridgeColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BridgeInputCard(
    uiState: BridgeUiState,
    isSubmitting: Boolean,
    canTakeCameraPhoto: Boolean,
    onModeSelected: (ClarityMode) -> Unit,
    onTextChanged: (String) -> Unit,
    onAddPhotoClick: () -> Unit,
    onTakePhotoClick: () -> Unit,
    onRemovePhotoClick: () -> Unit,
    onAddDocumentClick: () -> Unit,
    onRemoveDocumentClick: () -> Unit,
    onPickAudioClick: () -> Unit,
    onRecordVoiceClick: () -> Unit,
    onStopVoiceClick: () -> Unit,
    onRemoveAudioClick: () -> Unit,
    onOpenAppSettingsClick: () -> Unit,
    onLanguageSelected: (BridgeLanguage) -> Unit,
    onToggleSearchGrounding: (Boolean) -> Unit,
    onSubmitClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bridgeColors = LocalBridgeColors.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(1.2.dp, bridgeColors.cardBorder, MaterialTheme.shapes.large)
            .testTag("input_card"),
        shape = MaterialTheme.shapes.large,
        color = bridgeColors.translucentCard,
        tonalElevation = 1.dp,
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = BridgeConfig.Labels.INPUT_HEADING,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )

            // Mode selector pills
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Assistant mode",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ClarityMode.entries.forEach { mode ->
                        val selected = uiState.selectedMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { if (!isSubmitting) onModeSelected(mode) },
                            enabled = !isSubmitting,
                            label = {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = Color.White,
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = !isSubmitting,
                                selected = selected,
                                borderColor = bridgeColors.cardBorder,
                                selectedBorderColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("mode_chip_${mode.wireValue}")
                        )
                    }
                }
                Text(
                    text = uiState.selectedMode.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Multiline situation / question field with live counter
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val placeholderText = when (uiState.selectedMode) {
                    ClarityMode.CLARITY -> "Describe a situation, paste text from a confusing notice, or ask a question\u2026"
                    ClarityMode.DECISION -> "Describe your options, trade-offs, or criteria to sort, score (0\u2013100), and decide\u2026"
                    ClarityMode.DOCUMENT -> "Attach a PDF, Word, Excel, PowerPoint, or text file below and add any question\u2026"
                    ClarityMode.TRANSCRIPTION -> "Record a voice note or pick an audio file to transcribe and summarize\u2026"
                }

                OutlinedTextField(
                    value = uiState.inputText,
                    onValueChange = onTextChanged,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("situation_input"),
                    enabled = !isSubmitting,
                    minLines = 4,
                    maxLines = 8,
                    placeholder = {
                        Text(
                            text = placeholderText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyLarge,
                    shape = MaterialTheme.shapes.medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = bridgeColors.cardBorder,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Photos up to 10 MB \u2022 Docs (PDF/Office) 15 MB \u2022 Voice up to 2 min",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${uiState.inputText.length} / ${BridgeConfig.MAX_TEXT_LENGTH}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (uiState.inputText.length >= BridgeConfig.MAX_TEXT_LENGTH) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.testTag("character_counter")
                    )
                }
            }

            // Photo, Document & Voice attachment controls
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onAddPhotoClick,
                    enabled = !isSubmitting,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("add_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AddPhotoAlternate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (uiState.imageAttachment != null) "Change photo" else "Add a photo"
                    )
                }

                if (canTakeCameraPhoto) {
                    OutlinedButton(
                        onClick = onTakePhotoClick,
                        enabled = !isSubmitting,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("take_photo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CameraAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = "Take photo")
                    }
                }

                OutlinedButton(
                    onClick = onAddDocumentClick,
                    enabled = !isSubmitting,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("add_document_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AttachFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (uiState.documentAttachment != null) "Change doc" else "Attach PDF/Doc"
                    )
                }

                OutlinedButton(
                    onClick = onPickAudioClick,
                    enabled = !isSubmitting,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("pick_audio_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AudioFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "Audio file")
                }

                val isRecording = uiState.recordingState is RecordingUiState.Recording
                if (isRecording) {
                    Button(
                        onClick = onStopVoiceClick,
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("stop_voice_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = "Stop recording")
                    }
                } else {
                    OutlinedButton(
                        onClick = onRecordVoiceClick,
                        enabled = !isSubmitting,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("record_voice_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Mic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (uiState.audioAttachment != null) {
                                "Re-record voice note"
                            } else {
                                "Record voice"
                            }
                        )
                    }
                }
            }

            // Recording state banner
            RecordingStatusBanner(
                recordingState = uiState.recordingState,
                onOpenAppSettingsClick = onOpenAppSettingsClick
            )

            // Camera state banner
            CameraStatusBanner(
                cameraState = uiState.cameraState,
                onRetryCameraClick = onTakePhotoClick,
                onOpenAppSettingsClick = onOpenAppSettingsClick
            )

            // Attached Photo preview
            AnimatedVisibility(visible = uiState.imageAttachment != null) {
                uiState.imageAttachment?.let { image ->
                    AttachedPhotoRow(
                        image = image,
                        enabled = !isSubmitting,
                        onRemove = onRemovePhotoClick
                    )
                }
            }

            // Attached Document preview
            AnimatedVisibility(visible = uiState.documentAttachment != null) {
                uiState.documentAttachment?.let { doc ->
                    AttachedDocumentRow(
                        document = doc,
                        enabled = !isSubmitting,
                        onRemove = onRemoveDocumentClick
                    )
                }
            }

            // Attached Audio preview
            AnimatedVisibility(visible = uiState.audioAttachment != null) {
                uiState.audioAttachment?.let { audio ->
                    AttachedAudioRow(
                        audio = audio,
                        enabled = !isSubmitting,
                        onRemove = onRemoveAudioClick
                    )
                }
            }

            // Google Search Grounding toggle
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, bridgeColors.cardBorder, MaterialTheme.shapes.small)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.TravelExplore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Google Search grounding",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Verify live facts and attach web citations",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = uiState.useSearchGrounding,
                        onCheckedChange = { if (!isSubmitting) onToggleSearchGrounding(it) },
                        enabled = !isSubmitting,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("clarity_search_grounding_switch")
                    )
                }
            }

            // Response language selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Response language",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BridgeLanguage.entries.forEach { language ->
                        val selected = uiState.selectedLanguage == language
                        FilterChip(
                            selected = selected,
                            onClick = { if (!isSubmitting) onLanguageSelected(language) },
                            enabled = !isSubmitting,
                            label = {
                                Text(
                                    text = if (language == BridgeLanguage.ENGLISH) {
                                        language.displayName
                                    } else {
                                        "${language.displayName} \u00b7 ${language.nativeLabel}"
                                    },
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("language_chip_${language.name.lowercase()}")
                        )
                    }
                }
            }

            // Validation feedback
            AnimatedVisibility(visible = !uiState.validationError.isNullOrBlank()) {
                uiState.validationError?.let { errorMessage ->
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { liveRegion = LiveRegionMode.Polite }
                            .testTag("input_validation_error")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            // Eye-catching Strawberry Gradient Primary Submit CTA
            val ctaLabel = when (uiState.selectedMode) {
                ClarityMode.CLARITY -> BridgeConfig.Labels.PRIMARY_CTA
                ClarityMode.DECISION -> "Score & decide"
                ClarityMode.DOCUMENT -> "Analyze document"
                ClarityMode.TRANSCRIPTION -> "Transcribe & summarize"
            }

            Button(
                onClick = onSubmitClick,
                enabled = !isSubmitting,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    contentColor = Color.White,
                    disabledContainerColor = Color.Transparent,
                    disabledContentColor = Color.White.copy(alpha = 0.8f)
                ),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(bridgeColors.strawberryGradient)
                    .testTag("find_clarity_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 20.dp)
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Finding clarity\u2026",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = ctaLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }
            }

            // Brief privacy notice
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(14.dp)
                )
                Text(
                    text = "Submitted inputs are sent to Google Gemini via Firebase AI Logic. Completed clarity results sync privately to your Firestore history.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun RecordingStatusBanner(
    recordingState: RecordingUiState,
    onOpenAppSettingsClick: () -> Unit
) {
    when (recordingState) {
        RecordingUiState.Idle -> Unit
        is RecordingUiState.Recording -> {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("recording_active_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error)
                        )
                        Text(
                            text = "Recording voice note",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    Text(
                        text = "${formatDuration(recordingState.elapsedMs)} / 02:00",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
        is RecordingUiState.PermissionDenied -> {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("recording_permission_banner")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Microphone access is blocked",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Text(
                        text = if (recordingState.permanentlyDenied) {
                            "Android blocked microphone prompts for ClearMind. To record a voice note, open App Settings > Permissions > Microphone and choose Allow."
                        } else {
                            "ClearMind needs microphone access to record your voice note. Tap Record voice again to grant permission, or enable it in App Settings."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    TextButton(
                        onClick = onOpenAppSettingsClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("open_app_settings_button")
                    ) {
                        Text(text = "Open App Settings")
                    }
                }
            }
        }
        is RecordingUiState.Unavailable -> {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("recording_unavailable_banner")
            ) {
                Text(
                    text = recordingState.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
        is RecordingUiState.Error -> {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("recording_error_banner")
            ) {
                Text(
                    text = recordingState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

@Composable
fun CameraStatusBanner(
    cameraState: CameraUiState,
    onRetryCameraClick: () -> Unit,
    onOpenAppSettingsClick: () -> Unit
) {
    when (cameraState) {
        CameraUiState.Idle -> Unit
        is CameraUiState.PermissionDenied -> {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("camera_permission_banner")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Camera access needed",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Text(
                        text = if (cameraState.permanentlyDenied) {
                            "Android blocked camera prompts for ClearMind. Open App Settings > Permissions > Camera and choose Allow to snap photos."
                        } else {
                            "ClearMind needs camera permission to photograph documents or situations directly. Tap Try again to grant access, or pick a photo from your gallery."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!cameraState.permanentlyDenied) {
                            TextButton(
                                onClick = onRetryCameraClick,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("camera_retry_permission_button")
                            ) {
                                Text(text = "Try again")
                            }
                        }
                        TextButton(
                            onClick = onOpenAppSettingsClick,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("camera_open_settings_button")
                        ) {
                            Text(text = "Open App Settings")
                        }
                    }
                }
            }
        }
        is CameraUiState.Unavailable -> {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("camera_unavailable_banner")
            ) {
                Text(
                    text = cameraState.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

@Composable
private fun AttachedPhotoRow(
    image: ImageAttachment,
    enabled: Boolean,
    onRemove: () -> Unit
) {
    val bridgeColors = LocalBridgeColors.current
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, bridgeColors.cardBorder, MaterialTheme.shapes.small)
            .testTag("attached_photo_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                bitmap = image.bitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.cd_selected_photo),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = image.fileName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${AttachmentValidator.formatFileSize(image.sizeBytes)} \u2022 ${image.mimeType}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onRemove,
                enabled = enabled,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("remove_photo_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.cd_remove_photo),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AttachedDocumentRow(
    document: DocumentAttachment,
    enabled: Boolean,
    onRemove: () -> Unit
) {
    val bridgeColors = LocalBridgeColors.current
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, bridgeColors.cardBorder, MaterialTheme.shapes.small)
            .testTag("attached_document_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = document.fileName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${AttachmentValidator.formatFileSize(document.sizeBytes)} \u2022 Ready for analysis",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onRemove,
                enabled = enabled,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("remove_document_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.cd_remove_document),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AttachedAudioRow(
    audio: AudioAttachment,
    enabled: Boolean,
    onRemove: () -> Unit
) {
    val bridgeColors = LocalBridgeColors.current
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, bridgeColors.cardBorder, MaterialTheme.shapes.small)
            .testTag("attached_audio_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = audio.fileName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val durationLabel = if (audio.durationMs > 0L) {
                    "${formatDuration(audio.durationMs)} \u2022 "
                } else {
                    ""
                }
                Text(
                    text = "$durationLabel${AttachmentValidator.formatFileSize(audio.sizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onRemove,
                enabled = enabled,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("remove_audio_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.cd_remove_audio),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

fun formatDuration(elapsedMs: Long): String {
    val totalSeconds = (elapsedMs / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
