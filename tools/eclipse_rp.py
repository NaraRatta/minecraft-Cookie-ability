# -*- coding: utf-8 -*-
"""Eclipse 모델 묶음 (사용자 제공, 26.3 용) 을 서버 리소스팩에 합침 (Claude, 2026-12-28, 107 의심돼)
python -I tools/eclipse_rp.py <원래 팩.zip> <푼 Eclipse_Art 폴더> <결과.zip> <푼 Helios_Art 폴더>
- Helios (108 왼손 개틀링, 사용자 제공) : 우클릭 대신 플러그인이 spin_0 ~ 5 를 바꿔 총열을 돌리므로 그만큼 items 를 만듦
- pack.mcmeta 범위를 26.4 (104.0) 까지 넓힘
- iris (리볼버) : 원본은 1인칭에서 총구가 나를 향하고 3인칭은 위아래가 뒤집힘 → 왼손에 쥔 모습을 다시 계산. iris_kick1 · 2 = 쏠 때 튀는 모습
- 손에 든 모델이 바뀔 때 손이 내려갔다 올라오지 않게 hand_animation_on_swap = false
- chain = 사슬검 (tether) 에서 자루와 칼날을 뺀 사슬만 (108, 끝에 검을 따로 붙임)
- ember_cut = cut 을 불꽃색으로 (108)
- cut (참격) : 모델에 박힌 -29도를 뺌 (플러그인이 타마다 기울임). jointed (편집용) 는 안 넣음
"""
import io, json, math, os, sys, zipfile

import numpy as np
from PIL import Image


def rot(ax, deg):
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    return {'y': [[c, 0, s], [0, 1, 0], [-s, 0, c]], 'z': [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[ax]


def mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def left(ry, rz, scale, grip, at):
    """왼손 : 모델의 grip (px) 이 at (px, 손 기준) 에 오게. 왼손은 게임이 y · z 회전과 x 이동의 부호를 뒤집으므로 반대로 적음"""
    r = mul(rot('y', ry), rot('z', rz))
    d = [sum(r[i][k] * (grip[k] - 8) * scale for k in range(3)) for i in range(3)]
    t = [at[i] - d[i] for i in range(3)]
    return {'rotation': [0, -ry, -rz], 'translation': [round(-t[0], 3), round(t[1], 3), round(t[2], 3)], 'scale': [scale] * 3}


GRIP = (-1, 5, 8)
FIRST, THIRD = (0.5, (1.5, 1.2, 1.5)), (0.62, (0, -0.6, 0.0))


def gun(kick):
    return {'firstperson_lefthand': left(90 - 4, 4 + kick, FIRST[0], GRIP, FIRST[1]),
            'thirdperson_lefthand': left(90, 90 + kick, THIRD[0], GRIP, THIRD[1])}


def sword(tilt, scale, at, grip=(3.25, 8, 8)):
    """오른손 1인칭 : 날 (+X) 이 위로, tilt 도 앞으로 기움"""
    r = mul(rot('y', -90), rot('z', 90 + tilt))
    d = [sum(r[i][k] * (grip[k] - 8) * scale for k in range(3)) for i in range(3)]
    return {'rotation': [0, -90, 90 + tilt], 'translation': [round(at[i] - d[i], 3) for i in range(3)], 'scale': [scale] * 3}


def build(art):
    add = {}
    base = os.path.join(art, 'assets')
    for d, _, fs in os.walk(base):
        for f in fs:
            p = os.path.relpath(os.path.join(d, f), art).replace(os.sep, '/')
            if f != 'jointed.json':
                add[p] = open(os.path.join(d, f), 'rb').read()
    dump = lambda o: json.dumps(o, separators=(',', ':')).encode()
    item = lambda n: 'assets/eclipse/items/%s.json' % n
    model = lambda n: 'assets/eclipse/models/item/%s.json' % n
    m = json.loads(add[model('iris')])
    m['display'].update(gun(0))
    add[model('iris')] = dump(m)
    for n in ('vesper', 'sol'):
        m = json.loads(add[model(n)])
        m['display']['firstperson_righthand'] = sword(22, 0.42, (0.4, 2.0, 0.5), (-6.5, 8, 8))
        add[model(n)] = dump(m)
    m = json.loads(add[model('tether')])
    assert len(m['elements']) == 164
    m['elements'] = m['elements'][26:125]                     # 0~25 자루, 26~124 고리 18개, 125~ 칼날
    m.pop('display', None)
    add[model('chain')] = dump(m)
    add[item('chain')] = dump({'model': {'type': 'minecraft:model', 'model': 'eclipse:item/chain'}})
    m = json.loads(add[model('rift')])
    m['display']['firstperson_righthand'] = sword(22, 0.52, (0.4, 2.2, 0.5))
    add[model('rift')] = dump(m)
    for i, k in ((1, 14), (2, 28)):
        add[model('iris_kick%d' % i)] = dump({'parent': 'eclipse:item/iris', 'gui_light': 'front', 'display': gun(k)})
    for n in ('iris', 'iris_kick1', 'iris_kick2', 'rift', 'sol', 'vesper', 'tether'):
        add[item(n)] = dump({'hand_animation_on_swap': False, 'model': {'type': 'minecraft:model', 'model': 'eclipse:item/' + n}})
    add[item('none')] = dump({'hand_animation_on_swap': False, 'model': {'type': 'minecraft:empty'}})
    for i in range(11):
        m = json.loads(add[model('cut_%02d' % i)])
        for e in m['elements']:
            e.pop('rotation', None)
        add[model('cut_%02d' % i)] = dump(m)
        a = np.array(Image.open(io.BytesIO(add['assets/eclipse/textures/item/cut_%02d.png' % i])).convert('RGBA')).astype(float)
        red, green, blue = a[..., 0].copy(), a[..., 1].copy(), a[..., 2].copy()
        a[..., 0], a[..., 1], a[..., 2] = blue, green * 0.95 + red * 0.05, green * 0.6
        buf = io.BytesIO()
        Image.fromarray(a.clip(0, 255).astype(np.uint8)).save(buf, 'PNG', optimize=True)
        n = 'ember_cut_%02d' % i
        add['assets/eclipse/textures/item/%s.png' % n] = buf.getvalue()
        m['textures'] = {k: 'eclipse:item/' + n for k in m['textures']}
        add[model(n)] = dump(m)
        add[item(n)] = dump({'model': {'type': 'minecraft:model', 'model': 'eclipse:item/' + n}})
    return add


# 개틀링 : aurora = 평소 (총구를 아래로), spin_0 ~ 5 = 쏠 때 (플러그인이 장전된 석궁을 쥐여 주므로 석궁 자세 = 팔을 앞으로 든 상태 기준)
BIG = (-2.6, 5, 8)


def big(aim):
    return {'firstperson_lefthand': left(*((90 - 5, 3) if aim else (90 - 14, -34)), 0.5, BIG, (1.5, 1.2, 1.0) if aim else (0.5, 1.6, -1.0)),
            'thirdperson_lefthand': left(*((90 + 17, 6) if aim else (90, 90 - 58)), 0.6, BIG, (0, 0.5, -0.6) if aim else (0, -0.3, 0))}


def gatling(art):
    add = {}
    for d, _, fs in os.walk(os.path.join(art, 'assets')):
        for f in fs:
            p = os.path.join(d, f)
            add[os.path.relpath(p, art).replace(os.sep, '/')] = open(p, 'rb').read()
    for n in ('aurora', 'spin_0', 'spin_1', 'spin_2', 'spin_3', 'spin_4', 'spin_5'):
        add['assets/helios/items/%s.json' % n] = json.dumps(
            {'hand_animation_on_swap': False, 'model': {'type': 'minecraft:model', 'model': 'helios:item/' + n}}, separators=(',', ':')).encode()
        p = 'assets/helios/models/item/%s.json' % n
        m = json.loads(add[p])
        m['display'].update(big(n != 'aurora'))
        add[p] = json.dumps(m, separators=(',', ':')).encode()
    return add


if __name__ == '__main__':
    src, art, dst, helios = sys.argv[1:5]
    add = {**build(art), **gatling(helios)}
    with zipfile.ZipFile(src) as a, zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as b:
        for i in a.infolist():
            if i.filename.startswith(('assets/eclipse/', 'assets/helios/')):
                continue
            data = a.read(i)
            if i.filename == 'pack.mcmeta':
                mc = json.loads(data)
                mc['pack']['max_format'] = [104, 0]
                data = json.dumps(mc, ensure_ascii=False).encode()
            b.writestr(i, data, zipfile.ZIP_DEFLATED)
        for p in sorted(add):
            b.writestr(zipfile.ZipInfo(p, (2026, 12, 28, 0, 0, 0)), add[p], zipfile.ZIP_DEFLATED)
    print(len(add), 'files', os.path.getsize(dst))
