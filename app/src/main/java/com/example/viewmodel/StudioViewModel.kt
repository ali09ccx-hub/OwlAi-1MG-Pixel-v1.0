package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.AssetType
import com.example.data.model.StudioAsset
import com.example.data.model.StudioMessage
import com.example.data.model.StudioSession
import com.example.data.repository.AgentStreamEvent
import com.example.data.repository.GeminiStudioRepository
import com.example.data.repository.MediaGenerationOutcome
import com.example.data.repository.SessionSyncRepository
import com.example.localization.StudioPreferences
import com.example.localization.UserPreferencesRepository
import com.example.util.AssetBridge
import com.example.util.AudioPlaybackHelper
import com.example.util.AudioRecorderHelper
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "StudioViewModel"

sealed interface StreamUiState {
    data object Idle : StreamUiState
    data class Streaming(val text: String, val activeModel: String) : StreamUiState
    data class Error(val message: String) : StreamUiState
}

sealed interface LabUiState<out T> {
    data object Idle : LabUiState<Nothing>
    data object Loading : LabUiState<Nothing>
    data class Success<T>(val data: T) : LabUiState<T>
    data class Error(val message: String) : LabUiState<Nothing>
}

data class SandboxState(
    val isVisible: Boolean = false,
    val rawHtml: String = "",
    val injectedHtml: String = "",
    val capturedError: String? = null,
    val isFixing: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class StudioViewModel(
    private val currentUserId: String,
    private val localOnlyMode: Boolean,
    private val sessionRepository: SessionSyncRepository,
    private val geminiRepository: GeminiStudioRepository,
    private val prefsRepository: UserPreferencesRepository
) : ViewModel() {

    private val audioRecorder = AudioRecorderHelper()
    private val audioPlayback = AudioPlaybackHelper()

    val preferences: StateFlow<StudioPreferences> = prefsRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), StudioPreferences())

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    private val _streamState = MutableStateFlow<StreamUiState>(StreamUiState.Idle)
    val streamState: StateFlow<StreamUiState> = _streamState.asStateFlow()

    private val _fallbackNoticeModel = MutableStateFlow<String?>(null)
    val fallbackNoticeModel: StateFlow<String?> = _fallbackNoticeModel.asStateFlow()

    private val _assets = MutableStateFlow<List<StudioAsset>>(emptyList())
    val assets: StateFlow<List<StudioAsset>> = _assets.asStateFlow()

    private val _pendingImages = MutableStateFlow<List<Bitmap>>(emptyList())
    val pendingImages: StateFlow<List<Bitmap>> = _pendingImages.asStateFlow()

    private val _sandboxState = MutableStateFlow(SandboxState())
    val sandboxState: StateFlow<SandboxState> = _sandboxState.asStateFlow()

    private val _isRecordingMic = MutableStateFlow(false)
    val isRecordingMic: StateFlow<Boolean> = _isRecordingMic.asStateFlow()

    private val _isLiveCallActive = MutableStateFlow(false)
    val isLiveCallActive: StateFlow<Boolean> = _isLiveCallActive.asStateFlow()

    private val _transcribedDraft = MutableStateFlow<String?>(null)
    val transcribedDraft: StateFlow<String?> = _transcribedDraft.asStateFlow()

    private val _imageLabState = MutableStateFlow<LabUiState<MediaGenerationOutcome>>(LabUiState.Idle)
    val imageLabState: StateFlow<LabUiState<MediaGenerationOutcome>> = _imageLabState.asStateFlow()

    private val _videoLabState = MutableStateFlow<LabUiState<MediaGenerationOutcome>>(LabUiState.Idle)
    val videoLabState: StateFlow<LabUiState<MediaGenerationOutcome>> = _videoLabState.asStateFlow()

    private val _musicLabState = MutableStateFlow<LabUiState<MediaGenerationOutcome>>(LabUiState.Idle)
    val musicLabState: StateFlow<LabUiState<MediaGenerationOutcome>> = _musicLabState.asStateFlow()

    private val _visionLabState = MutableStateFlow<LabUiState<String>>(LabUiState.Idle)
    val visionLabState: StateFlow<LabUiState<String>> = _visionLabState.asStateFlow()

    private val _ttsState = MutableStateFlow<LabUiState<String>>(LabUiState.Idle)
    val ttsState: StateFlow<LabUiState<String>> = _ttsState.asStateFlow()

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    private val _pendingUserMessage = MutableStateFlow<StudioMessage?>(null)
    val pendingUserMessage: StateFlow<StudioMessage?> = _pendingUserMessage.asStateFlow()

    private var lastFailedPrompt: String? = null
    private var pendingExportHtmlBuffer: String? = null
    private var activeGenerationJob: Job? = null

    val sessions: StateFlow<List<StudioSession>> = sessionRepository.observeSessions(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Firestore sessions stream fallback to local cache", rootError)
            _syncError.value = rootError.localizedMessage
            sessionRepository.observeCachedSessions(currentUserId).collect { emit(it) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val messages: StateFlow<List<StudioMessage>> = _activeSessionId
        .flatMapLatest { sessionId ->
            if (sessionId.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                sessionRepository.observeMessages(currentUserId, sessionId)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Firestore messages stream fallback to local cache", rootError)
                        _syncError.value = rootError.localizedMessage
                        sessionRepository.observeCachedMessages(currentUserId, sessionId).collect { emit(it) }
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    fun selectSession(sessionId: String?) {
        _activeSessionId.value = sessionId
        _streamState.value = StreamUiState.Idle
        _pendingUserMessage.value = null
        lastFailedPrompt = null
    }

    fun startNewSession() {
        _activeSessionId.value = null
        _streamState.value = StreamUiState.Idle
        _fallbackNoticeModel.value = null
        _pendingUserMessage.value = null
        lastFailedPrompt = null
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            val result = sessionRepository.deleteSession(sessionId)
            result.onFailure { _syncError.value = it.localizedMessage }
            if (_activeSessionId.value == sessionId) {
                _activeSessionId.value = null
            }
        }
    }

    fun dismissSyncError() {
        _syncError.value = null
    }

    fun dismissFallbackNotice() {
        _fallbackNoticeModel.value = null
    }

    fun setLanguage(code: String) {
        viewModelScope.launch { prefsRepository.setLanguage(code) }
    }

    fun setSelectedModel(modelId: String) {
        viewModelScope.launch { prefsRepository.setSelectedModel(modelId) }
    }

    fun setHighThinking(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setHighThinking(enabled) }
    }

    fun setSearchGrounding(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setSearchGrounding(enabled) }
    }

    fun setMapsGrounding(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setMapsGrounding(enabled) }
    }

    fun setCustomGeminiApiKey(apiKey: String) {
        viewModelScope.launch { prefsRepository.setCustomGeminiApiKey(apiKey) }
    }

    fun attachBitmapForPrompt(context: Context, uri: Uri) {
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }
            if (bitmap != null) {
                _pendingImages.value = _pendingImages.value + bitmap
            }
        }
    }

    fun removePendingImage(index: Int) {
        val current = _pendingImages.value.toMutableList()
        if (index in current.indices) {
            current.removeAt(index)
            _pendingImages.value = current
        }
    }

    fun importAsset(context: Context, uri: Uri, forcedType: AssetType? = null) {
        viewModelScope.launch {
            val imported = withContext(Dispatchers.IO) {
                val currentList = _assets.value
                val count = if (forcedType != null) {
                    currentList.count { it.type == forcedType }
                } else {
                    currentList.size
                }
                AssetBridge.importFromUri(context, uri, forcedType, count)
            }
            if (imported != null) {
                _assets.value = _assets.value + imported
            }
        }
    }

    fun removeAsset(assetId: String) {
        _assets.value = _assets.value.filterNot { it.id == assetId }
    }

    fun sendPrompt(prompt: String, effectiveLanguageCode: String) {
        val trimmed = prompt.trim()
        if (trimmed.isBlank() && _pendingImages.value.isEmpty()) return
        val prefs = preferences.value
        if (localOnlyMode && prefs.customGeminiApiKey.isBlank()) {
            lastFailedPrompt = trimmed
            _streamState.value = StreamUiState.Error("API_KEY_REQUIRED")
            return
        }
        val imagesToSend = _pendingImages.value
        _pendingImages.value = emptyList()
        _fallbackNoticeModel.value = null
        lastFailedPrompt = trimmed

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            try {
                var targetSessionId = _activeSessionId.value
                val isFirstTurn = targetSessionId == null
                if (targetSessionId == null) {
                    val created = sessionRepository.createSession(
                        title = trimmed.take(48).ifBlank { "OwlAi Chat" },
                        selectedModel = prefs.selectedModel
                    )
                    targetSessionId = created.getOrElse { err ->
                        _streamState.value = StreamUiState.Error(err.localizedMessage ?: "Failed to create session")
                        return@launch
                    }
                    _activeSessionId.value = targetSessionId
                }

                val historySnapshot = if (isFirstTurn) emptyList() else messages.value
                _streamState.value = StreamUiState.Streaming("", prefs.selectedModel)

                val attachmentSummary = buildString {
                    if (imagesToSend.isNotEmpty()) append("${imagesToSend.size} image(s) ")
                    if (_assets.value.isNotEmpty()) append("Assets: ${_assets.value.joinToString { it.handle }}")
                }.trim()

                val userMessage = StudioMessage(
                    id = "pending_user_${System.currentTimeMillis()}",
                    userId = currentUserId,
                    sessionId = targetSessionId,
                    role = "user",
                    content = trimmed,
                    attachmentSummary = attachmentSummary
                )
                val alreadyLastUserMessage = historySnapshot.lastOrNull()?.let {
                    it.role == "user" && it.content.trim() == trimmed
                } == true

                if (!alreadyLastUserMessage) {
                    _pendingUserMessage.value = userMessage
                    sessionRepository.appendMessage(
                        sessionId = targetSessionId,
                        message = userMessage.copy(id = ""),
                        newSessionTitleIfFirst = if (isFirstTurn) trimmed.take(48) else null
                    )
                }

                geminiRepository.streamAgentResponse(
                    historyMessages = historySnapshot,
                    userPrompt = trimmed,
                    attachedImages = imagesToSend,
                    preferredModel = prefs.selectedModel,
                    languageCode = effectiveLanguageCode,
                    assets = _assets.value,
                    highThinking = prefs.highThinkingEnabled,
                    useSearchGrounding = prefs.searchGroundingEnabled,
                    useMapsGrounding = prefs.mapsGroundingEnabled,
                    localOnlyMode = localOnlyMode,
                    customApiKey = prefs.customGeminiApiKey
                ).collect { event ->
                    when (event) {
                        is AgentStreamEvent.ModelSwitched -> {
                            _fallbackNoticeModel.value = event.newModel
                        }
                        is AgentStreamEvent.Chunk -> {
                            _streamState.value = StreamUiState.Streaming(event.accumulatedText, event.activeModel)
                        }
                        is AgentStreamEvent.Completed -> {
                            val modelMsg = StudioMessage(
                                userId = currentUserId,
                                sessionId = targetSessionId,
                                role = "model",
                                content = event.fullText.ifBlank {
                                    if (event.htmlArtifact.isNotBlank()) "Ready. Open Live Preview or Download .html below." else ""
                                },
                                thinkingPlan = event.thinkingPlan,
                                htmlArtifact = event.htmlArtifact,
                                groundingSources = event.groundingSources,
                                modelUsed = event.modelUsed
                            )
                            sessionRepository.appendMessage(
                                sessionId = targetSessionId,
                                message = modelMsg
                            )
                            _pendingUserMessage.value = null
                            lastFailedPrompt = null
                            _streamState.value = StreamUiState.Idle
                        }
                    }
                }
            } catch (e: CancellationException) {
                _pendingUserMessage.value = null
                _streamState.value = StreamUiState.Idle
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Agent generation error", e)
                _streamState.value = StreamUiState.Error(e.localizedMessage ?: "Generation failed.")
            }
        }
    }

    fun retryLastPrompt(effectiveLanguageCode: String) {
        val prompt = lastFailedPrompt ?: return
        sendPrompt(prompt, effectiveLanguageCode)
    }

    fun stopGeneration() {
        activeGenerationJob?.cancel()
        _pendingUserMessage.value = null
        _streamState.value = StreamUiState.Idle
    }

    fun openSandbox(rawHtml: String) {
        val injected = AssetBridge.injectAssetsAndErrorBridge(rawHtml, _assets.value, includeErrorBridge = true)
        _sandboxState.value = SandboxState(
            isVisible = true,
            rawHtml = rawHtml,
            injectedHtml = injected,
            capturedError = null,
            isFixing = false
        )
    }

    fun closeSandbox() {
        _sandboxState.value = _sandboxState.value.copy(isVisible = false)
    }

    fun reportSandboxError(errorMsg: String) {
        if (_sandboxState.value.capturedError == null) {
            _sandboxState.value = _sandboxState.value.copy(capturedError = errorMsg)
        }
    }

    fun autoFixSandboxError(effectiveLanguageCode: String) {
        val current = _sandboxState.value
        val errorText = current.capturedError ?: return
        if (current.isFixing) return

        viewModelScope.launch {
            _sandboxState.value = current.copy(isFixing = true)
            try {
                val fixedRaw = geminiRepository.autoFixHtmlError(
                    brokenHtml = current.rawHtml,
                    errorMessage = errorText,
                    languageCode = effectiveLanguageCode,
                    localOnlyMode = localOnlyMode,
                    customApiKey = preferences.value.customGeminiApiKey
                )
                val injected = AssetBridge.injectAssetsAndErrorBridge(fixedRaw, _assets.value, includeErrorBridge = true)
                _sandboxState.value = SandboxState(
                    isVisible = true,
                    rawHtml = fixedRaw,
                    injectedHtml = injected,
                    capturedError = null,
                    isFixing = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _sandboxState.value = _sandboxState.value.copy(
                    isFixing = false,
                    capturedError = "Auto-fix failed: ${e.localizedMessage}"
                )
            }
        }
    }

    fun setPendingExportHtml(html: String) {
        pendingExportHtmlBuffer = html
    }

    fun consumePendingExportHtml(): String? {
        val html = pendingExportHtmlBuffer
        pendingExportHtmlBuffer = null
        return html
    }

    fun exportableHtml(rawHtml: String): String {
        return AssetBridge.injectAssetsAndErrorBridge(rawHtml, _assets.value, includeErrorBridge = false)
    }

    fun toggleMicTranscription(languageCode: String) {
        if (_isRecordingMic.value) {
            _isRecordingMic.value = false
            viewModelScope.launch {
                try {
                    val wav = withContext(Dispatchers.IO) { audioRecorder.stopAndGetWavBytes() }
                    val transcript = geminiRepository.transcribeAudio(
                        wavBytes = wav,
                        languageCode = languageCode,
                        localOnlyMode = localOnlyMode,
                        customApiKey = preferences.value.customGeminiApiKey
                    )
                    if (transcript.isNotBlank()) {
                        _transcribedDraft.value = transcript
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _streamState.value = StreamUiState.Error(e.localizedMessage ?: "Transcription failed.")
                }
            }
        } else {
            try {
                audioRecorder.startRecording()
                _isRecordingMic.value = true
            } catch (e: Exception) {
                _streamState.value = StreamUiState.Error(e.localizedMessage ?: "Microphone unavailable.")
            }
        }
    }

    fun consumeTranscribedDraft() {
        _transcribedDraft.value = null
    }

    fun toggleLiveVoiceTurn(cacheDir: File, languageCode: String) {
        if (_isLiveCallActive.value) {
            _isLiveCallActive.value = false
            viewModelScope.launch {
                try {
                    val wav = withContext(Dispatchers.IO) { audioRecorder.stopAndGetWavBytes() }
                    val outcome = geminiRepository.runLiveVoiceTurn(
                        wavBytes = wav,
                        languageCode = languageCode,
                        localOnlyMode = localOnlyMode,
                        customApiKey = preferences.value.customGeminiApiKey
                    )
                    if (outcome.audioBytes != null) {
                        audioPlayback.playDataUriOrBytes(cacheDir, outcome.audioBytes, null) {}
                    } else if (outcome.text.isNotBlank()) {
                        _ttsState.value = LabUiState.Success(outcome.text)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _ttsState.value = LabUiState.Error(e.localizedMessage ?: "Live voice failed.")
                }
            }
        } else {
            try {
                audioRecorder.startRecording()
                _isLiveCallActive.value = true
            } catch (e: Exception) {
                _ttsState.value = LabUiState.Error(e.localizedMessage ?: "Microphone unavailable.")
            }
        }
    }

    fun speakMessageTts(cacheDir: File, text: String) {
        viewModelScope.launch {
            _ttsState.value = LabUiState.Loading
            try {
                val outcome = geminiRepository.generateSpeech(text.take(1500), localOnlyMode = localOnlyMode)
                if (outcome.audioBytes != null) {
                    audioPlayback.playDataUriOrBytes(cacheDir, outcome.audioBytes, null) {
                        _ttsState.value = LabUiState.Idle
                    }
                    _ttsState.value = LabUiState.Success("Playing TTS")
                } else {
                    _ttsState.value = LabUiState.Error("TTS returned no audio bytes.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ttsState.value = LabUiState.Error(e.localizedMessage ?: "TTS failed.")
            }
        }
    }

    fun playAudioAsset(cacheDir: File, asset: StudioAsset) {
        viewModelScope.launch {
            audioPlayback.playDataUriOrBytes(cacheDir, asset.rawBytes, asset.dataUri) {}
        }
    }

    fun stopAudioPlayback() {
        audioPlayback.stop()
    }

    fun generateLabImage(
        prompt: String,
        editBitmap: Bitmap?,
        useProQuality: Boolean,
        resolution: ImageSize,
        aspectRatio: AspectRatio
    ) {
        viewModelScope.launch {
            _imageLabState.value = LabUiState.Loading
            try {
                val outcome = geminiRepository.generateOrEditImage(
                    prompt = prompt,
                    inputBitmap = editBitmap,
                    useProQuality = useProQuality,
                    resolution = resolution,
                    aspectRatio = aspectRatio,
                    localOnlyMode = localOnlyMode
                )
                if (outcome.bitmap != null) {
                    _imageLabState.value = LabUiState.Success(outcome)
                } else {
                    _imageLabState.value = LabUiState.Error(outcome.text.ifBlank { "No image returned by model." })
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _imageLabState.value = LabUiState.Error(e.localizedMessage ?: "Image generation failed.")
            }
        }
    }

    fun addBitmapToAssets(bitmap: Bitmap, name: String) {
        val currentImages = _assets.value.count { it.type == AssetType.IMAGE }
        val asset = AssetBridge.fromBitmap(bitmap, name, currentImages)
        _assets.value = _assets.value + asset
    }

    fun animateToVideo(bitmap: Bitmap, prompt: String, aspectRatio: String) {
        viewModelScope.launch {
            _videoLabState.value = LabUiState.Loading
            try {
                val outcome = geminiRepository.animateImageToVideo(bitmap, prompt, aspectRatio, localOnlyMode = localOnlyMode)
                _videoLabState.value = LabUiState.Success(outcome)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _videoLabState.value = LabUiState.Error(e.localizedMessage ?: "Video animation failed.")
            }
        }
    }

    fun generateMusic(prompt: String, fullLengthPro: Boolean) {
        viewModelScope.launch {
            _musicLabState.value = LabUiState.Loading
            try {
                val outcome = geminiRepository.generateMusic(prompt, fullLengthPro, localOnlyMode = localOnlyMode)
                if (outcome.audioBytes != null || outcome.text.isNotBlank()) {
                    _musicLabState.value = LabUiState.Success(outcome)
                } else {
                    _musicLabState.value = LabUiState.Error("No audio returned by Lyria.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _musicLabState.value = LabUiState.Error(e.localizedMessage ?: "Music generation failed.")
            }
        }
    }

    fun addAudioToAssets(bytes: ByteArray, mimeType: String, name: String) {
        val count = _assets.value.count { it.type == AssetType.AUDIO }
        val asset = AssetBridge.fromAudioBytes(bytes, mimeType, name, count)
        _assets.value = _assets.value + asset
    }

    fun analyzeMediaWithNeon(
        prompt: String,
        bitmap: Bitmap?,
        videoBytes: ByteArray?,
        videoMimeType: String
    ) {
        viewModelScope.launch {
            _visionLabState.value = LabUiState.Loading
            try {
                val analysis = geminiRepository.analyzeMedia(
                    prompt = prompt,
                    imageBitmap = bitmap,
                    videoBytes = videoBytes,
                    videoMimeType = videoMimeType,
                    localOnlyMode = localOnlyMode,
                    customApiKey = preferences.value.customGeminiApiKey
                )
                _visionLabState.value = LabUiState.Success(analysis)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _visionLabState.value = LabUiState.Error(e.localizedMessage ?: "Media analysis failed.")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioRecorder.release()
        audioPlayback.stop()
    }

    companion object {
        fun provideFactory(
            currentUserId: String,
            localOnlyMode: Boolean,
            context: Context
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val appContext = context.applicationContext
                StudioViewModel(
                    currentUserId = currentUserId,
                    localOnlyMode = localOnlyMode,
                    sessionRepository = SessionSyncRepository(appContext, localOnlyMode = localOnlyMode),
                    geminiRepository = GeminiStudioRepository(),
                    prefsRepository = UserPreferencesRepository(appContext)
                )
            }
        }
    }
}
