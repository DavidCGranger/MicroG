#!/bin/sh
# SPDX-FileCopyrightText: 2026 DavidCGranger
# SPDX-License-Identifier: Apache-2.0
#
# The libraries microG connects with, from a project of their own, OldDroid: Conscrypt, Kotlin, OkHttp with DoH, olddroid/tls and http3.
#
#   tools/libraries/build.sh FOLDER [ABI...]
#
# FOLDER is its checkout, whose tools/bundle/build.py puts them together and says what it needs (MOZILLA=kept:
# not today's root certificates but those that are there). With "java" for ABI only the classes. For a newer version of
# one, see there first, then run this without ABI, as classes and libraries belong together. Makes, in play-services-core:
#
#   libs/conscrypt-gmscore-VERSION.jar   Conscrypt in the package apps know from Google Play Services
#   libs/network-gmscore.jar             the others, for that package, with the Kotlin library and Okio
#   libs/coroutines-*.jar                kotlinx.coroutines (upstream's do not load before 4.4: AutoCloseable)
#   src/main/jniLibs                     one native library of Conscrypt and HTTP/3
set -eu
[ $# != 0 ] || { echo "Usage: $0 FOLDER [ABI...]" >&2; exit 1; }
root=$(cd "$(dirname "$0")/../.." && pwd)
core="$root/play-services-core"
from=$(cd "$1" && pwd)
shift
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
PREFIX=com/google/android/gms/ LIBRARY=conscrypt_gmscore_jni python3 "$from/tools/bundle/build.py" "$work" "$@"
# Compile the Harmony stubs for verification on the host only.
stubs="$from/libraries/conscrypt/conscrypt-android/stubs/org/apache/harmony/xnet/provider/jsse"
mkdir -p "$work/check"
classpath="$work/check:$work/conscrypt.jar:$work/network.jar"
javac -proc:none -cp "$classpath" -d "$work/check" "$stubs"/*.java "$root/tools/libraries/CheckConscrypt.java"
# The SDK level and revocation options are cached per VM.
for sdk in 10 8 9 18 19 23 24; do
    java -Xverify:all -cp "$classpath" olddroid.tls.CheckConscrypt "$sdk"
done
python3 "$from/tools/library.py" "$from/build/libraries" "$from/libraries/kotlinx.coroutines/kotlinx-coroutines-core" "$from/libraries/kotlinx.coroutines/kotlinx-coroutines-android"
# (Only now, with everything built: those before, of whatever version, go.)
version=$(sed -n 's/^name .*://p' "$from/libraries/conscrypt/conscrypt-android/module")
[ -n "$version" ] || { echo "Missing Conscrypt version" >&2; exit 1; }
mkdir -p "$core/libs"
find "$core/libs" -name '*-gmscore*.jar' -delete
cp "$work/conscrypt.jar" "$core/libs/conscrypt-gmscore-$version.jar"
cp "$work/network.jar" "$core/libs/network-gmscore.jar"
for name in core android; do cp "$from/build/libraries/kotlinx-coroutines-$name.jar" "$core/libs/coroutines-$name.jar"; done
rm -f "$core/libs/compat.jar"   # (network-gmscore.jar has it)
if [ -d "$work/jni" ]; then
    mkdir -p "$core/src/main/jniLibs"
    cp -R "$work/jni/." "$core/src/main/jniLibs/"
fi
for name in conscrypt http3; do
    mkdir -p "$root/LICENSES/$name"
    cp "$work/licenses/$name/"* "$root/LICENSES/$name/"
done
rm -f "$root/LICENSES/http3/LICENSE"   # (the Apache License, which is there)
