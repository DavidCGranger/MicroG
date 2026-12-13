#!/bin/sh
# SPDX-FileCopyrightText: 2026 DavidCGranger
# SPDX-License-Identifier: Apache-2.0
#
# The libraries microG connects with, from a project of their own, old-android: Conscrypt, Kotlin, OkHttp with DoH, oldandroid/tls and http3.
#
#   tools/libraries/build.sh FOLDER [ABI...]
#
# FOLDER is its checkout, whose tools/bundle/build.sh puts them together and says what it needs (MOZILLA=kept:
# not today's root certificates but those that are there). With "java" for ABI only the classes. For a newer version of
# one, see there first, then run this without ABI, as classes and libraries belong together. Makes, in play-services-core:
#
#   libs/conscrypt-gmscore-VERSION.jar   Conscrypt in the package apps know from Google Play Services
#   libs/network-gmscore.jar             the others, for that package, with the Kotlin library and Okio
#   src/main/jniLibs                     one native library of Conscrypt and HTTP/3
set -e
[ $# != 0 ] || { echo "Usage: $0 FOLDER [ABI...]" >&2; exit 1; }
root=$(cd "$(dirname "$0")/../.." && pwd)
core="$root/play-services-core"
from=$(cd "$1" && pwd)
shift
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
PREFIX=com/google/android/gms/ LIBRARY=conscrypt_gmscore_jni "$from/tools/bundle/build.sh" "$work" "$@"
# (Only now, with everything built: those before, of whatever version, go.)
. "$from/conscrypt/conscrypt-android/version"
mkdir -p "$core/libs"
find "$core/libs" -name '*-gmscore*.jar' -delete
cp "$work/conscrypt.jar" "$core/libs/conscrypt-gmscore-$CONSCRYPT_VERSION.jar"
cp "$work/network.jar" "$core/libs/network-gmscore.jar"
if [ -d "$work/jni" ]; then
    mkdir -p "$core/src/main/jniLibs"
    cp -R "$work/jni/." "$core/src/main/jniLibs/"
fi
for name in conscrypt http3; do
    mkdir -p "$root/LICENSES/$name"
    cp "$work/licenses/$name/"* "$root/LICENSES/$name/"
done
[ -f "$root/LICENSES/http3/LICENSE" ] && rm "$root/LICENSES/http3/LICENSE"   # (the Apache License, which is there)
