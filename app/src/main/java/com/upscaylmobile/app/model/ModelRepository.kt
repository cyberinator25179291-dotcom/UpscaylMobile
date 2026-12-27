package com.upscaylmobile.app.model

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.upscaylmobile.app.nativeengine.TileGridMath
import java.io.File
import java.io.IOException

/**
 * Manages bundled starter models in `assets/models/` and user-imported custom `.param`/`.bin` pairs
 * stored privately under `filesDir/custom_models/`.
 */
class ModelRepository(private val context: Context) {

    private val customModelsDir: File
        get() = File(context.filesDir, "custom_models").apply { mkdirs() }

    fun getAvailableModels(): List<UpscaleModel> {
        val bundled = listOf(
            UpscaleModel(
                id = "bundled_realesr_animevideov3_x4",
                displayName = "RealESR AnimeVideo v3 (4x)",
                description = "Fast, lightweight 4x super-resolution (bundled)",
                defaultScale = 4,
                paramPath = "models/realesr-animevideov3-x4.param",
                binPath = "models/realesr-animevideov3-x4.bin",
                isBundledAsset = true
            ),
            UpscaleModel(
                id = "bundled_realesr_animevideov3_x2",
                displayName = "RealESR AnimeVideo v3 (2x)",
                description = "Ultra-fast 2x super-resolution (bundled)",
                defaultScale = 2,
                paramPath = "models/realesr-animevideov3-x2.param",
                binPath = "models/realesr-animevideov3-x2.bin",
                isBundledAsset = true
            )
        )

        val custom = customModelsDir.listFiles()
            ?.filter { it.isDirectory }
            ?.mapNotNull { dir ->
                val paramFile = dir.listFiles()?.firstOrNull { it.extension.equals("param", ignoreCase = true) }
                val binFile = dir.listFiles()?.firstOrNull { it.extension.equals("bin", ignoreCase = true) }
                if (paramFile != null && binFile != null) {
                    val baseName = dir.name
                    val inferredScale = TileGridMath.inferScaleFromName(baseName)
                    UpscaleModel(
                        id = "custom_$baseName",
                        displayName = "$baseName (Custom)",
                        description = "Imported NCNN model (${binFile.length() / (1024 * 1024)} MB)",
                        defaultScale = inferredScale,
                        paramPath = paramFile.absolutePath,
                        binPath = binFile.absolutePath,
                        isBundledAsset = false
                    )
                } else {
                    null
                }
            }
            ?.sortedBy { it.displayName.lowercase() }
            .orEmpty()

        return bundled + custom
    }

    /**
     * Copies a user-selected `.param` and `.bin` document URI pair into app-private storage.
     */
    @Throws(IOException::class)
    fun importCustomModel(
        customName: String,
        paramUri: Uri,
        binUri: Uri
    ): UpscaleModel {
        val rawName = customName.trim().ifEmpty {
            queryDisplayName(paramUri)?.substringBeforeLast('.') ?: "custom_model_${System.currentTimeMillis()}"
        }
        val safeName = rawName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val targetDir = File(customModelsDir, safeName).apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }

        val paramDest = File(targetDir, "$safeName.param")
        val binDest = File(targetDir, "$safeName.bin")

        copyUriToFile(paramUri, paramDest)
        copyUriToFile(binUri, binDest)

        val scale = TileGridMath.inferScaleFromName(safeName)
        return UpscaleModel(
            id = "custom_$safeName",
            displayName = "$safeName (Custom)",
            description = "Imported NCNN model (${binDest.length() / (1024 * 1024)} MB)",
            defaultScale = scale,
            paramPath = paramDest.absolutePath,
            binPath = binDest.absolutePath,
            isBundledAsset = false
        )
    }

    fun deleteCustomModel(model: UpscaleModel): Boolean {
        if (model.isBundledAsset) return false
        val parentDir = File(model.paramPath).parentFile ?: return false
        return parentDir.deleteRecursively()
    }

    fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }

    private fun copyUriToFile(uri: Uri, dest: File) {
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Unable to open selected file: $uri")
        inputStream.use { input ->
            dest.outputStream().use { output ->
                input.copyTo(output)
            }
        }
    }
}
