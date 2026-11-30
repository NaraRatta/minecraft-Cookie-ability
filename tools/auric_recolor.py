"""
Auric 리소스팩 자수정 · 메아리 무기 = 바닐라 도구 모양 그대로 + 색만 바꾸기 (Claude, 2026-11-16)
사용법 : python -I auric_recolor.py <바닐라 textures/item 폴더> <리소스팩 폴더 (assets 가 있는 곳)>
  바닐라 폴더 = .minecraft/versions/26.3/26.3.jar 안의 assets/minecraft/textures/item 을 푼 곳

색 바꾸는 법 : 픽셀의 밝기 (HSV 의 V) 를 재료 색 줄 (ramp) 에 대응시킴 → 원래 명암 그대로, 색만 바뀜
  · 도구 (diamond_*) : 다이아 날 (청록) → 재료 밝은 색 줄, 막대 (갈색) → 재료 어두운 색 줄
  · 활 · 석궁 : 나무 (갈색) → 재료 밝은 색 줄. 회색 (줄 · 쇠 · 화살촉) 과 화살대 (석궁 · 당긴 활) 는 그대로
텍스처는 2배 (32×32) 로 키워 저장, 3D 모델은 16칸 그림을 줄마다 이어서 앞뒤로 늘여 다시 만듦 (display 는 원래 것 유지)
"""
import colorsys
import json
import os
import struct
import sys
import zlib

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from png_reader import read_png  # noqa: E402

# (밝기 V, 색) — 사이는 선형 보간
HEAD = {
    'amethyst': [(0.12, (36, 12, 66)), (0.25, (64, 30, 118)), (0.40, (100, 58, 176)), (0.55, (132, 88, 212)),
                 (0.75, (166, 122, 240)), (0.92, (198, 162, 255)), (1.0, (242, 228, 255))],
    # 메아리 : 다이아와 구분되게 더 어둡고 칙칙한 스컬크 청록 (2026-11-16 사용자 요청)
    'echo': [(0.12, (6, 22, 30)), (0.25, (12, 44, 56)), (0.40, (20, 68, 82)), (0.55, (30, 92, 106)),
             (0.75, (44, 122, 132)), (0.92, (74, 154, 160)), (1.0, (146, 198, 196))],
    # 새 시리즈 (2026-11-16) — 수지 : 진한 주황 / 프리즈머린 : 옅은 바다 초록 / 블레이즈 : 빨강→노랑 불꽃 / 엔더 : 검보라
    'resin': [(0.12, (52, 16, 6)), (0.25, (98, 34, 10)), (0.40, (150, 58, 14)), (0.55, (196, 84, 20)),
              (0.75, (228, 112, 30)), (0.92, (246, 150, 60)), (1.0, (255, 200, 140))],
    'prismarine': [(0.12, (14, 44, 40)), (0.25, (28, 80, 70)), (0.40, (52, 118, 104)), (0.55, (84, 152, 136)),
                   (0.75, (118, 184, 166)), (0.92, (160, 214, 196)), (1.0, (214, 240, 228))],
    'blaze': [(0.12, (100, 14, 4)), (0.25, (176, 40, 8)), (0.40, (224, 92, 12)), (0.55, (246, 146, 20)),
              (0.75, (255, 198, 40)), (0.92, (255, 232, 100)), (1.0, (255, 250, 200))],
    'ender': [(0.12, (8, 6, 14)), (0.25, (20, 14, 32)), (0.40, (36, 24, 56)), (0.55, (56, 34, 84)),
              (0.75, (90, 52, 120)), (0.92, (150, 80, 170)), (1.0, (220, 150, 230))],
}
GRIP = {
    'amethyst': [(0.16, (30, 14, 46)), (0.29, (58, 34, 88)), (0.41, (86, 54, 126)), (0.54, (116, 80, 162))],
    'echo': [(0.16, (6, 18, 26)), (0.29, (14, 38, 52)), (0.41, (24, 62, 82)), (0.54, (38, 90, 114))],
    'resin': [(0.16, (40, 16, 8)), (0.29, (72, 32, 14)), (0.41, (104, 50, 22)), (0.54, (136, 70, 32))],
    'prismarine': [(0.16, (14, 34, 32)), (0.29, (26, 58, 54)), (0.41, (40, 84, 78)), (0.54, (58, 112, 104))],
    'blaze': [(0.16, (60, 16, 6)), (0.29, (100, 30, 8)), (0.41, (140, 48, 12)), (0.54, (180, 72, 16))],
    'ender': [(0.16, (6, 4, 10)), (0.29, (14, 10, 22)), (0.41, (24, 16, 36)), (0.54, (36, 24, 52))],
}
SERIES = ['amethyst', 'echo', 'resin', 'prismarine', 'blaze', 'ender']
NEW_SERIES = ['resin', 'prismarine', 'blaze', 'ender']
JOBS = [  # (팩 이름, 바닐라 파일, 종류)
    ('sword', 'diamond_sword', 'tool'), ('axe', 'diamond_axe', 'tool'), ('pickaxe', 'diamond_pickaxe', 'tool'),
    ('shovel', 'diamond_shovel', 'tool'), ('hoe', 'diamond_hoe', 'tool'),
    ('bow', 'bow', 'bow'), ('bow_pull_0', 'bow_pulling_0', 'bow_pull'), ('bow_pull_1', 'bow_pulling_2', 'bow_pull'),
    ('crossbow', 'crossbow_standby', 'crossbow'), ('crossbow_loaded', 'crossbow_arrow', 'crossbow'),
    ('ingot', 'iron_ingot', 'ingot'),
]


def ramp(points, v):
    if v <= points[0][0]:
        return points[0][1]
    for (v0, c0), (v1, c1) in zip(points, points[1:]):
        if v <= v1:
            t = (v - v0) / (v1 - v0)
            return tuple(round(a + (b - a) * t) for a, b in zip(c0, c1))
    return points[-1][1]


def recolor(px, kind, mat):
    """반환 : 16×16 [(r,g,b,a) 또는 None], 두께 표 (True = 얇게 : 줄)"""
    img, thin = [], []
    for y in range(16):
        row, trow = [], []
        for x in range(16):
            r, g, b, a = px(x, y)
            if a == 0:
                row.append(None)
                trow.append(False)
                continue
            h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
            hd = h * 360
            c = (r, g, b)
            is_thin = False
            if kind == 'ingot':
                c = ramp(HEAD[mat], 0.12 + v * 0.88)                     # 주괴 : 철 주괴 명암 그대로 재료 색
            elif s < 0.15:
                is_thin = kind in ('bow', 'bow_pull', 'crossbow') and not (kind == 'crossbow' and v > 0.8)   # 회색 = 줄 · 쇠 → 그대로
            elif kind == 'tool':
                c = ramp(HEAD[mat], v) if 140 <= hd <= 200 else ramp(GRIP[mat], v)
            elif kind == 'bow_pull' and x - y in (0, 1):
                pass                                                     # 당긴 활의 화살대 (대각선 x-y = 0·1) 는 그대로
            elif kind in ('bow', 'bow_pull'):
                c = ramp(HEAD[mat], 0.12 + (v - 0.16) / (0.54 - 0.16) * (0.92 - 0.12))
            elif kind == 'crossbow' and 20 <= hd <= 34:                  # 석궁 나무 (화살대는 색상 38~39 라 그대로)
                c = ramp(HEAD[mat], 0.12 + (v - 0.12) / (0.71 - 0.12) * (0.92 - 0.12))
            row.append(c + (a,))
            trow.append(is_thin)
        img.append(row)
        thin.append(trow)
    return img, thin


def save_png(img, path, up=2):
    W = 16 * up
    raw = b''.join(b'\x00' + bytes(v for x in range(W) for v in (img[y // up][x // up] or (0, 0, 0, 0))) for y in range(W))

    def chunk(t, d):
        return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)
    with open(path, 'wb') as f:
        f.write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', W, W, 8, 6, 0, 0, 0))
                + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))


def rebuild_model(path, img, thin, template=None, tex=None):
    old = json.load(open(path if os.path.exists(path) else template, encoding='utf-8'))
    if tex:
        old['textures'] = {'0': tex, 'particle': tex}
    key = '#' + next(k for k in old['textures'] if k != 'particle')
    els = []
    for y in range(16):
        x = 0
        while x < 16:
            if img[y][x] is None:
                x += 1
                continue
            x0, t = x, thin[y][x]
            while x < 16 and img[y][x] is not None and thin[y][x] == t:
                x += 1
            d = 0.6 if t else 1.5
            z0, z1 = 8 - d / 2, 8 + d / 2
            faces = {
                'north': {'uv': [x, y, x0, y + 1], 'texture': key},
                'south': {'uv': [x0, y, x, y + 1], 'texture': key},
                'up': {'uv': [x0, y, x, y + 1], 'texture': key},
                'down': {'uv': [x0, y, x, y + 1], 'texture': key},
                'west': {'uv': [x0, y, x0 + 1, y + 1], 'texture': key},
                'east': {'uv': [x - 1, y, x, y + 1], 'texture': key},
            }
            els.append({'from': [x0, 15 - y, z0], 'to': [x, 16 - y, z1], 'faces': faces})
    new = {k: v for k, v in old.items() if k != 'elements'}
    new['elements'] = els
    json.dump(new, open(path, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
    return len(els)


if __name__ == '__main__':
    van, root = sys.argv[1], sys.argv[2]
    TEX = os.path.join(root, 'assets', 'auric', 'textures', 'item')
    MOD = os.path.join(root, 'assets', 'auric', 'models', 'item')
    ITM = os.path.join(root, 'assets', 'auric', 'items')
    for mat in SERIES:
        for name, src, kind in JOBS:
            # 주괴 : 자수정 · 메아리는 원래 팩 것 그대로, 새 시리즈만 만듦 (이름 <재료>_ingot)
            if kind == 'ingot' and mat not in NEW_SERIES:
                continue
            w, h, px = read_png(os.path.join(van, src + '.png'))
            assert w == 16 and h == 16, src
            img, thin = recolor(px, kind, mat)
            full = '%s_%s' % (mat, name)
            save_png(img, os.path.join(TEX, full + '.png'))
            tpl_name = 'enchanted_amethyst_ingot' if kind == 'ingot' else 'amethyst_' + name
            n = rebuild_model(os.path.join(MOD, full + '.json'), img, thin,
                              template=os.path.join(MOD, tpl_name + '.json'), tex='auric:item/' + full)
            # 아이템 정의 (활 · 석궁의 당김 상태 포함) : 자수정 것을 이름만 바꿔 복사
            if mat in NEW_SERIES and not name.startswith(('bow_pull', 'crossbow_loaded')):
                src_def = open(os.path.join(ITM, tpl_name + '.json'), encoding='utf-8').read()
                src_def = src_def.replace('auric:item/enchanted_amethyst_ingot', 'auric:item/' + full).replace('amethyst_', mat + '_')
                open(os.path.join(ITM, full + '.json'), 'w', encoding='utf-8').write(src_def)
            print(full, n, 'elements')
