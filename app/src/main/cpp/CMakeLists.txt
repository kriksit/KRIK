cmake_minimum_required(VERSION 3.22.1)
project(krik)
include(FetchContent)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
FetchContent_Declare(llama
    GIT_REPOSITORY https://github.com/ggerganov/llama.cpp.git
    GIT_TAG b4510
)
FetchContent_MakeAvailable(llama)
add_library(krik SHARED krik_jni.cpp)
target_link_libraries(krik PRIVATE llama android log)
