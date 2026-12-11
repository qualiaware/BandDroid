#!/bin/sh
# BandDroid: every `external fun` in Bridge.kt must be exported by the packaged Rust library, or
# the app crashes the first time it calls the missing one (0.7.0's first build: setPointerFeel).
set -e
cd "$(dirname "$0")/.."
so=app/src/main/jniLibs/arm64-v8a/libairgestures_bridge.so
nm="${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/28.2.13676358}/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-nm"
[ -x "$nm" ] || nm=nm
exports=$("$nm" -D --defined-only "$so" | sed -n 's/.* Java_dev_kb896_airgestures_Bridge_//p')
missing=0
for name in $(sed -n 's/.*external fun \([A-Za-z0-9_]*\)(.*/\1/p' app/src/main/java/dev/kb896/airgestures/Bridge.kt); do
    echo "$exports" | grep -qx "$name" || { echo "missing in $so: $name"; missing=1; }
done
[ $missing = 0 ] && echo "jni: every Bridge function is in the library"
exit $missing
