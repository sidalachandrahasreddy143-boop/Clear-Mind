package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.SettingsEthernet
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.CustomApiKeyConfig
import com.example.model.BridgeServiceInfo
import com.example.ui.theme.LocalBridgeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BridgeSettingsSheet(
    serviceInfo: BridgeServiceInfo,
    userEmail: String?,
    customApiKeyConfig: CustomApiKeyConfig = CustomApiKeyConfig(),
    apiKeyFeedbackError: String? = null,
    apiKeyFeedbackSuccess: String? = null,
    onSaveCustomApiKey: (String) -> Unit = {},
    onToggleCustomApiKeyEnabled: (Boolean) -> Unit = {},
    onClearCustomApiKey: () -> Unit = {},
    onDismiss: () -> Unit,
    onLoadSampleDemo: () -> Unit,
    onSignOutClick: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        BridgeSettingsContent(
            serviceInfo = serviceInfo,
            userEmail = userEmail,
            customApiKeyConfig = customApiKeyConfig,
            apiKeyFeedbackError = apiKeyFeedbackError,
            apiKeyFeedbackSuccess = apiKeyFeedbackSuccess,
            onSaveCustomApiKey = onSaveCustomApiKey,
            onToggleCustomApiKeyEnabled = onToggleCustomApiKeyEnabled,
            onClearCustomApiKey = onClearCustomApiKey,
            onDismiss = onDismiss,
            onLoadSampleDemo = onLoadSampleDemo,
            onSignOutClick = onSignOutClick
        )
    }
}

@Composable
fun BridgeSettingsContent(
    serviceInfo: BridgeServiceInfo,
    userEmail: String?,
    customApiKeyConfig: CustomApiKeyConfig = CustomApiKeyConfig(),
    apiKeyFeedbackError: String? = null,
    apiKeyFeedbackSuccess: String? = null,
    onSaveCustomApiKey: (String) -> Unit = {},
    onToggleCustomApiKeyEnabled: (Boolean) -> Unit = {},
    onClearCustomApiKey: () -> Unit = {},
    onDismiss: () -> Unit,
    onLoadSampleDemo: () -> Unit,
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bridgeColors = LocalBridgeColors.current
    var apiKeyDraft by remember(customApiKeyConfig.apiKey) {
        mutableStateOf(customApiKeyConfig.apiKey)
    }
    var revealKey by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .testTag("settings_sheet"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Settings, Account & Privacy",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("close_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.cd_close_settings)
                )
            }
        }

        // Signed-in Google Account card
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, bridgeColors.cardBorder, MaterialTheme.shapes.medium)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccountCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Google Account & Sync",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                ConfigDetailRow(
                    label = "Account",
                    value = userEmail?.takeIf { it.isNotBlank() } ?: "Google user"
                )
                ConfigDetailRow(label = "Cloud sync", value = "Firebase Firestore (user-isolated)")

                OutlinedButton(
                    onClick = onSignOutClick,
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Logout,
                        contentDescription = stringResource(R.string.cd_sign_out),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "Sign out")
                }
            }
        }

        // Separate Personal Gemini API Key Slot
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.2.dp, bridgeColors.cardBorder, MaterialTheme.shapes.medium)
                .testTag("settings_custom_api_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Key,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Personal Gemini API Key",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (customApiKeyConfig.isActive) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier.testTag("settings_api_mode_badge")
                    ) {
                        Text(
                            text = if (customApiKeyConfig.isActive) "Personal Key" else "Built-in AI",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (customApiKeyConfig.isActive) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = "Optional: Enter your own Google AI Studio Gemini API key to route Clarity, Chat, and Image Studio requests through your personal quota. Kept strictly on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it },
                    label = { Text("Your Gemini API Key") },
                    placeholder = { Text("Paste key (e.g. AIza...)") },
                    singleLine = true,
                    visualTransformation = if (revealKey) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    trailingIcon = {
                        IconButton(
                            onClick = { revealKey = !revealKey },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("settings_toggle_key_visibility")
                        ) {
                            Icon(
                                imageVector = if (revealKey) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = if (revealKey) "Hide API key" else "Show API key"
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = bridgeColors.cardBorder,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                    ),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_custom_api_key_input")
                )

                AnimatedVisibility(visible = !apiKeyFeedbackError.isNullOrBlank()) {
                    apiKeyFeedbackError?.let { msg ->
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_api_key_error")
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = !apiKeyFeedbackSuccess.isNullOrBlank()) {
                    apiKeyFeedbackSuccess?.let { msg ->
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_api_key_success")
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }

                Button(
                    onClick = { onSaveCustomApiKey(apiKeyDraft) },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(bridgeColors.strawberryGradient)
                        .testTag("settings_save_api_key_button")
                ) {
                    Text(
                        text = if (customApiKeyConfig.hasKey) "Update & Use My Key" else "Save & Use My Key",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }

                if (customApiKeyConfig.hasKey) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Use my personal API key",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Saved: ${customApiKeyConfig.maskedPreview()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = customApiKeyConfig.isEnabled,
                            onCheckedChange = onToggleCustomApiKeyEnabled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.testTag("settings_use_custom_key_switch")
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            apiKeyDraft = ""
                            onClearCustomApiKey()
                        },
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("settings_clear_api_key_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = "Remove saved key")
                    }
                }
            }
        }

        // Connection & Configuration block
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, bridgeColors.cardBorder, MaterialTheme.shapes.medium)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SettingsEthernet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "AI Service Configuration",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                ConfigDetailRow(label = "Provider", value = serviceInfo.providerName)
                ConfigDetailRow(
                    label = "Build status",
                    value = if (serviceInfo.isConfigured) {
                        "Configured in build"
                    } else {
                        "Not initialized"
                    }
                )
                ConfigDetailRow(label = "Attestation", value = serviceInfo.attestationMechanism)
                ConfigDetailRow(label = "Primary model", value = serviceInfo.primaryModel)
                ConfigDetailRow(label = "Fallback model", value = serviceInfo.fallbackModel)
                ConfigDetailRow(
                    label = "Client API key",
                    value = if (serviceInfo.usingCustomApiKey && !serviceInfo.maskedCustomApiKey.isNullOrBlank()) {
                        "Personal (${serviceInfo.maskedCustomApiKey})"
                    } else {
                        "Not embedded (managed via App Check)"
                    }
                )

                HorizontalDivider(color = bridgeColors.cardBorder)

                Text(
                    text = if (serviceInfo.usingCustomApiKey) {
                        "Your personal Gemini API key is active for Clarity, Chat, and Image Studio requests. Live Voice sessions continue to use Firebase AI Logic."
                    } else {
                        "Configuration indicates Firebase AI Logic is wired in this build. " +
                            "It does not guarantee network reachability, App Check token acceptance, or available project quota until a request runs."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Privacy details
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, bridgeColors.cardBorder, MaterialTheme.shapes.medium)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PrivacyTip,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Privacy & Safety",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Text(
                    text = "\u2022 ClearMind sends your submitted inputs to Google Gemini only when you submit or start a live session.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "\u2022 Any personal Gemini API key you enter is stored locally on this device and never synced to Firestore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "\u2022 Saved clarity cards and chat messages are stored strictly under your private Google user ID in Firestore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        OutlinedButton(
            onClick = onLoadSampleDemo,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("settings_load_sample_button")
        ) {
            Text(text = "Preview Sample Demo card")
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun ConfigDetailRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
