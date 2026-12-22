#!/usr/bin/env bash
# CI only: checks the generated files, creates the Xcode project and picks a simulator ($SIM).
set -euo pipefail
python3 tools/gen_publishers.py --check
python3 tools/gen_strings.py --check
xcodebuild -version
HOMEBREW_NO_AUTO_UPDATE=1 brew install --quiet xcodegen >/dev/null
xcodegen generate --quiet
xcrun simctl list devices available -j > /tmp/devices.json
python3 tools/pick_simulator.py /tmp/devices.json >> "$GITHUB_ENV"
