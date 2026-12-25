#!/usr/bin/env bash
# CI only: checks the generated files, creates the Xcode project and picks a simulator ($SIM).
set -euo pipefail
mkdir -p /tmp/shots
python3 tools/gen_publishers.py --check
python3 tools/gen_strings.py --check
xcodebuild -version
# The ready-made release: Homebrew has to build it from source on Intel Macs, which takes many minutes.
V=2.46.0
if curl -fsSL --retry 2 -o /tmp/xcodegen.zip "https://github.com/yonaskolb/XcodeGen/releases/download/$V/xcodegen.zip" && unzip -q /tmp/xcodegen.zip -d /tmp/xg; then
  shasum -a 256 /tmp/xcodegen.zip
  export PATH="/tmp/xg/xcodegen/bin:$PATH"
else
  HOMEBREW_NO_AUTO_UPDATE=1 brew install --quiet xcodegen >/dev/null
fi
bash tools/onnx.sh
xcodegen --version
xcodegen generate --quiet
xcrun simctl list devices available -j > /tmp/devices.json
python3 tools/pick_simulator.py /tmp/devices.json >> "$GITHUB_ENV"
