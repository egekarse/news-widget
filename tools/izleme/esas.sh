#!/bin/bash
# The replay repeats what the app's three background workers do around the rules (Telefon.kt). This prints a mark of
# those three; when it differs from esas.sha256, Telefon.kt has to be read against them again and the mark renewed:
#   bash tools/izleme/esas.sh > tools/izleme/esas.sha256
cd "$(dirname "$0")/../../app/src/main/java/com/ege/newswidget"
{ sed -n '/^class BreakingWorker/,$p' Breaking.kt; sed -n '/^class HighlightWorker/,$p' Highlights.kt; sed -n '/^class DigestWorker/,$p' Digest.kt; } | sha256sum | cut -c1-64
