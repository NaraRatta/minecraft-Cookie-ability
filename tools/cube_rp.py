"""
큐브 모델 (resources/models/*.txt) 을 리소스팩 모델 하나로 묶음 → 블록 디스플레이 수백 개 대신 아이템 디스플레이 하나 (79 보급관 최적화, 2026-12-28)

  python -I tools/cube_rp.py <원래 팩.zip> <결과.zip> <모델 이름[:따로 둘 블록]> ...
    예) odin_truck odin_turret odin_mg odin_trap_open:IRON_BLOCK

- txt 맨 위에 "# pack 네임스페이스:이름 cx cy cz k [따로 둘 블록]" 한 줄을 적음. CubeModel 이 이 줄을 보면 팩 모델로 그림 (줄을 지우면 예전 방식)
  모델 px = (원래 px - c) * k + 8. 따로 둘 블록 = 게임 중에 블록이 바뀌는 큐브 (블록 디스플레이로 남김)
- 모델이나 배율이 바뀌면 다시 돌리고 팩도 새로 올릴 것
"""
import json
import math
import sys
import zipfile

NS = 'cookie_cubes'
DIR = 'src/main/resources/models/'
SPECIAL = {}                                   # 블록 이름 != 텍스처 이름 인 것


def mat3(q):
    x, y, z, w = q
    return [[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
            [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
            [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]]


def euler(m):
    """R = Rz · Ry · Rx (게임의 rotationZYX) 가 되는 x · y · z 도"""
    s = max(-1, min(1, -m[2][0]))
    if abs(s) > 0.99999:
        return [math.degrees(math.atan2(-m[1][2] * 1, m[1][1])), math.degrees(math.asin(s)), 0.0]
    return [math.degrees(math.atan2(m[2][1], m[2][2])), math.degrees(math.asin(s)), math.degrees(math.atan2(m[1][0], m[0][0]))]


def back(e):
    a, b, c = (math.radians(v) for v in e)
    rx = [[1, 0, 0], [0, math.cos(a), -math.sin(a)], [0, math.sin(a), math.cos(a)]]
    ry = [[math.cos(b), 0, math.sin(b)], [0, 1, 0], [-math.sin(b), 0, math.cos(b)]]
    rz = [[math.cos(c), -math.sin(c), 0], [math.sin(c), math.cos(c), 0], [0, 0, 1]]
    mm = lambda p, q: [[sum(p[i][k] * q[k][j] for k in range(3)) for j in range(3)] for i in range(3)]
    return mm(rz, mm(ry, rx))


def convert(name, keep):
    path = DIR + name + '.txt'
    raw = open(path, 'rb').read().decode('utf-8')
    nl = '\r\n' if '\r\n' in raw else '\n'
    lines = [l for l in raw.replace('\r\n', '\n').split('\n') if not l.startswith('# pack ')]
    cubes = []
    for l in lines:
        t = l.split()
        if not t or l.startswith('#') or t[10] == keep:
            continue
        cubes.append(([float(v) for v in t[:3]], [float(v) for v in t[3:7]], [float(v) for v in t[7:10]], t[10], t[11] == '1'))
    # 게임은 from · to 를 -16 ~ 32 로 제한 → 돌리기 전 상자가 다 들어가게 줄임
    lo = [min(c[0][i] for c in cubes) for i in range(3)]
    hi = [max(c[0][i] + c[2][i] for c in cubes) for i in range(3)]
    mid = [round((lo[i] + hi[i]) / 2, 3) for i in range(3)]
    k = round(min(1.0, 23.5 / max(max(c[0][i] + c[2][i] - mid[i], mid[i] - c[0][i]) for c in cubes for i in range(3))), 4)
    tex, els = {}, []
    for corner, q, size, block, glow in cubes:
        low = SPECIAL.get(block, block.lower())
        tex[low] = 'minecraft:block/' + low
        a = [round((corner[i] - mid[i]) * k + 8, 4) for i in range(3)]
        b = [round((corner[i] + size[i] - mid[i]) * k + 8, 4) for i in range(3)]
        assert min(a + b) >= -16 and max(a + b) <= 32
        e = {'from': a, 'to': b, 'faces': {f: {'uv': [0, 0, 16, 16], 'texture': '#' + low} for f in ('north', 'south', 'west', 'east', 'up', 'down')}}
        if max(abs(v) for v in q[:3]) > 1e-5:
            m = mat3(q)
            r = euler(m)
            n = back(r)
            assert max(abs(m[i][j] - n[i][j]) for i in range(3) for j in range(3)) < 2e-3, (name, q, r)
            e['rotation'] = {'x': round(r[0], 4), 'y': round(r[1], 4), 'z': round(r[2], 4), 'origin': a}
        if glow:
            e['light_emission'] = 15
        els.append(e)
    tex['particle'] = els and next(iter(tex.values()))
    head = '# pack %s:%s %s %s %s %s%s' % (NS, name, *mid, k, ' ' + keep if keep else '')
    open(path, 'wb').write(nl.join([head] + lines).encode('utf-8'))
    print(head, len(els))
    j = lambda o: json.dumps(o, separators=(',', ':')).encode()
    return {'assets/%s/models/item/%s.json' % (NS, name): j({'textures': tex, 'elements': els}),
            'assets/%s/items/%s.json' % (NS, name): j({'model': {'type': 'minecraft:model', 'model': '%s:item/%s' % (NS, name)}})}


if __name__ == '__main__':
    src, dst = sys.argv[1:3]
    add = {}
    for a in sys.argv[3:]:
        n, _, keep = a.partition(':')
        add.update(convert(n, keep))
    with zipfile.ZipFile(src) as z, zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as o:
        for i in z.infolist():
            if i.filename not in add:
                o.writestr(i, z.read(i), zipfile.ZIP_DEFLATED, 9)
        for n in sorted(add):
            i = zipfile.ZipInfo(n, (2026, 12, 28, 0, 0, 0))
            o.writestr(i, add[n], zipfile.ZIP_DEFLATED, 9)
