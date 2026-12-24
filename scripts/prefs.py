"""Reads and writes Gözet's DataStore preferences file (a small protobuf map), for the update test."""
import sys, json

def varint(b, i):
    r = s = 0
    while True:
        c = b[i]; i += 1; r |= (c & 0x7f) << s; s += 7
        if not c & 0x80: return r, i

def enc_varint(n):
    out = bytearray()
    while True:
        c = n & 0x7f; n >>= 7
        out.append(c | (0x80 if n else 0))
        if not n: return bytes(out)

def fields(b):
    i = 0
    while i < len(b):
        key, i = varint(b, i); f, t = key >> 3, key & 7
        if t == 0: v, i = varint(b, i)
        elif t == 2: n, i = varint(b, i); v = b[i:i + n]; i += n
        elif t == 5: v = b[i:i + 4]; i += 4
        elif t == 1: v = b[i:i + 8]; i += 8
        else: raise ValueError(t)
        yield f, t, v

class Long(int):
    pass

class Raw(bytes):
    pass

def read(path):
    out = {}
    for f, t, entry in fields(open(path, 'rb').read()):
        k = v = None
        for ef, et, ev in fields(entry):
            if ef == 1: k = ev.decode()
            elif ef == 2:
                for vf, vt, vv in fields(ev):
                    v = {1: lambda x: bool(x), 3: lambda x: x if x < 2**31 else x - 2**32, 4: lambda x: Long(x),
                         5: lambda x: x.decode()}.get(vf, lambda x: Raw(ev))(vv)
        out[k] = v
    return out

def value(v):
    if isinstance(v, Raw): return bytes(v)
    if isinstance(v, Long): return b'\x20' + enc_varint(v if v >= 0 else v + 2**64)
    if isinstance(v, bool): return b'\x08' + enc_varint(int(v))
    if isinstance(v, int): return b'\x18' + enc_varint(v & 0xffffffff if v >= 0 else v + 2**32)
    s = v.encode(); return b'\x2a' + enc_varint(len(s)) + s

def write(path, prefs):
    out = bytearray()
    for k, v in prefs.items():
        kb = k.encode(); vb = value(v)
        entry = b'\x0a' + enc_varint(len(kb)) + kb + b'\x12' + enc_varint(len(vb)) + vb
        out += b'\x0a' + enc_varint(len(entry)) + entry
    open(path, 'wb').write(out)

if __name__ == '__main__':
    if sys.argv[1] == 'read': print(json.dumps({k: (repr(v) if isinstance(v, Raw) else v) for k, v in read(sys.argv[2]).items()}, ensure_ascii=False, indent=1))
    else:
        p = read(sys.argv[2]); p.update(json.loads(sys.argv[3])); write(sys.argv[2], p)
