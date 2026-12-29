cmake_minimum_required(VERSION 3.22.1)
project(tinyasr_jni LANGUAGES C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)

# arm64-v8a static library produced by cargo-ndk:
#   cargo ndk -t arm64-v8a build --release --features c-api
if(NOT DEFINED TINYASR_LIB_PATH)
    set(TINYASR_LIB_PATH "${CMAKE_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}/libtinyasr.a")
endif()

if(EXISTS "${TINYASR_LIB_PATH}")
    message(STATUS "Linking tinyasr static library: ${TINYASR_LIB_PATH}")
    add_library(tinyasr STATIC IMPORTED)
    set_target_properties(tinyasr PROPERTIES
        IMPORTED_LOCATION "${TINYASR_LIB_PATH}"
    )

    add_library(tinyasr_jni SHARED tinyasr_jni.c)
    target_include_directories(tinyasr_jni PRIVATE "${CMAKE_SOURCE_DIR}/include")
    target_link_libraries(tinyasr_jni
        tinyasr
        android
        log
        m
        dl
    )
    target_link_options(tinyasr_jni PRIVATE
        "-Wl,--no-undefined"
        "-Wl,-z,max-page-size=16384"
    )
else()
    message(WARNING "libtinyasr.a not found at ${TINYASR_LIB_PATH}. Run scripts/build_tinyasr_android.sh or use GitHub Actions.")
endif()
