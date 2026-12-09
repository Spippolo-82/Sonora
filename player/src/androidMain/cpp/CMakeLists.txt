cmake_minimum_required(VERSION 3.21.0 FATAL_ERROR)

set(CMAKE_CXX_STANDARD 11)

project(libffmpegJNI C CXX)

# FFMPEG_ROOT: ffmpeg-build out/android-<abi>, whose lib/ holds the unversioned shared libav* the apk ships.
if(NOT FFMPEG_ROOT)
    message(FATAL_ERROR "FFMPEG_ROOT is not set")
endif()

foreach(ffmpeg_lib avutil swresample avcodec)
    add_library(${ffmpeg_lib} SHARED IMPORTED)
    set_target_properties(${ffmpeg_lib} PROPERTIES IMPORTED_LOCATION ${FFMPEG_ROOT}/lib/lib${ffmpeg_lib}.so)
endforeach()

include_directories(${FFMPEG_ROOT}/include)
find_library(android_log_lib log)

add_library(ffmpegJNI SHARED ffmpeg_jni.cc)

target_link_libraries(ffmpegJNI
                      PRIVATE android
                      PRIVATE swresample
                      PRIVATE avcodec
                      PRIVATE avutil
                      PRIVATE ${android_log_lib})

target_link_options(ffmpegJNI PRIVATE "-Wl,-z,max-page-size=16384")

if(ANDROID_ABI STREQUAL "arm64-v8a")
    target_link_options(ffmpegJNI PRIVATE "-Wl,-Bsymbolic")
endif()
