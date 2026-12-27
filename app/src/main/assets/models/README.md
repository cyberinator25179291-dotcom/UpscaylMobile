# Bundled & Custom NCNN Models

This folder (`app/src/main/assets/models/`) ships with two lightweight starter Real-ESRGAN NCNN models:

- `realesr-animevideov3-x4.param` + `realesr-animevideov3-x4.bin` (4x, ~1.2 MB)
- `realesr-animevideov3-x2.param` + `realesr-animevideov3-x2.bin` (2x, ~1.2 MB)

## Adding More Models from OpenModelDB / Real-ESRGAN

You have two options:

1. **Import at runtime on your phone (recommended — no rebuild needed):**
   - Download any NCNN `.param` + `.bin` pair (for example from [Real-ESRGAN Releases](https://github.com/xinntao/Real-ESRGAN/releases), [Upscayl Custom Models](https://github.com/upscayl/custom-models), or [OpenModelDB](https://openmodeldb.info/) converted to NCNN via `pnnx` / `onnx2ncnn`).
   - In the app, tap **Import .param/.bin** in the **AI Model** card, select both files, and give the model a name (include `x2`, `x3`, or `x4` in the name to auto-select its scale).
2. **Bundle into the APK at build time:**
   - Drop `<model_name>.param` and `<model_name>.bin` into `app/src/main/assets/models/`.
   - Register a new `UpscaleModel(...)` entry in `app/src/main/java/com/upscaylmobile/app/model/ModelRepository.kt`.

### Blob Convention
- Standard Real-ESRGAN NCNN models use input blob `data` and output blob `output` with RGB `[0.0, 1.0]` float normalization.
- If a custom model uses different input/output blob names (e.g., `in0` / `out0`), `upscaler_jni.cpp` automatically falls back to `net.input_names()[0]` and `net.output_names()[0]`.
