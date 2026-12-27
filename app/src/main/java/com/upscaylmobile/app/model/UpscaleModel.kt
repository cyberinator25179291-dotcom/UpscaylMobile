package com.upscaylmobile.app.model

/**
 * Represents a Real-ESRGAN / OpenModelDB NCNN model (`.param` + `.bin` pair).
 */
data class UpscaleModel(
    val id: String,
    val displayName: String,
    val description: String,
    val defaultScale: Int,
    val paramPath: String,
    val binPath: String,
    val isBundledAsset: Boolean
)
