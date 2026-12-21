#!/usr/bin/env bash
set -euo pipefail

: "${AOSP_ROOT:?Set AOSP_ROOT to an existing AOSP checkout containing external/googletest}"
repository="$(cd -- "$(dirname -- "$0")/.."; pwd)"
googletest="$AOSP_ROOT/external/googletest/googletest"
test -f "$googletest/src/gtest-all.cc"
test -f "$googletest/src/gtest_main.cc"
build_directory="$(mktemp -d "${TMPDIR:-/tmp}/trux-native-unit.XXXXXX")"
trap 'rm -rf "$build_directory"' EXIT

"${CXX:-c++}" -std=c++17 -Wall -Wextra -pthread \
    -I"$repository/platform/vhal" -I"$googletest/include" -I"$googletest" \
    "$repository/platform/vhal/VehiclePropertyProvider.cpp" \
    "$repository/platform/vhal/VehicleHalAdapter.cpp" \
    "$repository/platform/vhal/tests/VehiclePropertyProviderTest.cpp" \
    "$googletest/src/gtest-all.cc" "$googletest/src/gtest_main.cc" \
    -o "$build_directory/native-provider-tests"

"$build_directory/native-provider-tests" "$@"