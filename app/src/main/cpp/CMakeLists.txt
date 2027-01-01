cmake_minimum_required(VERSION 3.22)
project(blockshoot CXX C)
set(CMAKE_CXX_STANDARD 17)

add_library(glue STATIC ${ANDROID_NDK}/sources/android/native_app_glue/android_native_app_glue.c)
target_include_directories(glue PUBLIC ${ANDROID_NDK}/sources/android/native_app_glue)

add_library(blockshoot SHARED android_main.cpp app.cpp world.cpp gfx.cpp)
# Keep the entry point the glue defines, our wrapper calls it.
target_link_options(blockshoot PRIVATE -u ANativeActivity_onCreate -Wl,-z,max-page-size=16384)
target_link_libraries(blockshoot glue android log EGL GLESv2 aaudio)
