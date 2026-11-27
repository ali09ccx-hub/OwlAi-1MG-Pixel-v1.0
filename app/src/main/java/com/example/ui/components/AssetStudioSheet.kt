package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.BitmapFactory
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.model.AssetType
import com.example.data.model.StudioAsset
import com.example.localization.StudioStrings
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedGlass
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateCarbon
import com.example.util.AssetBridge

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AssetStudioSheet(
    assets: List<StudioAsset>,
    strings: StudioStrings,
    onImportAsset: (Uri, AssetType) -> Unit,
    onRemoveAsset: (String) -> Unit,
    onPlayAudio: (StudioAsset) -> Unit,
    onStopAudio: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var active3dAssetId by remember { mutableStateOf<String?>(null) }
    var wireframeMode by remember { mutableStateOf(false) }
    var playingAudioId by remember { mutableStateOf<String?>(null) }

    val model3dPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportAsset(uri, AssetType.MODEL_3D)
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportAsset(uri, AssetType.AUDIO)
    }

    // Play Policy compliant zero-permission Android Photo Picker
    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onImportAsset(uri, AssetType.IMAGE)
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        color = ObsidianBg
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SlateCarbon)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("close_asset_studio_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = strings.close)
                    }
                    Text(
                        text = strings.assetStudio,
                        style = MaterialTheme.typography.titleLarge,
                        color = EmeraldGlow
                    )
                }
                Text(
                    text = "${assets.size} loaded",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan
                )
            }

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = SlateCarbon,
                contentColor = EmeraldGlow
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(strings.tab3dModels, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    icon = { Icon(Icons.Default.ViewInAr, contentDescription = null) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(strings.tabAudio, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    icon = { Icon(Icons.Default.AudioFile, contentDescription = null) }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text(strings.tabImages, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    icon = { Icon(Icons.Default.Image, contentDescription = null) }
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        Button(
                            onClick = { model3dPicker.launch(arrayOf("*/*")) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("upload_3d_model_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldGlow, contentColor = ObsidianBg)
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.upload3dModel)
                        }
                        Spacer(Modifier.height(12.dp))

                        val models = assets.filter { it.type == AssetType.MODEL_3D }
                        val previewModel = models.firstOrNull { it.id == active3dAssetId } ?: models.firstOrNull()

                        if (previewModel != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${previewModel.handle} (${previewModel.alias})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricCyan
                                )
                                FilterChip(
                                    selected = wireframeMode,
                                    onClick = { wireframeMode = !wireframeMode },
                                    label = { Text(strings.wireframeToggle) },
                                    leadingIcon = { Icon(Icons.Default.GridOn, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            val viewerHtml = remember(previewModel.id, wireframeMode) {
                                AssetBridge.buildThreeJsMiniViewerHtml(
                                    previewModel.dataUri,
                                    previewModel.displayName,
                                    wireframeMode
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
                            ) {
                                AndroidView(
                                    modifier = Modifier.fillMaxSize(),
                                    factory = { ctx ->
                                        WebView(ctx).apply {
                                            settings.javaScriptEnabled = true
                                            settings.domStorageEnabled = true
                                            settings.useWideViewPort = true
                                            settings.loadWithOverviewMode = true
                                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                            webChromeClient = WebChromeClient()
                                            webViewClient = WebViewClient()
                                        }
                                    },
                                    update = { webView ->
                                        val tag = "${previewModel.id}_$wireframeMode"
                                        if (webView.tag != tag) {
                                            webView.tag = tag
                                            webView.loadDataWithBaseURL("https://owlai.local/", viewerHtml, "text/html", "UTF-8", null)
                                        }
                                    }
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                        }

                        AssetList(
                            items = models,
                            emptyHint = strings.noAssetsHint,
                            onSelect = { active3dAssetId = it.id },
                            onDelete = onRemoveAsset
                        )
                    }

                    1 -> {
                        Button(
                            onClick = { audioPicker.launch(arrayOf("audio/*")) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("upload_audio_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg)
                        ) {
                            Icon(Icons.Default.AudioFile, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.uploadAudio)
                        }
                        Spacer(Modifier.height(12.dp))

                        val audioAssets = assets.filter { it.type == AssetType.AUDIO }
                        if (audioAssets.isEmpty()) {
                            EmptyAssetHint(strings.noAssetsHint)
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(audioAssets, key = { it.id }) { asset ->
                                    val isPlaying = playingAudioId == asset.id
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, GlassBorder, RoundedCornerShape(16.dp)),
                                        shape = RoundedCornerShape(16.dp),
                                        color = ElevatedGlass
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            IconButton(
                                                onClick = {
                                                    if (isPlaying) {
                                                        playingAudioId = null
                                                        onStopAudio()
                                                    } else {
                                                        playingAudioId = asset.id
                                                        onPlayAudio(asset)
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                                    contentDescription = "Play/Stop",
                                                    tint = EmeraldGlow
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = asset.displayName,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${asset.handle} • ${asset.alias}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ElectricCyan
                                                )
                                                if (isPlaying) {
                                                    Spacer(Modifier.height(6.dp))
                                                    AnimatedAudioWaveform()
                                                }
                                            }
                                            IconButton(onClick = { onRemoveAsset(asset.id) }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        OutlinedButton(
                            onClick = {
                                imagePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("upload_image_asset_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, tint = EmeraldGlow)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.uploadImage, color = EmeraldGlow)
                        }
                        Spacer(Modifier.height(12.dp))

                        val imageAssets = assets.filter { it.type == AssetType.IMAGE }
                        if (imageAssets.isEmpty()) {
                            EmptyAssetHint(strings.noAssetsHint)
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(imageAssets, key = { it.id }) { asset ->
                                    val bmp = remember(asset.id) {
                                        asset.rawBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                                    }
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, GlassBorder, RoundedCornerShape(16.dp)),
                                        shape = RoundedCornerShape(16.dp),
                                        color = ElevatedGlass
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (bmp != null) {
                                                Image(
                                                    bitmap = bmp.asImageBitmap(),
                                                    contentDescription = asset.displayName,
                                                    modifier = Modifier
                                                        .size(56.dp)
                                                        .clip(RoundedCornerShape(10.dp)),
                                                    contentScale = ContentScale.Crop
                                                )
                                                Spacer(Modifier.width(12.dp))
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = asset.displayName,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val dims = if (asset.widthPx != null && asset.heightPx != null) {
                                                    "${asset.widthPx}×${asset.heightPx}px"
                                                } else {
                                                    "${asset.sizeBytes / 1024} KB"
                                                }
                                                Text(
                                                    text = "${asset.handle} • ${asset.alias} • $dims",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = EmeraldGlow
                                                )
                                            }
                                            IconButton(onClick = { onRemoveAsset(asset.id) }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AssetList(
    items: List<StudioAsset>,
    emptyHint: String,
    onSelect: (StudioAsset) -> Unit,
    onDelete: (String) -> Unit
) {
    if (items.isEmpty()) {
        EmptyAssetHint(emptyHint)
    } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items, key = { it.id }) { asset ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
                        .clickable { onSelect(asset) },
                    shape = RoundedCornerShape(14.dp),
                    color = ElevatedGlass
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.ViewInAr, contentDescription = null, tint = EmeraldGlow)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(asset.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${asset.handle} • ${asset.alias} • ${asset.sizeBytes / 1024} KB", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                        }
                        IconButton(onClick = { onDelete(asset.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyAssetHint(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
            .background(SlateCarbon, RoundedCornerShape(16.dp))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AnimatedAudioWaveform() {
    val infinite = rememberInfiniteTransition(label = "wave")
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(18.dp)
    ) {
        repeat(10) { idx ->
            val scale by infinite.animateFloat(
                initialValue = 0.25f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(320 + idx * 45),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "bar_$idx"
            )
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height((16 * scale).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (idx % 2 == 0) EmeraldGlow else ElectricCyan)
            )
        }
    }
}
