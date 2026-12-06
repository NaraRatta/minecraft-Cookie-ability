import zlib, struct

def read(path):
    d = open(path, 'rb').read()
    assert d[:8] == b'\x89PNG\r\n\x1a\n'
    i = 8; idat = b''; plte = None; trns = None
    while i < len(d):
        n = struct.unpack('>I', d[i:i+4])[0]; t = d[i+4:i+8]; c = d[i+8:i+8+n]; i += 12 + n
        if t == b'IHDR': w, h, bd, ct, _, _, il = struct.unpack('>IIBBBBB', c)
        elif t == b'PLTE': plte = c
        elif t == b'tRNS': trns = c
        elif t == b'IDAT': idat += c
    assert il == 0
    ch = {6: 4, 2: 3, 3: 1, 0: 1, 4: 2}[ct]
    raw = zlib.decompress(idat)
    if bd < 8:
        stride = (w * bd + 7) // 8; chb = 1
    else:
        stride = w * ch; chb = ch
    rows = []; prev = bytearray(stride); p = 0
    for y in range(h):
        f = raw[p]; line = bytearray(raw[p+1:p+1+stride]); p += 1 + stride
        for x in range(stride):
            a = line[x-chb] if x >= chb else 0; b = prev[x]; cc = prev[x-chb] if x >= chb else 0
            if f == 1: line[x] = (line[x] + a) & 255
            elif f == 2: line[x] = (line[x] + b) & 255
            elif f == 3: line[x] = (line[x] + (a + b) // 2) & 255
            elif f == 4:
                pp = a + b - cc; pa, pb, pc = abs(pp-a), abs(pp-b), abs(pp-cc)
                line[x] = (line[x] + (a if pa <= pb and pa <= pc else b if pb <= pc else cc)) & 255
        rows.append(line); prev = line
    if bd < 8:
        per = 8 // bd; m = (1 << bd) - 1
        rows = [bytearray(((r[x // per] >> (8 - bd * (x % per + 1))) & m) for x in range(w)) for r in rows]
    px = [[None]*w for _ in range(h)]
    for y in range(h):
        for x in range(w):
            if ct == 6: px[y][x] = tuple(rows[y][x*4:x*4+4])
            elif ct == 2: px[y][x] = tuple(rows[y][x*3:x*3+3]) + (255,)
            elif ct == 3:
                k = rows[y][x]; r, g, b = plte[k*3:k*3+3]
                px[y][x] = (r, g, b, trns[k] if trns and k < len(trns) else 255)
            elif ct == 0: v = rows[y][x]; px[y][x] = (v, v, v, 255)
            elif ct == 4: v, a = rows[y][x*2:x*2+2]; px[y][x] = (v, v, v, a)
    return w, h, px

def write(path, px):
    h = len(px); w = len(px[0])
    raw = b''.join(b'\x00' + bytes(v for p in row for v in p) for row in px)
    def chunk(t, c): return struct.pack('>I', len(c)) + t + c + struct.pack('>I', zlib.crc32(t + c) & 0xffffffff)
    open(path, 'wb').write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))

def scale(px, k, bg=(40, 40, 48, 255)):
    out = []
    for row in px:
        r = []
        for p in row:
            q = p if p[3] > 0 else bg
            r += [q] * k
        out += [r[:] for _ in range(k)]
    return out
