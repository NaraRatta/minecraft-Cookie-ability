"""
Auric 새 시리즈 칠하기 (Claude, 2026-11-17)
사용법 : python -I series_paint.py <리소스팩 폴더> <바닐라 텍스처 폴더 (assets/minecraft/textures/item/iron_ingot.png 가 있는 곳의 최상위)>

하는 일 (달 시리즈 moon_paint.py 와 같은 방식) :
  - 별 시리즈 그림 (star_*) 의 밝기(V) → 시리즈 색 계단(RAMP) 으로 다시 칠해 <시리즈>_* 그림을 만듦
  - 회색 (채도 < 0.12) 은 그대로, 거의 흰색은 시리즈 하이라이트
  - 주괴 = 바닐라 철 주괴 밝기 → RAMP
  - 아이템 정의 · 모델 · 갑옷(equipment) json 은 moon_* 을 복사해 이름만 바꿈
  - ALPHA : 그림 불투명도 (슬라임 0.6 = 투명도 40%). 갑옷 몸 그림은 마크가 반투명을 지원하지 않아 불투명 그대로
  - HANDLE : 손잡이 (갈색 막대) 만 다른 계단으로 (당근 = 초록 꼭지)
"""
import colorsys
import json
import os
import struct
import sys
import zlib

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from png_reader import read_png  # noqa: E402

rp, vanilla = sys.argv[1:]
A = os.path.join(rp, 'assets', 'auric')

S = {
    'slime': dict(ramp=[(0, (18, 52, 16)), (0.3, (52, 120, 40)), (0.55, (96, 176, 72)), (0.8, (142, 216, 110)), (1, (204, 250, 186))],
                  hi=(220, 255, 210), alpha=0.8),
    'honey': dict(ramp=[(0, (58, 26, 4)), (0.3, (140, 70, 8)), (0.55, (214, 128, 20)), (0.8, (246, 176, 46)), (1, (255, 222, 120))],
                  hi=(255, 236, 170)),
    'wheat': dict(ramp=[(0, (52, 44, 20)), (0.3, (112, 96, 44)), (0.55, (166, 146, 74)), (0.8, (204, 186, 112)), (1, (230, 216, 156))],
                  hi=(240, 230, 186)),
    'carrot': dict(ramp=[(0, (72, 24, 4)), (0.3, (170, 66, 10)), (0.55, (228, 112, 24)), (0.8, (250, 150, 44)), (1, (255, 196, 120))],
                   hi=(255, 214, 160),
                   handle=[(0, (16, 46, 12)), (0.5, (52, 116, 32)), (1, (110, 186, 64))]),
    'quartz': dict(ramp=[(0, (96, 86, 82)), (0.3, (170, 160, 154)), (0.55, (214, 206, 200)), (0.8, (236, 232, 226)), (1, (252, 250, 247))],
                   hi=(255, 255, 255)),
    'lapis': dict(ramp=[(0, (6, 12, 48)), (0.3, (14, 34, 112)), (0.55, (24, 58, 160)), (0.8, (44, 88, 196)), (1, (96, 138, 226))],
                  hi=(140, 172, 236)),
}


def ramp(pts, v):
    v = max(0.0, min(1.0, v))
    for (a, c0), (b, c1) in zip(pts, pts[1:]):
        if v <= b:
            t = (v - a) / (b - a)
            return tuple(round(x + (y - x) * t) for x, y in zip(c0, c1))
    return pts[-1][1]


def save(img, w, h, path):
    raw = b''.join(b'\x00' + bytes(v for x in range(w) for v in (img[y][x] or (0, 0, 0, 0))) for y in range(h))

    def ch(t, d):
        return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)

    open(path, 'wb').write(b'\x89PNG\r\n\x1a\n' + ch(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0))
                           + ch(b'IDAT', zlib.compress(raw, 9)) + ch(b'IEND', b''))


def is_handle(r, g, b):
    h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
    return 0.05 <= h <= 0.14 and s > 0.4 and v < 0.6


def recolor(src, dst, cfg, alpha=True):
    w, h, px = read_png(src)
    a_mul = cfg.get('alpha', 1.0) if alpha else 1.0
    img = []
    for y in range(h):
        row = []
        for x in range(w):
            r, g, b, a = px(x, y)
            if a == 0:
                row.append(None)
                continue
            hh, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
            if s < 0.12:
                c = cfg['hi'] if v > 0.9 else (r, g, b)
            elif 'handle' in cfg and is_handle(r, g, b):
                c = ramp(cfg['handle'], v / 0.6)
            else:
                c = ramp(cfg['ramp'], v)
            row.append(c + (max(1, round(a * a_mul)),))
        img.append(row)
    save(img, w, h, dst)


def copy_json(src, dst, name):
    t = open(src, encoding='utf-8').read().replace('moon_', name + '_').replace('auric:moon"', 'auric:%s"' % name)
    json.loads(t)
    open(dst, 'w', encoding='utf-8').write(t)


T = os.path.join(A, 'textures', 'item')
for name, cfg in S.items():
    for f in os.listdir(T):
        if f.startswith('star_') and not f.startswith('star_ingot'):
            recolor(os.path.join(T, f), os.path.join(T, name + '_' + f[5:]), cfg)
    for sub in ('humanoid', 'humanoid_leggings'):
        d = os.path.join(A, 'textures', 'entity', 'equipment', sub)
        recolor(os.path.join(d, 'star.png'), os.path.join(d, name + '.png'), cfg, alpha=False)
    w, h, px = read_png(os.path.join(vanilla, 'assets', 'minecraft', 'textures', 'item', 'iron_ingot.png'))
    am = cfg.get('alpha', 1.0)
    img = [[(ramp(cfg['ramp'], px(x, y)[0] / 255) + (max(1, round(px(x, y)[3] * am)),)) if px(x, y)[3] else None
            for x in range(w)] for y in range(h)]
    save(img, w, h, os.path.join(T, name + '_ingot.png'))
    for sub in ('items', os.path.join('models', 'item')):
        d = os.path.join(A, sub)
        for f in os.listdir(d):
            if f.startswith('moon_'):
                copy_json(os.path.join(d, f), os.path.join(d, name + '_' + f[5:]), name)
    copy_json(os.path.join(A, 'equipment', 'moon.json'), os.path.join(A, 'equipment', name + '.json'), name)
    print('painted', name)
