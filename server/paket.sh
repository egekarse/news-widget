#!/bin/bash
# Packs the built server (after `gradle -p server installDist`) into one reproducible archive:  bash server/paket.sh out.tar.gz
set -euo pipefail
tar -C "$(dirname "$0")/build/install/gozet-server" --sort=name --mtime=@0 --owner=0 --group=0 --numeric-owner --mode=u=rwX,go=rX -cf - lib | gzip -9n > "$1"
