#!/usr/bin/env bash
set -euo pipefail

# Cross-compiles dkaraush/tinyasr for Android (arm64-v8a only) with cargo-ndk
# and links app/src/main/cpp/tinyasr_jni.c into libtinyasr_jni.so.
#
# Prerequisites:
#   rustup target add aarch64-linux-android
#   cargo install cargo-ndk
#   export ANDROID_NDK_HOME="$HOME/Android/Sdk/ndk/26.1.10909125"

TINYASR_DIR="${1:-../tinyasr}"
PROJECT_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
ANDROID_API="${ANDROID_API:-26}"

if [ ! -d "$TINYASR_DIR" ]; then
  echo "Cloning dkaraush/tinyasr into $TINYASR_DIR ..."
  git clone https://github.com/dkaraush/tinyasr.git "$TINYASR_DIR"
fi

pushd "$TINYASR_DIR" > /dev/null
echo "Building tinyasr for arm64-v8a..."
cargo ndk -t arm64-v8a -o "$PROJECT_ROOT/app/src/main/jniLibs" build --release --features c-api
popd > /dev/null

mkdir -p "$PROJECT_ROOT/app/src/main/jniLibs/arm64-v8a"
mkdir -p "$PROJECT_ROOT/app/src/main/cpp/include"
cp "$TINYASR_DIR/include/tinyasr.h" "$PROJECT_ROOT/app/src/main/cpp/include/tinyasr.h"

NDK_HOME="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}"
if [ -z "$NDK_HOME" ]; then
  echo "ERROR: Set ANDROID_NDK_HOME to NDK 26.1.10909125 before running this script."
  exit 1
fi

HOST_OS="linux-x86_64"
if [ "$(uname -s)" = "Darwin" ]; then
  HOST_OS="darwin-x86_64"
fi
CC="$NDK_HOME/toolchains/llvm/prebuilt/$HOST_OS/bin/aarch64-linux-android${ANDROID_API}-clang"
STATIC_LIB="$TINYASR_DIR/target/aarch64-linux-android/release/libtinyasr.a"

echo "Linking $STATIC_LIB with tinyasr_jni.c -> libtinyasr_jni.so"
"$CC" -shared -fPIC -O2 -std=c11 \
  -I"$PROJECT_ROOT/app/src/main/cpp/include" \
  "$PROJECT_ROOT/app/src/main/cpp/tinyasr_jni.c" \
  "$STATIC_LIB" \
  -llog -landroid -lm -ldl -pthread \
  -Wl,--no-undefined \
  -Wl,-z,max-page-size=16384 \
  -o "$PROJECT_ROOT/app/src/main/jniLibs/arm64-v8a/libtinyasr_jni.so"

rm -f "$PROJECT_ROOT/app/src/main/jniLibs/arm64-v8a/"*.a
echo "Done: $PROJECT_ROOT/app/src/main/jniLibs/arm64-v8a/libtinyasr_jni.so"
