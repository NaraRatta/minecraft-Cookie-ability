"""
80번 납치범 카우보이 모델 만들기 (Claude, 2026-11-25)
사용법 : python -I cowboy_gen.py <z80 폴더 (데이터팩 4개를 푼 곳)> <models 폴더>
  - 리볼버 (Western_Revolver) : center 방식, 총구 +Z → +X 로 돌림 (권총들과 같게)
  - 레버 소총 (Old_West_Lever_Rifle) : corner 방식, 총구 +X 그대로 (2번 샷건 자리 모델)
  - 클래식 차 (Vintage_ModelT) : corner 방식, 몸통 + 바퀴 4개 (execute positioned 묶음), 앞 = +X
  - 채찍 손잡이 (Cowboy_Whip MODEL_INFO.json 의 handle 7조각) : 손잡이 → 줄 방향 = +Z. 줄은 플러그인이 그때그때 그림
출력 형식 = CubeModel.load : 모서리(px) 쿼터니언(xyzw) 크기(px) 블록 발광
"""
import json
import math
import os
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))


def run_conv(mode, out, desc, files):
    subprocess.run([sys.executable, '-I', os.path.join(HERE, 'display_to_cubes.py'), mode, out, desc] + files, check=True)


def qmul(a, b):
    ax, ay, az, aw = a
    bx, by, bz, bw = b
    return (aw * bx + ax * bw + ay * bz - az * by,
            aw * by - ax * bz + ay * bw + az * bx,
            aw * bz + ax * by - ay * bx + az * bw,
            aw * bw - ax * bx - ay * by - az * bz)


def rotate_y90(path):
    """모델 전체를 Y 축으로 +90도 : +Z → +X"""
    s = math.sqrt(0.5)
    qr = (0.0, s, 0.0, s)
    out = []
    for ln in open(path, encoding='utf-8'):
        if ln.startswith('#') or not ln.strip():
            out.append(ln.rstrip('\n'))
            continue
        v = ln.split()
        x, y, z = float(v[0]), float(v[1]), float(v[2])
        q = tuple(float(c) for c in v[3:7])
        nx, nz = z, -x
        nq = qmul(qr, q)
        out.append('%.4f %.4f %.4f %.5f %.5f %.5f %.5f %s %s %s %s %s' % (nx, y, nz, *nq, v[7], v[8], v[9], v[10], v[11]))
    open(path, 'w', encoding='utf-8').write('\n'.join(out) + '\n')


def whip_handle(info, out):
    d = json.load(open(info, encoding='utf-8'))
    rows = []
    for s in d['segments']:
        if s['group'] != 'handle':
            continue
        a, b, w = s['start'], s['end'], s['width_m']
        z0, z1 = min(a[2], b[2]), max(a[2], b[2])
        y = (a[1] + b[1]) / 2
        rows.append('%.4f %.4f %.4f 0 0 0 1 %.4f %.4f %.4f %s 0' % (
            -w / 2 * 16, (y - w / 2) * 16, z0 * 16, w * 16, w * 16, (z1 - z0) * 16, s['block'].upper()))
    # 손잡이 끝에서 늘어진 줄 (2026-11-25 추가) : 플러그인이 손잡이를 45도 세워 쥐므로 (rotX -45),
    # 모델 좌표의 '아래' = (0, -0.707, -0.707), '앞' = (0, -0.707, 0.707). 아래로 늘어지며 앞으로 살짝 휨
    down = (0.0, -0.7071, -0.7071)
    fwd = (0.0, -0.7071, 0.7071)
    tip = (0.0, -0.2, 0.3)
    n, length, size = 16, 22.0, 1.4
    for k in range(n):
        t = k / (n - 1)
        bow = math.sin(t * math.pi) * 3.5
        side = math.sin(t * math.pi * 2) * 1.2
        px = tip[0] + side
        py = tip[1] + down[1] * t * length + fwd[1] * bow
        pz = tip[2] + down[2] * t * length + fwd[2] * bow
        rows.append('%.4f %.4f %.4f 0 0 0 1 %.4f %.4f %.4f BROWN_CONCRETE 0' % (px - size / 2, py - size / 2, pz - size / 2, size, size, size))
    with open(out, 'w', encoding='utf-8') as f:
        f.write('# 카우보이 채찍 손잡이 + 늘어진 줄 (tools/cowboy_gen.py, Claude). 손잡이 끝 → 줄 = +Z, 단위 px\n')
        f.write('# 모서리 위치(xyz) 회전 쿼터니언(xyzw) 크기(xyz) 블록 발광(0/1)\n')
        f.write('\n'.join(rows) + '\n')
    print(out, len(rows), 'cubes')


def main():
    z, models = sys.argv[1], sys.argv[2]
    rev = os.path.join(models, 'cowboy_revolver.txt')
    run_conv('center', rev, '서부 리볼버 (총구 +X)', [os.path.join(z, 'Western_Revolver_Vanilla_26_3/data/revolver/function/spawn/east.mcfunction')])
    rotate_y90(rev)
    run_conv('corner', os.path.join(models, 'cowboy_rifle.txt'), '레버 소총 (총구 +X)',
             [os.path.join(z, 'Old_West_Lever_Rifle_Vanilla_26_3/data/lever_rifle/function/spawn/east.mcfunction')])
    sp = os.path.join(z, 'Vintage_ModelT_Vanilla_BlockDisplay_26_3/data/vintage_t/function/spawn')
    run_conv('corner', os.path.join(models, 'cowboy_car.txt'), '클래식 차 (앞 +X)',
             [os.path.join(sp, n + '.mcfunction') for n in ('body', 'front_left', 'front_right', 'rear_left', 'rear_right')])
    car = os.path.join(models, 'cowboy_car.txt')        # 램프 (진주빛 개구리불) 는 발광
    open(car, 'w', encoding='utf-8').write(open(car, encoding='utf-8').read().replace('PEARLESCENT_FROGLIGHT 0', 'PEARLESCENT_FROGLIGHT 1'))
    whip_handle(os.path.join(z, 'Cowboy_Whip_Vanilla_BlockDisplay_26_3/MODEL_INFO.json'), os.path.join(models, 'cowboy_whip.txt'))


if __name__ == '__main__':
    main()
