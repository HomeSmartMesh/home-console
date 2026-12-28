#!/usr/bin/env bash
# Builds libhometunnel.so for 64-bit ARM phones into the folder given as the first argument.
# Needs Go and the Android NDK, in GO_HOME and ANDROID_NDK_HOME. Set TEST=yes to run the tests first.
set -euo pipefail
target=$(realpath -m "${1:?output folder}")
cd "$(dirname "$0")"
export PATH=$GO_HOME/bin:$PATH GOTOOLCHAIN=local GOFLAGS="-mod=readonly -p=${JOBS:-1}" GOMAXPROCS=${JOBS:-1}
if [ "${TEST:-no}" = yes ]; then go test ./link; fi
mkdir -p "$target/arm64-v8a"
CGO_ENABLED=1 GOOS=android GOARCH=arm64 \
  CC=$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android33-clang \
  CGO_LDFLAGS="-Wl,-z,max-page-size=16384 -Wl,-soname=libhometunnel.so" \
  go build -trimpath -buildvcs=false -buildmode=c-shared -ldflags="-s -w -buildid=" -o "$target/arm64-v8a/libhometunnel.so" .
rm -f "$target/arm64-v8a/libhometunnel.h"
