cmake_minimum_required(VERSION 3.22.1)
project(pocketbros C CXX)

set(CMAKE_C_STANDARD 11)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_C_FLAGS "${CMAKE_C_FLAGS} -O2 -Wno-unused-function -Wno-deprecated-declarations")
set(CMAKE_CXX_FLAGS "${CMAKE_CXX_FLAGS} -O2 -Wno-unused-function -Wno-deprecated-declarations")

add_library(pocketbros SHARED
    xconnector_epoll.c
    drawable.c
    gpu_image.c
    sysvshared_memory.c
    vulkan.cpp
)

target_link_libraries(pocketbros
    log
    android
    jnigraphics
    EGL
    GLESv2
    GLESv3
    dl
)

# 16 KB page alignment for Android 15/16 (Samsung S26 Ultra)
target_link_options(pocketbros PRIVATE "-Wl,-z,max-page-size=16384")
