"""
71번 루나리 오리지널 무기 모델 생성기 (Claude 디자인, 2026-11-14)
사용법 : python lunari_weapon_gen.py <출력 폴더>

달빛 테마 (진주빛 흰색 · 은색 금속 · 빛나는 코어) 의 오리지널 무기 5종을 상자 조합으로 만듦.
좌표 단위 = 블록 (파일에는 px = ×16 으로 저장), +Z = 앞, +Y = 위, 원점 = 손잡이 (반월은 가운데).
출력 형식은 CubeModel 과 같음 : 모서리(xyz) 쿼터니언(xyzw) 크기(xyz) 블록 발광(0/1)

  만월 (저격총)  : 두 줄 레일 총신 사이로 빛나는 선, 위에 초승달 고리 조준경, 총신 아래 작은 지느러미
  절단 (낫)      : 짧은 손잡이 + 위로 크게 휘어 앞을 향하는 초승달 날, 날 안쪽에 분홍빛
  중력 (포)      : 굵고 짧은 몸통 + 총구 고리, 고리 앞에 떠 있는 검은 구체와 보라빛 테
  화염 (포)      : 앞으로 갈수록 넓어지는 나팔 총구 (고리 세 겹) 안에 푸른 불꽃 결정
  반월 (원반)    : 가운데 빛나는 달 + 은색 고리, 휘어진 날 세 개 (120도 간격)
"""
import math
import os
import sys

out_dir = sys.argv[1]

PEARL = 'CALCITE'
PEARL2 = 'WHITE_CONCRETE'
ICE = 'PACKED_ICE'
SILVER = 'IRON_BLOCK'
STEEL = 'LIGHT_GRAY_CONCRETE'
DARK = 'POLISHED_DEEPSLATE'
CYAN = 'SEA_LANTERN'
BLUE = 'LIGHT_BLUE_CONCRETE'
DEEPBLUE = 'BLUE_ICE'
PURPLE = 'PURPLE_CONCRETE'
VIOLET = 'AMETHYST_BLOCK'
PINK = 'PINK_CONCRETE'
BLACK = 'BLACK_CONCRETE'


# ===== 벡터 · 쿼터니언 =====
def norm(v):
    l = math.sqrt(sum(c * c for c in v))
    return [c / l for c in v]


def cross(a, b):
    return [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]]


def mat_to_quat(ax, ay, az):
    """열 = 상자 x · y · z 축이 향하는 방향"""
    R = [[ax[0], ay[0], az[0]], [ax[1], ay[1], az[1]], [ax[2], ay[2], az[2]]]
    tr = R[0][0] + R[1][1] + R[2][2]
    if tr > 0:
        S = math.sqrt(tr + 1.0) * 2
        return ((R[2][1] - R[1][2]) / S, (R[0][2] - R[2][0]) / S, (R[1][0] - R[0][1]) / S, 0.25 * S)
    if R[0][0] > R[1][1] and R[0][0] > R[2][2]:
        S = math.sqrt(1.0 + R[0][0] - R[1][1] - R[2][2]) * 2
        return (0.25 * S, (R[0][1] + R[1][0]) / S, (R[0][2] + R[2][0]) / S, (R[2][1] - R[1][2]) / S)
    if R[1][1] > R[2][2]:
        S = math.sqrt(1.0 + R[1][1] - R[0][0] - R[2][2]) * 2
        return ((R[0][1] + R[1][0]) / S, 0.25 * S, (R[1][2] + R[2][1]) / S, (R[0][2] - R[2][0]) / S)
    S = math.sqrt(1.0 + R[2][2] - R[0][0] - R[1][1]) * 2
    return ((R[0][2] + R[2][0]) / S, (R[1][2] + R[2][1]) / S, 0.25 * S, (R[1][0] - R[0][1]) / S)


class Model:
    def __init__(self):
        self.lines = []

    def box(self, center, size, mat, glow=False, ax=(1, 0, 0), ay=(0, 1, 0)):
        """가운데 · 크기 (블록), 상자 x 축 = ax, y 축 = ay (z 는 직교)"""
        ax = norm(list(ax))
        ay = list(ay)
        d = sum(ax[i] * ay[i] for i in range(3))
        ay = norm([ay[i] - d * ax[i] for i in range(3)])
        az = cross(ax, ay)
        q = mat_to_quat(ax, ay, az)
        half = [size[0] / 2, size[1] / 2, size[2] / 2]
        corner = [center[i] - (ax[i] * half[0] + ay[i] * half[1] + az[i] * half[2]) for i in range(3)]
        self.lines.append('%s %s %s %s %d' % (
            ' '.join('%.4f' % (c * 16) for c in corner),
            ' '.join('%.5f' % c for c in q),
            ' '.join('%.4f' % (c * 16) for c in size), mat, 1 if glow else 0))

    def arc(self, center, u, v, radius, a0, a1, n, thick, width, mat, glow=False, taper=None):
        """center 를 중심으로 u·v 평면 위 원호 (도). thick = 반지름 방향 두께, width = 면에 수직 두께.
        taper(t) → 0~1 배율 (t = 0~1, 호를 따라 두께 바꾸기)"""
        u, v = norm(list(u)), norm(list(v))
        nrm = cross(u, v)
        for k in range(n):
            t0, t1 = k / n, (k + 1) / n
            b0 = math.radians(a0 + (a1 - a0) * t0)
            b1 = math.radians(a0 + (a1 - a0) * t1)
            p0 = [center[i] + radius * (math.cos(b0) * u[i] + math.sin(b0) * v[i]) for i in range(3)]
            p1 = [center[i] + radius * (math.cos(b1) * u[i] + math.sin(b1) * v[i]) for i in range(3)]
            mid = [(p0[i] + p1[i]) / 2 for i in range(3)]
            tang = [p1[i] - p0[i] for i in range(3)]
            length = math.sqrt(sum(c * c for c in tang)) * 1.08
            radial = norm([mid[i] - center[i] for i in range(3)])
            s = taper((t0 + t1) / 2) if taper else 1.0
            self.box(mid, (length, max(0.008, thick * s), max(0.008, width * s)), mat, glow, ax=tang, ay=radial)

    def ball(self, center, r, mat, glow=False):
        """둥근 공 (상자 세 개를 엇갈려)"""
        a, b = 2 * r, 2 * r * 0.72
        self.box(center, (a, b, b), mat, glow)
        self.box(center, (b, a, b), mat, glow)
        self.box(center, (b, b, a), mat, glow)
        k = 0.7071
        self.box(center, (a * 0.92, b * 0.9, b * 0.9), mat, glow, ax=(k, 0, k), ay=(0, 1, 0))
        self.box(center, (a * 0.92, b * 0.9, b * 0.9), mat, glow, ax=(k, 0, -k), ay=(0, 1, 0))

    def save(self, name, desc):
        with open(os.path.join(out_dir, name), 'w', encoding='utf-8', newline='\n') as f:
            f.write('# %s — 루나리 오리지널 무기 (Claude 디자인, tools/lunari_weapon_gen.py). 앞 = +Z, 위 = +Y, 원점 = 손잡이\n' % desc)
            f.write('# 모서리 위치(xyz) 회전 쿼터니언(xyzw) 크기(xyz) 블록 발광(0/1), 단위 px\n')
            f.write('\n'.join(self.lines) + '\n')
        print(name, len(self.lines), 'cubes')


X, Y, Z = (1, 0, 0), (0, 1, 0), (0, 0, 1)

# ===== 1. 만월 (저격총) : 길이 약 1.6 =====
m = Model()
# 손잡이 · 방아쇠울
m.box((0, -0.11, -0.02), (0.07, 0.2, 0.08), DARK, ax=X, ay=(0, 1, 0.35))
m.arc((0, -0.07, 0.07), Z, (0, -1, 0), 0.06, -20, 180, 6, 0.018, 0.03, STEEL)
# 몸통 (기관부)
m.box((0, 0.02, 0.05), (0.11, 0.1, 0.42), PEARL)
m.box((0, 0.075, 0.02), (0.08, 0.03, 0.3), ICE)
# 개머리 (뒤로 가며 아래로)
m.box((0, -0.02, -0.33), (0.08, 0.09, 0.38), PEARL, ax=X, ay=(0, 1, -0.22))
m.box((0, -0.075, -0.5), (0.085, 0.16, 0.06), PEARL2)
m.box((0, 0.035, -0.3), (0.06, 0.02, 0.3), STEEL, ax=X, ay=(0, 1, -0.22))
# 두 줄 레일 총신 + 사이 빛나는 선
for yy in (0.055, -0.015):
    m.box((0, yy, 0.62), (0.05, 0.032, 0.74), PEARL)
m.box((0, 0.02, 0.6), (0.022, 0.022, 0.7), CYAN, glow=True)
m.box((0, 0.02, 1.0), (0.06, 0.1, 0.05), SILVER)          # 총구 고정 고리
m.box((0, 0.02, 1.04), (0.03, 0.03, 0.04), CYAN, glow=True)
# 레일 사이 마디
for zz in (0.35, 0.55, 0.75):
    m.box((0, 0.02, zz), (0.065, 0.1, 0.025), STEEL)
# 초승달 고리 조준경 (앞을 바라보는 면)
m.arc((0, 0.2, 0.12), X, Y, 0.075, 40, 320, 12, 0.022, 0.035, SILVER)
m.arc((0, 0.2, 0.12), X, Y, 0.045, 60, 300, 8, 0.012, 0.02, BLUE, glow=True)
m.box((0, 0.12, 0.12), (0.03, 0.06, 0.05), STEEL)
# 총신 아래 지느러미 (뒤로 휘는 초승달)
m.arc((0, -0.05, 0.5), Z, (0, -1, 0), 0.16, 30, 150, 8, 0.02, 0.03, ICE, taper=lambda t: 1 - abs(t - 0.5) * 1.2)
m.save('lunari_moon.txt', '만월 (저격총)')

# ===== 2. 절단 (낫) : 손잡이 위로 휘는 날 =====
m = Model()
m.box((0, 0, 0.05), (0.06, 0.06, 0.5), DARK)                 # 손잡이
for zz in (-0.12, 0.05, 0.22):
    m.box((0, 0, zz), (0.075, 0.075, 0.025), SILVER)
m.box((0, 0, -0.22), (0.08, 0.08, 0.05), SILVER)              # 끝 마개
m.box((0, 0, -0.26), (0.04, 0.04, 0.03), PINK, glow=True)
# 날 받침 (손잡이 끝)
m.box((0, 0.03, 0.33), (0.1, 0.12, 0.08), SILVER)
m.box((0, 0.05, 0.36), (0.04, 0.04, 0.04), PINK, glow=True)
# 초승달 날 : 손잡이 끝에서 위로 솟아 앞으로 휘어 내려옴
blade = lambda t: max(0.12, 1.0 - t * 0.85)                   # 뿌리가 두껍고 끝으로 갈수록 가늘게
C = (0, -0.08, 0.42)                                            # 날의 원 중심 (손잡이 끝 아래 앞)
m.arc(C, Z, Y, 0.45, 118, -28, 18, 0.12, 0.045, PEARL, taper=blade)       # 위로 솟아 앞으로 넘어가 아래로
m.arc(C, Z, Y, 0.38, 112, -20, 16, 0.035, 0.05, PINK, glow=True, taper=blade)
m.arc(C, Z, Y, 0.505, 115, -25, 16, 0.025, 0.035, ICE, taper=blade)
# 뒤쪽 작은 갈고리
m.arc((0, 0.12, 0.3), (0, 0, -1), Y, 0.12, -30, 70, 6, 0.04, 0.035, PEARL2, taper=lambda t: 1 - t * 0.8)
m.save('lunari_cut.txt', '절단 (낫)')

# ===== 3. 중력 (포) : 굵은 몸통 + 떠 있는 검은 구체 =====
m = Model()
m.box((0, -0.11, -0.02), (0.08, 0.2, 0.09), DARK, ax=X, ay=(0, 1, 0.3))      # 손잡이
m.box((0, 0.04, 0.12), (0.2, 0.18, 0.58), VIOLET)                            # 몸통
m.box((0, 0.04, 0.12), (0.22, 0.12, 0.5), PEARL)
m.box((0, 0.14, 0.05), (0.12, 0.05, 0.36), PEARL2)                            # 등 덮개
m.box((0, 0.04, -0.2), (0.16, 0.14, 0.1), SILVER)                             # 뒤 마개
for sx in (-1, 1):                                                           # 옆 지느러미
    m.box((sx * 0.13, 0.06, 0.05), (0.03, 0.12, 0.3), ICE, ax=(1, 0, 0), ay=(0, 1, -0.4))
# 총구 고리 (앞을 바라봄)
m.arc((0, 0.04, 0.44), X, Y, 0.17, 0, 360, 16, 0.045, 0.06, SILVER)
m.arc((0, 0.04, 0.45), X, Y, 0.12, 0, 360, 12, 0.02, 0.03, PURPLE, glow=True)
for sx, sy in ((1, 0), (-1, 0), (0, 1), (0, -1)):                            # 고리 받침대
    m.box((sx * 0.1, 0.04 + sy * 0.1, 0.4), (0.04, 0.04, 0.1), STEEL)
# 떠 있는 검은 구체 + 보라빛 테
m.ball((0, 0.04, 0.7), 0.13, BLACK)
m.arc((0, 0.04, 0.7), X, Y, 0.17, 0, 360, 16, 0.018, 0.02, PURPLE, glow=True)
m.arc((0, 0.04, 0.7), X, Z, 0.16, 0, 360, 16, 0.014, 0.016, PINK, glow=True)
m.save('lunari_grav.txt', '중력 (포)')

# ===== 4. 화염 (포) : 나팔 총구 + 푸른 불꽃 결정 =====
m = Model()
m.box((0, -0.11, -0.02), (0.07, 0.2, 0.08), DARK, ax=X, ay=(0, 1, 0.3))
m.box((0, 0.03, 0.12), (0.13, 0.13, 0.55), PEARL)
m.box((0, 0.1, 0.1), (0.08, 0.04, 0.42), ICE)
m.box((0, 0.03, -0.18), (0.1, 0.1, 0.12), SILVER)
m.box((0, 0.03, -0.25), (0.05, 0.05, 0.04), BLUE, glow=True)
# 몸통 옆 연료관 (빛)
for sx in (-1, 1):
    m.box((sx * 0.075, 0.0, 0.12), (0.025, 0.025, 0.4), BLUE, glow=True)
# 나팔 총구 : 앞으로 갈수록 넓어지는 고리 세 겹
for i, (zz, r) in enumerate(((0.42, 0.1), (0.52, 0.14), (0.62, 0.19))):
    m.arc((0, 0.03, zz), X, Y, r, 0, 360, 12 + i * 2, 0.035, 0.05, SILVER if i != 1 else PEARL)
# 불꽃 결정 (안쪽, 기울어진 길쭉한 상자)
for ang, length in ((0, 0.26), (60, 0.2), (130, 0.22), (200, 0.2), (280, 0.24)):
    a = math.radians(ang)
    dirv = (math.cos(a) * 0.35, math.sin(a) * 0.35, 1)
    # 결정의 긴 쪽 (상자 x 축) 을 앞쪽 바깥으로 벌어지는 방향으로
    m.box((math.cos(a) * 0.04, 0.03 + math.sin(a) * 0.04, 0.6), (length, 0.045, 0.045), DEEPBLUE, glow=True,
          ax=dirv, ay=(0, 1, 0) if abs(math.sin(a)) < 0.9 else (1, 0, 0))
m.box((0, 0.03, 0.58), (0.07, 0.07, 0.1), CYAN, glow=True)
m.save('lunari_fire.txt', '화염 (포)')

# ===== 5. 반월 (원반) : 가운데 달 + 휘어진 날 세 개 =====
for name, seg in (('lunari_half.txt', 10), ('lunari_half_lite.txt', 5)):
    m = Model()
    # 원반 면 = YZ 평면 (면에 수직 = X) — 코드에서 바닥과 나란히 눕힘
    m.ball((0, 0, 0), 0.07, CYAN, glow=True)
    m.arc((0, 0, 0), Y, Z, 0.12, 0, 360, seg + 4, 0.035, 0.05, SILVER)
    for k in range(3):
        base = k * 120
        # 고리에서 바깥으로 뻗었다가 휘어지는 날
        m.arc((0, 0, 0), Y, Z, 0.27, base + 10, base + 95, seg, 0.09, 0.03, PEARL, taper=lambda t: 1 - t * 0.85)
        m.arc((0, 0, 0), Y, Z, 0.33, base + 15, base + 100, seg, 0.02, 0.035, ICE, glow=False, taper=lambda t: 1 - t * 0.7)
        a = math.radians(base + 10)
        m.box((0, math.cos(a) * 0.17, math.sin(a) * 0.17), (0.04, 0.1, 0.05), STEEL, ax=(1, 0, 0), ay=(0, math.cos(a), math.sin(a)))
    m.save(name, '반월 (원반)')
