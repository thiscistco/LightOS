cmake_minimum_required(VERSION 3.18)
project(lightosai CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Sumber llama.cpp diambil oleh workflow CI ke ./third_party (tag b3991, hanya arm64).
# Kalau folder itu tidak ada, build tetap berhasil dengan stub: aplikasi lalu memakai
# perintah aturan luring seperti biasa.
set(LLAMA_SRC "${CMAKE_CURRENT_SOURCE_DIR}/third_party")

if(EXISTS "${LLAMA_SRC}/CMakeLists.txt")
    message(STATUS "LightOS: llama.cpp ditemukan, mesin AI ikut dibangun")

    set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
    set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
    set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
    set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
    set(GGML_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
    set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)

    add_subdirectory("${LLAMA_SRC}" "${CMAKE_CURRENT_BINARY_DIR}/llama_cpp")

    add_library(lightosai SHARED lightos_ai.cpp)
    target_link_libraries(lightosai llama android log)
    target_compile_options(lightosai PRIVATE -O3 -fexceptions -frtti)
else()
    message(STATUS "LightOS: sumber llama.cpp tidak ada, membangun stub mesin AI")
    add_library(lightosai SHARED lightos_ai_stub.cpp)
endif()
