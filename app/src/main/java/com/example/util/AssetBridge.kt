package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.data.model.AssetType
import com.example.data.model.StudioAsset
import java.io.ByteArrayOutputStream
import java.util.UUID

object AssetBridge {
    private const val MAX_INLINE_BYTES = 15 * 1024 * 1024 // Keep safely under 20MB inline limit

    fun importFromUri(
        context: Context,
        uri: Uri,
        forcedType: AssetType? = null,
        existingCountForType: Int
    ): StudioAsset? {
        val cr = context.contentResolver
        val fileName = queryDisplayName(context, uri) ?: "asset_${System.currentTimeMillis()}"
        val detectedMime = cr.getType(uri) ?: guessMimeFromName(fileName)
        val type = forcedType ?: inferAssetType(fileName, detectedMime)

        val bytes = cr.openInputStream(uri)?.use { input ->
            val buffer = ByteArrayOutputStream()
            val data = ByteArray(16384)
            var total = 0
            while (true) {
                val read = input.read(data)
                if (read <= 0) break
                total += read
                if (total > MAX_INLINE_BYTES) break
                buffer.write(data, 0, read)
            }
            buffer.toByteArray()
        } ?: return null

        var widthPx: Int? = null
        var heightPx: Int? = null
        if (type == AssetType.IMAGE) {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            if (opts.outWidth > 0 && opts.outHeight > 0) {
                widthPx = opts.outWidth
                heightPx = opts.outHeight
            }
        }

        val index = existingCountForType + 1
        val handle = when (type) {
            AssetType.MODEL_3D -> "ASSET_3D_$index"
            AssetType.AUDIO -> "ASSET_AUDIO_$index"
            AssetType.IMAGE -> "ASSET_IMG_$index"
            AssetType.VIDEO -> "ASSET_VIDEO_$index"
        }
        val cleanStem = fileName.substringBeforeLast('.')
            .lowercase()
            .replace(Regex("[^a-z0-9_]+"), "_")
            .trim('_')
            .ifBlank { "item_$index" }
        val alias = when (type) {
            AssetType.MODEL_3D -> "@model_$cleanStem"
            AssetType.AUDIO -> "@sound_$cleanStem"
            AssetType.IMAGE -> "@tex_$cleanStem"
            AssetType.VIDEO -> "@video_$cleanStem"
        }

        val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val dataUri = "data:$detectedMime;base64,$base64"

        return StudioAsset(
            id = UUID.randomUUID().toString(),
            handle = handle,
            alias = alias,
            type = type,
            displayName = fileName,
            mimeType = detectedMime,
            dataUri = dataUri,
            rawBytes = bytes,
            widthPx = widthPx,
            heightPx = heightPx,
            sizeBytes = bytes.size.toLong()
        )
    }

    fun fromBitmap(
        bitmap: Bitmap,
        displayName: String,
        existingImageCount: Int
    ): StudioAsset {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        val bytes = stream.toByteArray()
        val index = existingImageCount + 1
        val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return StudioAsset(
            id = UUID.randomUUID().toString(),
            handle = "ASSET_IMG_$index",
            alias = "@tex_ai_$index",
            type = AssetType.IMAGE,
            displayName = displayName,
            mimeType = "image/png",
            dataUri = "data:image/png;base64,$base64",
            rawBytes = bytes,
            widthPx = bitmap.width,
            heightPx = bitmap.height,
            sizeBytes = bytes.size.toLong()
        )
    }

    fun fromAudioBytes(
        bytes: ByteArray,
        mimeType: String,
        displayName: String,
        existingAudioCount: Int
    ): StudioAsset {
        val index = existingAudioCount + 1
        val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return StudioAsset(
            id = UUID.randomUUID().toString(),
            handle = "ASSET_AUDIO_$index",
            alias = "@sound_ai_$index",
            type = AssetType.AUDIO,
            displayName = displayName,
            mimeType = mimeType,
            dataUri = "data:$mimeType;base64,$base64",
            rawBytes = bytes,
            sizeBytes = bytes.size.toLong()
        )
    }

    fun injectAssetsAndErrorBridge(
        rawHtml: String,
        assets: List<StudioAsset>,
        includeErrorBridge: Boolean = true
    ): String {
        var resolved = rawHtml.trim()
        for (asset in assets) {
            resolved = resolved.replace(asset.handle, asset.dataUri)
            resolved = resolved.replace(asset.alias, asset.dataUri)
        }

        // Ensure standalone HTML works properly both in WebView and when downloaded & opened in Chrome
        if (!resolved.contains("<html", ignoreCase = true)) {
            resolved = """
                <!DOCTYPE html>
                <html>
                <head>
                  <meta charset="utf-8">
                  <meta name="viewport" content="width=device-width,initial-scale=1.0,maximum-scale=1.0,user-scalable=no">
                </head>
                <body>
                  $resolved
                </body>
                </html>
            """.trimIndent()
        } else if (!resolved.contains("<!doctype", ignoreCase = true)) {
            resolved = "<!DOCTYPE html>\n$resolved"
        }

        if (!includeErrorBridge) return resolved

        val bridgeScript = """
            <script>
              (function() {
                if (window.__owlBridgeInstalled) return;
                window.__owlBridgeInstalled = true;
                function reportErr(msg) {
                  try {
                    if (window.OwlSandbox && typeof window.OwlSandbox.onJsError === 'function') {
                      window.OwlSandbox.onJsError(String(msg));
                    }
                  } catch (_) {}
                }
                window.addEventListener('error', function(e) {
                  reportErr((e.message || 'Script Error') + (e.lineno ? ' (line ' + e.lineno + ')' : ''));
                });
                window.addEventListener('unhandledrejection', function(e) {
                  reportErr('Unhandled Promise Rejection: ' + (e.reason && e.reason.message ? e.reason.message : e.reason));
                });
                var origErr = console.error;
                console.error = function() {
                  try {
                    var joined = Array.prototype.slice.call(arguments).join(' ');
                    if (joined) reportErr(joined);
                  } catch (_) {}
                  if (origErr) return origErr.apply(console, arguments);
                };
              })();
            </script>
        """.trimIndent()

        return when {
            resolved.contains("<head>", ignoreCase = true) ->
                resolved.replaceFirst(Regex("<head>", RegexOption.IGNORE_CASE), "<head>\n$bridgeScript")
            resolved.contains("<html", ignoreCase = true) -> {
                val htmlTagMatch = Regex("<html[^>]*>", RegexOption.IGNORE_CASE).find(resolved)
                if (htmlTagMatch != null) {
                    resolved.replaceRange(htmlTagMatch.range, "${htmlTagMatch.value}\n<head>$bridgeScript</head>")
                } else {
                    "$bridgeScript\n$resolved"
                }
            }
            else -> "$bridgeScript\n$resolved"
        }
    }

    fun buildThreeJsMiniViewerHtml(modelDataUri: String, fileName: String, wireframe: Boolean): String {
        val isFbx = fileName.lowercase().endsWith(".fbx")
        val safeUri = modelDataUri.replace("\"", "")
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8">
              <meta name="viewport" content="width=device-width,initial-scale=1.0,maximum-scale=1.0,user-scalable=no">
              <style>
                html,body { margin:0; padding:0; width:100%; height:100%; overflow:hidden; background:#090D12; }
                canvas { display:block; width:100%; height:100%; touch-action:none; }
                #hud { position:fixed; bottom:8px; left:10px; right:10px; color:#00F5A0; font:12px monospace; pointer-events:none; text-shadow:0 1px 4px #000; }
              </style>
              <script type="importmap">
                {
                  "imports": {
                    "three": "https://unpkg.com/three@0.170.0/build/three.module.js",
                    "three/addons/": "https://unpkg.com/three@0.170.0/examples/jsm/"
                  }
                }
              </script>
            </head>
            <body>
              <div id="hud">Loading 3D asset...</div>
              <script type="module">
                import * as THREE from 'three';
                import { OrbitControls } from 'three/addons/controls/OrbitControls.js';
                import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';
                import { FBXLoader } from 'three/addons/loaders/FBXLoader.js';

                const hud = document.getElementById('hud');
                const scene = new THREE.Scene();
                scene.background = new THREE.Color(0x090D12);

                const camera = new THREE.PerspectiveCamera(48, window.innerWidth / window.innerHeight, 0.01, 500);
                camera.position.set(2.5, 1.8, 3.2);

                const renderer = new THREE.WebGLRenderer({ antialias: true });
                renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
                renderer.setSize(window.innerWidth, window.innerHeight);
                document.body.appendChild(renderer.domElement);

                const controls = new OrbitControls(camera, renderer.domElement);
                controls.enableDamping = true;
                controls.autoRotate = true;
                controls.autoRotateSpeed = 1.2;

                scene.add(new THREE.AmbientLight(0xffffff, 0.9));
                const dir = new THREE.DirectionalLight(0x00F5A0, 1.6);
                dir.position.set(4, 8, 5);
                scene.add(dir);
                const rim = new THREE.DirectionalLight(0x00D9F5, 1.1);
                rim.position.set(-5, 3, -4);
                scene.add(rim);

                const grid = new THREE.GridHelper(6, 12, 0x00F5A0, 0x1E293B);
                scene.add(grid);

                function centerAndFit(obj) {
                  obj.traverse((child) => {
                    if (child.isMesh && child.material) {
                      const mats = Array.isArray(child.material) ? child.material : [child.material];
                      mats.forEach(m => { m.wireframe = ${if (wireframe) "true" else "false"}; });
                    }
                  });
                  const box = new THREE.Box3().setFromObject(obj);
                  const size = new THREE.Vector3();
                  const center = new THREE.Vector3();
                  box.getSize(size);
                  box.getCenter(center);
                  const maxDim = Math.max(size.x, size.y, size.z) || 1;
                  const scale = 2.0 / maxDim;
                  obj.scale.multiplyScalar(scale);
                  obj.position.sub(center.multiplyScalar(scale));
                  obj.position.y += (size.y * scale) * 0.5;
                  scene.add(obj);
                  hud.textContent = "Ready • Touch drag to orbit • Pinch to zoom";
                }

                try {
                  const dataUri = "$safeUri";
                  if (${if (isFbx) "true" else "false"}) {
                    new FBXLoader().load(dataUri, (obj) => centerAndFit(obj), undefined, (err) => {
                      hud.textContent = "FBX error: " + (err.message || err);
                    });
                  } else {
                    new GLTFLoader().load(dataUri, (gltf) => centerAndFit(gltf.scene), undefined, (err) => {
                      hud.textContent = "GLB/GLTF error: " + (err.message || err);
                    });
                  }
                } catch (e) {
                  hud.textContent = "Viewer error: " + e.message;
                }

                window.addEventListener('resize', () => {
                  camera.aspect = window.innerWidth / window.innerHeight;
                  camera.updateProjectionMatrix();
                  renderer.setSize(window.innerWidth, window.innerHeight);
                });

                function animate() {
                  requestAnimationFrame(animate);
                  controls.update();
                  renderer.render(scene, camera);
                }
                animate();
              </script>
            </body>
            </html>
        """.trimIndent()
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    private fun guessMimeFromName(name: String): String {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".glb") -> "model/gltf-binary"
            lower.endsWith(".gltf") -> "model/gltf+json"
            lower.endsWith(".fbx") -> "application/octet-stream"
            lower.endsWith(".mp3") -> "audio/mpeg"
            lower.endsWith(".wav") -> "audio/wav"
            lower.endsWith(".ogg") -> "audio/ogg"
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".webp") -> "image/webp"
            lower.endsWith(".mp4") -> "video/mp4"
            else -> "image/jpeg"
        }
    }

    private fun inferAssetType(name: String, mime: String): AssetType {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".glb") || lower.endsWith(".gltf") || lower.endsWith(".fbx") || mime.contains("gltf") -> AssetType.MODEL_3D
            mime.startsWith("audio/") || lower.endsWith(".mp3") || lower.endsWith(".wav") || lower.endsWith(".ogg") -> AssetType.AUDIO
            mime.startsWith("video/") || lower.endsWith(".mp4") -> AssetType.VIDEO
            else -> AssetType.IMAGE
        }
    }
}
