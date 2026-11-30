"""
체스 말 6종 × 흑 · 백 블록 디스플레이 모델 (Claude, 2026-11-21) → CubeModel 형식 txt
사용법 : python -I chess_pieces_gen.py <출력 폴더 (resources/models)>
  chess_<말>_<white|black>.txt  — 말 : king queen rook bishop knight pawn
  한 줄 = 큐브 하나 : 모서리(xyz) 회전 쿼터니언(xyzw) 크기(xyz) 블록 발광, 단위 px (16 = 1블록), Y 위, 가운데 x = z = 0, 바닥 y = 0
  둥근 단 = 같은 크기 정사각형 두 장을 0° · 45° 로 겹친 팔각형. 나이트는 +Z 쪽을 봄
크기 (높이) : 폰 20 · 룩 23 · 나이트 27 · 비숍 27 · 퀸 30 · 킹 35 px (1.25 ~ 2.2 블록) — 임의로 정한 값, CubeModel.spawn 크기로 키울 수 있음
"""
import math
import os
import sys

OUT = sys.argv[1]
os.makedirs(OUT, exist_ok=True)

# 재료 (몸통 · 테두리 · 강조)
MATS = {
    'white': {'body': 'SMOOTH_QUARTZ', 'trim': 'WHITE_CONCRETE', 'accent': 'CALCITE', 'slit': 'LIGHT_GRAY_CONCRETE'},
    'black': {'body': 'POLISHED_DEEPSLATE', 'trim': 'BLACK_CONCRETE', 'accent': 'POLISHED_BLACKSTONE', 'slit': 'GRAY_CONCRETE'},   # 몸통까지 검정이면 음영이 안 보여서 짙은 회색
}


# ---------- 쿼터니언 ----------
def q_axis(ax, deg):
    a = math.radians(deg) / 2
    s = math.sin(a)
    return (ax[0] * s, ax[1] * s, ax[2] * s, math.cos(a))


def q_mul(a, b):
    ax, ay, az, aw = a
    bx, by, bz, bw = b
    return (aw * bx + ax * bw + ay * bz - az * by,
            aw * by - ax * bz + ay * bw + az * bx,
            aw * bz + ax * by - ay * bx + az * bw,
            aw * bw - ax * bx - ay * by - az * bz)


def q_rot(q, v):
    x, y, z, w = q
    vx, vy, vz = v
    # v' = q v q*
    ix = w * vx + y * vz - z * vy
    iy = w * vy + z * vx - x * vz
    iz = w * vz + x * vy - y * vx
    iw = -x * vx - y * vy - z * vz
    return (ix * w + iw * -x + iy * -z - iz * -y,
            iy * w + iw * -y + iz * -x - ix * -z,
            iz * w + iw * -z + ix * -y - iy * -x)


ID = (0.0, 0.0, 0.0, 1.0)
Y45 = q_axis((0, 1, 0), 45)


class Piece:
    def __init__(self):
        self.cubes = []

    def box(self, center, size, mat, q=ID, glow=0):
        """가운데 · 크기 · 회전 → 모서리 = 가운데 − q·(크기/2)"""
        h = q_rot(q, (size[0] / 2, size[1] / 2, size[2] / 2))
        corner = (center[0] - h[0], center[1] - h[1], center[2] - h[2])
        self.cubes.append((corner, q, size, mat, glow))

    def disc(self, y, h, r, mat):
        """팔각 단 : 바닥 y, 높이 h, 반지름 r"""
        a = 2 * r * 0.83
        self.box((0, y + h / 2, 0), (a, h, a), mat)
        self.box((0, y + h / 2, 0), (a, h, a), mat, Y45)

    def base(self, m):
        self.disc(0, 2, 8, m['trim'])
        self.disc(2, 1.6, 7, m['body'])
        self.disc(3.6, 1, 6, m['trim'])

    def write(self, path, title):
        with open(path, 'w', encoding='utf-8', newline='\n') as f:
            f.write('# %s (tools/chess_pieces_gen.py). 한 줄 = 큐브 하나, 단위 px (16 = 1블록), Y 위, 가운데 x=z=0, 바닥 y=0\n' % title)
            f.write('# 모서리 위치(xyz) 회전 쿼터니언(xyzw) 크기(xyz) 블록 발광(0/1)\n')
            for c, q, s, mat, g in self.cubes:
                f.write('%.4f %.4f %.4f %.4f %.4f %.4f %.4f %.4f %.4f %.4f %s %d\n'
                        % (c[0], c[1], c[2], q[0], q[1], q[2], q[3], s[0], s[1], s[2], mat, g))


def pawn(m):
    p = Piece()
    p.base(m)
    p.disc(4.6, 7, 3.0, m['body'])
    p.disc(11.6, 1.4, 4.4, m['trim'])
    p.disc(13.0, 1.2, 3.4, m['body'])
    p.disc(14.2, 3.2, 4.1, m['body'])
    p.disc(17.4, 1.3, 3.2, m['body'])
    p.disc(18.7, 1.1, 1.9, m['body'])
    return p


def rook(m):
    p = Piece()
    p.base(m)
    p.disc(4.6, 11, 4.8, m['body'])
    p.disc(15.6, 1.4, 5.6, m['trim'])
    # 윗단 (정사각) + 성가퀴 8개
    p.box((0, 18.6, 0), (11.6, 2.6, 11.6), m['body'])
    for i in range(8):
        a = math.radians(i * 45)
        r = 4.6 if i % 2 == 0 else 5.4
        q = q_axis((0, 1, 0), -i * 45)
        p.box((math.sin(a) * r, 21.4, math.cos(a) * r), (2.6, 3.0, 2.0), m['body'], q)
    return p


def bishop(m):
    p = Piece()
    p.base(m)
    p.disc(4.6, 4, 4.0, m['body'])
    p.disc(8.6, 6, 3.0, m['body'])
    p.disc(14.6, 1.4, 4.4, m['trim'])
    p.disc(16.0, 1, 3.2, m['body'])
    p.disc(17.0, 3.2, 3.6, m['body'])           # 주교관 (모자)
    p.disc(20.2, 2.8, 3.1, m['body'])
    p.disc(23.0, 1.8, 2.2, m['body'])
    p.disc(24.8, 1.2, 1.2, m['body'])
    p.box((0, 26.6, 0), (1.8, 1.8, 1.8), m['trim'], Y45)        # 꼭대기 구슬
    # 비스듬한 홈 (모자 앞뒤를 가로지름)
    q = q_axis((0, 0, 1), 35)
    p.box((0.4, 21.2, 0), (0.7, 5.2, 7.6), m['slit'], q)
    return p


def knight(m):
    p = Piece()
    p.base(m)
    p.disc(4.6, 3.6, 4.4, m['body'])
    p.disc(8.2, 1.2, 4.8, m['trim'])
    tilt = q_axis((1, 0, 0), -14)              # 목이 뒤로 살짝 기움
    p.box((0, 14.5, -0.6), (5.6, 11, 6.4), m['body'], tilt)
    p.box((0, 11.5, 1.6), (5.2, 4.4, 5.2), m['body'])          # 가슴
    head = q_axis((1, 0, 0), 28)               # 머리는 앞으로 숙임
    p.box((0, 20.6, 2.6), (5.0, 4.6, 9.4), m['body'], head)
    p.box((0, 18.4, 6.8), (4.2, 3.2, 3.2), m['body'], head)    # 주둥이
    p.box((0, 17.6, 8.0), (3.4, 1.0, 1.4), m['slit'], head)    # 입
    for side in (-1, 1):
        p.box((side * 1.5, 24.6, -0.6), (1.2, 2.6, 1.4), m['body'], q_axis((1, 0, 0), -10))    # 귀
        p.box((side * 2.55, 21.4, 2.4), (0.3, 0.9, 0.9), m['slit'])                            # 눈
    # 갈기 (뒤쪽 줄)
    for i in range(5):
        p.box((0, 12.5 + i * 2.6, -3.9 + i * 0.5), (1.6, 2.4, 1.8), m['trim'], tilt)
    return p


def queen(m):
    p = Piece()
    p.base(m)
    p.disc(4.6, 4, 4.4, m['body'])
    p.disc(8.6, 9, 3.3, m['body'])
    p.disc(17.6, 1.4, 4.8, m['trim'])
    p.disc(19.0, 1.0, 3.6, m['body'])
    p.disc(20.0, 2.4, 4.4, m['body'])          # 관 받침
    for i in range(8):                         # 관 뾰족 8개 : 가늘고 바깥으로 벌어짐
        a = math.radians(i * 45 + 22.5)
        q = q_mul(q_axis((0, 1, 0), i * 45 + 22.5), q_axis((1, 0, 0), 18))
        p.box((math.sin(a) * 4.2, 24.0, math.cos(a) * 4.2), (1.0, 3.4, 1.0), m['body'], q)
    p.disc(22.4, 2.2, 2.4, m['body'])
    p.box((0, 26.2, 0), (2.4, 2.4, 2.4), m['trim'], Y45)        # 구슬
    p.box((0, 26.2, 0), (2.0, 2.0, 2.0), m['trim'], q_axis((1, 0, 0), 45))
    return p


def king(m):
    p = Piece()
    p.base(m)
    p.disc(4.6, 4, 4.6, m['body'])
    p.disc(8.6, 11, 3.5, m['body'])
    p.disc(19.6, 1.4, 5.0, m['trim'])
    p.disc(21.0, 1.0, 3.8, m['body'])
    p.disc(22.0, 3.0, 4.6, m['body'])          # 관
    p.disc(25.0, 1.2, 3.4, m['trim'])
    p.box((0, 29.6, 0), (1.8, 8.0, 1.8), m['trim'])            # 십자가 세로
    p.box((0, 30.8, 0), (5.4, 1.8, 1.8), m['trim'])            # 십자가 가로
    return p


PIECES = {'king': king, 'queen': queen, 'rook': rook, 'bishop': bishop, 'knight': knight, 'pawn': pawn}
NAMES = {'king': '킹', 'queen': '퀸', 'rook': '룩', 'bishop': '비숍', 'knight': '나이트', 'pawn': '폰'}
for color, m in MATS.items():
    for name, fn in PIECES.items():
        p = fn(m)
        p.write(os.path.join(OUT, 'chess_%s_%s.txt' % (name, color)), '체스 %s (%s)' % (NAMES[name], '백' if color == 'white' else '흑'))
        print(color, name, len(p.cubes))

# ---------- 주사위 (76번 차투랑가) : 8px 흰 정육면체 + 검은 눈. 가운데가 원점 (y −4 ~ 4) ----------
# 면 : +Y 1 · −Y 6 · +Z 2 · −Z 5 · +X 3 · −X 4 (마주 보는 면 합 7)
PIPS = {1: [(0, 0)], 2: [(-2, -2), (2, 2)], 3: [(-2, -2), (0, 0), (2, 2)], 4: [(-2, -2), (-2, 2), (2, -2), (2, 2)],
        5: [(-2, -2), (-2, 2), (0, 0), (2, -2), (2, 2)], 6: [(-2, -2), (-2, 0), (-2, 2), (2, -2), (2, 0), (2, 2)]}
FACE = {1: ((0, 1, 0), (1, 0, 0), (0, 0, 1)), 6: ((0, -1, 0), (1, 0, 0), (0, 0, 1)),
        2: ((0, 0, 1), (1, 0, 0), (0, 1, 0)), 5: ((0, 0, -1), (1, 0, 0), (0, 1, 0)),
        3: ((1, 0, 0), (0, 1, 0), (0, 0, 1)), 4: ((-1, 0, 0), (0, 1, 0), (0, 0, 1))}
d = Piece()
d.box((0, 0, 0), (8, 8, 8), 'WHITE_CONCRETE')
for v, (n, u, w) in FACE.items():
    for a, b in PIPS[v]:
        c = tuple(n[k] * 4.05 + u[k] * a + w[k] * b for k in range(3))
        size = tuple(0.3 if n[k] else 1.5 for k in range(3))
        d.box(c, size, 'BLACK_CONCRETE')
d.write(os.path.join(OUT, 'chess_dice.txt'), '주사위 (가운데 원점, +Y 1 · -Y 6 · +Z 2 · -Z 5 · +X 3 · -X 4)')
print('dice', len(d.cubes))
