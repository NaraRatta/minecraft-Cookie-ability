"""
Auric 장검 (대검 대신) 그리기 — 시험용 (Claude, 2026-11-17)
사용법 : python -I longsword_gen.py <리소스팩 폴더> <재료 (iron 등, 여러 개는 쉼표)> [미리보기.png]

대검 (greatsword_gen.py) 과 같은 대각선 좌표 · 팔레트 · 모델 방식을 쓰고 모양만 다름 :
  날 = 가늘고 김 (반폭 2칸, 대검은 4칸), 끝까지 거의 같은 폭 → 마지막에 뾰족
  손잡이 = 두 손으로 잡게 김 (대검의 1.3배), 가드 = 짧은 십자, 꼭지 = 작은 원
결과 파일 이름은 <재료>_greatsword (아이템 · 레시피는 그대로, 그림만 바뀜)
"""
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import greatsword_gen as G  # noqa: E402

N = G.N


def width(u):
    if u < -7:
        return -1
    if u <= 21:
        return 2
    return 2 - (u - 21) * 0.36


def draw(mat):
    ramp, grip, guard = G.P[mat]
    g = [[None] * N for _ in range(N)]
    for y in range(N):
        for x in range(N):
            u, s = x - y, x + y - 31
            if -30 <= u <= -27 and -1 <= s <= 2:                       # 꼭지
                g[y][x] = ('m', guard[2] if s < 0 else guard[1] if s <= 1 else guard[0])
            elif -26 <= u <= -12 and s in (0, 1):                       # 긴 손잡이 (두 손)
                band = ((u + 26) // 2) % 2
                g[y][x] = ('g', grip[1] if (s == 0) ^ (band == 1) else grip[0])
            elif -11 <= u <= -9 and abs(s - 0.5) <= 6.5 - (1 if u != -10 and abs(s - 0.5) > 5 else 0):   # 십자 가드
                g[y][x] = ('m', guard[2] if u == -11 else guard[1] if u == -10 else guard[0])
            else:
                w = width(u)
                if w >= 0 and abs(s) <= w + 0.01:
                    sw = int(w + 0.01)
                    if s <= -sw:
                        c = ramp[4]
                    elif s < 0:
                        c = ramp[3]
                    elif s >= sw:
                        c = ramp[1]
                    else:
                        c = ramp[2]
                    if s == 0 and -6 <= u <= 19:                         # 가운데 홈
                        c = ramp[1]
                    g[y][x] = ('b', c)
    G.accent(mat, g, ramp, guard)
    o = [row[:] for row in g]
    for y in range(N):
        for x in range(N):
            if g[y][x] is not None:
                continue
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                xx, yy = x + dx, y + dy
                if 0 <= xx < N and 0 <= yy < N and g[yy][xx] is not None:
                    part = g[yy][xx][0]
                    col = ramp[0] if part == 'b' else grip[0] if part == 'g' else tuple(max(0, v - 40) for v in guard[0])
                    o[y][x] = (part, col)
                    break
    return o


if __name__ == '__main__':
    root = sys.argv[1]
    mats = sys.argv[2].split(',')
    TEX = os.path.join(root, 'assets', 'auric', 'textures', 'item')
    MOD = os.path.join(root, 'assets', 'auric', 'models', 'item')
    grids = []
    for mat in mats:
        name = mat + '_greatsword'
        g = draw(mat)
        grids.append(g)
        G.save_png(g, os.path.join(TEX, name + '.png'))
        m = G.build_model(g, 'auric:item/' + name)
        json.dump(m, open(os.path.join(MOD, name + '.json'), 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
        print(name, len(m['elements']), 'elements')
    if len(sys.argv) > 3:
        G.preview(grids, sys.argv[3])
