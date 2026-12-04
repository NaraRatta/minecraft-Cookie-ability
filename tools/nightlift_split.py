# -*- coding: utf-8 -*-
"""
97 워커 헬기 (사용자 제공 Nightlift) : 로터가 돌게 모델을 셋으로 나눔 (2026-12-04)
  nightlift:helicopter_body  = 로터 빼고 전부
  nightlift:rotor_upper / rotor_lower = Blockbench 그룹 "Upper rotor" · "Lower rotor" 큐브만
Blockbench 원본의 큐브 순서 = 모델 JSON 큐브 순서 (183개, 처음 · 끝 좌표로 확인). 로터 축 (x, z 픽셀) 도 출력 → Ability97 의 ROTOR_AXIS_PX

사용 : python -I nightlift_split.py <기존 팩.zip> <Nightlift.bbmodel> <새 팩.zip>
"""
import json
import sys
import zipfile

MODEL = 'assets/nightlift/models/item/helicopter.json'


def group_uuids(outliner, name_part):
    out = []

    def walk(nodes, inside):
        for n in nodes:
            if isinstance(n, dict):
                walk(n.get('children', []), inside or name_part in n.get('name', ''))
            elif inside:
                out.append(n)
    walk(outliner, False)
    return set(out)


def main():
    src, bb_path, dst = sys.argv[1:4]
    bb = json.load(open(bb_path, encoding='utf-8'))
    with zipfile.ZipFile(src) as zi:
        model = json.loads(zi.read(MODEL).decode('utf-8'))
        items = {it.filename: zi.read(it.filename) for it in zi.infolist()}
    els = model['elements']
    assert len(els) == len(bb['elements'])
    idx = {e['uuid']: i for i, e in enumerate(bb['elements'])}
    upper = sorted(idx[u] for u in group_uuids(bb['outliner'], 'Upper rotor'))
    lower = sorted(idx[u] for u in group_uuids(bb['outliner'], 'Lower rotor'))
    rotor = set(upper) | set(lower)

    def sub(ids):
        m = {k: v for k, v in model.items() if k != 'elements'}
        m['elements'] = [els[i] for i in ids]
        return json.dumps(m, ensure_ascii=False).encode('utf-8')

    body_ids = [i for i in range(len(els)) if i not in rotor]
    rs = [els[i] for i in rotor]
    cx = (min(e['from'][0] for e in rs) + max(e['to'][0] for e in rs)) / 2
    cz = (min(e['from'][2] for e in rs) + max(e['to'][2] for e in rs)) / 2
    print('rotor axis px', round(cx, 3), round(cz, 3), 'upper', len(upper), 'lower', len(lower))
    new = {
        'assets/nightlift/models/item/helicopter_body.json': sub(body_ids),
        'assets/nightlift/models/item/rotor_upper.json': sub(upper),
        'assets/nightlift/models/item/rotor_lower.json': sub(lower),
    }
    for n in ('helicopter_body', 'rotor_upper', 'rotor_lower'):
        new[f'assets/nightlift/items/{n}.json'] = json.dumps(
            {'model': {'type': 'minecraft:model', 'model': f'nightlift:item/{n}'}}).encode('utf-8')
    items.update(new)
    with zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED) as zo:
        for name, data in items.items():
            zo.writestr(name, data)


if __name__ == '__main__':
    main()
