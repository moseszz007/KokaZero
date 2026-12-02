# KokaZero — builds libZeroTierOneJNI.so from a ZeroTierOne checkout.
#
# We compile the node core plus the JNI wrapper directly instead of using the
# upstream top-level CMake project: that project is wired for vcpkg, OpenSSL and
# the full daemon (controller, HTTP control plane), none of which a mobile
# client needs. This mirrors upstream's own java/CMakeLists.txt, but globs the
# node sources so it stays correct as the engine grows.
cmake_minimum_required(VERSION 3.22)
project(ZeroTierOneJNI C CXX)

set(ZT_SOURCE_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../third_party/ZeroTierOne"
    CACHE PATH "ZeroTierOne source tree")

if(NOT EXISTS "${ZT_SOURCE_DIR}/node/Node.cpp")
    message(FATAL_ERROR "ZT_SOURCE_DIR does not look like a ZeroTierOne checkout: ${ZT_SOURCE_DIR}")
endif()

file(GLOB NODE_SOURCES "${ZT_SOURCE_DIR}/node/*.cpp")
file(GLOB JNI_SOURCES "${ZT_SOURCE_DIR}/java/jni/*.cpp")

if(NOT NODE_SOURCES)
    message(FATAL_ERROR "No node sources found under ${ZT_SOURCE_DIR}/node")
endif()

add_library(ZeroTierOneJNI SHARED
    ${NODE_SOURCES}
    "${ZT_SOURCE_DIR}/osdep/OSUtils.cpp"
    "${ZT_SOURCE_DIR}/osdep/Http.cpp"
    "${ZT_SOURCE_DIR}/ext/http-parser/http_parser.c"
    ${JNI_SOURCES}
)

target_include_directories(ZeroTierOneJNI PRIVATE
    "${ZT_SOURCE_DIR}/include"
    "${ZT_SOURCE_DIR}/node"
    "${ZT_SOURCE_DIR}/osdep"
    "${ZT_SOURCE_DIR}/ext"
    "${ZT_SOURCE_DIR}/java/jni"
    "${ZT_SOURCE_DIR}/ext/prometheus-cpp-lite-1.0/simpleapi/include"
    "${ZT_SOURCE_DIR}/ext/prometheus-cpp-lite-1.0/core/include"
)

target_compile_definitions(ZeroTierOneJNI PRIVATE
    ZT_EXTOSDEP=1
)

# Protocol tracing (TRACE() macros -> ZT_EVENT_TRACE -> EventListener.onTrace).
# Enabled for diagnosis builds; it is chatty, so drop this for releases.
option(KOKA_ZT_TRACE "Build the engine with ZT_TRACE" OFF)
if(KOKA_ZT_TRACE)
    target_compile_definitions(ZeroTierOneJNI PRIVATE ZT_TRACE=1)
endif()

set_target_properties(ZeroTierOneJNI PROPERTIES
    OUTPUT_NAME "ZeroTierOneJNI"
    CXX_STANDARD 17
)

target_link_libraries(ZeroTierOneJNI log)

# Android 15+ requires 16 KB aligned LOAD segments for 64-bit ABIs.
target_link_options(ZeroTierOneJNI PRIVATE "-Wl,-z,max-page-size=16384")
