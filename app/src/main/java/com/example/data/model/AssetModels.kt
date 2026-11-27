package com.example.data.model

enum class AssetType {
    MODEL_3D,
    AUDIO,
    IMAGE,
    VIDEO
}

data class StudioAsset(
    val id: String,
    val handle: String,
    val alias: String,
    val type: AssetType,
    val displayName: String,
    val mimeType: String,
    val dataUri: String,
    val rawBytes: ByteArray? = null,
    val widthPx: Int? = null,
    val heightPx: Int? = null,
    val sizeBytes: Long = 0L
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is StudioAsset) return false
        return id == other.id && handle == other.handle && alias == other.alias && dataUri == other.dataUri
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + handle.hashCode()
        result = 31 * result + alias.hashCode()
        return result
    }
}

data class GeminiModelOption(
    val id: String,
    val label: String,
    val tierBadge: String,
    val description: String
)

val SelectableGeminiModels = listOf(
    GeminiModelOption(
        id = "gemini-3.8-flash",
        label = "Gemini 3.8 Flash",
        tierBadge = "Default • Free",
        description = "Fastest frontier coding, 3D architecture, vision & Search grounding"
    ),
    GeminiModelOption(
        id = "gemini-3.5-flash-lite",
        label = "Gemini 3.5 Flash-Lite",
        tierBadge = "Ultra-Fast • Free",
        description = "High-volume lightweight coding & automatic free fallback tier"
    ),
    GeminiModelOption(
        id = "gemini-4-argon",
        label = "Gemini 4 Argon",
        tierBadge = "Pro • Blaze",
        description = "Deepest reasoning for complex 3D engines, shaders & math"
    )
)

val FreeFallbackChain = listOf(
    "gemini-3.8-flash",
    "gemini-3.5-flash-lite"
)
