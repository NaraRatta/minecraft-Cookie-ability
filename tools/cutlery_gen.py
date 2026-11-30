"""
요리사 능력용 식기 그림 (Claude, 2026-11-19) — 나이프 · 포크 · 젓가락 2개 (따로따로)
사용법 : python -I cutlery_gen.py <리소스팩 폴더>
  assets/cook/textures/item/<이름>.png (16x16) + models/item/<이름>.json (handheld) + items/<이름>.json
  게임에서 아이템 모델 = cook:knife · cook:fork · cook:chopstick_a · cook:chopstick_b
  (무기 속성 없음 — 플러그인이 ItemDisplay 투사체 모양으로만 씀)
그림은 칼 아이콘처럼 왼쪽 아래 손잡이 → 오른쪽 위 끝 대각선 (x + y = 15 선)
"""
import json
import os
import struct
import sys
import zlib

rp = sys.argv[1]
A = os.path.join(rp, 'assets', 'cook')
for d in ('textures/item', 'models/item', 'items'):
    os.makedirs(os.path.join(A, d), exist_ok=True)

STEEL = {'E': (246, 248, 252), 'S': (196, 202, 212), 's': (132, 140, 154), 'k': (84, 90, 104)}

ART = {
    'knife': ({'H': (70, 42, 26), 'h': (124, 80, 48), 'B': (150, 150, 160), **STEEL}, [
        '................',
        '.............EE.',
        '............ESs.',
        '...........ESs..',
        '..........ESs...',
        '.........ESs....',
        '........ESs.....',
        '.......ESs......',
        '......ESs.......',
        '.....BBs........',
        '....hBB.........',
        '...hHH..........',
        '..hHH...........',
        '.hHH............',
        '.HH.............',
        '................']),
    'fork': (STEEL, None),       # 아래 fork_rows() 로 그림 (세 갈래가 대각선으로 떨어지게)
    # 젓가락 : 한 짝씩. 손잡이 쪽 진한 옻칠, 끝은 나무색 (a · b 는 결 색만 살짝 다름)
    'chopstick_a': ({'R': (120, 36, 30), 'r': (160, 58, 44), 'W': (214, 172, 112), 'w': (186, 140, 86)}, [
        '................',
        '..............w.',
        '.............W..',
        '............W...',
        '...........w....',
        '..........W.....',
        '.........W......',
        '........r.......',
        '.......r........',
        '......R.........',
        '.....r..........',
        '....R...........',
        '...R............',
        '..r.............',
        '.R..............',
        '................']),
    'chopstick_b': ({'R': (104, 30, 26), 'r': (146, 50, 40), 'W': (204, 162, 104), 'w': (176, 132, 80)}, [
        '................',
        '................',
        '..............w.',
        '.............W..',
        '............w...',
        '...........W....',
        '..........W.....',
        '.........r......',
        '........r.......',
        '.......R........',
        '......r.........',
        '.....R..........',
        '....R...........',
        '...r............',
        '..R.............',
        '................']),
}


def fork_rows():
    """포크는 32x32 (16px 대각선에서는 갈래가 체크무늬처럼 붙어 보여서). 축 = 왼쪽 아래 (2,29) → 오른쪽 위 (29,2)"""
    import math
    N = 32
    o = (2.5, 29.5)
    ax = (1 / math.sqrt(2), -1 / math.sqrt(2))
    pp = (1 / math.sqrt(2), 1 / math.sqrt(2))        # 축에 수직 (오른쪽 아래 = +)
    g = [['.'] * N for _ in range(N)]
    for y in range(N):
        for x in range(N):
            vx, vy = x + 0.5 - o[0], y + 0.5 - o[1]
            t = vx * ax[0] + vy * ax[1]
            d = vx * pp[0] + vy * pp[1]
            c = None
            if 0 <= t <= 22 and abs(d) <= 1.05:
                c = 'k' if t < 1.5 else ('E' if d < -0.3 else ('s' if d > 0.4 else 'S'))
            elif 22 < t <= 25 and abs(d) <= 1.05 + (t - 22) * 0.85:
                c = 's' if d > 0.6 else 'S'
            elif 25 < t <= 27 and abs(d) <= 3.7:
                c = 's' if d > 1.5 else 'S'
            elif 27 < t <= 36.5:
                for cc in (-2.75, 0.0, 2.75):
                    if abs(d - cc) <= 0.72:
                        c = 'E' if t > 35 else ('s' if d - cc > 0.2 else 'S')
            if c:
                g[y][x] = c
    return [''.join(r) for r in g]


def save(rows, pal, path):
    n = len(rows)
    raw = b''
    for row in rows:
        raw += b'\x00'
        for ch in row:
            raw += bytes(pal[ch] + (255,)) if ch in pal else b'\x00\x00\x00\x00'

    def chunk(t, d):
        return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)

    open(path, 'wb').write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', n, n, 8, 6, 0, 0, 0))
                           + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))


for name, (pal, rows) in ART.items():
    if rows is None:
        rows = fork_rows()
    assert all(len(r) == len(rows) for r in rows), name
    save(rows, pal, os.path.join(A, 'textures', 'item', name + '.png'))
    json.dump({'parent': 'minecraft:item/handheld', 'textures': {'layer0': 'cook:item/' + name}},
              open(os.path.join(A, 'models', 'item', name + '.json'), 'w', encoding='utf-8'))
    json.dump({'model': {'type': 'minecraft:model', 'model': 'cook:item/' + name}},
              open(os.path.join(A, 'items', name + '.json'), 'w', encoding='utf-8'))
    print('made', name)
