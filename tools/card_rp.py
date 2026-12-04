"""13번 덱섞기 카드 그림 리소스팩 합치기 (Claude, 2026-12-04)
python -I tools/card_rp.py <원래 팩.zip> <결과.zip> [미리보기 폴더]
카드 4장 (레드 · 골드 · 그린 · 블루) 을 32×32 픽셀로 직접 그림 (PIL 없이 zlib 로 PNG 작성)
  아이템 모델 = pickacard:red · gold · green · blue  (minecraft:item/generated, ItemDisplay 로 띄움)
"""
import json, os, struct, sys, zipfile, zlib

base, out = sys.argv[1:3]
preview = sys.argv[3] if len(sys.argv) > 3 else None
W = H = 32


def png(px):
    raw = b''.join(b'\x00' + bytes(c for p in row for c in p) for row in px)
    def chunk(t, d):
        return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)
    return b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', W, H, 8, 6, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b'')


def hexc(h, a=255):
    return ((h >> 16) & 255, (h >> 8) & 255, h & 255, a)


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c[:3]) + (c[3],)


X0, X1, Y0, Y1 = 7, 24, 2, 29                            # 카드 18 × 28
CREAM, INK, TRIM = hexc(0xF6EEDC), hexc(0x2A2230), hexc(0xE8C25A)


def card(body_hex, sym):
    body = hexc(body_hex)
    px = [[(0, 0, 0, 0)] * W for _ in range(H)]
    for y in range(Y0, Y1 + 1):
        for x in range(X0, X1 + 1):
            corner = (x in (X0, X1)) and (y in (Y0, Y1))
            if corner:
                continue
            edge = x in (X0, X1) or y in (Y0, Y1)
            if edge:
                px[y][x] = INK
            elif x in (X0 + 1, X1 - 1) or y in (Y0 + 1, Y1 - 1):
                px[y][x] = CREAM                          # 흰 테두리
            elif x in (X0 + 2, X1 - 2) or y in (Y0 + 2, Y1 - 2):
                px[y][x] = TRIM                           # 금색 안쪽 선
            else:
                g = 1.12 - 0.3 * (y - Y0) / (Y1 - Y0)     # 위가 밝은 그라데이션
                px[y][x] = shade(body, g)
    # 구석 표식 (왼쪽 위 · 오른쪽 아래)
    for (cx, cy) in ((X0 + 4, Y0 + 4), (X1 - 4, Y1 - 4)):
        for dx, dy in ((0, 0), (1, 0), (0, 1), (1, 1)):
            px[cy + dy - (1 if cx > 16 else 0)][cx + dx - (1 if cx > 16 else 0)] = CREAM
    # 가운데 문양
    cx, cy = 15.5, 15.5
    for y in range(H):
        for x in range(W):
            if sym(x - cx, y - cy):
                px[y][x] = CREAM
            elif sym(x - cx - 1, y - cy - 1) and not sym(x - cx, y - cy) and px[y][x][3] and px[y][x] not in (INK, CREAM, TRIM):
                px[y][x] = shade(body, 0.55)              # 그림자
    return px


def diamond(x, y):                                       # 레드 = 다이아
    return abs(x) / 4.6 + abs(y) / 6.6 <= 1


def star(x, y):                                          # 골드 = 별
    import math
    r = math.hypot(x, y)
    if r < 0.01:
        return True
    a = math.atan2(y, x) + math.pi / 2
    k = (math.cos(5 * a) + 1) / 2
    return r <= 2.6 + 3.6 * k ** 2.2


def clover(x, y):                                        # 그린 = 클로버
    c = ((0, -2.4), (-2.4, 0.6), (2.4, 0.6))
    if any((x - a) ** 2 + (y - b) ** 2 <= 2.6 ** 2 for a, b in c):
        return True
    return abs(x) <= 0.6 and 1.5 <= y <= 6


def drop(x, y):                                          # 블루 = 물방울
    if y >= 0:
        return x * x + (y - 1.2) ** 2 <= 4.2 ** 2
    return abs(x) <= (y + 6.5) * 0.62 and y >= -6.5


CARDS = {'red': (0xD8282E, diamond), 'gold': (0xD9A21C, star), 'green': (0x2E9E48, clover), 'blue': (0x2F62D6, drop)}
add = {}
for name, (col, sym) in CARDS.items():
    data = png(card(col, sym))
    add[f'assets/pickacard/textures/item/{name}.png'] = data
    model = {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'pickacard:item/{name}'},
             'display': {'fixed': {'rotation': [0, 180, 0], 'scale': [1, 1, 1]},
                         'thirdperson_righthand': {'rotation': [0, -90, 25], 'translation': [0, 3, 1], 'scale': [0.6, 0.6, 0.6]},
                         'firstperson_righthand': {'rotation': [0, -90, 25], 'translation': [1.13, 3.2, 1.13], 'scale': [0.6, 0.6, 0.6]}}}
    add[f'assets/pickacard/models/item/{name}.json'] = json.dumps(model, separators=(',', ':')).encode()
    add[f'assets/pickacard/items/{name}.json'] = json.dumps({'model': {'type': 'minecraft:model', 'model': f'pickacard:item/{name}'}}).encode()
    if preview:
        os.makedirs(preview, exist_ok=True)
        open(os.path.join(preview, f'card_{name}.png'), 'wb').write(data)

with zipfile.ZipFile(base) as a, zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED) as b:
    for i in a.infolist():
        if i.filename not in add:
            b.writestr(i, a.read(i), zipfile.ZIP_DEFLATED)
    for p, d in add.items():
        b.writestr(zipfile.ZipInfo(p, (2026, 12, 4, 0, 0, 0)), d, zipfile.ZIP_DEFLATED)
print(len(add), 'files added')
