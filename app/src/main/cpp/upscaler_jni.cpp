#include <jni.h>
#include <android/asset_manager.h>
#include <android/asset_manager_jni.h>
#include <android/bitmap.h>
#include <android/log.h>

#include <cpu.h>
#include <gpu.h>
#include <mat.h>
#include <net.h>

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>

#define LOG_TAG "UpscaylNative"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

constexpr int kDefaultTileSize = 256;
constexpr int kMinTileSize = 64;
constexpr int kMaxTileSize = 1024;
constexpr int kTilePad = 16;

class BitmapLockGuard {
public:
    BitmapLockGuard(JNIEnv* env, jobject bitmap) : env_(env), bitmap_(bitmap) {
        if (!bitmap_) return;
        if (AndroidBitmap_getInfo(env_, bitmap_, &info_) != ANDROID_BITMAP_RESULT_SUCCESS) {
            LOGE("AndroidBitmap_getInfo failed");
            return;
        }
        if (info_.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
            LOGE("Unsupported bitmap format: %d (expected RGBA_8888)", info_.format);
            return;
        }
        if (AndroidBitmap_lockPixels(env_, bitmap_, &pixels_) != ANDROID_BITMAP_RESULT_SUCCESS) {
            LOGE("AndroidBitmap_lockPixels failed");
            pixels_ = nullptr;
            return;
        }
        locked_ = true;
    }

    ~BitmapLockGuard() {
        if (locked_ && env_ && bitmap_) {
            AndroidBitmap_unlockPixels(env_, bitmap_);
        }
    }

    BitmapLockGuard(const BitmapLockGuard&) = delete;
    BitmapLockGuard& operator=(const BitmapLockGuard&) = delete;

    bool isValid() const { return locked_ && pixels_ != nullptr; }
    const AndroidBitmapInfo& info() const { return info_; }
    uint8_t* bytes() const { return static_cast<uint8_t*>(pixels_); }

private:
    JNIEnv* env_ = nullptr;
    jobject bitmap_ = nullptr;
    AndroidBitmapInfo info_{};
    void* pixels_ = nullptr;
    bool locked_ = false;
};

struct UpscalerEngine {
    std::mutex mutex;
    ncnn::Net net;
    bool initialized = false;
    bool gpuInstanceCreated = false;
    bool usingGpu = false;
    int scale = 4;
    std::string inputBlob = "data";
    std::string outputBlob = "output";
    std::string backendInfo = "Not initialized";

    // Cached load source so we can cleanly fall back from Vulkan to CPU if runtime inference fails
    bool loadedFromAssets = false;
    AAssetManager* assetManager = nullptr;
    std::string paramPath;
    std::string binPath;

    bool ensureGpuInstance() {
        if (!gpuInstanceCreated) {
            if (ncnn::create_gpu_instance() == 0) {
                gpuInstanceCreated = true;
            } else {
                LOGW("ncnn::create_gpu_instance() failed");
                return false;
            }
        }
        return ncnn::get_gpu_count() > 0;
    }

    void resolveBlobNames() {
        inputBlob = "data";
        outputBlob = "output";

        const auto& inputs = net.input_names();
        bool hasData = false;
        for (const char* name : inputs) {
            if (name && std::strcmp(name, "data") == 0) {
                hasData = true;
                break;
            }
        }
        if (!hasData && !inputs.empty() && inputs[0]) {
            inputBlob = inputs[0];
            LOGI("Model input blob fallback: %s", inputBlob.c_str());
        }

        const auto& outputs = net.output_names();
        bool hasOutput = false;
        for (const char* name : outputs) {
            if (name && std::strcmp(name, "output") == 0) {
                hasOutput = true;
                break;
            }
        }
        if (!hasOutput && !outputs.empty() && outputs[0]) {
            outputBlob = outputs[0];
            LOGI("Model output blob fallback: %s", outputBlob.c_str());
        }
    }

    bool loadWithBackend(bool wantGpu, bool isFallback) {
        net.clear();
        initialized = false;

        ncnn::Option opt;
        opt.lightmode = true;
        const int cpuThreads = std::max(1, ncnn::get_big_cpu_count());
        opt.num_threads = cpuThreads;

        if (wantGpu) {
            if (!ensureGpuInstance()) {
                LOGW("Vulkan GPU unavailable; falling back to CPU");
                return loadWithBackend(false, true);
            }
            opt.use_vulkan_compute = true;
            opt.use_fp16_storage = true;
            opt.use_fp16_arithmetic = true;
            opt.use_fp16_packed = true;
        } else {
            opt.use_vulkan_compute = false;
            opt.use_fp16_storage = false;
            opt.use_fp16_arithmetic = false;
            opt.use_fp16_packed = false;
        }

        net.opt = opt;

        int paramRet = -1;
        int binRet = -1;
        if (loadedFromAssets) {
            if (!assetManager) {
                LOGE("AAssetManager is null");
                return false;
            }
            paramRet = net.load_param(assetManager, paramPath.c_str());
            if (paramRet == 0) {
                binRet = net.load_model(assetManager, binPath.c_str());
            }
        } else {
            paramRet = net.load_param(paramPath.c_str());
            if (paramRet == 0) {
                binRet = net.load_model(binPath.c_str());
            }
        }

        if (paramRet != 0 || binRet != 0) {
            LOGE("Model load failed (wantGpu=%d, paramRet=%d, binRet=%d) for %s",
                 wantGpu ? 1 : 0, paramRet, binRet, paramPath.c_str());
            net.clear();
            if (wantGpu) {
                LOGW("Retrying model load on CPU after Vulkan load failure");
                return loadWithBackend(false, true);
            }
            backendInfo = "Load failed";
            return false;
        }

        resolveBlobNames();
        usingGpu = wantGpu;
        initialized = true;

        if (usingGpu) {
            const ncnn::GpuInfo& gpuInfo = ncnn::get_gpu_info(ncnn::get_default_gpu_index());
            backendInfo = std::string("Vulkan GPU (") + gpuInfo.device_name() + ")";
        } else if (isFallback) {
            backendInfo = "CPU Fallback (" + std::to_string(cpuThreads) + " threads)";
        } else {
            backendInfo = "CPU (" + std::to_string(cpuThreads) + " threads)";
        }

        LOGI("Model initialized: %s | scale=%d | blobs=(%s -> %s) | backend=%s",
             paramPath.c_str(), scale, inputBlob.c_str(), outputBlob.c_str(), backendInfo.c_str());
        return true;
    }

    void release() {
        net.clear();
        initialized = false;
        usingGpu = false;
        assetManager = nullptr;
        backendInfo = "Released";
    }
};

UpscalerEngine& getEngine() {
    static UpscalerEngine engine;
    return engine;
}

inline uint8_t floatToByte(float v) {
    float clamped = std::clamp(v, 0.0f, 1.0f);
    return static_cast<uint8_t>(clamped * 255.0f + 0.5f);
}

std::string jstringToStdString(JNIEnv* env, jstring jstr) {
    if (!jstr) return {};
    const char* chars = env->GetStringUTFChars(jstr, nullptr);
    if (!chars) return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(jstr, chars);
    return result;
}

}  // namespace

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_upscaylmobile_app_nativeengine_NativeUpscaler_initModel(
    JNIEnv* env,
    jobject /* thiz */,
    jobject assetManagerObj,
    jstring paramName,
    jstring binName,
    jint scale,
    jboolean useGpu) {
    auto& engine = getEngine();
    std::lock_guard<std::mutex> lock(engine.mutex);

    AAssetManager* mgr = AAssetManager_fromJava(env, assetManagerObj);
    if (!mgr) {
        LOGE("AAssetManager_fromJava returned null");
        return JNI_FALSE;
    }

    engine.loadedFromAssets = true;
    engine.assetManager = mgr;
    engine.paramPath = jstringToStdString(env, paramName);
    engine.binPath = jstringToStdString(env, binName);
    engine.scale = std::max(1, static_cast<int>(scale));

    return engine.loadWithBackend(useGpu == JNI_TRUE, false) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_upscaylmobile_app_nativeengine_NativeUpscaler_initModelFromFiles(
    JNIEnv* env,
    jobject /* thiz */,
    jstring paramPath,
    jstring binPath,
    jint scale,
    jboolean useGpu) {
    auto& engine = getEngine();
    std::lock_guard<std::mutex> lock(engine.mutex);

    engine.loadedFromAssets = false;
    engine.assetManager = nullptr;
    engine.paramPath = jstringToStdString(env, paramPath);
    engine.binPath = jstringToStdString(env, binPath);
    engine.scale = std::max(1, static_cast<int>(scale));

    return engine.loadWithBackend(useGpu == JNI_TRUE, false) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_upscaylmobile_app_nativeengine_NativeUpscaler_upscaleBitmap(
    JNIEnv* env,
    jobject /* thiz */,
    jobject inputBitmap,
    jobject outputBitmap,
    jint tileSizeArg,
    jobject progressCallback) {
    auto& engine = getEngine();
    std::lock_guard<std::mutex> lock(engine.mutex);

    if (!engine.initialized) {
        LOGE("upscaleBitmap called before initModel");
        return JNI_FALSE;
    }

    BitmapLockGuard inLock(env, inputBitmap);
    BitmapLockGuard outLock(env, outputBitmap);
    if (!inLock.isValid() || !outLock.isValid()) {
        LOGE("Failed to lock input or output bitmap pixels");
        return JNI_FALSE;
    }

    const int inW = static_cast<int>(inLock.info().width);
    const int inH = static_cast<int>(inLock.info().height);
    const int outW = static_cast<int>(outLock.info().width);
    const int outH = static_cast<int>(outLock.info().height);
    const int scale = engine.scale;

    if (inW <= 0 || inH <= 0 || outW != inW * scale || outH != inH * scale) {
        LOGE("Bitmap dimension mismatch: in=%dx%d, out=%dx%d, expected out=%dx%d (scale=%d)",
             inW, inH, outW, outH, inW * scale, inH * scale, scale);
        return JNI_FALSE;
    }

    int tileSize = tileSizeArg > 0 ? static_cast<int>(tileSizeArg) : kDefaultTileSize;
    tileSize = std::clamp(tileSize, kMinTileSize, kMaxTileSize);

    jmethodID onProgressMethod = nullptr;
    if (progressCallback != nullptr) {
        jclass callbackClass = env->GetObjectClass(progressCallback);
        if (callbackClass != nullptr) {
            onProgressMethod = env->GetMethodID(callbackClass, "onProgress", "(II)Z");
            env->DeleteLocalRef(callbackClass);
        }
    }

    const int xTiles = (inW + tileSize - 1) / tileSize;
    const int yTiles = (inH + tileSize - 1) / tileSize;
    const int totalTiles = xTiles * yTiles;
    int completedTiles = 0;

    const uint8_t* inBytes = inLock.bytes();
    uint8_t* outBytes = outLock.bytes();
    const uint32_t inStride = inLock.info().stride;
    const uint32_t outStride = outLock.info().stride;

    const float normVals[3] = {1.0f / 255.0f, 1.0f / 255.0f, 1.0f / 255.0f};
    std::vector<uint8_t> tileRgba;

    for (int yi = 0; yi < yTiles; ++yi) {
        const int y0 = yi * tileSize;
        const int y1 = std::min(y0 + tileSize, inH);
        const int padY0 = std::max(y0 - kTilePad, 0);
        const int padY1 = std::min(y1 + kTilePad, inH);
        const int padH = padY1 - padY0;

        for (int xi = 0; xi < xTiles; ++xi) {
            const int x0 = xi * tileSize;
            const int x1 = std::min(x0 + tileSize, inW);
            const int padX0 = std::max(x0 - kTilePad, 0);
            const int padX1 = std::min(x1 + kTilePad, inW);
            const int padW = padX1 - padX0;

            tileRgba.resize(static_cast<size_t>(padW) * static_cast<size_t>(padH) * 4u);
            for (int row = 0; row < padH; ++row) {
                const uint8_t* srcRow = inBytes + static_cast<size_t>(padY0 + row) * inStride + static_cast<size_t>(padX0) * 4u;
                uint8_t* dstRow = tileRgba.data() + static_cast<size_t>(row) * static_cast<size_t>(padW) * 4u;
                std::memcpy(dstRow, srcRow, static_cast<size_t>(padW) * 4u);
            }

            ncnn::Mat inMat = ncnn::Mat::from_pixels(tileRgba.data(), ncnn::Mat::PIXEL_RGBA2RGB, padW, padH);
            inMat.substract_mean_normalize(nullptr, normVals);

            ncnn::Mat outMat;
            auto runTile = [&]() -> bool {
                ncnn::Extractor ex = engine.net.create_extractor();
                if (ex.input(engine.inputBlob.c_str(), inMat) != 0) {
                    return false;
                }
                if (ex.extract(engine.outputBlob.c_str(), outMat) != 0) {
                    return false;
                }
                return !outMat.empty() && outMat.c >= 3;
            };

            if (!runTile()) {
                if (engine.usingGpu) {
                    LOGW("Vulkan tile inference failed at tile (%d,%d); falling back to CPU", xi, yi);
                    if (!engine.loadWithBackend(false, true) || !runTile()) {
                        LOGE("CPU fallback inference also failed");
                        return JNI_FALSE;
                    }
                } else {
                    LOGE("CPU inference failed at tile (%d,%d)", xi, yi);
                    return JNI_FALSE;
                }
            }

            // Determine actual model output scale per tile so mismatched custom scales never read out of bounds
            const float modelScaleX = static_cast<float>(outMat.w) / static_cast<float>(padW);
            const float modelScaleY = static_cast<float>(outMat.h) / static_cast<float>(padH);

            const float cropOffsetX = static_cast<float>(x0 - padX0) * modelScaleX;
            const float cropOffsetY = static_cast<float>(y0 - padY0) * modelScaleY;

            const int dstTileX0 = x0 * scale;
            const int dstTileY0 = y0 * scale;
            const int dstTileW = (x1 - x0) * scale;
            const int dstTileH = (y1 - y0) * scale;

            const float* rPlane = outMat.channel(0);
            const float* gPlane = outMat.channel(1);
            const float* bPlane = outMat.channel(2);

            const bool exactScaleMatch =
                (outMat.w == padW * scale) && (outMat.h == padH * scale);

            for (int dy = 0; dy < dstTileH; ++dy) {
                const int srcMatY = exactScaleMatch
                    ? ((y0 - padY0) * scale + dy)
                    : std::clamp(static_cast<int>(cropOffsetY + (static_cast<float>(dy) / scale) * modelScaleY), 0, outMat.h - 1);

                const int alphaSrcY = std::clamp(y0 + dy / scale, 0, inH - 1);
                const uint8_t* alphaInRow = inBytes + static_cast<size_t>(alphaSrcY) * inStride;
                uint8_t* dstRow = outBytes + static_cast<size_t>(dstTileY0 + dy) * outStride + static_cast<size_t>(dstTileX0) * 4u;

                const size_t matRowOffset = static_cast<size_t>(srcMatY) * static_cast<size_t>(outMat.w);

                for (int dx = 0; dx < dstTileW; ++dx) {
                    const int srcMatX = exactScaleMatch
                        ? ((x0 - padX0) * scale + dx)
                        : std::clamp(static_cast<int>(cropOffsetX + (static_cast<float>(dx) / scale) * modelScaleX), 0, outMat.w - 1);

                    const size_t matIdx = matRowOffset + static_cast<size_t>(srcMatX);
                    const int alphaSrcX = std::clamp(x0 + dx / scale, 0, inW - 1);

                    dstRow[dx * 4 + 0] = floatToByte(rPlane[matIdx]);
                    dstRow[dx * 4 + 1] = floatToByte(gPlane[matIdx]);
                    dstRow[dx * 4 + 2] = floatToByte(bPlane[matIdx]);
                    dstRow[dx * 4 + 3] = alphaInRow[alphaSrcX * 4 + 3];
                }
            }

            ++completedTiles;
            if (progressCallback != nullptr && onProgressMethod != nullptr) {
                jboolean keepGoing = env->CallBooleanMethod(
                    progressCallback, onProgressMethod, completedTiles, totalTiles);
                if (env->ExceptionCheck()) {
                    env->ExceptionClear();
                    LOGW("Progress callback threw an exception; aborting");
                    return JNI_FALSE;
                }
                if (keepGoing == JNI_FALSE) {
                    LOGI("Upscaling cancelled by caller at tile %d/%d", completedTiles, totalTiles);
                    return JNI_FALSE;
                }
            }
        }
    }

    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_com_upscaylmobile_app_nativeengine_NativeUpscaler_releaseModel(
    JNIEnv* /* env */,
    jobject /* thiz */) {
    auto& engine = getEngine();
    std::lock_guard<std::mutex> lock(engine.mutex);
    engine.release();
}

JNIEXPORT jstring JNICALL
Java_com_upscaylmobile_app_nativeengine_NativeUpscaler_getBackendInfo(
    JNIEnv* env,
    jobject /* thiz */) {
    auto& engine = getEngine();
    std::lock_guard<std::mutex> lock(engine.mutex);
    return env->NewStringUTF(engine.backendInfo.c_str());
}

}  // extern "C"
