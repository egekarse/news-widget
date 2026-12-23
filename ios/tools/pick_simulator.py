"""Prints SIM=<udid> for the newest available iPhone (a regular size, not Plus, Max, Air or e).

STORE=1 picks the Pro Max instead: App Store Connect wants 1320 x 2868 pictures.
"""
import json
import os
import re
import sys

devices = json.load(open(sys.argv[1]))["devices"]
found = []
for runtime, items in devices.items():
    m = re.search(r"iOS-(\d+)-(\d+)", runtime)
    if not m:
        continue
    for d in items:
        n = re.fullmatch(r"iPhone (\d+)( Pro Max)" if os.environ.get("STORE") else r"iPhone (\d+)( Pro)?", d["name"])
        if n:
            found.append(((int(m[1]), int(m[2])), int(n[1]), n[2] is None, d["udid"], d["name"]))
best = max(found)
print(f"SIM={best[3]}")
print(f"{best[4]} iOS {best[0]}", file=sys.stderr)
