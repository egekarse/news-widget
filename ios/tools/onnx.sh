#!/usr/bin/env bash
# Puts Microsoft's ONNX Runtime for iOS into ios/Frameworks: from its NuGet package, since the Swift package and the pod archives are gone.
# The version is the Android app's.
set -euo pipefail
cd "$(dirname "$0")/.."
V=1.32.0
SHA=339162cb352a4220321548b8387bc753e1b845633106c8c9cb9791ef2668b65e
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
