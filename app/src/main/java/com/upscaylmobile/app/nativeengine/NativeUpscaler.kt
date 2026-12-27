package com.upscaylmobile.app.nativeengine

import android.content.res.AssetManager
import android.graphics.Bitmap
import androidx.annotation.Keep

/**
 * JNI bridge to the native Tencent NCNN + Vulkan Real-ESRGAN upscaler in `upscaler_jni.cpp`.
 */
@Keep
object NativeUpscaler {
    init {
        System.loadLibrary("upscaler")
    }

    /**
     * Called from C++ after each tile finishes.
     * Return `true` to continue processing or `false` to cancel cleanly.
     */
    @Keep
    fun interface ProgressCallback {
        fun onProgress(completedTiles: Int, totalTiles: Int): Boolean
    }

    /**
     * Initializes an NCNN model bundled inside the APK `assets/` directory.
     */
    external fun initModel(
        assetManager: AssetManager,
        paramName: String,
        binName: String,
        scale: Int,
        useGpu: Boolean
    ): Boolean

    /**
     * Initializes a custom NCNN model from absolute filesystem paths (`.param` and `.bin`).
     */
    external fun initModelFromFiles(
        paramPath: String,
        binPath: String,
        scale: Int,
        useGpu: Boolean
    ): Boolean

    /**
     * Upscales [inputBitmap] into pre-allocated [outputBitmap] (both `ARGB_8888`),
     * using tiled inference with 16px overlap padding.
     */
    external fun upscaleBitmap(
        inputBitmap: Bitmap,
        outputBitmap: Bitmap,
        tileSize: Int,
        callback: ProgressCallback?
    ): Boolean

    /**
     * Releases native NCNN weights and GPU pipeline allocations.
     */
    external fun releaseModel()

    /**
     * Returns a human-readable description of the active backend
     * (e.g. "Vulkan GPU (Adreno ...)" or "CPU Fallback (4 threads)").
     */
    external fun getBackendInfo(): String
}
