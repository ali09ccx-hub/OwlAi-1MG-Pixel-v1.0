package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.repository.MediaGenerationOutcome
import com.example.localization.StudioStrings
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedGlass
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateCarbon
import com.example.viewmodel.LabUiState
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageSize

@Composable
fun MultimodalLabSheet(
    strings: StudioStrings,
    imageLabState: LabUiState<MediaGenerationOutcome>,
    videoLabState: LabUiState<MediaGenerationOutcome>,
    musicLabState: LabUiState<MediaGenerationOutcome>,
    visionLabState: LabUiState<String>,
    ttsState: LabUiState<String>,
    isLiveCallActive: Boolean,
    onGenerateImage: (String, Bitmap?, Boolean, ImageSize, AspectRatio) -> Unit,
    onSendImageToAssets: (Bitmap, String) -> Unit,
    onAnimateVideo: (Bitmap, String, String) -> Unit,
    onGenerateMusic: (String, Boolean) -> Unit,
    onSendAudioToAssets: (ByteArray, String, String) -> Unit,
    onPlayAudioBytes: (ByteArray, String) -> Unit,
    onAnalyzeMedia: (String, Bitmap?, ByteArray?, String) -> Unit,
    onSpeakTts: (String) -> Unit,
    onToggleLiveVoice: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    var imagePrompt by remember { mutableStateOf("") }
    var useProImage by remember { mutableStateOf(false) }
    var selectedResolution by remember { mutableStateOf(ImageSize.SIZE_1K) }
    var selectedImageSource by remember { mutableStateOf<Bitmap?>(null) }

    var videoPrompt by remember { mutableStateOf("") }
    var videoAspectRatio by remember { mutableStateOf("16:9") }
    var videoSourceBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var musicPrompt by remember { mutableStateOf("") }
    var fullTrackPro by remember { mutableStateOf(false) }

    var visionPrompt by remember { mutableStateOf("Analyze key objects, textures, and details in this media.") }
    var visionBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var visionVideoBytes by remember { mutableStateOf<ByteArray?>(null) }
    var visionVideoMime by remember { mutableStateOf("video/mp4") }

    var ttsText by remember { mutableStateOf("") }
    var micPermissionError by remember { mutableStateOf<String?>(null) }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionError = null
            onToggleLiveVoice()
        } else {
            micPermissionError = strings.micPermissionNeeded
        }
    }

    val editImagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            context.contentResolver.openInputStream(uri)?.use {
                selectedImageSource = BitmapFactory.decodeStream(it)
            }
        }
    }

    val videoSourcePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            context.contentResolver.openInputStream(uri)?.use {
                videoSourceBitmap = BitmapFactory.decodeStream(it)
            }
        }
    }

    val visionImagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            visionVideoBytes = null
            context.contentResolver.openInputStream(uri)?.use {
                visionBitmap = BitmapFactory.decodeStream(it)
            }
        }
    }

    val visionVideoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            visionBitmap = null
            val mime = context.contentResolver.getType(uri) ?: "video/mp4"
            visionVideoMime = mime
            context.contentResolver.openInputStream(uri)?.use { stream ->
                visionVideoBytes = stream.readBytes().take(15 * 1024 * 1024).toByteArray()
            }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        color = ObsidianBg
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SlateCarbon)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("close_multimodal_lab_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = strings.close)
                }
                Text(
                    text = strings.multimodalLab,
                    style = MaterialTheme.typography.titleLarge,
                    color = EmeraldGlow
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Live Voice + TTS Card
                LabCard(title = strings.liveVoiceTitle, icon = Icons.Default.GraphicEq) {
                    if (!micPermissionError.isNullOrBlank()) {
                        Text(micPermissionError.orEmpty(), color = CoralCrimson, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(6.dp))
                    }
                    Button(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) onToggleLiveVoice()
                            else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("live_voice_toggle_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isLiveCallActive) CoralCrimson else EmeraldGlow,
                            contentColor = ObsidianBg
                        )
                    ) {
                        Icon(
                            imageVector = if (isLiveCallActive) Icons.Default.CallEnd else Icons.Default.Mic,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (isLiveCallActive) strings.stopLiveVoice else strings.startLiveVoice)
                    }

                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = ttsText,
                        onValueChange = { ttsText = it },
                        label = { Text(strings.speakResponse) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { if (ttsText.isNotBlank()) onSpeakTts(ttsText) },
                        enabled = ttsText.isNotBlank() && ttsState !is LabUiState.Loading,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Default.RecordVoiceOver, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Gemini 3.8 Flash TTS")
                    }
                    if (ttsState is LabUiState.Error) {
                        Text(ttsState.message, color = CoralCrimson, style = MaterialTheme.typography.bodyMedium)
                    }
                }

                // 2. Image Create & Edit (Nano Banana 2.1 + Gemini 3 Pro Image 1K/2K/4K)
                LabCard(title = strings.imageStudioTitle, icon = Icons.Default.Image) {
                    OutlinedTextField(
                        value = imagePrompt,
                        onValueChange = { imagePrompt = it },
                        label = { Text("Prompt (e.g. PSX rusty steel corridor texture)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Pro Quality (gemini-3-pro-image)", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = useProImage, onCheckedChange = { useProImage = it })
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(strings.resolutionLabel, style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "1K" to ImageSize.SIZE_1K,
                            "2K" to ImageSize.SIZE_2K,
                            "4K" to ImageSize.SIZE_4K
                        ).forEach { (label, sz) ->
                            FilterChip(
                                selected = selectedResolution == sz,
                                onClick = { selectedResolution = sz },
                                label = { Text(label) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                editImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (selectedImageSource != null) "Photo Ready" else strings.editImageAction)
                        }
                        Button(
                            onClick = {
                                if (imagePrompt.isNotBlank()) {
                                    onGenerateImage(
                                        imagePrompt,
                                        selectedImageSource,
                                        useProImage,
                                        selectedResolution,
                                        AspectRatio.SQUARE_1x1
                                    )
                                }
                            },
                            enabled = imagePrompt.isNotBlank() && imageLabState !is LabUiState.Loading,
                            modifier = Modifier.weight(1f).height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldGlow, contentColor = ObsidianBg)
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(strings.generateAction)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    when (imageLabState) {
                        is LabUiState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Generating image (30-60s)...")
                        }
                        is LabUiState.Error -> Text(imageLabState.message, color = CoralCrimson)
                        is LabUiState.Success -> {
                            val bmp = imageLabState.data.bitmap
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Generated image",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(220.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                    contentScale = ContentScale.Fit
                                )
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { onSendImageToAssets(bmp, "ai_texture_${System.currentTimeMillis()}.png") },
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text(strings.sendToAssets, color = EmeraldGlow)
                                }
                            }
                        }
                        LabUiState.Idle -> Unit
                    }
                }

                // 3. Lyria Music Composer
                LabCard(title = strings.musicStudioTitle, icon = Icons.Default.MusicNote) {
                    OutlinedTextField(
                        value = musicPrompt,
                        onValueChange = { musicPrompt = it },
                        label = { Text("Music style (e.g. dark ambient PSX synth horror)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !fullTrackPro,
                            onClick = { fullTrackPro = false },
                            label = { Text(strings.musicDurationShort) }
                        )
                        FilterChip(
                            selected = fullTrackPro,
                            onClick = { fullTrackPro = true },
                            label = { Text(strings.musicDurationFull) }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { if (musicPrompt.isNotBlank()) onGenerateMusic(musicPrompt, fullTrackPro) },
                        enabled = musicPrompt.isNotBlank() && musicLabState !is LabUiState.Loading,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg)
                    ) {
                        Text(strings.generateAction)
                    }
                    when (musicLabState) {
                        is LabUiState.Loading -> CircularProgressIndicator(Modifier.padding(top = 8.dp).size(22.dp))
                        is LabUiState.Error -> Text(musicLabState.message, color = CoralCrimson)
                        is LabUiState.Success -> {
                            val bytes = musicLabState.data.audioBytes
                            if (bytes != null) {
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onPlayAudioBytes(bytes, musicLabState.data.audioMimeType) },
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Play")
                                    }
                                    OutlinedButton(
                                        onClick = { onSendAudioToAssets(bytes, musicLabState.data.audioMimeType, "lyria_track.wav") },
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Text(strings.sendToAssets)
                                    }
                                }
                            } else if (musicLabState.data.text.isNotBlank()) {
                                Text(musicLabState.data.text)
                            }
                        }
                        LabUiState.Idle -> Unit
                    }
                }

                // 4. Animate Image into Video (gemini-omni-1.2-flash, 16:9 or 9:16)
                LabCard(title = strings.videoAnimTitle, icon = Icons.Default.Movie) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("16:9", "9:16").forEach { ratio ->
                            FilterChip(
                                selected = videoAspectRatio == ratio,
                                onClick = { videoAspectRatio = ratio },
                                label = { Text("${strings.aspectRatioLabel}: $ratio") }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = videoPrompt,
                        onValueChange = { videoPrompt = it },
                        label = { Text("Motion prompt") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                videoSourcePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text(if (videoSourceBitmap != null) "Photo Selected" else "Pick Photo")
                        }
                        Button(
                            onClick = {
                                val bmp = videoSourceBitmap
                                if (bmp != null) onAnimateVideo(bmp, videoPrompt.ifBlank { "Cinematic slow camera motion" }, videoAspectRatio)
                            },
                            enabled = videoSourceBitmap != null && videoLabState !is LabUiState.Loading,
                            modifier = Modifier.weight(1f).height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AmberPulse, contentColor = ObsidianBg)
                        ) {
                            Text(strings.generateAction)
                        }
                    }
                    when (videoLabState) {
                        is LabUiState.Loading -> CircularProgressIndicator(Modifier.padding(top = 8.dp).size(22.dp))
                        is LabUiState.Error -> Text(videoLabState.message, color = CoralCrimson)
                        is LabUiState.Success -> {
                            val summary = if (videoLabState.data.videoBytes != null) {
                                "Generated ${videoLabState.data.videoBytes.size / 1024} KB (${videoLabState.data.videoMimeType}) [$videoAspectRatio]"
                            } else {
                                videoLabState.data.text
                            }
                            Text(summary, color = EmeraldGlow, style = MaterialTheme.typography.bodyMedium)
                        }
                        LabUiState.Idle -> Unit
                    }
                }

                // 5. Vision & Video Analyzer (gemini-3.8-flash)
                LabCard(title = strings.visionAnalyzerTitle, icon = Icons.Default.VideoFile) {
                    OutlinedTextField(
                        value = visionPrompt,
                        onValueChange = { visionPrompt = it },
                        label = { Text("Analysis instructions") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                visionImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Pick Image")
                        }
                        OutlinedButton(
                            onClick = {
                                visionVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Pick Video")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            onAnalyzeMedia(visionPrompt, visionBitmap, visionVideoBytes, visionVideoMime)
                        },
                        enabled = (visionBitmap != null || visionVideoBytes != null) && visionLabState !is LabUiState.Loading,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("${strings.analyzeAction} (Gemini 4 Neon)")
                    }
                    when (visionLabState) {
                        is LabUiState.Loading -> CircularProgressIndicator(Modifier.padding(top = 8.dp).size(22.dp))
                        is LabUiState.Error -> Text(visionLabState.message, color = CoralCrimson)
                        is LabUiState.Success -> Text(visionLabState.data, style = MaterialTheme.typography.bodyMedium)
                        LabUiState.Idle -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun LabCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, GlassBorder, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        color = ElevatedGlass
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = EmeraldGlow, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}
