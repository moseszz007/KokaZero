cmake_minimum_required(VERSION 3.22)
project(ZeroTierOneJNI C CXX)

# KokaZero builds the ZeroTier engine from upstream sources. Point ZT_SOURCE_DIR
# at a ZeroTierOne checkout (scripts/fetch-zerotier.ps1 does that for you).
set(ZT_SOURCE_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../third_party/ZeroTierOne"
    CACHE PATH "ZeroTierOne source tree")

if(NOT EXISTS "${ZT_SOURCE_DIR}/node/Node.cpp")
    message(FATAL_ERROR "ZT_SOURCE_DIR does not look like a ZeroTierOne checkout: ${ZT_SOURCE_DIR}")
endif()

# The Android client supplies its own "external" osdep: frames are passed to the
# app through JNI instead of a kernel tap device.
set(EXT_OSDEP ON CACHE BOOL "" FORCE)

add_subdirectory("${ZT_SOURCE_DIR}/ext" ext)
add_subdirectory("${ZT_SOURCE_DIR}/node" node)
add_subdirectory("${ZT_SOURCE_DIR}/osdep" osdep)

add_library(ZeroTierOneJNI SHARED
    "${ZT_SOURCE_DIR}/java/jni/com_zerotierone_sdk_Node.cpp"
    "${ZT_SOURCE_DIR}/java/jni/ZT_jnicache.cpp"
    "${ZT_SOURCE_DIR}/java/jni/ZT_jniutils.cpp"
)

target_include_directories(ZeroTierOneJNI PRIVATE
    "${ZT_SOURCE_DIR}/include"
    "${ZT_SOURCE_DIR}/node"
    "${ZT_SOURCE_DIR}/osdep"
    "${ZT_SOURCE_DIR}/java/jni"
)

target_link_libraries(ZeroTierOneJNI
    zerotier-core
    zerotier-osdep
    log
)

set_target_properties(ZeroTierOneJNI PROPERTIES
    OUTPUT_NAME "ZeroTierOneJNI"
    CXX_STANDARD 17
)

# Android 15+ requires 16 KB aligned LOAD segments for 64-bit ABIs.
target_link_options(ZeroTierOneJNI PRIVATE "-Wl,-z,max-page-size=16384")
