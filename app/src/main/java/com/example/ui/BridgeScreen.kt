package com.example.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.media.AttachmentValidationResult
import com.example.media.AttachmentValidator
import com.example.media.VoiceRecorderManager
import com.example.media.VoiceStartResult
import com.example.media.VoiceStopResult
import com.example.model.AnalysisUiState
import com.example.model.LiveConnectionState
import com.example.model.RecordingUiState
import com.example.ui.components.BridgeCameraCaptureDialog
import com.example.ui.components.BridgeChatTab
import com.example.ui.components.BridgeHeader
import com.example.ui.components.BridgeHistorySection
import com.example.ui.components.BridgeInputCard
import com.example.ui.components.BridgeIntroBanner
import com.example.ui.components.BridgeLiveTab
import com.example.ui.components.BridgeResultCard
import com.example.ui.components.BridgeSettingsSheet
import com.example.ui.components.BridgeStudioTab
import com.example.ui.components.StrawberryCreamBackdrop
import com.example.ui.theme.LocalBridgeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class MicPurpose {
    VOICE_NOTE,
    LIVE_SESSION
}

private enum class CameraTarget {
    CLARITY,
    STUDIO
}

@Composable
fun BridgeRoute(
    viewModel: BridgeViewModel,
    userDisplayName: String? = null,
    userEmail: String? = null,
    onSignOutClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val recorderManager = remember(context) { VoiceRecorderManager(context.applicationContext) }
    var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraTargetName by rememberSaveable { mutableStateOf(CameraTarget.CLARITY.name) }
    var showCameraCaptureDialog by remember { mutableStateOf(false) }
    var hasRequestedMicBefore by rememberSaveable { mutableStateOf(false) }
    var hasRequestedCameraBefore by rememberSaveable { mutableStateOf(false) }
    var pendingMicPurpose by remember { mutableStateOf(MicPurpose.VOICE_NOTE) }

    DisposableEffect(recorderManager) {
        onDispose {
            recorderManager.cancelAndRelease()
        }
    }

    LaunchedEffect(uiState.recordingState) {
        val current = uiState.recordingState
        if (current is RecordingUiState.Recording) {
            val startTime = System.currentTimeMillis() - current.elapsedMs
            while (true) {
                delay(250L)
                val elapsed = System.currentTimeMillis() - startTime
                if (elapsed >= 120_000L) {
                    when (val stopResult = recorderManager.stopRecording()) {
                        is VoiceStopResult.Recorded -> {
                            uiState.audioAttachment?.let { recorderManager.deleteFileIfExists(it.filePath) }
                            viewModel.onAudioRecorded(stopResult.attachment)
                        }
                        is VoiceStopResult.Failed -> viewModel.onAudioError(stopResult.message)
                    }
                    break
                } else {
                    viewModel.onAudioRecordingTick(elapsed)
                }
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        AttachmentValidator.loadAndValidateImage(context, uri)
                    }
                    when (result) {
                        is AttachmentValidationResult.Valid -> viewModel.onImageAttached(result.value)
                        is AttachmentValidationResult.Invalid -> viewModel.onImageValidationError(result.message)
                    }
                }
            }
        }
    )

    val studioPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        AttachmentValidator.loadAndValidateImage(context, uri)
                    }
                    when (result) {
                        is AttachmentValidationResult.Valid -> viewModel.onStudioSourceImageAttached(result.value)
                        is AttachmentValidationResult.Invalid -> viewModel.onStudioImageValidationError(result.message)
                    }
                }
            }
        }
    )

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        AttachmentValidator.loadAndValidateDocument(context, uri)
                    }
                    when (result) {
                        is AttachmentValidationResult.Valid -> viewModel.onDocumentAttached(result.value)
                        is AttachmentValidationResult.Invalid -> viewModel.onDocumentValidationError(result.message)
                    }
                }
            }
        }
    )

    val audioFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        AttachmentValidator.loadAndValidateAudioUri(context, uri)
                    }
                    when (result) {
                        is AttachmentValidationResult.Valid -> viewModel.onAudioRecorded(result.value)
                        is AttachmentValidationResult.Invalid -> viewModel.onAudioError(result.message)
                    }
                }
            }
        }
    )

    val systemCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
        onResult = { success ->
            val capturedUri = pendingCameraUriString?.let { Uri.parse(it) }
            val target = CameraTarget.entries.firstOrNull { it.name == pendingCameraTargetName }
                ?: CameraTarget.CLARITY
            pendingCameraUriString = null
            if (success && capturedUri != null) {
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        AttachmentValidator.loadAndValidateImage(context, capturedUri)
                    }
                    when (result) {
                        is AttachmentValidationResult.Valid -> {
                            when (target) {
                                CameraTarget.CLARITY -> viewModel.onImageAttached(result.value)
                                CameraTarget.STUDIO -> viewModel.onStudioSourceImageAttached(result.value)
                            }
                        }
                        is AttachmentValidationResult.Invalid -> {
                            when (target) {
                                CameraTarget.CLARITY -> viewModel.onImageValidationError(result.message)
                                CameraTarget.STUDIO -> viewModel.onStudioImageValidationError(result.message)
                            }
                        }
                    }
                }
            }
        }
    )

    fun startVoiceCapture() {
        if (uiState.liveConnectionState is LiveConnectionState.Active ||
            uiState.liveConnectionState is LiveConnectionState.Connecting
        ) {
            viewModel.stopLiveSession()
        }
        when (val started = recorderManager.startRecording()) {
            VoiceStartResult.Started -> viewModel.onAudioRecordingStarted()
            is VoiceStartResult.Unavailable -> viewModel.onAudioUnavailable(started.reason)
            is VoiceStartResult.Failed -> viewModel.onAudioError(started.message)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                when (pendingMicPurpose) {
                    MicPurpose.VOICE_NOTE -> startVoiceCapture()
                    MicPurpose.LIVE_SESSION -> viewModel.startLiveSession()
                }
            } else {
                val activity = context as? android.app.Activity
                val shouldShowRationale = activity?.let {
                    ActivityCompat.shouldShowRequestPermissionRationale(
                        it,
                        Manifest.permission.RECORD_AUDIO
                    )
                } ?: false
                val permanentlyDenied = hasRequestedMicBefore && !shouldShowRationale
                when (pendingMicPurpose) {
                    MicPurpose.VOICE_NOTE -> viewModel.onAudioPermissionDenied(permanentlyDenied)
                    MicPurpose.LIVE_SESSION -> viewModel.onLivePermissionDenied(permanentlyDenied)
                }
            }
            hasRequestedMicBefore = true
        }
    )

    val canResolveSystemCamera = remember(context) {
        val intent = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)
        intent.resolveActivity(context.packageManager) != null
    }

    val hasCameraHardware = remember(context, canResolveSystemCamera) {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) || canResolveSystemCamera
    }

    fun launchSystemCamera(target: CameraTarget) {
        val captureUri = createCameraCaptureUri(context)
        if (captureUri == null) {
            viewModel.onCameraUnavailable("Could not prepare temporary storage for camera photo.")
            return
        }
        pendingCameraTargetName = target.name
        pendingCameraUriString = captureUri.toString()
        try {
            systemCameraLauncher.launch(captureUri)
        } catch (_: ActivityNotFoundException) {
            pendingCameraUriString = null
            viewModel.onCameraUnavailable("No camera app was found on this device. Use Add a photo instead.")
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                viewModel.clearCameraState()
                showCameraCaptureDialog = true
            } else {
                val activity = context as? android.app.Activity
                val shouldShowRationale = activity?.let {
                    ActivityCompat.shouldShowRequestPermissionRationale(
                        it,
                        Manifest.permission.CAMERA
                    )
                } ?: false
                val permanentlyDenied = hasRequestedCameraBefore && !shouldShowRationale
                viewModel.onCameraPermissionDenied(permanentlyDenied)
            }
            hasRequestedCameraBefore = true
        }
    )

    fun startCameraFlow(target: CameraTarget) {
        pendingCameraTargetName = target.name
        if (!hasCameraHardware) {
            viewModel.onCameraUnavailable(
                "No camera hardware was detected on this device. Use Add a photo to pick an image instead."
            )
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.clearCameraState()
            showCameraCaptureDialog = true
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (showCameraCaptureDialog) {
        BackHandler { showCameraCaptureDialog = false }
    } else if (uiState.isSettingsOpen) {
        BackHandler { viewModel.closeSettings() }
    } else if (uiState.activeTab != BridgeTab.CLARITY) {
        BackHandler { viewModel.selectTab(BridgeTab.CLARITY) }
    }

    val openAppSettings: () -> Unit = {
        val settingsIntent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(settingsIntent)
    }

    BridgeScreen(
        uiState = uiState,
        userDisplayName = userDisplayName,
        canTakeCameraPhoto = true,
        onSelectTab = viewModel::selectTab,
        onModeSelected = viewModel::onModeSelected,
        onTextChanged = viewModel::onTextChanged,
        onAddPhotoClick = {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        },
        onTakePhotoClick = { startCameraFlow(CameraTarget.CLARITY) },
        onRemovePhotoClick = viewModel::removeImage,
        onAddDocumentClick = {
            documentPickerLauncher.launch(
                arrayOf(
                    "application/pdf",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                    "text/plain",
                    "text/csv",
                    "text/markdown"
                )
            )
        },
        onRemoveDocumentClick = viewModel::removeDocument,
        onPickAudioClick = {
            audioFilePickerLauncher.launch(arrayOf("audio/*"))
        },
        onRecordVoiceClick = {
            if (!recorderManager.hasMicrophoneHardware()) {
                viewModel.onAudioUnavailable("This device does not appear to have a microphone.")
            } else {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    startVoiceCapture()
                } else {
                    pendingMicPurpose = MicPurpose.VOICE_NOTE
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        },
        onStopVoiceClick = {
            when (val stopResult = recorderManager.stopRecording()) {
                is VoiceStopResult.Recorded -> {
                    uiState.audioAttachment?.let { recorderManager.deleteFileIfExists(it.filePath) }
                    viewModel.onAudioRecorded(stopResult.attachment)
                }
                is VoiceStopResult.Failed -> viewModel.onAudioError(stopResult.message)
            }
        },
        onRemoveAudioClick = {
            uiState.audioAttachment?.let { recorderManager.deleteFileIfExists(it.filePath) }
            viewModel.removeAudio()
        },
        onOpenAppSettingsClick = openAppSettings,
        onLanguageSelected = viewModel::onLanguageSelected,
        onToggleSearchGrounding = viewModel::onToggleSearchGrounding,
        onSubmitClick = viewModel::submitForClarity,
        onViewSampleClick = viewModel::loadSampleDemo,
        onClearResultClick = viewModel::clearResult,
        onOpenSettingsClick = viewModel::openSettings,
        onSelectHistoryRecord = viewModel::selectHistoryRecord,
        onDeleteHistoryRecord = viewModel::deleteHistoryRecord,
        // Chat
        onChatDraftChanged = viewModel::onChatDraftChanged,
        onChatTierSelected = viewModel::onChatTierSelected,
        onToggleChatSearch = viewModel::onToggleChatSearch,
        onToggleChatMaps = viewModel::onToggleChatMaps,
        onChatSendClick = viewModel::sendChatMessage,
        onClearChatClick = viewModel::clearChatHistory,
        // Studio
        onStudioPromptChanged = viewModel::onStudioPromptChanged,
        onStudioPickPhotoClick = {
            studioPhotoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        },
        onStudioTakePhotoClick = { startCameraFlow(CameraTarget.STUDIO) },
        onStudioRemovePhotoClick = viewModel::removeStudioSourceImage,
        onStudioAspectRatioSelected = viewModel::onStudioAspectRatioSelected,
        onStudioGenerateClick = viewModel::generateOrEditStudioImage,
        onStudioUseForEditClick = viewModel::useGeneratedImageForEdit,
        onStudioSendToClarityClick = viewModel::sendGeneratedImageToClarity,
        // Live
        onLiveModeSelected = viewModel::onLiveModeSelected,
        onLiveLanguageSelected = viewModel::onLiveLanguageSelected,
        onLiveStartClick = {
            if (uiState.recordingState is RecordingUiState.Recording) {
                recorderManager.cancelAndRelease()
                viewModel.onAudioCancelled()
            }
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.startLiveSession()
            } else {
                pendingMicPurpose = MicPurpose.LIVE_SESSION
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        onLiveStopClick = viewModel::stopLiveSession,
        onLiveClearTranscriptsClick = viewModel::clearLiveTranscripts,
        modifier = modifier
    )

    if (showCameraCaptureDialog) {
        val activeTarget = CameraTarget.entries.firstOrNull { it.name == pendingCameraTargetName }
            ?: CameraTarget.CLARITY
        BridgeCameraCaptureDialog(
            canUseSystemCameraFallback = canResolveSystemCamera,
            onPhotoConfirmed = { attachment ->
                when (activeTarget) {
                    CameraTarget.CLARITY -> viewModel.onImageAttached(attachment)
                    CameraTarget.STUDIO -> viewModel.onStudioSourceImageAttached(attachment)
                }
                showCameraCaptureDialog = false
            },
            onUseSystemCameraFallback = {
                showCameraCaptureDialog = false
                launchSystemCamera(activeTarget)
            },
            onDismiss = { showCameraCaptureDialog = false }
        )
    }

    if (uiState.isSettingsOpen) {
        val currentServiceInfo = remember(uiState.customApiKeyConfig) { viewModel.serviceInfo }
        BridgeSettingsSheet(
            serviceInfo = currentServiceInfo,
            userEmail = userEmail,
            customApiKeyConfig = uiState.customApiKeyConfig,
            apiKeyFeedbackError = uiState.apiKeyFeedbackError,
            apiKeyFeedbackSuccess = uiState.apiKeyFeedbackSuccess,
            onSaveCustomApiKey = viewModel::saveCustomApiKey,
            onToggleCustomApiKeyEnabled = viewModel::setCustomApiKeyEnabled,
            onClearCustomApiKey = viewModel::clearCustomApiKey,
            onDismiss = viewModel::closeSettings,
            onLoadSampleDemo = viewModel::loadSampleDemo,
            onSignOutClick = {
                viewModel.closeSettings()
                onSignOutClick()
            }
        )
    }
}

@Composable
fun BridgeScreen(
    uiState: BridgeUiState,
    userDisplayName: String?,
    canTakeCameraPhoto: Boolean,
    onSelectTab: (BridgeTab) -> Unit,
    onModeSelected: (com.example.config.ClarityMode) -> Unit,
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
    onLanguageSelected: (com.example.config.BridgeLanguage) -> Unit,
    onToggleSearchGrounding: (Boolean) -> Unit,
    onSubmitClick: () -> Unit,
    onViewSampleClick: () -> Unit,
    onClearResultClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
    onSelectHistoryRecord: (com.example.data.SavedAnalysisRecord) -> Unit,
    onDeleteHistoryRecord: (String) -> Unit,
    onChatDraftChanged: (String) -> Unit,
    onChatTierSelected: (com.example.config.ChatModelTier) -> Unit,
    onToggleChatSearch: () -> Unit,
    onToggleChatMaps: () -> Unit,
    onChatSendClick: () -> Unit,
    onClearChatClick: () -> Unit,
    onStudioPromptChanged: (String) -> Unit,
    onStudioPickPhotoClick: () -> Unit,
    onStudioTakePhotoClick: () -> Unit = {},
    onStudioRemovePhotoClick: () -> Unit,
    onStudioAspectRatioSelected: (com.example.config.StudioAspectRatio) -> Unit,
    onStudioGenerateClick: () -> Unit,
    onStudioUseForEditClick: () -> Unit,
    onStudioSendToClarityClick: () -> Unit,
    onLiveModeSelected: (com.example.config.LiveVoiceMode) -> Unit,
    onLiveLanguageSelected: (com.example.config.BridgeLanguage) -> Unit,
    onLiveStartClick: () -> Unit,
    onLiveStopClick: () -> Unit,
    onLiveClearTranscriptsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSubmitting = uiState.analysisState is AnalysisUiState.Loading
    val bridgeColors = LocalBridgeColors.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 760.dp
        val isWideTwoColumn = maxWidth >= 900.dp
        val isCompactPhone = maxWidth < 400.dp
        val horizontalPadding = if (isCompactPhone) 14.dp else 20.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        tonalElevation = 3.dp,
                        modifier = Modifier
                            .border(1.dp, bridgeColors.cardBorder)
                            .testTag("bottom_nav_bar")
                    ) {
                        BridgeTab.entries.forEach { tab ->
                            val selected = uiState.activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { onSelectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab),
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(text = tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                StrawberryCreamBackdrop()

                Row(modifier = Modifier.fillMaxSize()) {
                    if (useNavigationRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            modifier = Modifier
                                .fillMaxHeight()
                                .border(1.dp, bridgeColors.cardBorder)
                                .testTag("side_nav_rail")
                        ) {
                            Spacer(modifier = Modifier.height(16.dp))
                            BridgeTab.entries.forEach { tab ->
                                val selected = uiState.activeTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { onSelectTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab),
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(text = tab.label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                    ),
                                    modifier = Modifier.testTag("nav_rail_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 1140.dp)
                                .padding(horizontal = horizontalPadding, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            BridgeHeader(
                                userDisplayName = userDisplayName,
                                onOpenSettings = onOpenSettingsClick,
                                onLoadSample = onViewSampleClick
                            )

                            when (uiState.activeTab) {
                                BridgeTab.CLARITY -> {
                                    BridgeIntroBanner(compactLayout = !isWideTwoColumn)

                                    if (isWideTwoColumn) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            BridgeInputCard(
                                                uiState = uiState,
                                                isSubmitting = isSubmitting,
                                                canTakeCameraPhoto = canTakeCameraPhoto,
                                                onModeSelected = onModeSelected,
                                                onTextChanged = onTextChanged,
                                                onAddPhotoClick = onAddPhotoClick,
                                                onTakePhotoClick = onTakePhotoClick,
                                                onRemovePhotoClick = onRemovePhotoClick,
                                                onAddDocumentClick = onAddDocumentClick,
                                                onRemoveDocumentClick = onRemoveDocumentClick,
                                                onPickAudioClick = onPickAudioClick,
                                                onRecordVoiceClick = onRecordVoiceClick,
                                                onStopVoiceClick = onStopVoiceClick,
                                                onRemoveAudioClick = onRemoveAudioClick,
                                                onOpenAppSettingsClick = onOpenAppSettingsClick,
                                                onLanguageSelected = onLanguageSelected,
                                                onToggleSearchGrounding = onToggleSearchGrounding,
                                                onSubmitClick = onSubmitClick,
                                                modifier = Modifier.weight(1f)
                                            )

                                            Column(
                                                modifier = Modifier.weight(1.05f),
                                                verticalArrangement = Arrangement.spacedBy(16.dp)
                                            ) {
                                                BridgeResultCard(
                                                    analysisState = uiState.analysisState,
                                                    onRetryClick = onSubmitClick,
                                                    onViewSampleClick = onViewSampleClick,
                                                    onClearResultClick = onClearResultClick
                                                )

                                                BridgeHistorySection(
                                                    records = uiState.savedHistory,
                                                    historyError = uiState.historyError,
                                                    onSelectRecord = onSelectHistoryRecord,
                                                    onDeleteRecord = onDeleteHistoryRecord
                                                )
                                            }
                                        }
                                    } else {
                                        BridgeInputCard(
                                            uiState = uiState,
                                            isSubmitting = isSubmitting,
                                            canTakeCameraPhoto = canTakeCameraPhoto,
                                            onModeSelected = onModeSelected,
                                            onTextChanged = onTextChanged,
                                            onAddPhotoClick = onAddPhotoClick,
                                            onTakePhotoClick = onTakePhotoClick,
                                            onRemovePhotoClick = onRemovePhotoClick,
                                            onAddDocumentClick = onAddDocumentClick,
                                            onRemoveDocumentClick = onRemoveDocumentClick,
                                            onPickAudioClick = onPickAudioClick,
                                            onRecordVoiceClick = onRecordVoiceClick,
                                            onStopVoiceClick = onStopVoiceClick,
                                            onRemoveAudioClick = onRemoveAudioClick,
                                            onOpenAppSettingsClick = onOpenAppSettingsClick,
                                            onLanguageSelected = onLanguageSelected,
                                            onToggleSearchGrounding = onToggleSearchGrounding,
                                            onSubmitClick = onSubmitClick
                                        )

                                        BridgeResultCard(
                                            analysisState = uiState.analysisState,
                                            onRetryClick = onSubmitClick,
                                            onViewSampleClick = onViewSampleClick,
                                            onClearResultClick = onClearResultClick
                                        )

                                        BridgeHistorySection(
                                            records = uiState.savedHistory,
                                            historyError = uiState.historyError,
                                            onSelectRecord = onSelectHistoryRecord,
                                            onDeleteRecord = onDeleteHistoryRecord
                                        )
                                    }
                                }

                                BridgeTab.CHAT -> {
                                    BridgeChatTab(
                                        messages = uiState.chatMessages,
                                        draftText = uiState.chatDraft,
                                        selectedTier = uiState.chatTier,
                                        useGoogleSearch = uiState.chatUseGoogleSearch,
                                        useGoogleMaps = uiState.chatUseGoogleMaps,
                                        isSending = uiState.isChatSending,
                                        chatError = uiState.chatError,
                                        onDraftChanged = onChatDraftChanged,
                                        onTierSelected = onChatTierSelected,
                                        onToggleGoogleSearch = onToggleChatSearch,
                                        onToggleGoogleMaps = onToggleChatMaps,
                                        onSendClick = onChatSendClick,
                                        onClearChatClick = onClearChatClick
                                    )
                                }

                                BridgeTab.STUDIO -> {
                                    BridgeStudioTab(
                                        promptText = uiState.studioPrompt,
                                        sourceImage = uiState.studioSourceImage,
                                        aspectRatio = uiState.studioAspectRatio,
                                        studioState = uiState.studioState,
                                        cameraState = uiState.cameraState,
                                        onPromptChanged = onStudioPromptChanged,
                                        onPickSourceImageClick = onStudioPickPhotoClick,
                                        onTakeSourcePhotoClick = onStudioTakePhotoClick,
                                        onOpenAppSettingsClick = onOpenAppSettingsClick,
                                        onRemoveSourceImageClick = onStudioRemovePhotoClick,
                                        onAspectRatioSelected = onStudioAspectRatioSelected,
                                        onGenerateClick = onStudioGenerateClick,
                                        onUseGeneratedForEditClick = onStudioUseForEditClick,
                                        onSendToClarityClick = onStudioSendToClarityClick
                                    )
                                }

                                BridgeTab.LIVE -> {
                                    BridgeLiveTab(
                                        selectedMode = uiState.liveMode,
                                        targetLanguage = uiState.liveLanguage,
                                        connectionState = uiState.liveConnectionState,
                                        transcripts = uiState.liveTranscripts,
                                        onModeSelected = onLiveModeSelected,
                                        onLanguageSelected = onLiveLanguageSelected,
                                        onStartLiveClick = onLiveStartClick,
                                        onStopLiveClick = onLiveStopClick,
                                        onOpenAppSettingsClick = onOpenAppSettingsClick,
                                        onClearTranscriptsClick = onLiveClearTranscriptsClick
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun tabIcon(tab: BridgeTab) = when (tab) {
    BridgeTab.CLARITY -> Icons.Outlined.AutoAwesome
    BridgeTab.CHAT -> Icons.Outlined.ChatBubbleOutline
    BridgeTab.STUDIO -> Icons.Outlined.Image
    BridgeTab.LIVE -> Icons.Outlined.GraphicEq
}

private fun createCameraCaptureUri(context: Context): Uri? {
    return try {
        val dir = File(context.cacheDir, "captures").apply { mkdirs() }
        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    } catch (_: Exception) {
        null
    }
}
