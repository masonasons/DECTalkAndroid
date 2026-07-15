# Build the DECtalk engine + shim + JNI bridge as libdectalk.so.
#
# The source list (engine/sources.txt) and preprocessor defines are the
# self-contained, statically-linked configuration used by the emscripten/WASM
# port (and the Apple xcframework build) — no dlopen of per-language modules,
# audio device disabled, in-memory synthesis only.
#
# Engine sources live in <repo>/upstream, fetched by scripts/bootstrap.sh.
cmake_minimum_required(VERSION 3.22)
project(dectalk C)

get_filename_component(REPO_ROOT "${CMAKE_CURRENT_SOURCE_DIR}/../../../.." ABSOLUTE)
set(DAPI "${REPO_ROOT}/upstream/src/dapi/src")

if(NOT EXISTS "${DAPI}/api/ttsapi.c")
    message(FATAL_ERROR
        "DECtalk engine sources not found at ${DAPI}. "
        "Run scripts/bootstrap.sh first to fetch them.")
endif()

# Language selection. US English only for now (matches emscripten reference).
set(LANG_DEFINES ENGLISH ENGLISH_US)

set(ENGINE_DEFINES
    _REENTRANT NOMME LTSSIM TTSSIM ANSI BLD_DECTALK_DLL
    ACCESS32 TYPING_MODE OS_SIXTY_FOUR_BIT ACNA DISABLE_AUDIO
    ${LANG_DEFINES}
)

set(ENGINE_INCLUDES
    "${REPO_ROOT}/upstream/src"
    "${DAPI}"
    "${DAPI}/api" "${DAPI}/cmd" "${DAPI}/dic" "${DAPI}/include"
    "${DAPI}/kernel" "${DAPI}/lts" "${DAPI}/osf" "${DAPI}/ph"
    "${DAPI}/protos" "${DAPI}/vtm" "${DAPI}/nt"
)

# This is 1990s C. Compile in its native dialect (gnu89) so implicit ints and
# implicit function declarations are warnings, not the hard errors modern clang
# defaults to. -fcommon restores pre-C99 tentative-definition merging.
set(ENGINE_C_FLAGS
    -std=gnu89 -w -fcommon
    -Wno-error=implicit-function-declaration
    -Wno-error=implicit-int
    -Wno-error=int-conversion
    -Wno-error=incompatible-function-pointer-types
)

# Read the shared source list (relative to ${DAPI}).
file(STRINGS "${REPO_ROOT}/engine/sources.txt" ENGINE_SOURCE_LINES)
set(ENGINE_SOURCES "")
foreach(line IN LISTS ENGINE_SOURCE_LINES)
    string(STRIP "${line}" line)
    if(line STREQUAL "" OR line MATCHES "^#")
        continue()
    endif()
    list(APPEND ENGINE_SOURCES "${DAPI}/${line}")
endforeach()

add_library(dectalk SHARED
    ${ENGINE_SOURCES}
    dtk_shim.c
    dtk_jni.c
)

target_compile_definitions(dectalk PRIVATE ${ENGINE_DEFINES})
target_include_directories(dectalk PRIVATE ${ENGINE_INCLUDES} include)

# Legacy dialect flags apply only to the engine sources; the shim and JNI
# bridge are modern C.
foreach(src IN LISTS ENGINE_SOURCES)
    set_source_files_properties("${src}" PROPERTIES COMPILE_OPTIONS
        "${ENGINE_C_FLAGS}")
endforeach()

target_link_libraries(dectalk log)

# Align ELF LOAD segments for Android's 16 KB page-size devices (default in
# NDK r28+; r27 needs it explicitly).
target_link_options(dectalk PRIVATE "-Wl,-z,max-page-size=16384")
