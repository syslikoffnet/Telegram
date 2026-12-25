cmake_minimum_required(VERSION 3.22.1)
project(rubberband-engine CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Вендоренная Rubber Band Library 3.3.0 (GPLv2, см. LICENSE модуля):
# single/RubberBandSingle.cpp — агрегатор, тянет ../src/**/*.cpp
# относительными путями, поэтому дерево кладём как есть рядом.
# Нужны оба include-каталога: корень (rubberband/*.h) и src/ (common/*.h
# из src/faster и src/finer). FFT и ресемплер — встроенные (макросы
# USE_FFTW/USE_SPEEX не определены), ext/ не нужен.
add_library(rubberband-engine SHARED
    jni_bridge.cpp
    rubberband/single/RubberBandSingle.cpp)

target_include_directories(rubberband-engine PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}/rubberband
    ${CMAKE_CURRENT_SOURCE_DIR}/rubberband/src)

target_compile_options(rubberband-engine PRIVATE -O2)

# Выравнивание под 16KB-страницы (Android 15+ arm64): без него .so не
# загрузится на таких устройствах; на обычных 4KB-устройствах вреда нет.
target_link_options(rubberband-engine PRIVATE "-Wl,-z,max-page-size=16384")

find_library(log-lib log)
target_link_libraries(rubberband-engine ${log-lib})
