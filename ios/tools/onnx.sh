#!/usr/bin/env bash
# Puts Microsoft's ONNX Runtime for iOS into ios/Frameworks: from its NuGet package, since the Swift package and the pod archives are gone.
# Not newer than 1.28.0 without a look inside: later ones (Android has 1.32.0, with it switched off) carry Microsoft's telemetry, on by
# default. This one has no network code at all.
set -euo pipefail
cd "$(dirname "$0")/.."
V=1.28.0
SHA=0299c13fb655fe8a23ad752fa049f78d6b983d905b101ba125fd2ccd4b69304d
[ "$(cat Frameworks/onnxruntime.version 2>/dev/null)" = "$V" ] && exit 0
T=$(mktemp -d)
trap 'rm -r "$T"' EXIT
curl -fsSL --retry 4 --retry-all-errors -o "$T/ort.nupkg" "https://api.nuget.org/v3-flatcontainer/microsoft.ml.onnxruntime/$V/microsoft.ml.onnxruntime.$V.nupkg"
unzip -q "$T/ort.nupkg" runtimes/ios/native/onnxruntime.xcframework.zip -d "$T"
echo "$SHA  $T/runtimes/ios/native/onnxruntime.xcframework.zip" | shasum -a 256 -c -
mkdir -p Frameworks
rm -rf Frameworks/onnxruntime.xcframework
unzip -q "$T/runtimes/ios/native/onnxruntime.xcframework.zip" -d Frameworks
echo "$V" > Frameworks/onnxruntime.version
