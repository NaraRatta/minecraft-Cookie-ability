"""
79번 보급관 트럭 위 오딘 포탑 모델 (Claude, 2026-11-24)
사용법 : python -E -P turret_gen.py <odin_mg.txt> <출력 odin_turret.txt>
  손에 드는 오딘 (총구 -X, 손잡이 x72 y6) 에 포탑 부품을 더함 — 좌표는 오딘과 같아서 손잡이 · pivot 그대로 씀
  · 방탄 방패 (총열 구멍 · 관측 틈 · 양옆으로 꺾인 날개, 위 테두리에 빨간 발광 줄)
  · 큰 탄통 (올리브) + 탄띠, 조준경, 총구 소염기 링
"""
import math
import sys

out = []


def add(corner, q, size, mat, glow=0):
    out.append((*corner, *q, *size, mat, glow))


def box(x0, y0, z0, x1, y1, z1, mat, glow=0):
    add((x0, y0, z0), (0, 0, 0, 1), (x1 - x0, y1 - y0, z1 - z0), mat, glow)


def ybox(px, pz, deg, length, y0, y1, thick, mat):
    """(px, pz) 에서 시작해 Y 축으로 deg 만큼 돌린 판 (로컬 +X 로 length, +Z 로 thick)"""
    a = math.radians(deg)
    q = (0, math.sin(a / 2), 0, math.cos(a / 2))
    add((px, y0, pz), q, (length, y1 - y0, thick), mat)


def main():
    src, dst = sys.argv[1], sys.argv[2]
    lines = [ln.strip() for ln in open(src, encoding='utf-8') if ln.strip() and not ln.startswith('#')]

    S = 'POLISHED_DEEPSLATE'
    # ----- 방패 (x 44~45.6) : 총열 (y 9~18, z ±3) 자리만 비움 -----
    box(44.0, -4.0, -16.0, 45.6, 8.6, 16.0, S)
    box(44.0, 18.4, -16.0, 45.6, 30.0, 16.0, S)
    box(44.0, 8.6, -16.0, 45.6, 18.4, -3.2, S)
    box(44.0, 8.6, 3.2, 45.6, 18.4, 16.0, S)
    box(43.4, 22.0, -7.0, 44.0, 23.4, 7.0, 'BLACK_CONCRETE')            # 관측 틈
    box(43.6, 29.0, -16.4, 46.0, 30.6, 16.4, 'BLACK_CONCRETE')           # 위 테두리
    box(43.4, 29.4, -12.0, 43.8, 30.2, 12.0, 'RED_CONCRETE', 1)          # 빨간 발광 줄
    box(43.6, -4.6, -16.4, 46.0, -3.0, 16.4, 'BLACK_CONCRETE')           # 아래 테두리
    # 날개 : 방패 양끝에서 뒤 (+X) 로 35도 꺾임
    ybox(45.6, 16.0, -35, 11.0, -3.0, 28.0, 1.6, S)
    ybox(45.6, -16.0 - 1.6, 35, 11.0, -3.0, 28.0, 1.6, S)
    # ----- 탄통 (왼쪽 +Z) + 탄띠 -----
    box(56.0, -6.0, 5.0, 72.0, 8.0, 14.0, 'GREEN_TERRACOTTA')
    box(55.6, 8.0, 4.6, 72.4, 9.4, 14.4, 'BLACK_CONCRETE')
    box(62.0, 9.4, 8.0, 66.0, 10.4, 11.0, 'GRAY_CONCRETE')               # 손잡이
    for i in range(4):
        box(66.0 + i * 1.6, 9.4 + i * 1.3, 3.4 - i * 0.5, 67.4 + i * 1.6, 11.0 + i * 1.3, 5.2 - i * 0.5, 'YELLOW_CONCRETE')
    # ----- 조준경 -----
    box(60.0, 20.0, -1.4, 80.0, 23.0, 1.4, 'BLACK_CONCRETE')
    box(59.4, 20.4, -1.0, 60.0, 22.6, 1.0, 'LIGHT_BLUE_STAINED_GLASS', 1)
    box(64.0, 18.0, -0.8, 66.0, 20.0, 0.8, 'GRAY_CONCRETE')
    box(74.0, 18.0, -0.8, 76.0, 20.0, 0.8, 'GRAY_CONCRETE')
    # ----- 총구 소염기 링 · 총열 덮개 -----
    box(-21.0, 12.2, -2.2, -19.0, 17.8, 2.2, 'POLISHED_BLACKSTONE')
    box(-6.0, 12.0, -2.0, 18.0, 13.0, 2.0, 'GRAY_CONCRETE')

    for r in out:
        lines.append('%.4f %.4f %.4f %.5f %.5f %.5f %.5f %.4f %.4f %.4f %s %d' % r)
    with open(dst, 'w', encoding='utf-8') as f:
        f.write('# 79번 트럭 포탑 오딘 — odin_mg + 방패 · 탄통 · 조준경 (tools/turret_gen.py, Claude). 한 줄 = 큐브 하나, 단위 px, 총구 -X\n')
        f.write('# 모서리 위치(xyz) 회전 쿼터니언(xyzw) 크기(xyz) 블록 발광(0/1)\n')
        f.write('\n'.join(lines) + '\n')
    print(dst, len(lines), 'cubes')


if __name__ == '__main__':
    main()
