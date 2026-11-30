"""
79번 보급관 트럭 모델 꾸미기 (Claude, 2026-11-24)
사용법 : python -E -P truck_gen.py <truck_body_base.txt> <출력 odin_truck.txt>
  truck_body_base.txt = Armored_Troop_Truck 데이터팩의 몸체만 (display_to_cubes.py center 모드, 바퀴 X)

  · 파란 콘크리트 유리 → 유리 블록
  · 원래 바퀴 (얇은 판) 대신 둥근 바퀴 : 막대 4개를 45도씩 돌려 겹친 정8각형 + 휠 + 허브, 앞 1축 · 뒤 2축 (뒤는 두 겹)
  · 앞 유리 · 보닛 판 · 계기판 · 핸들의 옆으로 비틀린 회전을 반듯하게 (straighten), 운전석 천장 4px 높임 (cab_lift), 운전석 · 핸들을 가운데로 (center_driver)
  · 펜더, 그릴, 전조등 (발광), 후미등 (발광), 배기관, 연료 탱크, 발판, 흙받이, 짐칸 뒷문
좌표 : px (16 = 1블록), 앞 = -X, 위 = +Y, 오른쪽 = -Z. 크기 키우기는 플러그인에서 (TRUCK_SCALE)
"""
import math
import sys

REPLACE = {'LIGHT_BLUE_CONCRETE': 'GLASS'}
GLOW = {'YELLOW_CONCRETE'}
out = []


def box(x0, y0, z0, x1, y1, z1, mat, glow=0, rz=0.0, cx=None, cy=None):
    """축 정렬 상자 (rz = Z 축 회전 도, 가운데 (cx, cy) 기준)"""
    sx, sy, sz = x1 - x0, y1 - y0, z1 - z0
    if rz == 0:
        out.append((x0, y0, z0, (0, 0, 0, 1), (sx, sy, sz), mat, glow))
        return
    a = math.radians(rz)
    q = (0, 0, math.sin(a / 2), math.cos(a / 2))
    # 가운데를 축으로 돌림 : 모서리 = 가운데 + R × (-반크기)
    hx, hy = -sx / 2, -sy / 2
    rx = hx * math.cos(a) - hy * math.sin(a)
    ry = hx * math.sin(a) + hy * math.cos(a)
    cx = (x0 + x1) / 2 if cx is None else cx
    cy = (y0 + y1) / 2 if cy is None else cy
    out.append((cx + rx, cy + ry, z0, q, (sx, sy, sz), mat, glow))


def octagon(x, cy, R, z0, z1, mat):
    """정8각형 (안쪽 반지름 R) = 길이 2R · 폭 0.83R 막대 4개 (0 · 45 · 90 · 135도)"""
    w = 2 * R * math.tan(math.radians(22.5))
    for rz in (0, 45, 90, 135):
        box(x - R, cy - w / 2, z0, x + R, cy + w / 2, z1, mat, rz=rz, cx=x, cy=cy)


def wheel(x, z0, z1, r=7.5):
    """바퀴 하나 : 가운데 (x, r), z0~z1 두께. 8각형이라 아래 면이 땅에 평평하게 닿음"""
    octagon(x, r, r, z0, z1, 'BLACK_CONCRETE')
    outer = z1 if abs(z1) > abs(z0) else z0
    sign = 1 if outer > 0 else -1
    zz0, zz1 = sorted((outer - sign * 0.4, outer + sign * 0.3))
    octagon(x, r, r * 0.55, zz0, zz1, 'GRAY_CONCRETE')                       # 휠
    zh0, zh1 = sorted((outer, outer + sign * 0.7))
    octagon(x, r, r * 0.2, zh0, zh1, 'IRON_BLOCK')                           # 허브


CAB_X = (-32.5, -4.0)     # 운전석 칸 (앞 유리 ~ 뒤 벽) — 이 안의 큐브만
CAB_FROM, CAB_LIFT = 23.0, 4.0   # y 23px 위쪽을 4px 올림 (걸치는 큐브 = 창 · 기둥은 늘어남) = 운전석 천장 높이기 (보닛 · 계기판은 그대로)


def qrot(q, v):
    x, y, z, w = q
    vx, vy, vz = v
    tx, ty, tz = 2 * (y * vz - z * vy), 2 * (z * vx - x * vz), 2 * (x * vy - y * vx)
    return (vx + w * tx + (y * tz - z * ty), vy + w * ty + (z * tx - x * tz), vz + w * tz + (x * ty - y * tx))


def straighten(ln):
    """앞쪽 (x < 0) 에서 Y 축으로만 비틀린 큐브 (원본 데이터팩의 앞 유리 · 보닛 판 · 계기판 · 핸들) 를 반듯하게 — 가운데 그대로"""
    v = ln.split()
    q = [float(a) for a in v[3:7]]
    if abs(q[1]) < 1e-6 or abs(q[0]) + abs(q[2]) > 1e-6 or float(v[0]) > -10:
        return ln
    c = [float(a) for a in v[0:3]]
    size = [float(a) for a in v[7:10]]
    h = qrot(q, [a / 2 for a in size])
    center = [c[i] + h[i] for i in range(3)]
    v[0:3] = ['%.4f' % (center[i] - size[i] / 2) for i in range(3)]
    v[3:7] = ['0.00000', '0.00000', '0.00000', '1.00000']
    return ' '.join(v)


def center_driver(ln):
    """운전석 의자 · 등받이 (오른쪽 z -4 가운데) → 가운데 (z 0), 핸들도 가운데"""
    v = ln.split()
    if v[10] != 'BLACK_CONCRETE':
        return ln
    x0, y0, z0 = float(v[0]), float(v[1]), float(v[2])
    sx, sy, sz = float(v[7]), float(v[8]), float(v[9])
    if not (-28 <= x0 and x0 + sx <= -15 and -8 <= z0 and z0 + sz <= 0.5 and y0 >= 14 and y0 + sy <= 23):
        return ln
    if x0 >= -22:
        v[2] = '%.4f' % (z0 + 4.0)              # 의자 · 등받이
    elif x0 < -26:
        v[2] = '%.4f' % (-sz / 2)               # 핸들
    return ' '.join(v)


def cab_lift(ln):
    v = ln.split()
    x, y = float(v[0]), float(v[1])
    sx, sy = float(v[7]), float(v[8])
    q = [float(a) for a in v[3:7]]
    if abs(q[0]) + abs(q[1]) + abs(q[2]) > 1e-6:
        return ln                                   # 돌아간 큐브 (바퀴 등) 는 그대로
    if x < CAB_X[0] or x + sx > CAB_X[1]:
        return ln
    y0, y1 = y, y + sy
    n0 = y0 + (CAB_LIFT if y0 >= CAB_FROM else 0)
    n1 = y1 + (CAB_LIFT if y1 > CAB_FROM else 0)
    v[1] = '%.4f' % n0
    v[8] = '%.4f' % (n1 - n0)
    return ' '.join(v)


def main():
    src, dst = sys.argv[1], sys.argv[2]
    lines = []
    for ln in open(src, encoding='utf-8'):
        if ln.startswith('#') or not ln.strip():
            continue
        v = ln.split()
        if v[10] in REPLACE:
            v[10] = REPLACE[v[10]]
        if v[10] in GLOW:
            v[11] = '1'
        lines.append(' '.join(v))

    # ----- 바퀴 : 앞 1축, 뒤 2축 (두 겹) -----
    for side in (1, -1):
        z_in, z_out = 11.5 * side, 17.0 * side
        wheel(-24.8, *sorted((z_in, z_out)))
        for x in (17.0, 31.0):
            wheel(x, *sorted((z_in, z_out)))
            wheel(x, *sorted((6.0 * side, 11.3 * side)))       # 안쪽 겹바퀴
        # 축
    for x in (-24.8, 17.0, 31.0):
        box(x - 1.2, 6.3, -16.0, x + 1.2, 8.7, 16.0, 'POLISHED_BLACKSTONE')

    # ----- 펜더 (바퀴 위 덮개) -----
    for side in (1, -1):
        z0, z1 = sorted((10.5 * side, 17.8 * side))
        box(-34.0, 16.2, z0, -15.6, 17.4, z1, 'GRAY_CONCRETE')                 # 앞 펜더 윗면
        box(-34.0, 12.4, z0, -32.8, 16.2, z1, 'GRAY_CONCRETE')                 # 앞쪽 내림
        box(8.0, 16.2, z0, 40.0, 17.4, z1, 'GRAY_CONCRETE')                    # 뒤 펜더
        box(38.8, 9.0, z0, 40.0, 16.2, z1, 'BLACK_CONCRETE')                   # 흙받이
        box(-14.8, 4.0, z0, -13.8, 13.0, z1, 'BLACK_CONCRETE')                 # 앞바퀴 흙받이

    # ----- 앞 : 그릴 · 전조등 · 범퍼 -----
    box(-38.9, 11.6, -7.5, -38.2, 17.2, 7.5, 'BLACK_CONCRETE')
    for y in (12.6, 14.1, 15.6):
        box(-39.3, y, -7.0, -38.8, y + 0.7, 7.0, 'LIGHT_GRAY_CONCRETE')
    for side in (1, -1):
        z0, z1 = sorted((8.4 * side, 12.6 * side))
        box(-39.6, 12.0, z0, -37.6, 16.2, z1, 'GRAY_CONCRETE')                 # 전조등 틀
        z0, z1 = sorted((9.0 * side, 12.0 * side))
        box(-40.0, 12.6, z0, -39.4, 15.6, z1, 'SHROOMLIGHT', 1)                # 전조등
    box(-44.0, 7.2, -15.5, -41.6, 10.4, 15.5, 'POLISHED_BLACKSTONE')           # 큰 범퍼

    # ----- 뒤 : 후미등 · 짐칸 뒷문 -----
    for side in (1, -1):
        z0, z1 = sorted((10.5 * side, 13.5 * side))
        box(41.4, 10.8, z0, 42.0, 12.6, z1, 'RED_CONCRETE', 1)
    box(38.4, 17.2, -12.8, 39.6, 22.6, 12.8, 'GRAY_CONCRETE')                  # 뒷문
    for z in (-6.0, 0.0, 6.0):
        box(39.6, 17.6, z - 0.4, 40.0, 22.2, z + 0.4, 'BLACK_CONCRETE')        # 뒷문 무늬

    # ----- 옆 : 배기관 · 연료 탱크 · 발판 -----
    box(-6.4, 14.0, -16.4, -4.8, 36.0, -14.8, 'GRAY_CONCRETE')                 # 배기관 (오른쪽, 캡 뒤)
    box(-6.8, 36.0, -16.8, -4.4, 37.0, -14.4, 'BLACK_CONCRETE')
    box(-12.0, 6.4, 13.4, -2.0, 11.4, 17.4, 'LIGHT_GRAY_CONCRETE')             # 연료 탱크 (왼쪽)
    box(-11.0, 6.0, 13.2, -10.2, 11.8, 17.6, 'BLACK_CONCRETE')
    box(-4.0, 6.0, 13.2, -3.2, 11.8, 17.6, 'BLACK_CONCRETE')
    box(-24.0, 7.4, -17.6, -14.8, 8.4, -13.6, 'POLISHED_BLACKSTONE')           # 운전석 발판 (오른쪽)
    box(-24.0, 7.4, 13.6, -14.8, 8.4, 17.6, 'POLISHED_BLACKSTONE')

    # ----- 지붕 경광등 (작게) -----
    box(-22.0, 28.6, -1.2, -19.6, 30.0, 1.2, 'ORANGE_STAINED_GLASS', 1)

    for (x, y, z, q, s, mat, glow) in out:
        lines.append('%.4f %.4f %.4f %.5f %.5f %.5f %.5f %.4f %.4f %.4f %s %d' % (x, y, z, *q, *s, mat, glow))
    lines = [cab_lift(center_driver(straighten(ln))) for ln in lines]
    with open(dst, 'w', encoding='utf-8') as f:
        f.write('# 79번 보급관 트럭 — Armored_Troop_Truck 몸체 + tools/truck_gen.py 꾸밈 (Claude). 한 줄 = 큐브 하나, 단위 px (16 = 1블록), Y 위, 앞 -X\n')
        f.write('# 모서리 위치(xyz) 회전 쿼터니언(xyzw) 크기(xyz) 블록 발광(0/1)\n')
        f.write('\n'.join(lines) + '\n')
    print(dst, len(lines), 'cubes')


if __name__ == '__main__':
    main()
