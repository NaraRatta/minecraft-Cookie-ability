"""
당근 대검 BDEngine 모델 (Claude, 2026-11-20) — 참고 파일 "당근 창.bdengine" 과 같은 방식 (당근 · 황금 당근 아이템 디스플레이를 늘이고 기울여 조립)
사용법 : python -I bde_carrot_greatsword.py <참고.bdengine> <출력.bdengine>
  .bdengine = gzip( "PRJ2" + 01 + 파일 수(u32) + [이름 길이(u16) + 이름 + 크기(u32) + 내용] ) — 내용 scene.json
  아이템 디스플레이 transforms = 4x4 행렬 (행 우선, 마지막 열 = 위치). display = none → 그림 한 장이 -0.5 ~ 0.5 정사각형
  당근 그림은 끝 (왼쪽 아래) → 잎 (오른쪽 위) 대각선 → Rz(-135°) 로 끝이 위, 잎이 아래로 세움
모양 (아래 → 위, 블록 단위) : 황금 당근 손잡이 끝 → 잎이 감긴 손잡이 → 황금 당근 가드 (양옆 + 위로 꺾인 가시)
  → 넓은 당근 칼날 (가운데 몸통 3줄 + 양옆 불꽃처럼 바깥으로 벌어진 날 4단 + 가운데 황금 홈) → 뾰족한 끝
"""
import copy
import gzip
import json
import math
import struct
import sys
import uuid

ref_path, out_path = sys.argv[1], sys.argv[2]


def load(path):
    t = gzip.decompress(open(path, 'rb').read())
    assert t[:4] == b'PRJ2'
    n = struct.unpack('<I', t[5:9])[0]
    pos = 9
    files = {}
    for _ in range(n):
        ln = struct.unpack('<H', t[pos:pos + 2])[0]
        name = t[pos + 2:pos + 2 + ln].decode('utf-8')
        size = struct.unpack('<I', t[pos + 2 + ln:pos + 6 + ln])[0]
        files[name] = t[pos + 6 + ln:pos + 6 + ln + size]
        pos += 6 + ln + size
    return t[4:5], files


def save(path, ver, files):
    body = b'PRJ2' + ver + struct.pack('<I', len(files))
    for name, data in files.items():
        nb = name.encode('utf-8')
        body += struct.pack('<H', len(nb)) + nb + struct.pack('<I', len(data)) + data
    open(path, 'wb').write(gzip.compress(body))


# ---------- 행렬 ----------
def mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(4)) for j in range(4)] for i in range(4)]


def T(x, y, z):
    return [[1, 0, 0, x], [0, 1, 0, y], [0, 0, 1, z], [0, 0, 0, 1]]


def Rz(deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    return [[c, -s, 0, 0], [s, c, 0, 0], [0, 0, 1, 0], [0, 0, 0, 1]]


def Ry(deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    return [[c, 0, s, 0], [0, 1, 0, 0], [-s, 0, c, 0], [0, 0, 0, 1]]


def S(x, y, z):
    return [[x, 0, 0, 0], [0, y, 0, 0], [0, 0, z, 0], [0, 0, 0, 1]]


def decompose(M):
    """M3 = Q · (S · U)  (QR, 그람-슈미트) → 회전 (XYZ 오일러) · 크기 · 기울임 (BDEngine 편집용 기본값, 렌더는 transforms 사용)"""
    cols = [[M[i][k] for i in range(3)] for k in range(3)]

    def dot(a, b):
        return sum(x * y for x, y in zip(a, b))

    q = []
    T_ = [[0] * 3 for _ in range(3)]
    for k in range(3):
        v = cols[k][:]
        for j in range(k):
            T_[j][k] = dot(q[j], cols[k])
            v = [v[i] - T_[j][k] * q[j][i] for i in range(3)]
        n = math.sqrt(dot(v, v)) or 1e-9
        T_[k][k] = n
        q.append([x / n for x in v])
    R = [[q[k][i] for k in range(3)] for i in range(3)]
    sy = max(-1.0, min(1.0, R[0][2]))
    ry = math.asin(sy)
    if abs(sy) < 0.9999:
        rx = math.atan2(-R[1][2], R[2][2])
        rz = math.atan2(-R[0][1], R[0][0])
    else:
        rx = math.atan2(R[2][1], R[1][1])
        rz = 0.0
    sc = [T_[0][0], T_[1][1], T_[2][2]]
    return {
        'position': [M[0][3], M[1][3], M[2][3]],
        'rotation': {'x': rx, 'y': ry, 'z': rz},
        'scale': sc,
        'shear': {'xy': T_[0][1] / sc[0], 'xz': T_[0][2] / sc[0], 'yz': T_[1][2] / sc[1]},
        'mirrorX': False,
    }


# ---------- 조각 ----------
UP = Rz(-135)          # 당근 끝이 위, 잎이 아래
parts = []
zc = [0.0]


def carrot(kind, x, y, length, width, tilt=0.0, z=None, flip=False, depth=1.0):
    """(x, y) = 조각 가운데, length = 세로로 늘린 배율, width = 가로 배율, tilt = 기울기 (도, 반시계), flip = 끝이 아래"""
    if z is None:
        zc[0] += 0.004
        z = zc[0]
    M = mul(T(x, y, z), mul(Rz(tilt + (180 if flip else 0)), mul(S(width, length, depth), UP)))
    parts.append((kind, M))


C, G = 'carrot', 'golden_carrot'

# 손잡이 끝 (황금 당근 두 개 십자)
carrot(G, 0.0, 0.05, 0.42, 0.9, 0, flip=True)
carrot(G, 0.0, 0.05, 0.42, 0.9, 90)
# 손잡이 : 끝이 아래인 당근 3개 → 잎 (초록) 이 감은 끈처럼
for i, y in enumerate((0.38, 0.72, 1.02)):
    carrot(C, 0.0, y, 0.46, 0.75, 0, flip=True)
# 가드 : 양옆으로 뻗은 황금 당근 + 끝에서 위로 꺾인 가시
for side in (-1, 1):
    carrot(G, side * 0.55, 1.28, 0.95, 1.1, -side * 90)          # 끝이 바깥
    carrot(G, side * 1.02, 1.48, 0.55, 0.8, -side * 28)          # 위로 꺾인 가시
    carrot(C, side * 0.30, 1.36, 0.45, 0.9, -side * 60)          # 가드 안쪽 장식
carrot(G, 0.0, 1.30, 0.55, 1.4, 0)                                 # 가드 가운데
# 칼날 : 아래 조각이 앞에 오게 (z = 높이에 따라 뒤로) → 아래 조각의 당근 끝이 위 조각의 잎을 가림
def bz(y):
    return 0.03 - y * 0.008


# 칼날 몸통 (가운데, 위로 갈수록 좁게)
for y, ln, wd in ((2.15, 1.9, 2.15), (3.45, 1.9, 1.95), (4.7, 1.8, 1.7)):
    carrot(C, 0.0, y, ln, wd, 0, z=bz(y))
# 양옆 날 : 불꽃처럼 끝이 바깥으로 살짝 벌어짐 (톱니)
for side in (-1, 1):
    for i, (y, ln) in enumerate(((1.95, 1.25), (2.75, 1.25), (3.55, 1.2), (4.3, 1.1), (4.95, 0.95))):
        carrot(C, side * (0.33 - i * 0.04), y, ln, 0.95, -side * (12 - i * 2), z=bz(y) + 0.002 * side)
# 끝
carrot(C, 0.0, 5.75, 1.5, 1.35, 0, z=bz(5.75))
carrot(C, 0.0, 6.45, 0.75, 0.8, 0, z=bz(6.45))
# 가운데 황금 홈 (앞 · 뒤)
for y in (2.0, 3.15, 4.25):
    carrot(G, 0.0, y, 1.3, 0.6, 0, z=0.06)
    carrot(G, 0.0, y, 1.3, 0.6, 0, z=-0.06)

ver, files = load(ref_path)
scene = json.loads(files['scene.json'].decode('utf-8'))
root = scene[0]
group = root['children'][0]
tmpl = None


def find(n):
    global tmpl
    if n.get('isItemDisplay') and tmpl is None:
        tmpl = n
    for c in n.get('children', []):
        find(c)


find(group)
root['name'] = '당근 대검'
root['uuid'] = str(uuid.uuid4())
root['spentTimeMinutes'] = 0
group['name'] = '대검'
group['uuid'] = str(uuid.uuid4())
group['transforms'] = [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1]
group['defaultTransform'] = {'position': [0, 0, 0], 'rotation': {'x': 0, 'y': 0, 'z': 0}, 'scale': [1, 1, 1],
                             'shear': {'xy': 0, 'xz': 0, 'yz': 0}, 'mirrorX': False}
children = []
for kind, M in parts:
    n = copy.deepcopy(tmpl)
    n['name'] = kind + '[display=none]'
    n['itemState'] = {'name': kind, 'variant': {'display': 'none'}, 'components': {}, 'count': 1}
    n['defaultItemState'] = copy.deepcopy(n['itemState'])
    n['objectName'] = kind
    n['transforms'] = [M[0][0], M[0][1], M[0][2], M[0][3], M[1][0], M[1][1], M[1][2], M[1][3],
                       M[2][0], M[2][1], M[2][2], M[2][3], 0, 0, 0, 1]
    n['defaultTransform'] = decompose(M)
    n['uuid'] = str(uuid.uuid4())
    children.append(n)
group['children'] = children
files = {'scene.json': json.dumps(scene, ensure_ascii=False, separators=(',', ':')).encode('utf-8')}
save(out_path, ver, files)
json.dump(scene, open(out_path + '.json', 'w', encoding='utf-8'), ensure_ascii=False)
print('pieces', len(parts))
