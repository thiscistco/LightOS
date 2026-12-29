cmake_minimum_required(VERSION 3.18)
project(lightosai CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Mesin AI luring: llama.cpp (tag b3991) diambil saat build, hanya untuk arm64-v8a.
include(FetchContent)
FetchContent_Declare(
  llama_cpp
  URL https://codeload.github.com/ggml-org/llama.cpp/tar.gz/refs/tags/b3991
  DOWNLOAD_EXTRACT_TIMESTAMP TRUE
)

set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
FetchContent_MakeAvailable(llama_cpp)

add_library(lightosai SHARED lightos_ai.cpp)
target_link_libraries(lightosai llama android log)
target_compile_options(lightosai PRIVATE -O3 -fexceptions -frtti)
