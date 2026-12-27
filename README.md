# Upscayl Mobile (Android Native AI Image Upscaler)

Offline, local AI super-resolution for Android (`arm64-v8a`) built with **Kotlin**, **Jetpack Compose (Material 3)**, **C++ JNI**, and prebuilt **Tencent NCNN + Vulkan**.

## Architecture

- **Native Engine (`app/src/main/cpp/upscaler_jni.cpp`)**
  - Uses prebuilt Tencent NCNN Android Vulkan static libraries (`app/src/main/jni/ncnn/arm64-v8a/`).
  - Enables Vulkan FP16 compute (`use_vulkan_compute`, `use_fp16_storage`, `use_fp16_arithmetic`, `use_fp16_packed`) with automatic fallback to multi-threaded CPU if Vulkan initialization or inference fails.
  - Processes arbitrarily large images with **tiled inference** (`128` / `256` / `512` px tiles) and **16px overlap padding** to prevent OOM errors and tile seams.
  - Safe `AndroidBitmap_lockPixels` RAII locking with RGBA→RGB `[0.0, 1.0]` float normalization and clamped `[0, 255]` output writeback preserving alpha.
- **UI & Storage (`app/src/main/java/com/upscaylmobile/app/`)**
  - Dark Material 3 single-activity Compose UI (`UpscalerScreen.kt`).
  - Gallery Photo Picker (`ActivityResultContracts.PickVisualMedia`).
  - Interactive drag-to-split **Before/After Comparison Slider** (`BeforeAfterSlider.kt`).
  - Lossless PNG export to `Pictures/UpscaylMobile/` via `MediaStore` (`GallerySaver.kt`).
  - Runtime custom `.param` + `.bin` model importer (`ModelRepository.kt`).
  - Built-in **Self-Test** button to verify Vulkan GPU init, active backend/device name, and valid upscaled output directly on your phone.

## Building

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk` (`arm64-v8a` only).

## Adding More Models

See [`app/src/main/assets/models/README.md`](app/src/main/assets/models/README.md) for instructions on importing or bundling additional `.param`/`.bin` models from OpenModelDB or Real-ESRGAN.
