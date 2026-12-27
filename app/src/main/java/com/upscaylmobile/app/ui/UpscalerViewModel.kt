package com.upscaylmobile.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.upscaylmobile.app.model.ModelRepository
import com.upscaylmobile.app.model.UpscaleModel
import com.upscaylmobile.app.nativeengine.NativeUpscaler
import com.upscaylmobile.app.storage.GallerySaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

data class SelfTestReport(
    val passed: Boolean,
    val backendInfo: String,
    val modelName: String,
    val elapsedMs: Long,
    val outputResolution: String,
    val details: String
)

data class UpscalerUiState(
    val availableModels: List<UpscaleModel> = emptyList(),
    val selectedModel: UpscaleModel? = null,
    val scale: Int = 4,
    val tileSize: Int = 256,
    val useGpu: Boolean = true,
    val backendInfo: String = "Idle",
    val inputBitmap: Bitmap? = null,
    val outputBitmap: Bitmap? = null,
    val isProcessing: Boolean = false,
    val completedTiles: Int = 0,
    val totalTiles: Int = 0,
    val elapsedMs: Long = 0L,
    val isSaving: Boolean = false,
    val statusMessage: String? = null,
    val selfTestReport: SelfTestReport? = null,
    val isRunningSelfTest: Boolean = false
)

class UpscalerViewModel(application: Application) : AndroidViewModel(application) {

    private val modelRepository = ModelRepository(application)
    private val _uiState = MutableStateFlow(UpscalerUiState())
    val uiState: StateFlow<UpscalerUiState> = _uiState.asStateFlow()

    private val cancelFlag = AtomicBoolean(false)
    private var activeUpscaleJob: Job? = null

    init {
        refreshModels()
    }

    fun refreshModels(selectModelId: String? = null) {
        val models = modelRepository.getAvailableModels()
        val chosen = models.firstOrNull { it.id == selectModelId }
            ?: _uiState.value.selectedModel?.let { current -> models.firstOrNull { it.id == current.id } }
            ?: models.firstOrNull()
        _uiState.update {
            it.copy(
                availableModels = models,
                selectedModel = chosen,
                scale = chosen?.defaultScale ?: it.scale
            )
        }
    }

    fun selectModel(model: UpscaleModel) {
        _uiState.update {
            it.copy(
                selectedModel = model,
                scale = model.defaultScale,
                outputBitmap = null
            )
        }
    }

    fun setScale(scale: Int) {
        _uiState.update { it.copy(scale = scale) }
    }

    fun setTileSize(tileSize: Int) {
        _uiState.update { it.copy(tileSize = tileSize) }
    }

    fun setUseGpu(useGpu: Boolean) {
        _uiState.update { it.copy(useGpu = useGpu) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun dismissSelfTestReport() {
        _uiState.update { it.copy(selfTestReport = null) }
    }

    fun loadImageFromUri(uri: Uri) {
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                try {
                    val options = BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                        val decoded = BitmapFactory.decodeStream(stream, null, options)
                        if (decoded != null && decoded.config != Bitmap.Config.ARGB_8888) {
                            decoded.copy(Bitmap.Config.ARGB_8888, false).also { decoded.recycle() }
                        } else {
                            decoded
                        }
                    }
                } catch (_: Exception) {
                    null
                }
            }

            if (bitmap != null) {
                _uiState.update {
                    it.copy(
                        inputBitmap = bitmap,
                        outputBitmap = null,
                        completedTiles = 0,
                        totalTiles = 0,
                        elapsedMs = 0L,
                        statusMessage = "Loaded ${bitmap.width}×${bitmap.height} image"
                    )
                }
            } else {
                _uiState.update { it.copy(statusMessage = "Failed to decode selected image") }
            }
        }
    }

    fun importCustomModel(name: String, paramUri: Uri, binUri: Uri) {
        viewModelScope.launch {
            try {
                val imported = withContext(Dispatchers.IO) {
                    modelRepository.importCustomModel(name, paramUri, binUri)
                }
                refreshModels(selectModelId = imported.id)
                _uiState.update { it.copy(statusMessage = "Imported model: ${imported.displayName}") }
            } catch (e: Exception) {
                _uiState.update { it.copy(statusMessage = "Import failed: ${e.message}") }
            }
        }
    }

    fun deleteCustomModel(model: UpscaleModel) {
        viewModelScope.launch {
            val deleted = withContext(Dispatchers.IO) {
                modelRepository.deleteCustomModel(model)
            }
            if (deleted) {
                refreshModels()
                _uiState.update { it.copy(statusMessage = "Removed ${model.displayName}") }
            }
        }
    }

    fun startUpscale() {
        val state = _uiState.value
        val input = state.inputBitmap ?: return
        val model = state.selectedModel ?: return
        if (state.isProcessing) return

        cancelFlag.set(false)
        val startTime = SystemClock.elapsedRealtime()

        _uiState.update {
            it.copy(
                isProcessing = true,
                outputBitmap = null,
                completedTiles = 0,
                totalTiles = 0,
                elapsedMs = 0L,
                statusMessage = null
            )
        }

        val timerJob = viewModelScope.launch {
            while (isActive) {
                _uiState.update { it.copy(elapsedMs = SystemClock.elapsedRealtime() - startTime) }
                delay(100L)
            }
        }

        activeUpscaleJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val initialized = initNativeModel(model, state.scale, state.useGpu)
                val backend = NativeUpscaler.getBackendInfo()
                _uiState.update { it.copy(backendInfo = backend) }

                if (!initialized) {
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            statusMessage = "Failed to initialize model (${model.displayName})"
                        )
                    }
                    return@launch
                }

                val outW = input.width * state.scale
                val outH = input.height * state.scale
                val output = try {
                    Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                } catch (_: OutOfMemoryError) {
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            statusMessage = "Output ${outW}×${outH} exceeds available memory. Try 2x scale or a smaller image."
                        )
                    }
                    return@launch
                }

                val success = NativeUpscaler.upscaleBitmap(
                    inputBitmap = input,
                    outputBitmap = output,
                    tileSize = state.tileSize,
                    callback = NativeUpscaler.ProgressCallback { completed, total ->
                        _uiState.update {
                            it.copy(completedTiles = completed, totalTiles = total)
                        }
                        !cancelFlag.get()
                    }
                )

                val finalBackend = NativeUpscaler.getBackendInfo()
                val totalElapsed = SystemClock.elapsedRealtime() - startTime

                if (success) {
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            outputBitmap = output,
                            backendInfo = finalBackend,
                            elapsedMs = totalElapsed,
                            statusMessage = "Upscaled to ${outW}×${outH} via $finalBackend"
                        )
                    }
                } else {
                    output.recycle()
                    val msg = if (cancelFlag.get()) "Upscaling cancelled" else "Upscaling failed during native inference"
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            backendInfo = finalBackend,
                            elapsedMs = totalElapsed,
                            statusMessage = msg
                        )
                    }
                }
            } finally {
                timerJob.cancel()
            }
        }
    }

    fun cancelUpscale() {
        cancelFlag.set(true)
    }

    fun saveUpscaledToGallery() {
        val output = _uiState.value.outputBitmap ?: return
        val scale = _uiState.value.scale
        if (_uiState.value.isSaving) return

        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    GallerySaver.savePngToGallery(getApplication(), output, scale)
                }
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        statusMessage = "Saved PNG to Pictures/UpscaylMobile/"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        statusMessage = "Save failed: ${e.message}"
                    )
                }
            }
        }
    }

    /**
     * Runs a fast synthetic 64×64 pattern through NCNN to verify Vulkan GPU init (or CPU fallback)
     * and confirm valid, non-degenerate upscaled RGB output on the user's device.
     */
    fun runSelfTest() {
        val state = _uiState.value
        val model = state.selectedModel ?: return
        if (state.isProcessing || state.isRunningSelfTest) return

        _uiState.update { it.copy(isRunningSelfTest = true, selfTestReport = null) }

        viewModelScope.launch(Dispatchers.IO) {
            val startTime = SystemClock.elapsedRealtime()
            val testW = 64
            val testH = 64
            val scale = model.defaultScale

            val input = Bitmap.createBitmap(testW, testH, Bitmap.Config.ARGB_8888)
            for (y in 0 until testH) {
                for (x in 0 until testW) {
                    val checker = ((x / 8) + (y / 8)) % 2 == 0
                    val r = if (checker) (x * 4).coerceAtMost(255) else 40
                    val g = (y * 4).coerceAtMost(255)
                    val b = if (checker) 200 else 100
                    input.setPixel(x, y, Color.argb(255, r, g, b))
                }
            }

            val output = Bitmap.createBitmap(testW * scale, testH * scale, Bitmap.Config.ARGB_8888)

            try {
                val initOk = initNativeModel(model, scale, state.useGpu)
                val backend = NativeUpscaler.getBackendInfo()
                if (!initOk) {
                    _uiState.update {
                        it.copy(
                            isRunningSelfTest = false,
                            backendInfo = backend,
                            selfTestReport = SelfTestReport(
                                passed = false,
                                backendInfo = backend,
                                modelName = model.displayName,
                                elapsedMs = SystemClock.elapsedRealtime() - startTime,
                                outputResolution = "${output.width}×${output.height}",
                                details = "Native initModel() returned false."
                            )
                        )
                    }
                    return@launch
                }

                val upscaleOk = NativeUpscaler.upscaleBitmap(input, output, 64, null)
                val finalBackend = NativeUpscaler.getBackendInfo()
                val elapsed = SystemClock.elapsedRealtime() - startTime

                var minLuma = 255
                var maxLuma = 0
                val sampleStep = 4
                for (y in 0 until output.height step sampleStep) {
                    for (x in 0 until output.width step sampleStep) {
                        val px = output.getPixel(x, y)
                        val luma = (Color.red(px) + Color.green(px) + Color.blue(px)) / 3
                        if (luma < minLuma) minLuma = luma
                        if (luma > maxLuma) maxLuma = luma
                    }
                }
                val hasVariance = (maxLuma - minLuma) > 15
                val passed = upscaleOk && hasVariance

                _uiState.update {
                    it.copy(
                        isRunningSelfTest = false,
                        backendInfo = finalBackend,
                        selfTestReport = SelfTestReport(
                            passed = passed,
                            backendInfo = finalBackend,
                            modelName = model.displayName,
                            elapsedMs = elapsed,
                            outputResolution = "${testW}×${testH} → ${output.width}×${output.height}",
                            details = if (passed) {
                                "Output pixels valid (luminance range $minLuma–$maxLuma). Pipeline is healthy."
                            } else {
                                "Inference returned=$upscaleOk, luminance range=$minLuma–$maxLuma."
                            }
                        )
                    )
                }
            } finally {
                input.recycle()
                output.recycle()
            }
        }
    }

    private fun initNativeModel(model: UpscaleModel, scale: Int, useGpu: Boolean): Boolean {
        return if (model.isBundledAsset) {
            NativeUpscaler.initModel(
                assetManager = getApplication<Application>().assets,
                paramName = model.paramPath,
                binName = model.binPath,
                scale = scale,
                useGpu = useGpu
            )
        } else {
            NativeUpscaler.initModelFromFiles(
                paramPath = model.paramPath,
                binPath = model.binPath,
                scale = scale,
                useGpu = useGpu
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        cancelFlag.set(true)
        activeUpscaleJob?.cancel()
        NativeUpscaler.releaseModel()
    }
}
