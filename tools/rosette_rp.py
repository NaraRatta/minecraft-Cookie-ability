# -*- coding: utf-8 -*-
"""로제트 산탄총 (사용자 제공 Rosette_Shotgun_26.4.1.zip) 을 서버 리소스팩에 합침 (Claude, 2026-12-28, 109 49호)
python -I tools/rosette_rp.py <원래 팩.zip> <푼 Rosette_Art 폴더> <결과.zip>
- briar = 평소, pump_03 · 05 · 07 · 09 · 11 = 쏜 뒤 앞손잡이가 뒤로 갔다 오는 모습 (플러그인이 1틱에 한 장씩 바꿈)
  원본의 15장 중 쓰는 것만 넣음 (한 장이 1MB 라 다 넣으면 클라이언트가 무거움)
- 플러그인이 아이템 디스플레이로 그리므로 (손에 쥔 아이템 X) 원본의 석궁 당기기 조건은 빼고 모델 하나씩만 가리킴
"""
import json
import os
import sys
import zipfile

NAMES = ('briar', 'pump_03', 'pump_05', 'pump_07', 'pump_09', 'pump_11')


def small(v):
    if isinstance(v, float):
        v = round(v, 4)
        return int(v) if v == int(v) else v
    if isinstance(v, list):
        return [small(i) for i in v]
    return {k: small(i) for k, i in v.items()} if isinstance(v, dict) else v


if __name__ == '__main__':
    src, art, dst = sys.argv[1:4]
    base = os.path.join(art, 'assets', 'rosette')
    dump = lambda o: json.dumps(o, separators=(',', ':')).encode()
    add = {'assets/rosette/textures/item/metals.png': open(os.path.join(base, 'textures', 'item', 'metals.png'), 'rb').read()}
    for n in NAMES:
        m = small(json.load(open(os.path.join(base, 'models', 'item', n + '.json'), encoding='utf-8')))
        add['assets/rosette/models/item/%s.json' % n] = dump(m)
        add['assets/rosette/items/%s.json' % n] = dump({'model': {'type': 'minecraft:model', 'model': 'rosette:item/' + n}})
    with zipfile.ZipFile(src) as a, zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as b:
        for i in a.infolist():
            if not i.filename.startswith('assets/rosette/'):
                b.writestr(i, a.read(i), zipfile.ZIP_DEFLATED)
        for p in sorted(add):
            b.writestr(zipfile.ZipInfo(p, (2026, 12, 28, 0, 0, 0)), add[p], zipfile.ZIP_DEFLATED)
    print(len(add), 'files', os.path.getsize(dst))
