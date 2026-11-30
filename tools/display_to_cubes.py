"""
block_display 데이터팩 (summon 줄) → CubeModel txt (Claude, 2026-11-24)
사용법 : python -E -P display_to_cubes.py <mode> <출력.txt> <설명> <mcfunction> [mcfunction ...]
  mode = corner : translation 이 큐브 모서리 (마인크래프트 원래 뜻)
         center : translation 이 큐브 가운데 (생성기가 가운데로 적은 데이터팩 — 미리보기 그림과 맞춰 보고 고를 것)
출력 : 모서리(px) 쿼터니언(xyzw) 크기(px) 블록 발광 — CubeModel.load 형식 (16px = 1블록)
"""
import math
import re
import sys

LINE = re.compile(r'(?:Name|id):"minecraft:([a-z_]+)".*?translation:\[([^\]]*)\],left_rotation:\[([^\]]*)\],scale:\[([^\]]*)\]')
POS = re.compile(r'execute positioned ~([-0-9.]*) ~([-0-9.]*) ~([-0-9.]*)')   # 바퀴 등 따로 놓은 묶음 (2026-11-25)


def fl(s):
    return [float(x.strip().rstrip('f')) for x in s.split(',')]


def qrot(q, v):
    x, y, z, w = q
    vx, vy, vz = v
    tx = 2 * (y * vz - z * vy)
    ty = 2 * (z * vx - x * vz)
    tz = 2 * (x * vy - y * vx)
    return (vx + w * tx + (y * tz - z * ty), vy + w * ty + (z * tx - x * tz), vz + w * tz + (x * ty - y * tx))


def main():
    mode, out, desc = sys.argv[1], sys.argv[2], sys.argv[3]
    rows = []
    for path in sys.argv[4:]:
        for ln in open(path, encoding='utf-8'):
            m = LINE.search(ln)
            if not m:
                continue
            t, q, s = fl(m.group(2)), fl(m.group(3)), fl(m.group(4))
            pm = POS.search(ln)
            if pm:
                t = [t[i] + float(pm.group(i + 1) or 0) for i in range(3)]
            n = math.sqrt(sum(c * c for c in q)) or 1
            q = [c / n for c in q]
            if mode == 'center':
                h = qrot(q, [c / 2 for c in s])
                t = [t[i] - h[i] for i in range(3)]
            glow = 1 if ('glow' in ln or m.group(1) in ('sea_lantern', 'glowstone', 'shroomlight')) else 0
            rows.append('%.4f %.4f %.4f %.5f %.5f %.5f %.5f %.4f %.4f %.4f %s %d' % (
                t[0] * 16, t[1] * 16, t[2] * 16, *q, s[0] * 16, s[1] * 16, s[2] * 16, m.group(1).upper(), glow))
    with open(out, 'w', encoding='utf-8') as f:
        f.write('# ' + desc + ' (tools/display_to_cubes.py, mode=' + mode + ', Claude). 한 줄 = 큐브 하나, 단위 px (16 = 1블록), Y 위\n')
        f.write('# 모서리 위치(xyz) 회전 쿼터니언(xyzw) 크기(xyz) 블록 발광(0/1)\n')
        f.write('\n'.join(rows) + '\n')
    print(out, len(rows), 'cubes')


if __name__ == '__main__':
    main()
