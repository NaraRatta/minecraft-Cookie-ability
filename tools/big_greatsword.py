"""
큰 대검 (Claude, 2026-11-20) — 손에 들면 화면 반을 덮는 크기의 대검 그림 + 모델
사용법 : python -I big_greatsword.py <리소스팩 폴더> [재질 ...]   (기본 = iron)
  assets/auric/textures/item/<재질>_greatsword_big.png (64x64, 칼 아이콘처럼 왼쪽 아래 손잡이 → 오른쪽 위 끝)
  assets/auric/models/item/<재질>_greatsword.json 을 덮어씀 : parent item/handheld + display 크게 (1인칭 2.2배 · 3인칭 1.7배)
  인벤토리 · 바닥 · 액자는 원래 크기 (64px 그림을 그대로 한 칸에)
모양 : 둥근 보석 손잡이 끝 → 가죽 감은 손잡이 → 끝이 칼끝 쪽으로 꺾인 넓은 가드 → 넓은 칼날 (가운데 홈 + 밑동 가시) → 뾰족한 끝. 1px 진한 테두리
"""
import json
import math
import os
import struct
import sys
import zlib

rp = sys.argv[1]
mats = sys.argv[2:] or ['iron']
A = os.path.join(rp, 'assets', 'auric')

# 재질별 색 (E 하이라이트 · S 몸 · s 그늘 · k 어두움 · o 테두리 · H/h 손잡이 · G/g 보석 · L 홈 빛)
PALETTES = {
    'iron': {
        'E': (238, 242, 248), 'S': (196, 203, 214), 's': (146, 154, 168), 'k': (92, 98, 112), 'o': (34, 36, 44),
        'H': (62, 38, 24), 'h': (104, 66, 40), 'G': (88, 160, 220), 'g': (170, 226, 255), 'L': (205, 235, 255),
    },
}

N = 64
O = (5.0, 59.0)                                   # 손잡이 끝 (왼쪽 아래)
AX = (1 / math.sqrt(2), -1 / math.sqrt(2))        # 칼끝 방향 (오른쪽 위)
PP = (1 / math.sqrt(2), 1 / math.sqrt(2))         # 축에 수직 (오른쪽 아래 = +, 그늘 쪽)
T_TIP = 76.0


def classify(t, d):
    ad = abs(d)
    # 손잡이 끝 보석
    if -1.0 <= t <= 4.0 and math.hypot(t - 1.5, d) <= 2.9:
        r = math.hypot(t - 1.0, d + 0.8)
        return 'g' if r < 1.2 else 'G'
    # 손잡이 (가죽 감기)
    if 4.0 < t <= 16.0 and ad <= 1.7:
        return 'h' if int((t - 4.0) / 1.6) % 2 == 0 and d < 0.6 else 'H'
    # 가드 가운데 보석 받침
    if 15.5 < t <= 21.0 and ad <= 2.4:
        return 'G' if ad <= 1.1 and 16.5 < t <= 20.0 else 'k'
    # 가드 : 가로 막대 (윗면 빛) + 양 끝이 칼끝 쪽으로 꺾인 가시 (칼날과 1px 떨어짐)
    if 15.5 < t <= 19.5 and ad <= 10.0:
        if ad >= 9.0:
            return 'k'
        return 'E' if t > 18.5 else ('s' if d > 0 else 'S')
    if 19.5 < t <= 26.5 and 7.6 <= ad <= 10.0 - (t - 19.5) * 0.3:
        return 'E' if d < 0 and ad < 8.6 else ('S' if d < 0 else 's')
    # 칼날
    if 19.5 < t <= T_TIP:
        if t <= 64.0:
            hw = 6.4 - (t - 19.5) * 0.03
        else:
            hw = (6.4 - 44.5 * 0.03) * (T_TIP - t) / (T_TIP - 64.0)
        # 밑동 가시 (칼끝 쪽으로 뻗음)
        for base in (29.0, 37.0):
            if base <= t <= base + 4.5:
                hw = max(hw, hw + 2.2 * (1 - (t - base) / 4.5))
        if ad <= hw:
            if ad <= 0.75 and t < 62.0:               # 가운데 홈 + 빛
                return 'L' if 0.0 <= d <= 0.75 else 'k'
            if ad >= hw - 1.1:                        # 날 (가장자리)
                return 'E' if d < 0 else 'S'
            return 'S' if d < 0 else 's'
    return None


def draw():
    g = [[None] * N for _ in range(N)]
    for y in range(N):
        for x in range(N):
            vx, vy = x + 0.5 - O[0], y + 0.5 - O[1]
            t = vx * AX[0] + vy * AX[1]
            d = vx * PP[0] + vy * PP[1]
            g[y][x] = classify(t, d)
    out = [row[:] for row in g]
    for y in range(N):                                 # 1px 테두리
        for x in range(N):
            if g[y][x]:
                continue
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx, ny = x + dx, y + dy
                if 0 <= nx < N and 0 <= ny < N and g[ny][nx]:
                    out[y][x] = 'o'
                    break
    return out


def save(grid, pal, path):
    raw = b''
    for row in grid:
        raw += b'\x00'
        for ch in row:
            raw += bytes(pal[ch] + (255,)) if ch else b'\x00\x00\x00\x00'

    def chunk(t, dd):
        return struct.pack('>I', len(dd)) + t + dd + struct.pack('>I', zlib.crc32(t + dd) & 0xffffffff)

    open(path, 'wb').write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', N, N, 8, 6, 0, 0, 0))
                           + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))


def display():
    """크게 키우면 손잡이가 손에서 멀어지므로 (모델 가운데 기준으로 커짐) 그만큼 되돌림.
    손잡이 = 그림 (6, 58) = 모델 좌표 가운데에서 (-6.5, -6.5)"""
    def comp(rz, k, k0):
        a = math.radians(rz)
        x1 = -6.5 * math.cos(a) + 6.5 * math.sin(a)
        y1 = -6.5 * math.sin(a) - 6.5 * math.cos(a)
        return round(-y1 * (k - k0), 2), round(-x1 * (k - k0), 2)   # (y, z) 보정
    fp, tp = 2.2, 1.7
    fy, fz = comp(25, fp, 0.68)
    ty, tz = comp(55, tp, 0.85)
    return {
        'thirdperson_righthand': {'rotation': [0, -90, 55], 'translation': [0, 4 + ty, 0.5 + tz], 'scale': [tp] * 3},
        'thirdperson_lefthand': {'rotation': [0, 90, -55], 'translation': [0, 4 + ty, 0.5 + tz], 'scale': [tp] * 3},
        'firstperson_righthand': {'rotation': [0, -90, 25], 'translation': [1.13, 3.2 + fy, 1.13 + fz], 'scale': [fp] * 3},
        'firstperson_lefthand': {'rotation': [0, 90, -25], 'translation': [1.13, 3.2 + fy, 1.13 + fz], 'scale': [fp] * 3},
    }


grid = draw()
for mat in mats:
    pal = PALETTES[mat]
    os.makedirs(os.path.join(A, 'textures', 'item'), exist_ok=True)
    save(grid, pal, os.path.join(A, 'textures', 'item', mat + '_greatsword_big.png'))
    model = {'parent': 'minecraft:item/handheld', 'textures': {'layer0': 'auric:item/' + mat + '_greatsword_big'},
             'display': display()}
    json.dump(model, open(os.path.join(A, 'models', 'item', mat + '_greatsword.json'), 'w', encoding='utf-8'), indent=1)
    print('made', mat, json.dumps(model['display']['firstperson_righthand']))
