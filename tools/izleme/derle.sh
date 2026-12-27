#!/bin/bash
# Compiles the app and the news watch together (they share internal code) and leaves the classes in izleme-sinif/.
set -euo pipefail
cd "$(dirname "$0")/../.."
to=app/src/test/java/com/ege/newswidget
cp tools/izleme/*.kt $to/
trap 'for f in tools/izleme/*.kt; do rm -f "$to/$(basename "$f")"; done' EXIT
./gradlew -q -I tools/izleme/sinif.init.gradle.kts :app:izlemeSinif
du -sh izleme-sinif
