"""
80번 애드온 레몬즙 : 반투명 (50%) 덫 모델 (2027-01-01)

  python tools/trap_clear_rp.py <원래 팩.zip> <결과.zip>

- models/odin_trap_open_clear.txt · odin_trap_closed_clear.txt (원래 덫과 같은 큐브) 를 팩 모델 하나로 묶음 (cube_rp.convert).
  원래 덫의 철 블록 부분은 바닥 블록 모양이지만, 블록 디스플레이는 반투명이 안 돼서 여기서는 그 부분도 반투명 텍스처
- 텍스처는 단색 + 옅은 무늬를 직접 그림 (16 x 16, 알파 50%)
"""
import io
import json
import os
import random
import sys
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from PIL import Image  # noqa: E402
import cube_rp  # noqa: E402

ALPHA = 128
COLOR = {'netherite_block': (66, 61, 63), 'polished_deepslate': (72, 72, 73), 'black_concrete': (8, 10, 15),
         'gray_concrete': (54, 57, 61), 'iron_block': (176, 176, 176)}


def texture(name):
    rnd = random.Random(name)
    im = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            d = rnd.randint(-6, 6)
            im.putpixel((x, y), tuple(max(0, min(255, c + d)) for c in COLOR[name]) + (ALPHA,))
    b = io.BytesIO()
    im.save(b, 'PNG')
    return b.getvalue()


src, dst = sys.argv[1:3]
add = {}
for n in ('odin_trap_open_clear', 'odin_trap_closed_clear'):
    for path, data in cube_rp.convert(n, '').items():
        if '/models/' in path:
            m = json.loads(data)
            used = {v.split('/')[-1] for v in m['textures'].values()}
            m['textures'] = {k: 'cookie_cubes:item/clear_' + v.split('/')[-1] for k, v in m['textures'].items()}
            for t in used:
                add['assets/cookie_cubes/textures/item/clear_%s.png' % t] = texture(t)
            data = json.dumps(m, separators=(',', ':')).encode()
        add[path] = data
with zipfile.ZipFile(src) as z, zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as o:
    for i in z.infolist():
        if i.filename not in add:
            o.writestr(i, z.read(i), zipfile.ZIP_DEFLATED, 9)
    for n in sorted(add):
        o.writestr(zipfile.ZipInfo(n, (2027, 1, 1, 0, 0, 0)), add[n], zipfile.ZIP_DEFLATED, 9)
print('\n'.join(sorted(add)))
