"""
홀로그램 판 (얇은 큐브 + 반투명 RGBA 텍스처) → 진하게 칠해진 부분만 얇은 발광 상자로 (Claude, 72번 장총 줌 홀로그램)
사용법 : python hologram_to_cubes.py <bbmodel> <텍스처 폴더> <출력 txt> [알파 기준 (기본 120)] [격자 (기본 32)]

- 판마다 (요소 하나 = 판 하나, 가장 얇은 축이 판의 두께) 그 판 텍스처를 격자로 나눠 칸 평균 알파가 기준 이상이면 칠함
- 진한 칸 (알파 200 이상) = ORANGE_CONCRETE, 나머지 = ORANGE_STAINED_GLASS, 모두 발광
- 같은 줄에서 이어진 칸은 하나로 합침. 출력 = CubeModel 형식 (원본 좌표 그대로)
"""
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from png_reader import read_png  # noqa: E402

src, texdir, dst = sys.argv[1], sys.argv[2], sys.argv[3]
amin = int(sys.argv[4]) if len(sys.argv) > 4 else 120
N = int(sys.argv[5]) if len(sys.argv) > 5 else 32
m = json.load(open(src, encoding='utf-8'))
tex_names = [t['name'] for t in m['textures']]
out = []
for e in m['elements']:
    f, t = e['from'], e['to']
    size = [t[i] - f[i] for i in range(3)]
    thin = size.index(min(size))                    # 판 두께 축
    axes = [i for i in range(3) if i != thin]       # 판 면의 두 축 (가로 u, 세로 v = y 가 있으면 y)
    if 1 in axes:
        v_ax = 1
        u_ax = [a for a in axes if a != 1][0]
    else:
        u_ax, v_ax = axes
    # 텍스처 번호 : 텍스처가 지정된 면 아무거나
    tex = None
    for face in e['faces'].values():
        if face.get('texture') is not None:
            tex = face['texture']
            break
    if tex is None:
        continue
    W, H, px = read_png(os.path.join(texdir, tex_names[int(tex)]))
    cw, ch = W / N, H / N
    grid = []
    for gy in range(N):
        row = []
        for gx in range(N):
            acc, n = 0, 0
            for yy in range(int(gy * ch), int((gy + 1) * ch)):
                for xx in range(int(gx * cw), int((gx + 1) * cw)):
                    acc += px(xx, yy)[3]
                    n += 1
            a = acc / max(1, n)
            row.append(2 if a >= 200 else (1 if a >= amin else 0))
        grid.append(row)
    du, dv = size[u_ax] / N, size[v_ax] / N
    depth = max(size[thin], 0.08)
    for gy in range(N):
        gx = 0
        while gx < N:
            k = grid[gy][gx]
            if k == 0:
                gx += 1
                continue
            s = gx
            while gx < N and grid[gy][gx] == k:
                gx += 1
            corner = [0.0, 0.0, 0.0]
            sz = [0.0, 0.0, 0.0]
            corner[u_ax] = f[u_ax] + s * du
            corner[v_ax] = t[v_ax] - (gy + 1) * dv          # 텍스처 위쪽 = 판 위쪽
            corner[thin] = (f[thin] + t[thin]) / 2 - depth / 2
            sz[u_ax] = (gx - s) * du
            sz[v_ax] = dv
            sz[thin] = depth
            mat = 'ORANGE_CONCRETE' if k == 2 else 'ORANGE_STAINED_GLASS'
            out.append('%s 0 0 0 1 %s %s 1' % (' '.join('%.4f' % c for c in corner), ' '.join('%.4f' % c for c in sz), mat))
with open(dst, 'w', encoding='utf-8', newline='\n') as fo:
    fo.write('# %s 에서 변환 (Claude, tools/hologram_to_cubes.py, 알파 %d 이상, 격자 %d). 원본 좌표 그대로\n' % (os.path.basename(src), amin, N))
    fo.write('# 모서리 위치(xyz) 회전 쿼터니언(xyzw) 크기(xyz) 블록 발광(0/1)\n')
    fo.write('\n'.join(out) + '\n')
print(os.path.basename(src), len(out), 'boxes')
