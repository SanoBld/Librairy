# Speech to text for Android: whisper.cpp (MIT licence) and a small bridge to Kotlin.
cmake_minimum_required(VERSION 3.22)
project(recorder C CXX)

set(CMAKE_CXX_STANDARD 17)
# Speech is far too slow without optimisation, even in a test build
set(CMAKE_BUILD_TYPE Release)

foreach(off WHISPER_BUILD_TESTS WHISPER_BUILD_EXAMPLES WHISPER_BUILD_SERVER GGML_BUILD_TESTS GGML_BUILD_EXAMPLES GGML_NATIVE GGML_OPENMP GGML_LLAMAFILE)
    set(${off} OFF CACHE BOOL "" FORCE)
endforeach()

if(ANDROID_ABI STREQUAL "arm64-v8a")
    # One version per kind of processor, picked when the app runs: recent phones are several times faster this way
    set(BUILD_SHARED_LIBS ON CACHE BOOL "" FORCE)
    set(GGML_BACKEND_DL ON CACHE BOOL "" FORCE)
    set(GGML_CPU_ALL_VARIANTS ON CACHE BOOL "" FORCE)
else()
    set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
    # Not every x86 device has these
    foreach(off GGML_AVX GGML_AVX2 GGML_FMA GGML_F16C GGML_BMI2)
        set(${off} OFF CACHE BOOL "" FORCE)
    endforeach()
endif()

include(FetchContent)
FetchContent_Declare(whisper
    GIT_REPOSITORY https://github.com/ggml-org/whisper.cpp.git
    GIT_TAG 96ec4d9823e9d0211944172da35f9f29134af990 # v1.9.6
)
FetchContent_MakeAvailable(whisper)

add_library(recorder SHARED whisper_bridge.cpp)
target_link_libraries(recorder PRIVATE whisper)
if(GGML_BACKEND_DL)
    target_compile_definitions(recorder PRIVATE GGML_BACKEND_DL)
    # Gradle only packs what librecorder links to: these are put in a folder it reads (see build.gradle.kts)
    get_property(targets DIRECTORY ${whisper_SOURCE_DIR}/ggml/src PROPERTY BUILDSYSTEM_TARGETS)
    list(FILTER targets INCLUDE REGEX "^ggml-cpu-")
    foreach(target ${targets})
        get_target_property(type ${target} TYPE)
        if(type STREQUAL "MODULE_LIBRARY")
            set(copy ${PROCESSOR_LIBS}/${ANDROID_ABI}/lib${target}.so)
            add_custom_command(OUTPUT ${copy} DEPENDS ${target}
                COMMAND ${CMAKE_COMMAND} -E copy $<TARGET_FILE:${target}> ${copy})
            list(APPEND copies ${copy})
        endif()
    endforeach()
    add_custom_target(processor_libs DEPENDS ${copies})
    add_dependencies(recorder processor_libs)
endif()
target_link_options(recorder PRIVATE -Wl,-z,max-page-size=16384)
