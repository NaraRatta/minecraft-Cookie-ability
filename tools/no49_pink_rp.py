# -*- coding: utf-8 -*-
"""109 49호 이펙트 핑크색 (Claude, 2026-12-30)
python -I tools/no49_pink_rp.py <원래 팩.zip (v68)> <결과.zip>
- eclipse:ember_cut (107 · 108 도 씀) 은 그대로 두고, 109 가 쓰는 6장만 no49:cut_NN 으로 핑크 복사
- cinder:flame 의 그림 (ribbon.png, 109 Q 만 씀) 은 그 자리에서 핑크로. ⚠ 이미 핑크인 팩에 다시 돌리지 말 것
"""
import io
import json
import sys
import zipfile

import numpy as np
from PIL import Image

CUTS = ('01', '03', '04', '06', '07', '09')
RAMP = [(0, (0x6A, 0x0C, 0x3C)), (0.3, (0xD6, 0x24, 0x78)), (0.55, (0xFF, 0x62, 0xA8)), (0.78, (0xFF, 0xAE, 0xD4)), (1, (0xFF, 0xF4, 0xFA))]


def pink(data):
    a = np.array(Image.open(io.BytesIO(data)).convert('RGBA'))
    t = a[..., :3].astype(float).sum(-1) / 765              # 불꽃은 어두움 → 빨강 → 노랑 → 흰색 순서로 밝아짐
    for c in range(3):
        a[..., c] = np.interp(t, [r[0] for r in RAMP], [r[1][c] for r in RAMP]).round()
    out = io.BytesIO()
    Image.fromarray(a).save(out, 'PNG', optimize=True)
    return out.getvalue()


if __name__ == '__main__':
    src, dst = sys.argv[1:3]
    ribbon = 'assets/cinder/textures/item/ribbon.png'
    with zipfile.ZipFile(src) as a, zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as b:
        if any(n.startswith('assets/no49/') for n in a.namelist()):
            sys.exit('이미 핑크인 팩')
        for i in a.infolist():
            b.writestr(i, pink(a.read(i)) if i.filename == ribbon else a.read(i), zipfile.ZIP_DEFLATED)
        for n in CUTS:
            old, new = 'ember_cut_' + n, 'cut_' + n
            m = a.read('assets/eclipse/models/item/%s.json' % old).decode().replace('eclipse:item/' + old, 'no49:item/' + new)
            for path, data in (('textures/item/%s.png' % new, pink(a.read('assets/eclipse/textures/item/%s.png' % old))),
                               ('models/item/%s.json' % new, m.encode()),
                               ('items/%s.json' % new, json.dumps({'model': {'type': 'minecraft:model', 'model': 'no49:item/' + new}}, separators=(',', ':')).encode())):
                b.writestr(zipfile.ZipInfo('assets/no49/' + path, (2026, 12, 30, 0, 0, 0)), data, zipfile.ZIP_DEFLATED)
