"""
Blockbench 메시 모델 (얇은 판) → 바닥에 그릴 점 목록 (Claude)
사용법 : python bbmesh_to_points.py <bbmodel> <출력 txt> [점 간격 px (기본 1.0)]

앞면 (z 가 가장 작은 쪽) 삼각형·사각형만 골라 그 안을 간격마다 점으로 채움.
한 줄 = 점 하나 : x y 칸 (단위 px, 모델 원점 기준, 칸 = 텍스처 64px 네모 번호)
"""
import json
import math
import sys

src, dst = sys.argv[1], sys.argv[2]
step = float(sys.argv[3]) if len(sys.argv) > 3 else 1.0
m = json.load(open(src, encoding='utf-8'))


def rot(v, r, o):
    # 메시 회전 (ZYX, 도) 은 이 모델에선 0 이지만 혹시 몰라 적용
    x, y, z = v[0] - o[0], v[1] - o[1], v[2] - o[2]
    rx, ry, rz = (math.radians(a) for a in r)
    # X
    y, z = y * math.cos(rx) - z * math.sin(rx), y * math.sin(rx) + z * math.cos(rx)
    # Y
    x, z = x * math.cos(ry) + z * math.sin(ry), -x * math.sin(ry) + z * math.cos(ry)
    # Z
    x, y = x * math.cos(rz) - y * math.sin(rz), x * math.sin(rz) + y * math.cos(rz)
    return (x + o[0], y + o[1], z + o[2])


pts = set()
out = []
for e in m['elements']:
    if e.get('type') != 'mesh' or not e.get('visibility', True):
        continue
    o = e.get('origin', [0, 0, 0])
    r = e.get('rotation', [0, 0, 0])
    V = {k: rot([v[0] + o[0], v[1] + o[1], v[2] + o[2]], r, o) for k, v in e['vertices'].items()}
    zmin = min(v[2] for v in V.values())
    for f in e['faces'].values():
        vs = [V[k] for k in f['vertices']]
        if max(abs(v[2] - zmin) for v in vs) > 1e-3:
            continue                     # 앞면만
        uv = list(f['uv'].values())[0]
        cell = int(uv[1] // 64) * 4 + int(uv[0] // 64)
        tris = [vs] if len(vs) == 3 else [[vs[0], vs[1], vs[2]], [vs[0], vs[2], vs[3]]]
        for a, b, c in tris:
            minx, maxx = min(a[0], b[0], c[0]), max(a[0], b[0], c[0])
            miny, maxy = min(a[1], b[1], c[1]), max(a[1], b[1], c[1])

            def inside(px, py):
                d1 = (px - b[0]) * (a[1] - b[1]) - (a[0] - b[0]) * (py - b[1])
                d2 = (px - c[0]) * (b[1] - c[1]) - (b[0] - c[0]) * (py - c[1])
                d3 = (px - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (py - a[1])
                neg = d1 < 0 or d2 < 0 or d3 < 0
                pos = d1 > 0 or d2 > 0 or d3 > 0
                return not (neg and pos)

            got = False
            x = math.floor(minx / step) * step
            while x <= maxx + 1e-9:
                y = math.floor(miny / step) * step
                while y <= maxy + 1e-9:
                    if inside(x, y):
                        key = (round(x / step), round(y / step))
                        if key not in pts:
                            pts.add(key)
                            out.append((x, y, cell))
                        got = True
                    y += step
                x += step
            if not got:                  # 아주 가는 면 : 무게중심 하나라도
                cx, cy = (a[0] + b[0] + c[0]) / 3, (a[1] + b[1] + c[1]) / 3
                key = (round(cx / step), round(cy / step))
                if key not in pts:
                    pts.add(key)
                    out.append((cx, cy, cell))

with open(dst, 'w', encoding='utf-8', newline='\n') as fo:
    fo.write('# ' + src.replace(chr(92), '/').split('/')[-1] + ' 에서 변환 (Claude, tools/bbmesh_to_points.py). 한 줄 = 점 : x y 칸 (px, 정면 -Z 판의 XY)\n')
    for x, y, c in out:
        fo.write('%.3f %.3f %d\n' % (x, y, c))
print(len(out), 'points')
