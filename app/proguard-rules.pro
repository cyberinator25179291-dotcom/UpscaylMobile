# Keep JNI bridge and callback invoked from native C++ code
-keep class com.upscaylmobile.app.nativeengine.NativeUpscaler { *; }
-keep interface com.upscaylmobile.app.nativeengine.NativeUpscaler$ProgressCallback { *; }
