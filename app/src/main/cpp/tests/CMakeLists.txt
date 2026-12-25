# Host-side (desktop) test build for the platform-agnostic core; not used by the Android build
#
#   cmake -S app/src/main/cpp/tests -B /tmp/waqt-tests
#   cmake --build /tmp/waqt-tests
#   ctest --test-dir /tmp/waqt-tests --output-on-failure

cmake_minimum_required(VERSION 3.22)
project(waqt_core_tests C CXX)

set(CMAKE_CXX_STANDARD 23)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)   # plain -std=c++23, not gnu++23

set(WAQT_CPP_ROOT ${CMAKE_CURRENT_SOURCE_DIR}/..)

add_executable(waqt_core_tests
    core_tests.cpp
    ${WAQT_CPP_ROOT}/core/AstronomicalMath.cpp
    ${WAQT_CPP_ROOT}/core/PrayerCalculator.cpp
    ${WAQT_CPP_ROOT}/core/NotificationGenerator.cpp
    ${WAQT_CPP_ROOT}/core/WaqtEngine.cpp
    ${WAQT_CPP_ROOT}/storage/Database.cpp
    ${WAQT_CPP_ROOT}/storage/sqlite3.c
)

target_include_directories(waqt_core_tests PRIVATE ${WAQT_CPP_ROOT}/core ${WAQT_CPP_ROOT}/storage)
target_compile_definitions(waqt_core_tests PRIVATE SQLITE_THREADSAFE=1 SQLITE_OMIT_LOAD_EXTENSION)
set_source_files_properties(${WAQT_CPP_ROOT}/storage/sqlite3.c PROPERTIES COMPILE_OPTIONS "-w")

find_package(Threads REQUIRED)
target_link_libraries(waqt_core_tests PRIVATE Threads::Threads ${CMAKE_DL_LIBS})

enable_testing()
add_test(NAME core COMMAND waqt_core_tests)
