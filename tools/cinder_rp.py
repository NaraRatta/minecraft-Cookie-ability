# -*- coding: utf-8 -*-
"""홍련 화염방사기 (사용자 제공 Cinder_Flamethrower_26.4.1.zip) 를 서버 리소스팩에 합침 (Claude, 2026-12-29, 109 49호 Q)
python -I tools/cinder_rp.py <원래 팩.zip> <푼 Cinder_Art 폴더> <결과.zip>
- solstice = 불을 뿜을 때 모습 (원본 ignited), flame = 불길 한 장 (24프레임 움직이는 그림)
- 플러그인이 아이템 디스플레이로 그리고 불길 길이도 플러그인이 늘리므로 원본의 사용 조건 · flame_1~4 는 뺌
"""
import json
import os
import sys
import zipfile


def small(v):
    if isinstance(v, float):
        v = round(v, 4)
        return int(v) if v == int(v) else v
    if isinstance(v, list):
        return [small(i) for i in v]
    return {k: small(i) for k, i in v.items()} if isinstance(v, dict) else v


if __name__ == '__main__':
    src, art, dst = sys.argv[1:4]
    base = os.path.join(art, 'assets', 'cinder')
    read = lambda *p: open(os.path.join(base, *p), 'rb').read()
    dump = lambda o: json.dumps(o, separators=(',', ':')).encode()
    add = {'assets/cinder/textures/item/' + n: read('textures', 'item', n) for n in ('metals.png', 'ribbon.png', 'ribbon.png.mcmeta')}
    for name, frm in (('solstice', 'ignited'), ('flame', 'flame_0')):
        m = small(json.loads(read('models', 'item', frm + '.json')))
        m.pop('display', None)                       # 디스플레이로만 그림
        m.pop('groups', None)
        add['assets/cinder/models/item/%s.json' % name] = dump(m)
        add['assets/cinder/items/%s.json' % name] = dump({'model': {'type': 'minecraft:model', 'model': 'cinder:item/' + name}})
    with zipfile.ZipFile(src) as a, zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as b:
        for i in a.infolist():
            if not i.filename.startswith('assets/cinder/'):
                b.writestr(i, a.read(i), zipfile.ZIP_DEFLATED)
        for p in sorted(add):
            b.writestr(zipfile.ZipInfo(p, (2026, 12, 29, 0, 0, 0)), add[p], zipfile.ZIP_DEFLATED)
    print(len(add), 'files', os.path.getsize(dst))
