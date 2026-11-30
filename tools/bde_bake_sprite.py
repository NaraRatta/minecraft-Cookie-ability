"""
BDEngine 모델 (아이템 디스플레이, display=none, 한 평면에 놓인 것) → 아이템 그림 (Claude, 2026-11-20)
사용법 : python bde_bake_sprite.py <.bdengine 또는 scene.json> <아이템 그림 폴더> <출력.png> [크기=64] [각도=-45] [테두리=1]
  정면 (+z 쪽에서 본 모습) 을 각도만큼 돌려 (기본 -45 = 칼 아이콘처럼 왼쪽 아래 손잡이 → 오른쪽 위 끝) 정사각형에 맞춰 찍음.
  픽셀마다 가운데 한 점에서 모든 조각을 역변환해 그 조각 그림의 텍셀을 가져옴 (가장 앞 = z 가 큰 조각). 점무늬 없이 깔끔한 픽셀아트
  아이템 그림 폴더 = <이름>.png (예 : carrot.png, golden_carrot.png — 클라이언트 jar 의 assets/minecraft/textures/item)
"""
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from bde_common import collect_items, load_scene, read_png, write_png   # noqa: E402


def bake(scene, texdir, size=64, angle=-45.0, outline=1, margin=1.5):
    items = collect_items(scene)
    tex = {}
    pieces = []
    a = math.radians(angle)
    ca, sa = math.cos(a), math.sin(a)
    for name, m in items:
        if name not in tex:
            tex[name] = read_png(os.path.join(texdir, name + '.png'))
        # 2D 부분 (x, y) 를 화면 회전과 합침 : 화면 = Rot(angle) · (m · [x, y, 0, 1])
        a11, a12, tx = m[0], m[1], m[3]
        a21, a22, ty = m[4], m[5], m[7]
        b11, b12, b21, b22 = ca * a11 - sa * a21, ca * a12 - sa * a22, sa * a11 + ca * a21, sa * a12 + ca * a22
        btx, bty = ca * tx - sa * ty, sa * tx + ca * ty
        det = b11 * b22 - b12 * b21
        if abs(det) < 1e-9:
            continue
        inv = (b22 / det, -b12 / det, -b21 / det, b11 / det)
        z = m[11]
        # 조각의 화면 범위 (네 모서리)
        cs = [(b11 * x + b12 * y + btx, b21 * x + b22 * y + bty) for x, y in ((-.5, -.5), (.5, -.5), (.5, .5), (-.5, .5))]
        pieces.append((z, name, inv, btx, bty, min(c[0] for c in cs), max(c[0] for c in cs), min(c[1] for c in cs), max(c[1] for c in cs)))
    pieces.sort(key=lambda p: -p[0])                  # 앞 조각부터
    # 실제로 칠해지는 범위 (그림 픽셀 기준) 를 먼저 구해 꽉 차게
    xs, ys = [], []
    for z, name, inv, btx, bty, x0, x1, y0, y1 in pieces:
        w, h, px = tex[name]
        for v in range(h):
            for u in range(w):
                if px[v][u][3] < 128:
                    continue
                x, y = (u + 0.5) / w - 0.5, 0.5 - (v + 0.5) / h
                # 순방향 (inv 의 역 = b)
                d = inv[0] * inv[3] - inv[1] * inv[2]
                b11, b12, b21, b22 = inv[3] / d, -inv[1] / d, -inv[2] / d, inv[0] / d
                xs.append(b11 * x + b12 * y + btx)
                ys.append(b21 * x + b22 * y + bty)
    minx, maxx, miny, maxy = min(xs), max(xs), min(ys), max(ys)
    span = max(maxx - minx, maxy - miny)
    usable = size - 2 * (outline + margin)
    sc = usable / span
    cx, cy = (minx + maxx) / 2, (miny + maxy) / 2
    grid = [[None] * size for _ in range(size)]
    for py in range(size):
        for px_ in range(size):
            X = (px_ + 0.5 - size / 2) / sc + cx
            Y = (size / 2 - (py + 0.5)) / sc + cy
            for z, name, inv, btx, bty, x0, x1, y0, y1 in pieces:
                if X < x0 or X > x1 or Y < y0 or Y > y1:
                    continue
                dx, dy = X - btx, Y - bty
                x = inv[0] * dx + inv[1] * dy
                y = inv[2] * dx + inv[3] * dy
                if abs(x) > 0.5 or abs(y) > 0.5:
                    continue
                w, h, px = tex[name]
                u = min(w - 1, int((x + 0.5) * w))
                v = min(h - 1, int((0.5 - y) * h))
                c = px[v][u]
                if c[3] >= 128:
                    grid[py][px_] = c[:3]
                    break
    if outline:
        dark = (38, 22, 14)
        out = [row[:] for row in grid]
        for y in range(size):
            for x in range(size):
                if grid[y][x] is None and any(0 <= x + dx < size and 0 <= y + dy < size and grid[y + dy][x + dx]
                                              for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    out[y][x] = dark
        grid = out
    return grid


if __name__ == '__main__':
    scene = load_scene(sys.argv[1])
    size = int(sys.argv[4]) if len(sys.argv) > 4 else 64
    angle = float(sys.argv[5]) if len(sys.argv) > 5 else -45.0
    outline = int(sys.argv[6]) if len(sys.argv) > 6 else 1
    g = bake(scene, sys.argv[2], size, angle, outline)
    write_png(sys.argv[3], g)
    print('baked', size)
