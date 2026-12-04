# -*- coding: utf-8 -*-
"""
96 대머리 '횃불' 무기 (사용자 제공 Ashwake) 를 Auric 리소스팩에 합침 + 불꽃이 움직이게 (2026-12-04)

원본 불꽃 = 큐브 16개 (원소 49~64) 위치 고정, 텍스처 애니메이션은 색만 바뀜 → 불꽃 모양이 안 움직임.
→ 불꽃 큐브를 흔들고 · 늘린 모델 VARIANTS 벌을 만들고, 아이템 정의를 range_dispatch (minecraft:time, source random, wobble)
  로 바꿔 클라이언트가 틱마다 무작위로 (부드럽게) 고르게 함. 서버는 아무것도 안 보냄.

사용 : python -I ashwake_rp.py <기존 팩.zip> <Ashwake_Resource 를 푼 폴더> <새 팩.zip>
"""
import json
import math
import os
import sys
import zipfile

FLAME = range(49, 65)       # 불꽃 큐브 번호
BASE_Y = 19.28              # 불꽃 밑 (여기서 위로 갈수록 크게 흔들림)
Y_MAX = 31.9                # 모델 좌표 한계 32 안
VARIANTS = 6
# (위아래 늘림, x 기울기, z 기울기, 작은 불씨 위로) — 한 벌씩
SHAPES = [
    (1.00, 0.00, 0.00, 0.0),
    (1.10, 0.06, -0.03, 0.6),
    (0.93, -0.05, 0.04, -0.3),
    (1.16, -0.03, -0.06, 1.0),
    (0.97, 0.07, 0.05, 0.2),
    (1.06, -0.07, 0.02, 0.8),
]


def variant(model, k):
    sy, kx, kz, ember = SHAPES[k]
    m = json.loads(json.dumps(model))
    for i in FLAME:
        e = m['elements'][i]
        f, t = e['from'], e['to']
        small = (t[0] - f[0]) * (t[1] - f[1]) * (t[2] - f[2]) < 1.0       # 작은 불씨
        cy = (f[1] + t[1]) / 2
        h = max(0.0, cy - BASE_Y)
        new_cy = BASE_Y + h * sy + (ember if small else 0)
        half = (t[1] - f[1]) / 2 * (sy if not small else 1)
        dx, dz = kx * h, kz * h
        e['from'] = [round(f[0] + dx, 3), round(new_cy - half, 3), round(f[2] + dz, 3)]
        e['to'] = [round(t[0] + dx, 3), round(new_cy + half, 3), round(t[2] + dz, 3)]
    # 모델 좌표는 -16 ~ 32 까지만 (넘으면 모델을 못 읽어 보라 · 검정 큐브가 됨, 2026-12-04 v52 버그) → 넘으면 불꽃 높이를 줄임
    top = max(m['elements'][i]['to'][1] for i in FLAME)
    if top > Y_MAX:
        k = (Y_MAX - BASE_Y) / (top - BASE_Y)
        for i in FLAME:
            e = m['elements'][i]
            e['from'][1] = round(BASE_Y + (e['from'][1] - BASE_Y) * k, 3)
            e['to'][1] = round(BASE_Y + (e['to'][1] - BASE_Y) * k, 3)
    for e in m['elements']:
        for v in e['from'] + e['to']:
            assert -16 <= v <= 32, (k, e)
    return m


def main():
    src, add, dst = sys.argv[1:4]
    base = os.path.join(add, 'assets', 'ashwake')
    model = json.load(open(os.path.join(base, 'models', 'item', 'torch_staff.json'), encoding='utf-8'))
    files = {}
    for root, _, fs in os.walk(base):
        for fn in fs:
            p = os.path.join(root, fn)
            files[os.path.relpath(p, add).replace(os.sep, '/')] = open(p, 'rb').read()
    for k in range(VARIANTS):
        files[f'assets/ashwake/models/item/torch_staff_f{k}.json'] = json.dumps(variant(model, k), ensure_ascii=False).encode('utf-8')
    entries = [{'threshold': k / VARIANTS, 'model': {'type': 'minecraft:model', 'model': f'ashwake:item/torch_staff_f{k}'}}
               for k in range(VARIANTS)]
    files['assets/ashwake/items/torch_staff.json'] = json.dumps({
        'model': {'type': 'minecraft:range_dispatch', 'property': 'minecraft:time', 'source': 'random', 'wobble': True,
                  'entries': entries,
                  'fallback': {'type': 'minecraft:model', 'model': 'ashwake:item/torch_staff'}}
    }, indent=2).encode('utf-8')
    with zipfile.ZipFile(src) as zi, zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED) as zo:
        for it in zi.infolist():
            if it.filename.startswith('assets/ashwake/'):
                continue
            zo.writestr(it, zi.read(it.filename))
        for name, data in sorted(files.items()):
            zo.writestr(name, data)
    print('ashwake files', len(files))


if __name__ == '__main__':
    main()
