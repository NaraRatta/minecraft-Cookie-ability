"""BDEngine · PNG 공용 (순수 파이썬) — bde_bake_sprite.py 등이 씀"""
import gzip
import json
import struct
import zlib


def read_png(path):
    """→ (w, h, [[(r, g, b, a), ...], ...]) — 8비트 RGBA · RGB · 팔레트 · 회색"""
    d = open(path, 'rb').read()
    pos = 8
    w = h = ct = bd = 0
    idat = b''
    plte = trns = None
    while pos < len(d):
        ln = struct.unpack('>I', d[pos:pos + 4])[0]
        typ = d[pos + 4:pos + 8]
        body = d[pos + 8:pos + 8 + ln]
        pos += 12 + ln
        if typ == b'IHDR':
            w, h, bd, ct = struct.unpack('>IIBB', body[:10])
        elif typ == b'PLTE':
            plte = [tuple(body[i:i + 3]) for i in range(0, len(body), 3)]
        elif typ == b'tRNS':
            trns = body
        elif typ == b'IDAT':
            idat += body
    raw = zlib.decompress(idat)
    ch = {6: 4, 2: 3, 3: 1, 0: 1, 4: 2}[ct]
    bits = bd if ct == 3 else bd * ch
    stride = (w * bits + 7) // 8
    bpp = max(1, bits // 8)
    rows, prev, i = [], bytearray(stride), 0
    for _ in range(h):
        f = raw[i]
        line = bytearray(raw[i + 1:i + 1 + stride])
        i += 1 + stride
        for x in range(stride):
            a = line[x - bpp] if x >= bpp else 0
            b = prev[x]
            c = prev[x - bpp] if x >= bpp else 0
            if f == 1:
                line[x] = (line[x] + a) & 255
            elif f == 2:
                line[x] = (line[x] + b) & 255
            elif f == 3:
                line[x] = (line[x] + (a + b) // 2) & 255
            elif f == 4:
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                line[x] = (line[x] + (a if pa <= pb and pa <= pc else (b if pb <= pc else c))) & 255
        rows.append(bytes(line))
        prev = line
    px = []
    for row in rows:
        out = []
        for x in range(w):
            if ct == 6:
                out.append(tuple(row[x * 4:x * 4 + 4]))
            elif ct == 2:
                out.append(tuple(row[x * 3:x * 3 + 3]) + (255,))
            elif ct == 3:
                if bd == 8:
                    idx = row[x]
                else:
                    per = 8 // bd
                    idx = (row[x // per] >> (8 - bd * (x % per + 1))) & ((1 << bd) - 1)
                out.append(plte[idx] + ((trns[idx] if trns and idx < len(trns) else 255),))
            elif ct == 4:
                out.append((row[x * 2],) * 3 + (row[x * 2 + 1],))
            else:
                out.append((row[x],) * 3 + (255,))
        px.append(out)
    return w, h, px


def write_png(path, grid, bg=None):
    """grid = [[(r,g,b) 또는 None]] → RGBA (None = 투명, bg 를 주면 그 색으로 RGB)"""
    h, w = len(grid), len(grid[0])
    raw = b''
    for row in grid:
        raw += b'\x00'
        for c in row:
            if bg is not None:
                raw += bytes(c if c else bg)
            else:
                raw += bytes(c) + b'\xff' if c else b'\x00\x00\x00\x00'

    def chunk(t, dd):
        return struct.pack('>I', len(dd)) + t + dd + struct.pack('>I', zlib.crc32(t + dd) & 0xffffffff)
    ct = 2 if bg is not None else 6
    open(path, 'wb').write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, ct, 0, 0, 0))
                           + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))


def load_scene(path):
    if path.endswith('.json'):
        return json.load(open(path, encoding='utf-8'))
    t = gzip.decompress(open(path, 'rb').read())
    n = struct.unpack('<H', t[9:11])[0]
    return json.loads(t[15 + n:].decode('utf-8'))


def _mul(a, b):
    return [sum(a[r * 4 + k] * b[k * 4 + c] for k in range(4)) for r in range(4) for c in range(4)]


def collect_items(scene):
    """→ [(아이템 이름, 4x4 행 우선 월드 행렬 16개)]"""
    out = []

    def walk(node, parent):
        m = _mul(parent, node.get('transforms', [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1]))
        if node.get('isItemDisplay'):
            out.append((node['itemState']['name'], m))
        for c in node.get('children', []):
            walk(c, m)
    for n in scene:
        walk(n, [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1])
    return out
