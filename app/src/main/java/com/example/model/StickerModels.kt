package com.example.model

import android.graphics.Bitmap

enum class GenerationStage(val label: String) {
    IDLE("Ready"),
    STAGE_1_PRO_IMAGE("Generating with Nano Banana Pro (gemini-3-pro-image)..."),
    STAGE_2_NANO_BANANA("Generating with Nano Banana 2.1 (gemini-nano-banana-2.1)..."),
    STAGE_3_IMAGEN("Fallback: Generating with Imagen 3..."),
    KEYING_PROCESSING("Refining Transparent Cutout..."),
    COMPLETED("Completed"),
    FAILED("Failed")
}

enum class ImageModelPreference(
    val displayName: String,
    val badge: String,
    val modelId: String
) {
    PRO("Nano Banana Pro", "Max Detail", "gemini-3-pro-image"),
    FAST("Nano Banana 2.1", "Fast", "gemini-nano-banana-2.1")
}

enum class ExportFormat(val extension: String, val mimeType: String, val displayName: String) {
    PNG("png", "image/png", "PNG (Lossless)"),
    WEBP("webp", "image/webp", "WebP (Sticker)")
}

data class StickerHistoryItem(
    val id: String,
    val prompt: String,
    val rawBitmap: Bitmap,
    val processedBitmap: Bitmap,
    val timestamp: Long = System.currentTimeMillis()
)

data class StickerError(
    val title: String,
    val message: String,
    val technicalDetails: String? = null,
    val showApiKeyAction: Boolean = false
)
