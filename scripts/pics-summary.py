# Sums up the PulsePic lines between PulseMark steps: where pictures came from and how long they took.
import re, sys
step = 'start'; rows = {}
for l in open(sys.argv[1], encoding='utf-8', errors='ignore'):
    m = re.search(r'PulseMark: (\S+)', l)
    if m: step = m.group(1); rows.setdefault(step, []); continue
    m = re.search(r'ok src=(\w+) ms=(-?\d+)', l)
    if m: rows.setdefault(step, []).append((m.group(1), int(m.group(2))))
for k, v in rows.items():
    by = {}
    for s, ms in v: by.setdefault(s, []).append(ms)
    parts = []
    for s, ms in sorted(by.items()):
        ms.sort(); parts.append(f"{s} {len(ms)} (median {ms[len(ms)//2]} ms, slowest {ms[-1]} ms)")
    print(f"{k}: " + (", ".join(parts) if parts else "0"))
