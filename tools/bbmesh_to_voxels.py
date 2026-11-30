"""
Blockbench 메시 모델 (폴리곤) → 블록 디스플레이용 큐브 목록 (복셀화, Claude)
사용법 : python bbmesh_to_voxels.py <bbmodel> <출력 txt> <칸 크기 (모델 단위)> <재질번호=블록,...> [발광 재질번호,...]

1) 모든 메시 면 (삼각형·사각형) 을 칸 크기의 40% 간격으로 점을 찍어 그 점이 들어간 칸을 그 면의 재질로 칠함 (겉면만, 속은 비움)
   한 칸에 재질이 여럿이면 PRIORITY 앞쪽 (작은 장식 재질) 이 이김
2) 같은 재질이 이어진 칸을 x → y → z 순서로 큰 상자로 합침 (greedy)
3) 출력 = CubeModel 형식 (회전 없음, 단위 px = 모델 단위, 원점 = 모델 원점)
재질 번호 = 면의 texture 번호 (bbmodel 의 textures 순서). 텍스처가 없으면 요소의 color 번호
"""
import json
import math
import sys
from collections import defaultdict

src, dst, vs = sys.argv[1], sys.argv[2], float(sys.argv[3])
MATS = {}
for kv in sys.argv[4].split(','):
    k, v = kv.split('=')
    MATS[int(k)] = v
GLOW = set(int(x) for x in sys.argv[5].split(',')) if len(sys.argv) > 5 and sys.argv[5] else set()
PRIORITY = sys.argv[6].split(',') if len(sys.argv) > 6 else None   # 재질 번호 우선순위 (앞이 이김)

m = json.load(open(src, encoding='utf-8'))


def rot_zyx(v, r):
    x, y, z = v
    rx, ry, rz = (math.radians(a) for a in r)
    y, z = y * math.cos(rx) - z * math.sin(rx), y * math.sin(rx) + z * math.cos(rx)
    x, z = x * math.cos(ry) + z * math.sin(ry), -x * math.sin(ry) + z * math.cos(ry)
    x, y = x * math.cos(rz) - y * math.sin(rz), x * math.sin(rz) + y * math.cos(rz)
    return [x, y, z]


# 그룹 회전 (있으면)
group_of = {}


def walk(children, chain):
    for c in children:
        if isinstance(c, str):
            group_of[c] = chain
        else:
            walk(c['children'], chain + [(c.get('rotation', [0, 0, 0]), c.get('origin', [0, 0, 0]))])


walk(m.get('outliner', []), [])

prio = {}
if PRIORITY:
    for i, k in enumerate(PRIORITY):
        prio[int(k)] = i

cells = {}
tri_count = 0
for e in m['elements']:
    if e.get('type') != 'mesh' or not e.get('visibility', True):
        continue
    o = e.get('origin', [0, 0, 0])
    r = e.get('rotation', [0, 0, 0])
    V = {}
    for k, v in e['vertices'].items():
        p = rot_zyx(v, r)
        p = [p[i] + o[i] for i in range(3)]
        for gr, go in reversed(group_of.get(e['uuid'], [])):
            q = rot_zyx([p[i] - go[i] for i in range(3)], gr)
            p = [q[i] + go[i] for i in range(3)]
        V[k] = p
    for f in e['faces'].values():
        mat = f.get('texture')
        if mat is None:
            mat = e.get('color', 0)
        mat = int(mat)
        vs_ = [V[k] for k in f['vertices']]
        tris = [vs_] if len(vs_) == 3 else [[vs_[0], vs_[1], vs_[2]], [vs_[0], vs_[2], vs_[3]]] if len(vs_) == 4 else \
            [[vs_[0], vs_[i], vs_[i + 1]] for i in range(1, len(vs_) - 1)]
        for a, b, c in tris:
            tri_count += 1
            ab = [b[i] - a[i] for i in range(3)]
            ac = [c[i] - a[i] for i in range(3)]
            la = math.sqrt(sum(x * x for x in ab))
            lc = math.sqrt(sum(x * x for x in ac))
            step = vs * 0.4
            nu = max(1, int(math.ceil(la / step)))
            nv = max(1, int(math.ceil(lc / step)))
            for iu in range(nu + 1):
                for iv in range(nv + 1 - 0):
                    u, w = iu / nu, iv / nv
                    if u + w > 1.0 + 1e-9:
                        continue
                    pt = [a[i] + ab[i] * u + ac[i] * w for i in range(3)]
                    key = (math.floor(pt[0] / vs), math.floor(pt[1] / vs), math.floor(pt[2] / vs))
                    old = cells.get(key)
                    if old is None or prio.get(mat, 99) < prio.get(old, 99):
                        cells[key] = mat

# ----- greedy 합치기 -----
done = set()
boxes = []
for key in sorted(cells):
    if key in done:
        continue
    mat = cells[key]
    x, y, z = key
    dx = 1
    while (x + dx, y, z) in cells and cells[(x + dx, y, z)] == mat and (x + dx, y, z) not in done:
        dx += 1
    dy = 1
    while all((x + i, y + dy, z) in cells and cells[(x + i, y + dy, z)] == mat and (x + i, y + dy, z) not in done for i in range(dx)):
        dy += 1
    dz = 1
    while all((x + i, y + j, z + dz) in cells and cells[(x + i, y + j, z + dz)] == mat and (x + i, y + j, z + dz) not in done
              for i in range(dx) for j in range(dy)):
        dz += 1
    for i in range(dx):
        for j in range(dy):
            for k in range(dz):
                done.add((x + i, y + j, z + k))
    boxes.append((x * vs, y * vs, z * vs, dx * vs, dy * vs, dz * vs, mat))

count = defaultdict(int)
with open(dst, 'w', encoding='utf-8', newline='\n') as fo:
    fo.write('# %s 에서 복셀화 (Claude, tools/bbmesh_to_voxels.py, 칸 %.3f). 단위 px = 모델 단위, 원점 그대로, 회전 없음\n'
             % (src.replace(chr(92), '/').split('/')[-1], vs))
    fo.write('# 모서리 위치(xyz) 회전 쿼터니언(xyzw) 크기(xyz) 블록 발광(0/1)\n')
    for x, y, z, sx, sy, sz, mat in boxes:
        name = MATS.get(mat, 'GRAY_CONCRETE')
        count[name] += 1
        fo.write('%.4f %.4f %.4f 0 0 0 1 %.4f %.4f %.4f %s %d\n' % (x, y, z, sx, sy, sz, name, 1 if mat in GLOW else 0))
print(src.replace(chr(92), '/').split('/')[-1], 'triangles', tri_count, 'cells', len(cells), 'boxes', len(boxes), dict(count))
