# -*- coding: utf-8 -*-
"""
110 곤충 무리 : 파란 반짝이 알갱이가 상자 안에 떠 있는 입체 모델 (2027-01-01)
  알갱이 = 아주 작은 정육면체라 어느 방향에서 봐도 안쪽까지 차 보임. 깜빡임 = 움직이는 텍스처 (.mcmeta)
  모델 3장 (swarm_a · b · c) 을 겹쳐서 플러그인이 따로따로 흔듦. 모델 크기 32 × 19.2 × 32 px = 2 × 1.2 × 2 블록 (가운데 8 8 8)

사용 : python -I swarm_rp.py <기존 팩.zip> <새 팩.zip> [미리보기.png]
"""
import json
import math
import random
import struct
import sys
import zipfile
import zlib

COUNT, FRAMES, CELLS = 520, 12, 4                 # 모델 한 장의 알갱이 수, 깜빡임 장수, 텍스처 한 줄의 칸 수
BASE = [(54, 92, 196), (74, 120, 222), (92, 146, 240), (126, 176, 255), (160, 204, 255), (214, 234, 255)]


def png(w, h, px):
    raw = b''.join(b'\0' + bytes(c for x in range(w) for c in px[y * w + x]) for y in range(h))

    def chunk(t, d):
        return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d))
    return b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b'')


def texture():
    rnd = random.Random(110)
    size = 16
    cells = [(BASE[min(5, i // 3)], rnd.random(), rnd.choice((1, 1, 2))) for i in range(CELLS * CELLS)]
    px = []
    for f in range(FRAMES):
        for y in range(size):
            for x in range(size):
                c, ph, sp = cells[(y // 4) * CELLS + x // 4]
                k = 0.5 + 0.5 * math.sin((f / FRAMES * sp + ph) * 2 * math.pi)
                k = k ** 3                          # 잠깐 반짝, 대부분은 은은하게
                px.append(tuple(int(v * (0.72 + 0.28 * k) + (255 - v) * 0.75 * k) for v in c) + (255,))
    return png(size, size * FRAMES, px)


def model(seed):
    rnd = random.Random(seed)
    els = []
    for _ in range(COUNT):
        s = rnd.choice((0.2, 0.25, 0.25, 0.3, 0.3, 0.4, 0.55))
        x, y, z = (rnd.uniform(8 - h + 1, 8 + h - 1 - s) for h in (16, 9.6, 16))
        u, v = rnd.randrange(CELLS) * 4 + 1, rnd.randrange(CELLS) * 4 + 1
        face = {'uv': [u, v, u + 2, v + 2], 'texture': '#0'}
        a = [round(x, 3), round(y, 3), round(z, 3)]
        els.append({'from': a, 'to': [round(q + s, 3) for q in a], 'shade': False,
                    'faces': {d: face for d in ('north', 'south', 'east', 'west', 'up', 'down')}})
    return els


def needle():
    """침 : +Z 로 뻗은 가는 결정 (길이 22px, 가운데 8 8 8)"""
    els = []
    for z0, z1, h, v in ((-3, 1, 0.35, 0), (1, 9, 0.75, 4), (9, 14, 0.5, 8), (14, 19, 0.22, 12)):
        face = {'uv': [0, v, 16, v + 4], 'texture': '#0'}
        els.append({'from': [8 - h, 8 - h, z0], 'to': [8 + h, 8 + h, z1], 'shade': False,
                    'faces': {d: face for d in ('north', 'south', 'east', 'west', 'up', 'down')}})
    return els


def needle_texture():
    rows = [(74, 120, 222), (126, 176, 255), (190, 222, 255), (240, 248, 255)]
    return png(16, 16, [rows[y // 4] + (255,) for y in range(16) for _ in range(16)])


def main():
    src, dst = sys.argv[1:3]
    files = {'assets/cookie_swarm/textures/item/speck.png': texture(),
             'assets/cookie_swarm/textures/item/speck.png.mcmeta': json.dumps({'animation': {'frametime': 2, 'interpolate': True}}).encode()}
    sets = []
    for i, n in enumerate('abc'):
        els = model(1100 + i)
        sets.append(els)
        files[f'assets/cookie_swarm/models/item/swarm_{n}.json'] = json.dumps(
            {'textures': {'0': 'cookie_swarm:item/speck', 'particle': 'cookie_swarm:item/speck'}, 'elements': els}, separators=(',', ':')).encode()
        files[f'assets/cookie_swarm/items/swarm_{n}.json'] = json.dumps(
            {'model': {'type': 'minecraft:model', 'model': f'cookie_swarm:item/swarm_{n}'}}).encode()
    files['assets/cookie_swarm/textures/item/needle.png'] = needle_texture()
    files['assets/cookie_swarm/models/item/needle.json'] = json.dumps(
        {'textures': {'0': 'cookie_swarm:item/needle', 'particle': 'cookie_swarm:item/needle'}, 'elements': needle()}, separators=(',', ':')).encode()
    files['assets/cookie_swarm/items/needle.json'] = json.dumps({'model': {'type': 'minecraft:model', 'model': 'cookie_swarm:item/needle'}}).encode()
    with zipfile.ZipFile(src) as zi, zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED) as zo:
        for it in zi.infolist():
            if not it.filename.startswith('assets/cookie_swarm/'):
                zo.writestr(it, zi.read(it.filename))
        for n, d in files.items():
            zo.writestr(n, d)
    print('files', len(files), 'specks', sum(map(len, sets)))
    if len(sys.argv) > 3:                           # 비스듬히 내려다본 미리보기
        w, h = 720, 460
        px = [(40, 32, 30, 255)] * (w * h)
        pts = []
        for els in sets:
            for e in els:
                x, y, z = (a - 8 for a in e['from'])
                s = e['to'][0] - e['from'][0]
                rx, rz = x * 0.82 - z * 0.57, x * 0.57 + z * 0.82
                pts.append((rz, rx, y * 0.94 - rz * 0.34, s, BASE[min(5, int(e['faces']['up']['uv'][1] // 4 * 4 + e['faces']['up']['uv'][0] // 4) // 3)]))
        for d, x, y, s, c in sorted(pts, reverse=True):
            k = 400 / (26 + d * 0.35 + 8)
            n = max(2, int(s * k))
            cx, cy = int(w / 2 + x * k), int(h / 2 - y * k)
            for yy in range(cy, cy + n):
                for xx in range(cx, cx + n):
                    if 0 <= xx < w and 0 <= yy < h:
                        px[yy * w + xx] = c + (255,)
        open(sys.argv[3], 'wb').write(png(w, h, px))


if __name__ == '__main__':
    main()
