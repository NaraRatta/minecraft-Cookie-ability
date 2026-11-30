"""
리소스팩 아이템 모델 (얇은 픽셀 그림 큐브) → 블록 디스플레이용 큐브 목록 (Claude, 71번 루나리)
사용법 : python itemmodel_to_cubes.py <모델 json> <텍스처 png> <출력 txt> <목표 길이 블록> [최대 부풀림 px] [최소 크기 px (작은 조각 빼기)]

- 색 : 큐브 south 면 uv 영역의 평균색 → 가장 가까운 블록 (아래 PALETTE). light_emission 이 있으면 발광
- 부풀림 : 그림 실루엣 가장자리에서 멀수록 앞뒤로 두껍게 (쿠션처럼) — 원래 두께 + min(최대, 0.75 + 가장자리 거리 × 0.9) (앞뒤 각각)
- 방향 : 그림의 긴 축 (PCA, 오른쪽 위 끝 = 앞) → +Z, 그림 면에 수직 → +X, 긴 축의 왼쪽 위 → +Y. 가운데 = 원점
- 크기 : 긴 축 길이가 목표 길이 (블록) 가 되도록 px 단위로 미리 곱함 (16px = 1블록)
출력은 tools/bbmodel_to_cubes.py 와 같은 형식 (CubeModel 로 읽음)
"""
import json
import math
import sys
import os

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from png_reader import read_png  # noqa: E402

src, tex, dst, target = sys.argv[1], sys.argv[2], sys.argv[3], float(sys.argv[4])
max_add = float(sys.argv[5]) if len(sys.argv) > 5 else 3.0
min_size = float(sys.argv[6]) if len(sys.argv) > 6 else 0.0

PALETTE = {
    'WHITE_CONCRETE': (207, 213, 214), 'LIGHT_GRAY_CONCRETE': (125, 125, 115), 'GRAY_CONCRETE': (54, 57, 61),
    'BLACK_CONCRETE': (8, 10, 15), 'BROWN_CONCRETE': (96, 60, 32), 'RED_CONCRETE': (142, 32, 32),
    'ORANGE_CONCRETE': (224, 97, 0), 'YELLOW_CONCRETE': (241, 175, 21), 'LIME_CONCRETE': (94, 169, 24),
    'GREEN_CONCRETE': (73, 91, 36), 'CYAN_CONCRETE': (21, 119, 136), 'LIGHT_BLUE_CONCRETE': (35, 137, 198),
    'BLUE_CONCRETE': (44, 46, 143), 'PURPLE_CONCRETE': (100, 31, 156), 'MAGENTA_CONCRETE': (169, 48, 159),
    'PINK_CONCRETE': (213, 101, 142),
    'WHITE_TERRACOTTA': (209, 178, 161), 'LIGHT_GRAY_TERRACOTTA': (135, 107, 98), 'GRAY_TERRACOTTA': (57, 42, 35),
    'BLACK_TERRACOTTA': (37, 22, 16), 'RED_TERRACOTTA': (143, 61, 46), 'CYAN_TERRACOTTA': (86, 91, 91),
    'BLUE_TERRACOTTA': (74, 59, 91), 'PURPLE_TERRACOTTA': (118, 70, 86), 'LIGHT_BLUE_TERRACOTTA': (113, 108, 137),
    'MAGENTA_TERRACOTTA': (149, 88, 108),
    'QUARTZ_BLOCK': (235, 229, 222), 'IRON_BLOCK': (220, 220, 220), 'POLISHED_DEEPSLATE': (72, 72, 73),
    'DEEPSLATE_TILES': (54, 54, 55), 'POLISHED_BLACKSTONE': (53, 48, 56), 'OBSIDIAN': (15, 10, 24),
    'CRYING_OBSIDIAN': (32, 10, 60), 'AMETHYST_BLOCK': (133, 97, 191), 'PURPUR_BLOCK': (169, 125, 169),
    'PRISMARINE_BRICKS': (99, 171, 158), 'DARK_PRISMARINE': (51, 91, 75), 'LAPIS_BLOCK': (30, 67, 140),
    'DIAMOND_BLOCK': (98, 237, 228), 'SEA_LANTERN': (172, 199, 190), 'GLOWSTONE': (171, 131, 84),
    'SHROOMLIGHT': (240, 146, 70), 'GOLD_BLOCK': (246, 208, 61), 'REDSTONE_BLOCK': (175, 24, 5),
    'NETHER_WART_BLOCK': (114, 2, 2), 'WARPED_WART_BLOCK': (22, 119, 121), 'SNOW_BLOCK': (249, 254, 254),
    'MAGMA_BLOCK': (142, 63, 31), 'ICE': (145, 183, 253), 'PACKED_ICE': (141, 180, 250), 'BLUE_ICE': (116, 167, 253),
    'TUBE_CORAL_BLOCK': (49, 87, 207), 'BUBBLE_CORAL_BLOCK': (165, 26, 162), 'FIRE_CORAL_BLOCK': (163, 35, 46),
    'HORN_CORAL_BLOCK': (216, 199, 66), 'CALCITE': (223, 224, 220), 'END_STONE': (219, 222, 158),
}


def nearest(c):
    best, bd = None, 1e18
    for name, p in PALETTE.items():
        # 사람 눈에 맞춘 가중 거리
        d = 2 * (c[0] - p[0]) ** 2 + 4 * (c[1] - p[1]) ** 2 + 3 * (c[2] - p[2]) ** 2
        if d < bd:
            best, bd = name, d
    return best


m = json.load(open(src, encoding='utf-8'))
W, H, px = read_png(tex)
tsz = m.get('texture_size', [W, H])
su, sv = W / 16.0, H / 16.0          # uv (0~16) → 픽셀

els = [e for e in m['elements'] if (e['to'][0] - e['from'][0]) * (e['to'][1] - e['from'][1]) >= min_size * min_size or min_size <= 0]

# ----- 실루엣 격자 (0.25px) 와 가장자리 거리 -----
G = 0.25
xs = [v for e in els for v in (e['from'][0], e['to'][0])]
ys = [v for e in els for v in (e['from'][1], e['to'][1])]
x0, y0 = min(xs), min(ys)
nx, ny = int(round((max(xs) - x0) / G)) + 2, int(round((max(ys) - y0) / G)) + 2
occ = [[False] * ny for _ in range(nx)]
for e in m['elements']:
    for i in range(int(round((e['from'][0] - x0) / G)), int(round((e['to'][0] - x0) / G))):
        for j in range(int(round((e['from'][1] - y0) / G)), int(round((e['to'][1] - y0) / G))):
            if 0 <= i < nx and 0 <= j < ny:
                occ[i][j] = True
INF = 10 ** 9
dist = [[0 if not occ[i][j] else INF for j in range(ny)] for i in range(nx)]
# 두 번 훑는 거리 변환 (8방향, 칸 단위)
for i in range(nx):
    for j in range(ny):
        if dist[i][j]:
            best = INF if i and j and i < nx - 1 and j < ny - 1 else 0
            for di, dj, w in ((-1, 0, 1), (0, -1, 1), (-1, -1, 1.414), (1, -1, 1.414)):
                a, b = i + di, j + dj
                if 0 <= a < nx and 0 <= b < ny:
                    best = min(best, dist[a][b] + w)
            dist[i][j] = best
for i in range(nx - 1, -1, -1):
    for j in range(ny - 1, -1, -1):
        if dist[i][j]:
            best = dist[i][j]
            for di, dj, w in ((1, 0, 1), (0, 1, 1), (1, 1, 1.414), (-1, 1, 1.414)):
                a, b = i + di, j + dj
                if 0 <= a < nx and 0 <= b < ny:
                    best = min(best, dist[a][b] + w)
            dist[i][j] = best

# ----- 긴 축 (PCA) -----
pts = [(x0 + (i + 0.5) * G, y0 + (j + 0.5) * G) for i in range(nx) for j in range(ny) if occ[i][j]]
mx = sum(p[0] for p in pts) / len(pts)
my = sum(p[1] for p in pts) / len(pts)
cxx = sum((p[0] - mx) ** 2 for p in pts)
cyy = sum((p[1] - my) ** 2 for p in pts)
cxy = sum((p[0] - mx) * (p[1] - my) for p in pts)
ang = 0.5 * math.atan2(2 * cxy, cxx - cyy)
ux, uy = math.cos(ang), math.sin(ang)
if ux + uy < 0:                        # 오른쪽 위 끝을 앞으로
    ux, uy = -ux, -uy
if len(sys.argv) > 7:                  # 축을 직접 지정 (도, 그림 +X 기준 반시계)
    a = math.radians(float(sys.argv[7]))
    ux, uy = math.cos(a), math.sin(a)
vx, vy = -uy, ux                       # 긴 축의 왼쪽 = 위
proj = [(p[0] - mx) * ux + (p[1] - my) * uy for p in pts]
length = max(proj) - min(proj)
mid = (max(proj) + min(proj)) / 2
cx, cy = mx + ux * mid, my + uy * mid  # 긴 축 가운데
scale = target * 16.0 / length          # 그림 px → 출력 px
zc = sum((e['from'][2] + e['to'][2]) / 2 for e in els) / len(els)

out = []
for e in els:
    f, t = e['from'], e['to']
    # 색
    face = e['faces'].get('south') or e['faces'].get('north') or list(e['faces'].values())[0]
    u1, v1, u2, v2 = face['uv']
    pu0, pu1 = sorted((u1 * su, u2 * su))
    pv0, pv1 = sorted((v1 * sv, v2 * sv))
    acc = [0, 0, 0]
    n = 0
    for yy in range(int(pv0), max(int(pv0) + 1, int(math.ceil(pv1)))):
        for xx in range(int(pu0), max(int(pu0) + 1, int(math.ceil(pu1)))):
            if 0 <= xx < W and 0 <= yy < H:
                r, g, b, a = px(xx, yy)
                if a < 30:
                    continue
                acc[0] += r
                acc[1] += g
                acc[2] += b
                n += 1
    if n == 0:
        continue
    col = (acc[0] / n, acc[1] / n, acc[2] / n)
    mat = nearest(col)
    glow = 1 if e.get('light_emission', 0) > 0 else 0
    # 부풀림 (큐브 안 가장자리에서 가장 먼 칸 기준 → 가운데가 두툼)
    dmax = 0
    for i in range(int(round((f[0] - x0) / G)), int(round((t[0] - x0) / G))):
        for j in range(int(round((f[1] - y0) / G)), int(round((t[1] - y0) / G))):
            if 0 <= i < nx and 0 <= j < ny:
                dmax = max(dmax, dist[i][j])
    edge_px = dmax * G
    add = min(max_add, 0.75 + edge_px * 0.9)        # 가장자리도 기본 0.75px, 안쪽으로 갈수록 더
    zf = min(f[2], t[2]) - zc - add
    zt = max(f[2], t[2]) - zc + add
    # 그림 좌표 → 출력 : 긴 축 (u) → +Z, 그림 면 수직 (z) → +X, 왼쪽 (v) → +Y
    # 큐브는 축과 나란하지 않으니 (그림 축이 대각선) 회전 쿼터니언으로 : 큐브 원래 축 (x, y, z) 을 새 축으로
    # 새 좌표계 기준 벡터 : X' = 그림 z, Y' = v, Z' = u.  그림 x 축 = (0, -sin?, ..) → 행렬로 계산
    # 그림 단위 벡터들의 새 좌표 : ex = (0, vx, ux), ey = (0, vy, uy), ez = (1, 0, 0)
    ex, ey, ez = (0.0, vx, ux), (0.0, vy, uy), (1.0, 0.0, 0.0)
    # 모서리 (from) 를 새 좌표로
    px0 = (f[0] - cx) * scale
    py0 = (f[1] - cy) * scale
    pz0 = zf * scale
    corner = [ex[k] * px0 + ey[k] * py0 + ez[k] * pz0 for k in range(3)]
    size = [(t[0] - f[0]) * scale, (t[1] - f[1]) * scale, (zt - zf) * scale]
    # 회전 행렬 R (열 = ex, ey, ez) → 쿼터니언
    R = [[ex[0], ey[0], ez[0]], [ex[1], ey[1], ez[1]], [ex[2], ey[2], ez[2]]]
    tr = R[0][0] + R[1][1] + R[2][2]
    if tr > 0:
        S = math.sqrt(tr + 1.0) * 2
        qw, qx, qy, qz = 0.25 * S, (R[2][1] - R[1][2]) / S, (R[0][2] - R[2][0]) / S, (R[1][0] - R[0][1]) / S
    elif R[0][0] > R[1][1] and R[0][0] > R[2][2]:
        S = math.sqrt(1.0 + R[0][0] - R[1][1] - R[2][2]) * 2
        qw, qx, qy, qz = (R[2][1] - R[1][2]) / S, 0.25 * S, (R[0][1] + R[1][0]) / S, (R[0][2] + R[2][0]) / S
    elif R[1][1] > R[2][2]:
        S = math.sqrt(1.0 + R[1][1] - R[0][0] - R[2][2]) * 2
        qw, qx, qy, qz = (R[0][2] - R[2][0]) / S, (R[0][1] + R[1][0]) / S, 0.25 * S, (R[1][2] + R[2][1]) / S
    else:
        S = math.sqrt(1.0 + R[2][2] - R[0][0] - R[1][1]) * 2
        qw, qx, qy, qz = (R[1][0] - R[0][1]) / S, (R[0][2] + R[2][0]) / S, (R[1][2] + R[2][1]) / S, 0.25 * S
    out.append('%s %s %d' % (' '.join('%.4f' % v for v in [*corner, qx, qy, qz, qw, *size]), mat, glow))

with open(dst, 'w', encoding='utf-8', newline='\n') as fo:
    fo.write('# %s 에서 변환 (Claude, tools/itemmodel_to_cubes.py). 앞 = +Z, 위 = +Y, 가운데 원점, 길이 %.2f 블록, 부풀림 최대 %.1fpx\n'
             % (os.path.basename(src), target, max_add))
    fo.write('# 모서리 위치(xyz) 회전 쿼터니언(xyzw) 크기(xyz) 블록 발광(0/1)\n')
    fo.write('\n'.join(out) + '\n')
print(os.path.basename(src), len(out), 'cubes, axis %.0f deg, length %.1fpx, scale %.3f' % (math.degrees(math.atan2(uy, ux)), length, scale))
