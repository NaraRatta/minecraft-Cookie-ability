"""
깨진 거울 대검 (Claude, 2026-11-21) — 시험작 : 별 시리즈 기준
사용법 : python -I mirror_greatsword.py <리소스팩 폴더> [이름=star_greatsword_mirror] [씨앗=7]
  textures/item/<이름>.png (96x96, 왼쪽 32x96 칸에 칼) + models/item/<이름>.json (조각마다 큐브, 조각끼리 앞뒤로 어긋남)

모양 (그림 좌표, 위 = 칼끝) : 넓은 칼날 (끝은 비스듬히 자른 모양) → 금 장식 가드 (양옆 소용돌이) → 남색 손잡이 + 금 고리 → 금 꼭지
  칼날 = 깨진 거울 : 한 점에서 뻗는 금 (방사 11줄) + 들쭉날쭉한 고리 2개로 조각을 나눔.
  큰 금은 투명 틈, 작은 금은 진한 선. 조각마다 반사 방향 · 밝기가 달라 (남색 그늘 · 하늘색 · 흰 반짝임) 깨진 거울처럼 보임
모델 : 조각 하나 = 그 조각 픽셀의 줄마다 상자. 조각마다 z 를 조금씩 (바깥 조각일수록 크게) 밀어서 들뜬 느낌. 테두리 1px 은 밝은 날
"""
import json
import math
import os
import random
import struct
import sys
import zlib

rp = sys.argv[1]
NAME = sys.argv[2] if len(sys.argv) > 2 else 'star_greatsword_mirror'
SEED = int(sys.argv[3]) if len(sys.argv) > 3 else 7
rnd = random.Random(SEED)

W, H = 32, 96          # 칼이 차지하는 칸
TEX = 96               # 정사각형 텍스처 (오른쪽은 비움)
PX = 0.375             # 그림 1칸 = 모델 0.375 (높이 96칸 = 36)
OX, OY = 2.0, -6.0     # 모델 좌표 시작 (x 2~14, y -6~30 : 허용 범위 -16~32 안)

# ---------- 색 (별 시리즈 : 남색 거울 + 금 장식) ----------
MIRROR = [(22, 30, 64), (44, 62, 112), (84, 110, 170), (140, 170, 222), (206, 222, 248), (250, 252, 255)]
GOLD = [(96, 58, 10), (170, 112, 24), (222, 168, 52), (250, 214, 110), (255, 244, 196)]
NAVY = [(14, 16, 40), (30, 34, 78), (52, 60, 120)]
CRACK = (16, 20, 44)


def lerp(a, b, t):
    return tuple(round(a[k] + (b[k] - a[k]) * t) for k in range(3))


def ramp(r, t):
    t = max(0.0, min(1.0, t)) * (len(r) - 1)
    i = min(len(r) - 2, int(t))
    return lerp(r[i], r[i + 1], t - i)


# ---------- 칼날 윤곽 ----------
BLADE_TOP, BLADE_BOT = 3, 66
CX = 15.5


def blade_half(y):
    """칼날 반폭 (y = 그림 줄). 아래 넓고 위로 살짝 좁아짐, 맨 위는 비스듬히 자름"""
    if y < BLADE_TOP or y > BLADE_BOT:
        return None
    t = (y - BLADE_TOP) / (BLADE_BOT - BLADE_TOP)
    return 9.6 + 1.6 * t


def in_blade(x, y):
    hw = blade_half(y)
    if hw is None:
        return False
    dx = x + 0.5 - CX
    if abs(dx) > hw:
        return False
    # 끝 : 오른쪽 위 → 왼쪽 아래로 비스듬히 자름 (왼쪽이 더 김)
    cut = BLADE_TOP + 9 + dx * 0.9
    return y + 0.5 >= cut


# ---------- 깨진 조각 ----------
C0 = (CX + 1.0, 30.0)                      # 금이 시작하는 점
RAYS = sorted(rnd.uniform(0, 2 * math.pi) for _ in range(3)) + [i * 2 * math.pi / 11 + rnd.uniform(-0.18, 0.18) for i in range(11)]
RAYS = sorted(a % (2 * math.pi) for a in RAYS[3:])
RINGS = [(4.5, 1.2), (12.0, 2.5), (22.0, 3.5)]   # (반지름, 들쭉날쭉 정도)
RING_PHASE = [rnd.uniform(0, 6.28) for _ in RINGS]


def ray_jitter(a, r):
    return a + 0.06 * math.sin(r * 0.9 + a * 3)


def shard_of(x, y):
    dx, dy = x + 0.5 - C0[0], (y + 0.5 - C0[1]) * 0.8
    r = math.hypot(dx, dy)
    a = math.atan2(dy, dx) % (2 * math.pi)
    a2 = (a - 0.06 * math.sin(r * 0.9 + a * 3)) % (2 * math.pi)
    sector = sum(1 for ra in RAYS if a2 >= ra) % len(RAYS)
    ring = 0
    for i, (rr, j) in enumerate(RINGS):
        if r > rr + j * math.sin(a * 5 + RING_PHASE[i]):
            ring = i + 1
    return ring * 100 + sector, r


# ---------- 그리기 ----------
img = [[None] * TEX for _ in range(TEX)]     # (r, g, b) 또는 None
part = [[None] * W for _ in range(H)]        # 조각 id / 'guard' / 'grip' …
shard_light = {}

for y in range(H):
    for x in range(W):
        if in_blade(x, y):
            sid, r = shard_of(x, y)
            part[y][x] = sid
blade_ids = sorted(set(p for row in part for p in row if p is not None))
for sid in blade_ids:
    ang = rnd.uniform(0, 2 * math.pi)        # 반사 방향
    base = rnd.uniform(0.2, 0.75)
    shard_light[sid] = (math.cos(ang), math.sin(ang), base, rnd.uniform(0.35, 0.7))

# 금 (조각 경계) : 방사 금 = 투명 틈 (가운데 근처는 넓게), 고리 금 = 진한 선
crack = {}
for y in range(H):
    for x in range(W):
        sid = part[y][x]
        if not isinstance(sid, int):
            continue
        for nx, ny in ((x + 1, y), (x, y + 1)):
            if nx < W and ny < H and isinstance(part[ny][nx], int) and part[ny][nx] != sid:
                same_ring = part[ny][nx] // 100 == sid // 100
                crack[(x, y)] = 'gap' if same_ring else 'line'
hole = set()
for y in range(H):
    for x in range(W):
        if isinstance(part[y][x], int) and math.hypot(x + 0.5 - C0[0], (y + 0.5 - C0[1]) * 0.8) < 2.2:
            hole.add((x, y))

for y in range(H):
    for x in range(W):
        sid = part[y][x]
        if not isinstance(sid, int):
            continue
        if (x, y) in hole or crack.get((x, y)) == 'gap':
            part[y][x] = None
            continue
        if crack.get((x, y)) == 'line':
            img[y][x] = CRACK
            continue
        lx, ly, base, amp = shard_light[sid]
        t = base + amp * (((x - CX) / 12) * lx + ((y - 34) / 34) * ly) * 0.5
        # 가장자리 (칼날 바깥 1px) = 밝은 날
        edge = not in_blade(x - 1, y) or not in_blade(x + 1, y) or not in_blade(x, y - 1)
        c = ramp(MIRROR, t + (0.35 if edge else 0))
        if rnd.random() < 0.008:
            c = MIRROR[-1]                       # 반짝임
        img[y][x] = c

# 가드 : 금 장식 (가운데 받침 + 양옆 소용돌이)
GY0, GY1 = 66, 73
for y in range(GY0, GY1 + 1):
    for x in range(W):
        dx = x + 0.5 - CX
        t = (y - GY0) / (GY1 - GY0)
        width = 14.5 - 6 * abs(t - 0.35)
        if abs(dx) <= width:
            part[y][x] = 'guard'
# 소용돌이 끝 (위로 말림)
for side in (-1, 1):
    for i in range(14):
        a = i / 13 * math.pi * 1.4
        r = 3.2 - i * 0.12
        px_ = CX + side * (12.5 + r * math.cos(a) * 0.6) - 0.5
        py_ = GY0 + 2 - r * math.sin(a) * 1.2
        for ox in (0, side):
            xx, yy = int(round(px_)) + ox, int(round(py_))
            if 0 <= xx < W and 0 <= yy < H:
                part[yy][xx] = 'guard'
# 칼등 금 장식 : 칼날 왼쪽 (등) 을 따라 가드에서 위로, 6칸마다 칼끝 쪽으로 뻗은 작은 가시
for y in range(38, GY0):
    hw = blade_half(y)
    xl = int(math.floor(CX - hw)) - 1
    for xx in (xl, xl - 1) if y > 52 else (xl,):
        if 0 <= xx < W:
            part[y][xx] = 'trim'
    if (GY0 - y) % 6 == 0 and xl - 2 >= 0:
        part[y][xl - 1] = 'trim'
        part[y - 1][xl - 2] = 'trim'
# 손잡이 · 꼭지
for y in range(GY1 + 1, 88):
    for x in range(W):
        if abs(x + 0.5 - CX) <= 2.0:
            part[y][x] = 'grip'
for y in range(88, 95):
    for x in range(W):
        if math.hypot(x + 0.5 - CX, (y - 91) * 1.1) <= 3.4:
            part[y][x] = 'pommel'

for y in range(H):
    for x in range(W):
        p = part[y][x]
        if p == 'guard':
            top = y == GY0 or part[y - 1][x] != 'guard'
            dx = x + 0.5 - CX
            t = 0.75 - (y - GY0) / 14 + (0.25 if top else 0) + 0.15 * math.sin(dx * 0.9)
            img[y][x] = ramp(GOLD, t)
            if abs(dx) < 2.5 and GY0 + 2 <= y <= GY1 - 2:
                img[y][x] = (90, 140, 230) if abs(dx) < 1.2 else NAVY[1]     # 가운데 보석
        elif p == 'trim':
            img[y][x] = ramp(GOLD, 0.45 + 0.4 * ((y % 6) / 6))
        elif p == 'grip':
            ring = (y - GY1) % 5 == 0
            dx = x + 0.5 - CX
            img[y][x] = ramp(GOLD, 0.6 - dx * 0.1) if ring else NAVY[2 if dx < 0 else 1]
        elif p == 'pommel':
            d = math.hypot(x + 0.5 - CX + 0.8, (y - 90.2) * 1.1)
            img[y][x] = ramp(GOLD, 0.95 - d / 4)

# 바깥 1px 테두리 (진한 남색) — 실루엣 또렷하게
outline = []
for y in range(H):
    for x in range(W):
        if img[y][x] is None and part[y][x] is None:
            for nx, ny in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
                if 0 <= nx < W and 0 <= ny < H and img[ny][nx] is not None and isinstance(part[ny][nx], str):
                    outline.append((x, y))
                    break
for x, y in outline:
    img[y][x] = NAVY[0]
    part[y][x] = 'outline'

# ---------- 텍스처 저장 ----------
A = os.path.join(rp, 'assets', 'auric')
os.makedirs(os.path.join(A, 'textures', 'item'), exist_ok=True)
os.makedirs(os.path.join(A, 'models', 'item'), exist_ok=True)
raw = b''
for y in range(TEX):
    raw += b'\x00'
    for x in range(TEX):
        c = img[y][x]
        raw += bytes(c) + b'\xff' if c else b'\x00\x00\x00\x00'


def chunk(t, d):
    return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)


open(os.path.join(A, 'textures', 'item', NAME + '.png'), 'wb').write(
    b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', TEX, TEX, 8, 6, 0, 0, 0))
    + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))

# ---------- 모델 : 조각 · 부위마다 줄 단위 상자 ----------
U = 16.0 / TEX


def uv(x0, y0, x1, y1):
    return [x0 * U, y0 * U, x1 * U, y1 * U]


group_z = {}
for sid in blade_ids:
    ring = sid // 100
    group_z[sid] = (rnd.uniform(-0.16, 0.16) * (1 + ring * 1.1), 0.32 + rnd.uniform(-0.04, 0.08))
HALF = {'guard': 0.85, 'grip': 0.6, 'pommel': 0.7, 'trim': 0.5, 'outline': None}

elements = []
for y in range(H):
    x = 0
    while x < W:
        p = part[y][x]
        if p is None or img[y][x] is None:
            x += 1
            continue
        x1 = x
        while x1 + 1 < W and part[y][x1 + 1] == p and img[y][x1 + 1] is not None:
            x1 += 1
        if isinstance(p, int):
            zoff, h = group_z.get(p, (0, 0.32))
        elif p == 'outline':
            # 테두리는 이웃 부위 두께를 따름
            nb = [part[ny][nx] for nx, ny in ((x, y - 1), (x, y + 1), (x - 1, y), (x1 + 1, y)) if 0 <= nx < W and 0 <= ny < H]
            nb = [q for q in nb if isinstance(q, str) and q != 'outline']
            zoff, h = 0, HALF.get(nb[0], 0.6) if nb else 0.6
        else:
            zoff, h = 0, HALF[p]
        fx0, fx1 = OX + x * PX, OX + (x1 + 1) * PX
        fy1 = OY + (H - y) * PX
        fy0 = fy1 - PX
        z0, z1 = 8 - h + zoff, 8 + h + zoff
        front = uv(x, y, x1 + 1, y + 1)
        e = {'from': [round(fx0, 4), round(fy0, 4), round(z0, 4)], 'to': [round(fx1, 4), round(fy1, 4), round(z1, 4)],
             'faces': {
                 'north': {'uv': uv(x1 + 1, y, x, y + 1), 'texture': '#0'},
                 'south': {'uv': front, 'texture': '#0'},
                 'east': {'uv': uv(x1, y, x1 + 1, y + 1), 'texture': '#0'},
                 'west': {'uv': uv(x, y, x + 1, y + 1), 'texture': '#0'},
                 'up': {'uv': front, 'texture': '#0'},
                 'down': {'uv': front, 'texture': '#0'}}}
        if p in ('guard', 'pommel') or (isinstance(p, int) and shard_light[p][2] > 0.7):
            pass
        elements.append(e)
        x = x1 + 1

# 손에 든 모습 : SF2 "밤" 검 (세로 모델) 의 display 를 기준으로, 이 모델이 약 1.9배 크므로 크기 × 0.53,
# 손잡이가 모델 가운데에서 더 아래 (−8.4, 밤은 −4) 라서 그만큼 위로 올림 — 게임에서 확인 필요
display = {
    'thirdperson_righthand': {'rotation': [0, 90, 0], 'translation': [0, 10.9, 2], 'scale': [2.1, 2.1, 2.1]},
    'thirdperson_lefthand': {'rotation': [0, 90, 0], 'translation': [0, 10.9, 2], 'scale': [2.1, 2.1, 2.1]},
    'firstperson_righthand': {'rotation': [-21.39, -85.14, -10.2], 'translation': [3.5, 3.55, -1.75], 'scale': [1.05, 1.05, 1.05]},
    'firstperson_lefthand': {'rotation': [-21.39, -85.14, -10.2], 'translation': [3.5, 3.55, -1.75], 'scale': [1.05, 1.05, 1.05]},
    'ground': {'rotation': [0, 0, 45], 'translation': [0, 6, 0], 'scale': [1.4, 1.4, 1.4]},
    'gui': {'rotation': [0, 0, 45], 'translation': [1.5, -1.5, 0], 'scale': [0.58, 0.58, 0.58]},
    'fixed': {'rotation': [0, 0, -45], 'scale': [1.05, 1.05, 1.05]},
}
model = {'texture_size': [TEX, TEX], 'textures': {'0': 'auric:item/' + NAME, 'particle': 'auric:item/' + NAME},
         'elements': elements, 'display': display}
json.dump(model, open(os.path.join(A, 'models', 'item', NAME + '.json'), 'w', encoding='utf-8'), separators=(',', ':'))
json.dump({'model': {'type': 'minecraft:model', 'model': 'auric:item/' + NAME}},
          open(os.path.join(A, 'items', NAME + '.json') if os.path.isdir(os.path.join(A, 'items')) else os.devnull, 'w', encoding='utf-8'))
print('shards', len(blade_ids), 'elements', len(elements))
