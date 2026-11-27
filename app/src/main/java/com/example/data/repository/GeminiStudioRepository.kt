package com.example.data.repository

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.AssetType
import com.example.data.model.FreeFallbackChain
import com.example.data.model.StudioAsset
import com.example.data.model.StudioMessage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "GeminiStudioRepo"
private const val AI_TIMEOUT_MS = 60_000L

sealed interface AgentStreamEvent {
    data class Chunk(val accumulatedText: String, val activeModel: String) : AgentStreamEvent
    data class ModelSwitched(val newModel: String) : AgentStreamEvent
    data class Completed(
        val fullText: String,
        val thinkingPlan: String,
        val htmlArtifact: String,
        val groundingSources: List<String>,
        val modelUsed: String
    ) : AgentStreamEvent
}

data class MediaGenerationOutcome(
    val bitmap: Bitmap? = null,
    val audioBytes: ByteArray? = null,
    val audioMimeType: String = "audio/wav",
    val videoBytes: ByteArray? = null,
    val videoMimeType: String = "video/mp4",
    val text: String = ""
)

class GeminiStudioRepository {

    private val aiBackend by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI())
    }

    private fun buildSystemInstruction(
        languageCode: String,
        assets: List<StudioAsset>
    ): Content {
        val assetContext = if (assets.isEmpty()) {
            "No custom user assets are currently loaded."
        } else {
            assets.joinToString("\n") { a ->
                "- Handle: ${a.handle} (alias: ${a.alias}), Type: ${a.type.name}, Name: ${a.displayName}, MIME: ${a.mimeType}"
            }
        }

        val langDirective = if (languageCode.startsWith("ar")) {
            "CRITICAL: Respond in natural, fluent Arabic (العربية) for all explanations and agent plans. Keep HTML/CSS/JS code and technical identifiers in standard syntax."
        } else {
            "Respond in the language matching locale '$languageCode' (or the language of the user's prompt)."
        }

        val prompt = """
            You are OwlAi 1MG Pixel, a helpful, thoughtful AI assistant, coding partner, and interactive web/3D creator.
            $langDirective

            OPERATING MODES:
            1. MODE A — Natural Conversation, Ideas & Knowledge Q&A (DEFAULT):
               For greetings, brainstorming, explanations, writing, general questions, or coding snippets that are not a full standalone app/game, respond naturally and directly like a friendly expert. Do NOT emit [AGENT_PLAN] or full HTML documents unless the user asks you to build, code, or create an interactive app, webpage, tool, or game.
            2. MODE B — Playable Web App & 2D/3D Game Builder:
               When the user asks to build a game, simulation, tool, or interactive webpage:
               - Briefly outline your architecture inside [AGENT_PLAN]...[/AGENT_PLAN] tags.
               - Deliver a 100% complete, runnable, self-contained single-file HTML5 document inside a single ```html ... ``` code fence (start with <!DOCTYPE html><html> and end with </html>).
               - Must work smoothly BOTH inside Android WebView AND when downloaded as an .html file and opened in Chrome/desktop/mobile browsers:
                 * Include <meta charset="utf-8"> and <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">.
                 * Put all CSS and JavaScript inline inside the single HTML file. Never leave TODOs, placeholders, or missing functions.
                 * Support both mobile touch controls (on-screen virtual joystick/buttons or touch gestures with touch-action: none) AND desktop keyboard/mouse controls.
                 * If building a 3D experience, load Three.js cleanly from https://unpkg.com/three@0.170.0/build/three.module.js (or https://cdn.jsdelivr.net/npm/three@0.170.0/build/three.module.js) via <script type="importmap">, include a try/catch error overlay fallback if offline, and generate procedural geometries/textures when no custom assets are loaded.
                 * Reference any loaded user assets verbatim by their Handle (e.g., ASSET_3D_1, ASSET_AUDIO_1, ASSET_IMG_1) so the sandbox & exporter automatically embed live Data URIs.

            CURRENTLY LOADED USER ASSETS:
            $assetContext
        """.trimIndent()

        return content { text(prompt) }
    }

    private fun createChatModel(
        modelName: String,
        languageCode: String,
        assets: List<StudioAsset>,
        highThinking: Boolean,
        useSearchGrounding: Boolean,
        useMapsGrounding: Boolean
    ): GenerativeModel {
        val tools = buildList {
            if (useSearchGrounding) add(Tool.googleSearch())
            if (useMapsGrounding) add(Tool.googleMaps())
        }.ifEmpty { null }

        val config = if (highThinking) {
            // Per Thinking Mode guidelines: gemini-4-argon with ThinkingLevel.HIGH and NO maxOutputTokens
            generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.HIGH
                }
            }
        } else {
            generationConfig {
                temperature = 0.7f
            }
        }

        return aiBackend.generativeModel(
            modelName = modelName,
            generationConfig = config,
            tools = tools,
            systemInstruction = buildSystemInstruction(languageCode, assets)
        )
    }

    fun streamAgentResponse(
        historyMessages: List<StudioMessage>,
        userPrompt: String,
        attachedImages: List<Bitmap>,
        preferredModel: String,
        languageCode: String,
        assets: List<StudioAsset>,
        highThinking: Boolean,
        useSearchGrounding: Boolean,
        useMapsGrounding: Boolean
    ): Flow<AgentStreamEvent> = flow {
        val candidateModels = buildFallbackSequence(
            preferredModel = if (highThinking) "gemini-4-argon" else preferredModel
        )

        val chatHistory = buildSanitizedHistory(historyMessages, userPrompt)

        var lastError: Exception? = null
        var previousFailedWithQuota = false

        for ((idx, candidateModel) in candidateModels.withIndex()) {
            if (idx > 0 && previousFailedWithQuota) {
                emit(AgentStreamEvent.ModelSwitched(candidateModel))
            }

            // Try with requested grounding tools first, then gracefully degrade tools if model rejects them
            val toolConfigs = if (useSearchGrounding || useMapsGrounding) {
                listOf(Pair(useSearchGrounding, useMapsGrounding), Pair(false, false))
            } else {
                listOf(Pair(false, false))
            }

            var succeededForModel = false
            var shouldFallbackNextModel = false
            previousFailedWithQuota = false

            for ((trySearch, tryMaps) in toolConfigs) {
                try {
                    val model = createChatModel(
                        modelName = candidateModel,
                        languageCode = languageCode,
                        assets = assets,
                        highThinking = highThinking && candidateModel == "gemini-4-argon",
                        useSearchGrounding = trySearch,
                        useMapsGrounding = tryMaps
                    )
                    val chat = model.startChat(history = chatHistory)
                    val userContent = content("user") {
                        attachedImages.forEach { bmp -> image(bmp) }
                        text(userPrompt)
                    }

                    val buffer = StringBuilder()
                    val groundingSet = linkedSetOf<String>()

                    withTimeout(AI_TIMEOUT_MS) {
                        chat.sendMessageStream(userContent).collect { chunk ->
                            val chunkText = chunk.text.orEmpty()
                            if (chunkText.isNotEmpty()) {
                                buffer.append(chunkText)
                                emit(AgentStreamEvent.Chunk(buffer.toString(), candidateModel))
                            }
                            chunk.candidates.firstOrNull()?.groundingMetadata?.groundingChunks?.forEach { gChunk ->
                                val webTitle = gChunk.web?.title
                                val webUri = gChunk.web?.uri
                                if (!webUri.isNullOrBlank()) {
                                    groundingSet.add(if (!webTitle.isNullOrBlank()) "$webTitle — $webUri" else webUri)
                                }
                            }
                        }
                    }

                    val full = buffer.toString()
                    if (full.isBlank()) {
                        throw IllegalStateException("Model returned an empty response.")
                    }

                    val (plan, html, cleanBody) = parseAgentResponse(full)
                    emit(
                        AgentStreamEvent.Completed(
                            fullText = cleanBody,
                            thinkingPlan = plan,
                            htmlArtifact = html,
                            groundingSources = groundingSet.toList(),
                            modelUsed = candidateModel
                        )
                    )
                    succeededForModel = true
                    break
                } catch (e: CancellationException) {
                    throw e
                } catch (e: TimeoutCancellationException) {
                    lastError = e
                    shouldFallbackNextModel = true
                    break
                } catch (e: Exception) {
                    lastError = e
                    val msg = (e.localizedMessage ?: e.toString()).lowercase()
                    Log.w(TAG, "Attempt failed on $candidateModel (search=$trySearch, maps=$tryMaps): $msg")

                    if (isQuotaOrServiceError(e, msg)) {
                        previousFailedWithQuota = true
                        shouldFallbackNextModel = true
                        break
                    }
                    // If tool is unsupported on this tier, retry this same model without grounding tools
                    if (trySearch || tryMaps) {
                        continue
                    }
                    // Fallback silently on unsupported/billing model errors (e.g. Blaze-only Argon)
                    if (isModelUnavailableOrBillingError(msg)) {
                        shouldFallbackNextModel = true
                        break
                    }
                    shouldFallbackNextModel = false
                    break
                }
            }

            if (succeededForModel) return@flow
            if (!shouldFallbackNextModel) break
        }

        throw lastError ?: IllegalStateException("All configured Gemini models failed to respond.")
    }

    suspend fun autoFixHtmlError(
        brokenHtml: String,
        errorMessage: String,
        languageCode: String
    ): String {
        val prompt = """
            Fix the JavaScript/HTML runtime error below in this self-contained HTML5/Three.js document.
            Error: $errorMessage
            Language for brief explanation: $languageCode
            Return the complete fixed document inside a ```html ... ``` block.

            CODE:
            $brokenHtml
        """.trimIndent()

        val models = listOf("gemini-3.8-flash", "gemini-3.5-flash-lite")
        var lastErr: Exception? = null
        for (modelId in models) {
            try {
                val model = aiBackend.generativeModel(modelId)
                val response = withTimeout(AI_TIMEOUT_MS) {
                    model.generateContent(prompt)
                }
                val text = response.text.orEmpty()
                val (_, html, _) = parseAgentResponse(text)
                if (html.isNotBlank()) return html
                if (text.contains("<html", ignoreCase = true)) return text
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastErr = e
            }
        }
        throw lastErr ?: IllegalStateException("Unable to auto-fix HTML error.")
    }

    suspend fun generateOrEditImage(
        prompt: String,
        inputBitmap: Bitmap?,
        useProQuality: Boolean,
        resolution: ImageSize,
        aspectRatio: AspectRatio
    ): MediaGenerationOutcome {
        val modelId = if (useProQuality) "gemini-3-pro-image" else "gemini-nano-banana-2.1"
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE, ResponseModality.TEXT)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(aspectRatio)
                .setImageSize(resolution)
                .build()
        }
        val model = aiBackend.generativeModel(modelName = modelId, generationConfig = config)
        val response = withTimeout(AI_TIMEOUT_MS) {
            if (inputBitmap != null) {
                model.generateContent(
                    content {
                        image(inputBitmap)
                        text(prompt)
                    }
                )
            } else {
                model.generateContent(prompt)
            }
        }
        val parts = response.candidates.firstOrNull()?.content?.parts.orEmpty()
        val imagePart = parts.filterIsInstance<ImagePart>().firstOrNull()
        val text = response.text.orEmpty()
        return MediaGenerationOutcome(
            bitmap = imagePart?.image,
            text = text
        )
    }

    suspend fun analyzeMedia(
        prompt: String,
        imageBitmap: Bitmap?,
        videoBytes: ByteArray?,
        videoMimeType: String
    ): String {
        val model = aiBackend.generativeModel("gemini-3.8-flash")
        val response = withTimeout(AI_TIMEOUT_MS) {
            model.generateContent(
                content {
                    if (imageBitmap != null) image(imageBitmap)
                    if (videoBytes != null) inlineData(videoBytes, videoMimeType)
                    text(prompt)
                }
            )
        }
        return response.text?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Gemini returned an empty analysis.")
    }

    suspend fun generateSpeech(textToSpeak: String): MediaGenerationOutcome {
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.AUDIO)
        }
        val model = aiBackend.generativeModel(
            modelName = "gemini-3.1-flash-tts-preview",
            generationConfig = config
        )
        val response = withTimeout(AI_TIMEOUT_MS) {
            model.generateContent(textToSpeak)
        }
        val audioPart = response.candidates.firstOrNull()?.content?.parts
            ?.filterIsInstance<InlineDataPart>()
            ?.firstOrNull()
        return MediaGenerationOutcome(
            audioBytes = audioPart?.inlineData,
            audioMimeType = audioPart?.mimeType ?: "audio/pcm",
            text = response.text.orEmpty()
        )
    }

    suspend fun transcribeAudio(wavBytes: ByteArray, languageCode: String): String {
        val model = aiBackend.generativeModel("gemini-3.8-flash")
        val response = withTimeout(AI_TIMEOUT_MS) {
            model.generateContent(
                content {
                    inlineData(wavBytes, "audio/wav")
                    text("Transcribe the spoken audio accurately in its original language (hint: $languageCode). Return only the transcript text.")
                }
            )
        }
        return response.text?.trim().orEmpty()
    }

    suspend fun generateMusic(prompt: String, fullLengthPro: Boolean): MediaGenerationOutcome {
        val modelId = if (fullLengthPro) "lyria-3-pro-preview" else "lyria-3-clip-preview"
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.AUDIO)
        }
        val model = aiBackend.generativeModel(
            modelName = modelId,
            generationConfig = config
        )
        val response = withTimeout(AI_TIMEOUT_MS) {
            model.generateContent(prompt)
        }
        val audioPart = response.candidates.firstOrNull()?.content?.parts
            ?.filterIsInstance<InlineDataPart>()
            ?.firstOrNull()
        return MediaGenerationOutcome(
            audioBytes = audioPart?.inlineData,
            audioMimeType = audioPart?.mimeType ?: "audio/wav",
            text = response.text.orEmpty()
        )
    }

    suspend fun animateImageToVideo(
        inputBitmap: Bitmap,
        prompt: String,
        aspectRatioLabel: String
    ): MediaGenerationOutcome {
        val model = aiBackend.generativeModel("gemini-omni-1.2-flash")
        val response = withTimeout(AI_TIMEOUT_MS) {
            model.generateContent(
                content {
                    image(inputBitmap)
                    text("Animate this image into a smooth $aspectRatioLabel video clip. Motion prompt: $prompt")
                }
            )
        }
        val videoPart = response.candidates.firstOrNull()?.content?.parts
            ?.filterIsInstance<InlineDataPart>()
            ?.firstOrNull()
        return MediaGenerationOutcome(
            videoBytes = videoPart?.inlineData,
            videoMimeType = videoPart?.mimeType ?: "video/mp4",
            text = response.text.orEmpty()
        )
    }

    suspend fun runLiveVoiceTurn(
        wavBytes: ByteArray,
        languageCode: String
    ): MediaGenerationOutcome {
        val textModel = aiBackend.generativeModel(
            modelName = "gemini-3.8-flash",
            systemInstruction = content {
                text("You are OwlAi 1MG Pixel Live Voice Assistant. Respond conversationally and concisely in locale '$languageCode'.")
            }
        )
        val replyText = withTimeout(AI_TIMEOUT_MS) {
            textModel.generateContent(
                content {
                    inlineData(wavBytes, "audio/wav")
                    text("Listen to the user audio and reply naturally and concisely.")
                }
            ).text.orEmpty()
        }
        if (replyText.isBlank()) {
            return MediaGenerationOutcome(text = "")
        }
        return try {
            val ttsOutcome = generateSpeech(replyText.take(600))
            ttsOutcome.copy(text = replyText)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            MediaGenerationOutcome(text = replyText)
        }
    }

    private fun buildSanitizedHistory(
        historyMessages: List<StudioMessage>,
        currentUserPrompt: String
    ): List<Content> {
        val raw = historyMessages
            .filter { it.content.isNotBlank() || it.htmlArtifact.isNotBlank() }
            .takeLast(14)
            .toMutableList()

        // Drop trailing user message if Firestore already emitted the just-sent prompt
        while (raw.isNotEmpty() && raw.last().role != "model" && raw.last().content.trim() == currentUserPrompt.trim()) {
            raw.removeAt(raw.lastIndex)
        }
        // Ensure strict alternating turns and never end history on a user turn before sendMessageStream
        val alternating = mutableListOf<StudioMessage>()
        for (msg in raw) {
            val normalizedRole = if (msg.role == "model") "model" else "user"
            if (alternating.isEmpty() && normalizedRole != "user") {
                continue
            }
            if (alternating.isNotEmpty() && alternating.last().role == normalizedRole) {
                alternating[alternating.lastIndex] = msg.copy(role = normalizedRole)
            } else {
                alternating.add(msg.copy(role = normalizedRole))
            }
        }
        while (alternating.isNotEmpty() && alternating.last().role == "user") {
            alternating.removeAt(alternating.lastIndex)
        }

        return alternating.map { msg ->
            content(role = msg.role) {
                val combined = buildString {
                    append(msg.content)
                    if (msg.htmlArtifact.isNotBlank()) {
                        append("\n```html\n")
                        append(msg.htmlArtifact.take(12000))
                        append("\n```")
                    }
                }
                text(combined)
            }
        }
    }

    private fun buildFallbackSequence(preferredModel: String): List<String> {
        val result = mutableListOf<String>()
        result.add(preferredModel)
        for (fallback in FreeFallbackChain) {
            if (!result.contains(fallback)) {
                result.add(fallback)
            }
        }
        return result
    }

    private fun isModelUnavailableOrBillingError(lowerMessage: String): Boolean {
        return lowerMessage.contains("404") ||
            lowerMessage.contains("not found") ||
            lowerMessage.contains("unsupported") ||
            lowerMessage.contains("billing") ||
            lowerMessage.contains("blaze")
    }

    private fun isQuotaOrServiceError(e: Exception, lowerMessage: String): Boolean {
        return e is QuotaExceededException ||
            lowerMessage.contains("429") ||
            lowerMessage.contains("503") ||
            lowerMessage.contains("quota") ||
            lowerMessage.contains("rate limit") ||
            lowerMessage.contains("resource exhausted") ||
            lowerMessage.contains("try again later") ||
            lowerMessage.contains("overloaded")
    }

    companion object {
        fun parseAgentResponse(raw: String): Triple<String, String, String> {
            val planRegex = Regex("\\[AGENT_PLAN\\](.*?)\\[/AGENT_PLAN\\]", RegexOption.DOT_MATCHES_ALL)
            val planMatch = planRegex.find(raw)
            val plan = planMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val withoutPlan = if (planMatch != null) raw.replace(planMatch.value, "").trim() else raw

            // 1. Standard closed ```html ... ``` fence
            val htmlFenceRegex = Regex("```html\\s*(.*?)```", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            val htmlFenceMatch = htmlFenceRegex.find(withoutPlan)
            if (htmlFenceMatch != null) {
                val html = htmlFenceMatch.groupValues[1].trim()
                val body = withoutPlan.replace(htmlFenceMatch.value, "").trim()
                return Triple(plan, html, body)
            }

            // 2. Closed generic ``` ... ``` fence containing an HTML document
            val genericFenceRegex = Regex("```(?:[a-zA-Z0-9_-]*)\\s*(.*?)```", RegexOption.DOT_MATCHES_ALL)
            val genericMatch = genericFenceRegex.findAll(withoutPlan).firstOrNull { match ->
                val inner = match.groupValues[1]
                inner.contains("<!doctype html", ignoreCase = true) ||
                    inner.contains("<html", ignoreCase = true) ||
                    (inner.contains("<canvas", ignoreCase = true) && inner.contains("<script", ignoreCase = true))
            }
            if (genericMatch != null) {
                val html = genericMatch.groupValues[1].trim()
                val body = withoutPlan.replace(genericMatch.value, "").trim()
                return Triple(plan, html, body)
            }

            // 3. Unclosed ```html fence (e.g. while streaming or if output truncated)
            val openHtmlFenceRegex = Regex("```html\\s*(.*)$", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            val openMatch = openHtmlFenceRegex.find(withoutPlan)
            if (openMatch != null) {
                val html = openMatch.groupValues[1].trim().removeSuffix("```").trim()
                val body = withoutPlan.replace(openMatch.value, "").trim()
                return Triple(plan, html, body)
            }

            // 4. Raw unfenced HTML document
            val rawHtmlRegex = Regex("(<!DOCTYPE\\s+html[^>]*>.*?</html>|<html[^>]*>.*?</html>)", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            val rawMatch = rawHtmlRegex.find(withoutPlan)
            if (rawMatch != null) {
                val html = rawMatch.value.trim()
                val body = withoutPlan.replace(rawMatch.value, "").trim()
                return Triple(plan, html, body)
            }

            return Triple(plan, "", withoutPlan.trim())
        }
    }
}
