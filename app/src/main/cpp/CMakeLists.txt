cmake_minimum_required(VERSION 3.22.1)
project(upscaler LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Prebuilt Tencent NCNN (Android Vulkan, arm64-v8a)
set(ncnn_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../jni/ncnn/${ANDROID_ABI}/lib/cmake/ncnn")
find_package(ncnn REQUIRED)

# Enable OpenMP (use static OpenMP runtime so no unbundled libomp.so is needed at runtime)
find_package(OpenMP)

add_library(upscaler SHARED
    upscaler_jni.cpp
)

target_compile_options(upscaler PRIVATE
    -O3
    -fopenmp
    -fvisibility=hidden
)

target_link_options(upscaler PRIVATE
    -fopenmp
    -static-openmp
)

target_link_libraries(upscaler
    ncnn
    vulkan
    jnigraphics
    android
    log
)
