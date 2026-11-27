package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.StudioMessage
import com.example.data.model.StudioSession
import com.example.firebase.signOut
import com.example.localization.StudioStrings
import com.example.ui.components.AssetStudioSheet
import com.example.ui.components.MessageBubbleCard
import com.example.ui.components.MultimodalLabSheet
import com.example.ui.components.OwlEyeLogo
import com.example.ui.components.SettingsDialog
import com.example.ui.components.WebViewSandboxSheet
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedGlass
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateCarbon
import com.example.viewmodel.StreamUiState
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(
    currentUserId: String,
    strings: StudioStrings,
    isLocalOnlyMode: Boolean = false,
    onLanguageSelected: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: StudioViewModel = viewModel(
        key = "${currentUserId}_$isLocalOnlyMode",
        factory = StudioViewModel.provideFactory(currentUserId, isLocalOnlyMode, context)
    )

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val streamState by viewModel.streamState.collectAsStateWithLifecycle()
    val fallbackModel by viewModel.fallbackNoticeModel.collectAsStateWithLifecycle()
    val assets by viewModel.assets.collectAsStateWithLifecycle()
    val pendingImages by viewModel.pendingImages.collectAsStateWithLifecycle()
    val sandboxState by viewModel.sandboxState.collectAsStateWithLifecycle()
    val isRecordingMic by viewModel.isRecordingMic.collectAsStateWithLifecycle()
    val isLiveCallActive by viewModel.isLiveCallActive.collectAsStateWithLifecycle()
    val transcribedDraft by viewModel.transcribedDraft.collectAsStateWithLifecycle()
    val imageLabState by viewModel.imageLabState.collectAsStateWithLifecycle()
    val videoLabState by viewModel.videoLabState.collectAsStateWithLifecycle()
    val musicLabState by viewModel.musicLabState.collectAsStateWithLifecycle()
    val visionLabState by viewModel.visionLabState.collectAsStateWithLifecycle()
    val ttsState by viewModel.ttsState.collectAsStateWithLifecycle()
    val pendingUserMessage by viewModel.pendingUserMessage.collectAsStateWithLifecycle()
    val syncError by viewModel.syncError.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    var showAssetStudio by remember { mutableStateOf(false) }
    var showMultimodalLab by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    LaunchedEffect(syncError) {
        val err = syncError
        if (!err.isNullOrBlank()) {
            snackbarHostState.showSnackbar(err)
            viewModel.dismissSyncError()
        }
    }

    LaunchedEffect(transcribedDraft) {
        val draft = transcribedDraft
        if (!draft.isNullOrBlank()) {
            inputText = if (inputText.isBlank()) draft else "$inputText $draft"
            viewModel.consumeTranscribedDraft()
        }
    }

    LaunchedEffect(messages.size, pendingUserMessage, streamState) {
        val total = messages.size + (if (pendingUserMessage != null) 1 else 0)
        if (total > 0) {
            listState.animateScrollToItem((total - 1).coerceAtLeast(0))
        }
    }

    val photoPromptPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.attachBitmapForPrompt(context, uri)
    }

    val exportHtmlLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        val html = viewModel.consumePendingExportHtml()
        if (uri != null && html != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(viewModel.exportableHtml(html).toByteArray(Charsets.UTF_8))
                    out.flush()
                }
                scope.launch { snackbarHostState.showSnackbar(strings.savedHtmlNotice) }
            } catch (e: Exception) {
                scope.launch {
                    snackbarHostState.showSnackbar("${strings.saveFailedNotice}: ${e.localizedMessage.orEmpty()}")
                }
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.toggleMicTranscription(strings.langCode)
        } else {
            scope.launch { snackbarHostState.showSnackbar(strings.micPermissionNeeded) }
        }
    }

    val copyHtmlToClipboard: (String) -> Unit = { html ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("OwlAi HTML", viewModel.exportableHtml(html)))
        scope.launch { snackbarHostState.showSnackbar(strings.copiedNotice) }
    }

    val drawerContent: @Composable () -> Unit = {
        SessionDrawerContent(
            strings = strings,
            sessions = sessions,
            activeSessionId = activeSessionId,
            onNewSession = {
                viewModel.startNewSession()
                scope.launch { drawerState.close() }
            },
            onSelectSession = { id ->
                viewModel.selectSession(id)
                scope.launch { drawerState.close() }
            },
            onDeleteSession = { id -> viewModel.deleteSession(id) },
            onOpenLab = {
                scope.launch { drawerState.close() }
                showMultimodalLab = true
            },
            onOpenSettings = {
                scope.launch { drawerState.close() }
                showSettings = true
            }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp

        val mainStudioScaffold: @Composable () -> Unit = {
            Scaffold(
                containerColor = ObsidianBg,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = SlateCarbon,
                            titleContentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        navigationIcon = {
                            if (!isExpanded) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("open_drawer_button")
                                ) {
                                    Icon(Icons.Default.Menu, contentDescription = strings.sessionsTitle)
                                }
                            }
                        },
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OwlEyeLogo(size = 28.dp, animateGlow = true)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = strings.appTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = when {
                                            isLocalOnlyMode -> strings.localModeBadge
                                            preferences.highThinkingEnabled -> "gemini-4-argon • HIGH"
                                            else -> preferences.selectedModel
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldGlow,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { showAssetStudio = true },
                                modifier = Modifier.testTag("top_asset_studio_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (assets.isNotEmpty()) {
                                            Badge(containerColor = EmeraldGlow, contentColor = ObsidianBg) {
                                                Text("${assets.size}")
                                            }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.FolderOpen, contentDescription = strings.assetStudio, tint = ElectricCyan)
                                }
                            }
                            IconButton(
                                onClick = { showMultimodalLab = true },
                                modifier = Modifier.testTag("top_multimodal_lab_button")
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = strings.multimodalLab, tint = EmeraldGlow)
                            }
                            IconButton(
                                onClick = { showSettings = true },
                                modifier = Modifier.testTag("top_settings_button")
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = strings.settings)
                            }
                        }
                    )
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .imePadding()
                ) {
                    // Optional Gemini API Key prompt banner when running standalone without google-services.json
                    AnimatedVisibility(visible = isLocalOnlyMode && preferences.customGeminiApiKey.isBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ElectricCyan.copy(alpha = 0.14f))
                                .border(0.5.dp, ElectricCyan.copy(alpha = 0.45f))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.apiKeyRequiredNotice,
                                style = MaterialTheme.typography.bodyMedium,
                                color = ElectricCyan,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = { showSettings = true },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(strings.openSettingsAction, color = ElectricCyan)
                            }
                        }
                    }

                    // Quota fallback banner
                    AnimatedVisibility(visible = !fallbackModel.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(AmberPulse.copy(alpha = 0.16f))
                                .border(0.5.dp, AmberPulse.copy(alpha = 0.5f))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.switchedModelNotice.format(fallbackModel.orEmpty()),
                                style = MaterialTheme.typography.bodyMedium,
                                color = AmberPulse,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { viewModel.dismissFallbackNotice() }) {
                                Icon(Icons.Default.Close, contentDescription = strings.close, tint = AmberPulse)
                            }
                        }
                    }

                    // Chat thread or Welcome state
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        if (messages.isEmpty() && pendingUserMessage == null && streamState is StreamUiState.Idle) {
                            WelcomeEmptyState(
                                strings = strings,
                                onSelectStarter = { starter ->
                                    inputText = starter
                                }
                            )
                        } else {
                            val pendingMsg = pendingUserMessage
                            val showPendingUser = pendingMsg != null && messages.none {
                                it.role == "user" && it.content.trim() == pendingMsg.content.trim()
                            }

                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(messages, key = { it.id.ifBlank { it.hashCode().toString() } }) { msg ->
                                    MessageBubbleCard(
                                        message = msg,
                                        strings = strings,
                                        onRunPreview = { html -> viewModel.openSandbox(html) },
                                        onCopyHtml = copyHtmlToClipboard,
                                        onExportHtml = { html ->
                                            viewModel.setPendingExportHtml(html)
                                            exportHtmlLauncher.launch("owlai_${System.currentTimeMillis() / 1000}.html")
                                        },
                                        onSpeakTts = { text ->
                                            viewModel.speakMessageTts(context.cacheDir, text)
                                        }
                                    )
                                }

                                if (showPendingUser && pendingMsg != null) {
                                    item(key = pendingMsg.id) {
                                        MessageBubbleCard(
                                            message = pendingMsg,
                                            strings = strings,
                                            onRunPreview = {},
                                            onCopyHtml = {},
                                            onExportHtml = {},
                                            onSpeakTts = {}
                                        )
                                    }
                                }

                                val currentStream = streamState
                                if (currentStream is StreamUiState.Streaming) {
                                    item(key = "streaming_bubble") {
                                        val (plan, html, body) = com.example.data.repository.GeminiStudioRepository.parseAgentResponse(currentStream.text)
                                        MessageBubbleCard(
                                            message = StudioMessage(
                                                id = "streaming",
                                                role = "model",
                                                content = body.ifBlank { if (currentStream.text.isBlank()) "..." else currentStream.text },
                                                thinkingPlan = plan,
                                                htmlArtifact = html,
                                                modelUsed = currentStream.activeModel
                                            ),
                                            strings = strings,
                                            onRunPreview = {},
                                            onCopyHtml = {},
                                            onExportHtml = {},
                                            onSpeakTts = {}
                                        )
                                    }
                                }

                                if (currentStream is StreamUiState.Error) {
                                    item(key = "stream_error") {
                                        val needsApiKey = currentStream.message == "API_KEY_REQUIRED"
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(1.dp, CoralCrimson, RoundedCornerShape(14.dp)),
                                            color = CoralCrimson.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(14.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(14.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = if (needsApiKey) strings.apiKeyRequiredNotice else currentStream.message,
                                                    color = CoralCrimson,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Spacer(Modifier.width(10.dp))
                                                OutlinedButton(
                                                    onClick = {
                                                        if (needsApiKey) showSettings = true
                                                        else viewModel.retryLastPrompt(strings.langCode)
                                                    },
                                                    modifier = Modifier.testTag("retry_prompt_button"),
                                                    shape = RoundedCornerShape(12.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (needsApiKey) Icons.Default.Settings else Icons.Default.Refresh,
                                                        contentDescription = null,
                                                        tint = CoralCrimson,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(
                                                        text = if (needsApiKey) strings.openSettingsAction else strings.retryAction,
                                                        color = CoralCrimson
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Loaded assets & pending images strip
                    if (assets.isNotEmpty() || pendingImages.isNotEmpty()) {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(pendingImages) { idx, bmp ->
                                Box(modifier = Modifier.size(54.dp)) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Attached photo",
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(10.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                    IconButton(
                                        onClick = { viewModel.removePendingImage(idx) },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(20.dp)
                                            .background(ObsidianBg.copy(alpha = 0.8f), CircleShape)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove", modifier = Modifier.size(12.dp))
                                    }
                                }
                            }
                            items(assets, key = { it.id }) { asset ->
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = ElevatedGlass,
                                    modifier = Modifier.border(1.dp, ElectricCyan.copy(alpha = 0.4f), RoundedCornerShape(50))
                                ) {
                                    Text(
                                        text = asset.handle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Bottom Composer
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .border(1.dp, GlassBorder, RoundedCornerShape(22.dp)),
                        shape = RoundedCornerShape(22.dp),
                        color = SlateCarbon
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                FilterChip(
                                    selected = preferences.highThinkingEnabled,
                                    onClick = { viewModel.setHighThinking(!preferences.highThinkingEnabled) },
                                    label = { Text("High Thinking", style = MaterialTheme.typography.labelSmall) },
                                    leadingIcon = { Icon(Icons.Default.Psychology, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                )
                                FilterChip(
                                    selected = isRecordingMic,
                                    onClick = {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) viewModel.toggleMicTranscription(strings.langCode)
                                        else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    },
                                    label = {
                                        Text(
                                            if (isRecordingMic) strings.recordingActive else strings.voiceTranscribe,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Mic,
                                            contentDescription = null,
                                            tint = if (isRecordingMic) CoralCrimson else EmeraldGlow,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                IconButton(
                                    onClick = { showAssetStudio = true },
                                    modifier = Modifier.testTag("composer_assets_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = strings.attachAssets, tint = EmeraldGlow)
                                }
                                IconButton(
                                    onClick = {
                                        photoPromptPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.testTag("composer_photo_button")
                                ) {
                                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Attach image", tint = ElectricCyan)
                                }

                                OutlinedTextField(
                                    value = inputText,
                                    onValueChange = { inputText = it },
                                    placeholder = {
                                        Text(
                                            strings.askAnythingPlaceholder,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("prompt_input_field"),
                                    maxLines = 4,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = EmeraldGlow.copy(alpha = 0.5f),
                                        unfocusedBorderColor = GlassBorder
                                    ),
                                    shape = RoundedCornerShape(16.dp)
                                )

                                Spacer(Modifier.width(6.dp))

                                val isStreaming = streamState is StreamUiState.Streaming
                                IconButton(
                                    onClick = {
                                        if (isStreaming) {
                                            viewModel.stopGeneration()
                                        } else {
                                            val toSend = inputText
                                            inputText = ""
                                            viewModel.sendPrompt(toSend, strings.langCode)
                                        }
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(if (isStreaming) CoralCrimson else EmeraldGlow)
                                        .testTag("send_prompt_button")
                                ) {
                                    if (isStreaming) {
                                        Icon(Icons.Default.Stop, contentDescription = strings.stop, tint = ObsidianBg)
                                    } else {
                                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = strings.send, tint = ObsidianBg)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isExpanded) {
            PermanentNavigationDrawer(
                drawerContent = {
                    PermanentDrawerSheet(
                        drawerContainerColor = SlateCarbon,
                        modifier = Modifier.width(280.dp)
                    ) {
                        drawerContent()
                    }
                }
            ) {
                mainStudioScaffold()
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(drawerContainerColor = SlateCarbon) {
                        drawerContent()
                    }
                }
            ) {
                mainStudioScaffold()
            }
        }

        // Overlays
        if (sandboxState.isVisible) {
            WebViewSandboxSheet(
                sandboxState = sandboxState,
                strings = strings,
                onClose = { viewModel.closeSandbox() },
                onReportError = { err -> viewModel.reportSandboxError(err) },
                onAutoFix = { viewModel.autoFixSandboxError(strings.langCode) },
                onCopyHtml = { copyHtmlToClipboard(sandboxState.rawHtml) },
                onExportHtml = {
                    viewModel.setPendingExportHtml(sandboxState.rawHtml)
                    exportHtmlLauncher.launch("owlai_${System.currentTimeMillis() / 1000}.html")
                }
            )
        }

        if (showAssetStudio) {
            AssetStudioSheet(
                assets = assets,
                strings = strings,
                onImportAsset = { uri, type -> viewModel.importAsset(context, uri, type) },
                onRemoveAsset = { id -> viewModel.removeAsset(id) },
                onPlayAudio = { asset -> viewModel.playAudioAsset(context.cacheDir, asset) },
                onStopAudio = { viewModel.stopAudioPlayback() },
                onClose = { showAssetStudio = false }
            )
        }

        if (showMultimodalLab) {
            MultimodalLabSheet(
                strings = strings,
                imageLabState = imageLabState,
                videoLabState = videoLabState,
                musicLabState = musicLabState,
                visionLabState = visionLabState,
                ttsState = ttsState,
                isLiveCallActive = isLiveCallActive,
                onGenerateImage = { prompt, bmp, pro, res, ratio ->
                    viewModel.generateLabImage(prompt, bmp, pro, res, ratio)
                },
                onSendImageToAssets = { bmp, name ->
                    viewModel.addBitmapToAssets(bmp, name)
                    scope.launch { snackbarHostState.showSnackbar("Added to Asset Studio") }
                },
                onAnimateVideo = { bmp, prompt, ratio ->
                    viewModel.animateToVideo(bmp, prompt, ratio)
                },
                onGenerateMusic = { prompt, fullPro ->
                    viewModel.generateMusic(prompt, fullPro)
                },
                onSendAudioToAssets = { bytes, mime, name ->
                    viewModel.addAudioToAssets(bytes, mime, name)
                    scope.launch { snackbarHostState.showSnackbar("Added audio to Asset Studio") }
                },
                onPlayAudioBytes = { bytes, mime ->
                    val tempAsset = com.example.data.model.StudioAsset(
                        id = "preview",
                        handle = "",
                        alias = "",
                        type = com.example.data.model.AssetType.AUDIO,
                        displayName = "preview",
                        mimeType = mime,
                        dataUri = "",
                        rawBytes = bytes
                    )
                    viewModel.playAudioAsset(context.cacheDir, tempAsset)
                },
                onAnalyzeMedia = { prompt, bmp, vBytes, vMime ->
                    viewModel.analyzeMediaWithNeon(prompt, bmp, vBytes, vMime)
                },
                onSpeakTts = { text ->
                    viewModel.speakMessageTts(context.cacheDir, text)
                },
                onToggleLiveVoice = {
                    viewModel.toggleLiveVoiceTurn(context.cacheDir, strings.langCode)
                },
                onClose = { showMultimodalLab = false }
            )
        }

        if (showSettings) {
            SettingsDialog(
                preferences = preferences,
                strings = strings,
                isLocalOnlyMode = isLocalOnlyMode,
                onSaveApiKey = { key ->
                    viewModel.setCustomGeminiApiKey(key)
                    scope.launch { snackbarHostState.showSnackbar(strings.apiKeySavedNotice) }
                },
                onSelectModel = { viewModel.setSelectedModel(it) },
                onToggleHighThinking = { viewModel.setHighThinking(it) },
                onToggleSearchGrounding = { viewModel.setSearchGrounding(it) },
                onToggleMapsGrounding = { viewModel.setMapsGrounding(it) },
                onSelectLanguage = { code ->
                    viewModel.setLanguage(code)
                    onLanguageSelected(code)
                },
                onSignOut = {
                    showSettings = false
                    signOut(credentialManager, scope)
                },
                onDismiss = { showSettings = false }
            )
        }
    }
}

@Composable
private fun WelcomeEmptyState(
    strings: StudioStrings,
    onSelectStarter: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OwlEyeLogo(size = 80.dp, animateGlow = true)
        Spacer(Modifier.height(16.dp))
        Text(
            text = strings.welcomeHeadline,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = strings.welcomeSubhead,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 460.dp)
        )
        Spacer(Modifier.height(22.dp))

        val starters = listOf(
            Icons.Default.AutoAwesome to strings.starterPromptPsx,
            Icons.Default.Psychology to strings.starterPromptSpace,
            Icons.Default.Code to strings.starterPromptScience
        )
        starters.forEach { (icon, prompt) ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(vertical = 5.dp)
                    .border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
                    .clickable { onSelectStarter(prompt) },
                shape = RoundedCornerShape(16.dp),
                color = ElevatedGlass
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = EmeraldGlow,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionDrawerContent(
    strings: StudioStrings,
    sessions: List<StudioSession>,
    activeSessionId: String?,
    onNewSession: () -> Unit,
    onSelectSession: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onOpenLab: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
            OwlEyeLogo(size = 30.dp, animateGlow = false)
            Spacer(Modifier.width(10.dp))
            Text(strings.sessionsTitle, style = MaterialTheme.typography.titleLarge, color = EmeraldGlow)
        }

        Spacer(Modifier.height(8.dp))

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clickable(onClick = onNewSession)
                .testTag("new_session_button"),
            shape = RoundedCornerShape(14.dp),
            color = EmeraldGlow
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = ObsidianBg)
                Spacer(Modifier.width(6.dp))
                Text(strings.newSession, style = MaterialTheme.typography.labelLarge, color = ObsidianBg)
            }
        }

        Spacer(Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(sessions, key = { it.id }) { session ->
                val isSelected = session.id == activeSessionId
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (isSelected) EmeraldGlow else GlassBorder,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { onSelectSession(session.id) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) ElevatedGlass else ObsidianBg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = session.title,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (session.lastMessagePreview.isNotBlank()) {
                                Text(
                                    text = session.lastMessagePreview,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(onClick = { onDeleteSession(session.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = strings.deleteSession, tint = CoralCrimson)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clickable(onClick = onOpenLab),
            shape = RoundedCornerShape(12.dp),
            color = ElevatedGlass
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp)
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = ElectricCyan)
                Spacer(Modifier.width(8.dp))
                Text(strings.multimodalLab, style = MaterialTheme.typography.labelLarge)
            }
        }
        Spacer(Modifier.height(6.dp))
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clickable(onClick = onOpenSettings),
            shape = RoundedCornerShape(12.dp),
            color = ElevatedGlass
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp)
            ) {
                Icon(Icons.Default.Settings, contentDescription = null, tint = EmeraldGlow)
                Spacer(Modifier.width(8.dp))
                Text(strings.settings, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
