cmake_minimum_required(VERSION 3.22.1)
project(axiom_llama LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(axiom_llama SHARED llama_jni.cpp)

find_library(log-lib log)

if(EXISTS "${CMAKE_CURRENT_SOURCE_DIR}/llama.cpp/CMakeLists.txt")
    message(STATUS "Axiom: Building with native llama.cpp engine")
    set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
    set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
    set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)

    add_subdirectory(llama.cpp build-llama EXCLUDE_FROM_ALL)
    target_compile_definitions(axiom_llama PRIVATE AXIOM_HAS_LLAMA=1)
    target_include_directories(axiom_llama PRIVATE
        ${CMAKE_CURRENT_SOURCE_DIR}/llama.cpp/include
        ${CMAKE_CURRENT_SOURCE_DIR}/llama.cpp/ggml/include
    )
    target_link_libraries(axiom_llama PRIVATE llama ${log-lib})
else()
    message(WARNING "Axiom: llama.cpp directory not found; compiling lightweight stub.")
    target_compile_definitions(axiom_llama PRIVATE AXIOM_HAS_LLAMA=0)
    target_link_libraries(axiom_llama PRIVATE ${log-lib})
endif()
