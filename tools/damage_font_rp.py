# -*- coding: utf-8 -*-
"""피해 숫자 글씨체 (Claude, 2026-12-30) — hptextbar 의 SPECIAL_FONT 가 씀
python -I tools/damage_font_rp.py <원래 팩.zip (v69)> <폰트 zip 을 푼 폴더> <결과.zip>
cookie_damage:cinzel · baskerville · marcellus · cormorant (모두 OFL — 라이선스 글도 같이 넣음). 없는 글자 (⚡ 등) 는 기본 글꼴
"""
import json
import sys
import zipfile
from pathlib import Path

FONTS = {'cinzel': ('Cinzel', 'static/Cinzel-Black.ttf'),
         'baskerville': ('Libre_Baskerville', 'static/LibreBaskerville-Bold.ttf'),
         'marcellus': ('Marcellus', 'Marcellus-Regular.ttf'),
         'cormorant': ('Cormorant_Garamond', 'static/CormorantGaramond-Bold.ttf')}

if __name__ == '__main__':
    src, fonts, dst = sys.argv[1:4]
    with zipfile.ZipFile(src) as a, zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as b:
        if any(n.startswith('assets/cookie_damage/') for n in a.namelist()):
            sys.exit('이미 글씨체가 든 팩')
        for i in a.infolist():
            b.writestr(i, a.read(i), zipfile.ZIP_DEFLATED)
        for name, (folder, file) in FONTS.items():
            d = {'providers': [{'type': 'ttf', 'file': 'cookie_damage:%s.ttf' % name, 'size': 11.0, 'oversample': 8.0, 'shift': [0.0, 0.0], 'skip': ''},
                               {'type': 'reference', 'id': 'minecraft:default'}]}
            for path, data in (('font/%s.json' % name, json.dumps(d, indent=1).encode()),
                               ('font/%s.ttf' % name, (Path(fonts) / folder / file).read_bytes()),
                               ('font/%s_ofl.txt' % name, (Path(fonts) / folder / 'OFL.txt').read_bytes())):
                b.writestr(zipfile.ZipInfo('assets/cookie_damage/' + path, (2026, 12, 30, 0, 0, 0)), data, zipfile.ZIP_DEFLATED)
