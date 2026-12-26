"""
CubeModel txt 미리보기 (Claude, 2026-11-24) — 옆 · 앞 · 위 · 비스듬히 4장을 세로로 붙인 PNG
사용법 : python -E -P cubes_preview.py <모델.txt> <출력.png>
display_reduce.py 의 순수 파이썬 래스터를 씀
"""
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import display_reduce as D  # noqa: E402

D.COLORS.update({
    'oak_planks': (162, 130, 78), 'orange_concrete': (224, 97, 1), 'orange_terracotta': (161, 83, 37), 'shroomlight': (240, 146, 70), 'amethyst_block': (133, 97, 191),
    'pink_concrete': (214, 101, 143), 'purple_concrete': (100, 32, 156), 'purple_terracotta': (118, 70, 86),
    'magenta_concrete': (169, 48, 159), 'raw_gold_block': (221, 169, 46), 'white_concrete': (207, 213, 214),
    'pink_wool': (237, 141, 172), 'blue_terracotta': (74, 59, 91), 'magenta_terracotta': (149, 88, 108),
    'white_terracotta': (209, 178, 161), 'yellow_concrete': (241, 175, 21), 'netherite_block': (66, 61, 63),
    'polished_deepslate': (72, 72, 73), 'light_blue_concrete': (35, 137, 198), 'blue_concrete': (45, 47, 143),
    'green_concrete': (73, 91, 36), 'brown_concrete': (96, 60, 32), 'red_concrete': (142, 33, 33),
    'light_gray_concrete': (125, 125, 115), 'glass': (200, 230, 240), 'tinted_glass': (44, 38, 46),
    'dark_oak_planks': (66, 43, 20), 'cyan_terracotta': (86, 91, 91), 'green_terracotta': (76, 83, 42),
})


def load(path):
    out = []
    for ln in open(path, encoding='utf-8'):
        if ln.startswith('#') or not ln.strip():
            continue
        v = ln.split()
        t = [float(a) for a in v[0:3]]
        q = tuple(float(a) for a in v[3:7])
        s = [float(a) for a in v[7:10]]
        c = D.qrot(D.qinv(q), t)
        out.append(D.Box(v[10].lower(), q, [min(c[i], c[i] + s[i]) for i in range(3)],
                         [max(c[i], c[i] + s[i]) for i in range(3)], ln))
    return out


def shot(boxes, out, views=((0, 0), (math.pi / 2, 0), (0, -math.pi / 2), (0.6, -0.45))):
    grid = []
    for v in views:
        grid += D.render(boxes, v, 700, 300, D.view_bbox(boxes, v))
    D.fast_png(out, grid, (40, 40, 48))


if __name__ == '__main__':
    b = load(sys.argv[1])
    cs = [c for x in b for c in x.corners()]
    print('bbox x %.1f~%.1f y %.1f~%.1f z %.1f~%.1f' % (min(c[0] for c in cs), max(c[0] for c in cs),
          min(c[1] for c in cs), max(c[1] for c in cs), min(c[2] for c in cs), max(c[2] for c in cs)))
    shot(b, sys.argv[2])
