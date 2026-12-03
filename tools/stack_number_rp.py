"""
Auric 스택 숫자 (슬롯 아이콘 왼쪽 위, 2026-12-04) 리소스팩 부분 (Claude, 2026-11-17)
사용법 : python -I stack_number_rp.py <리소스팩 폴더>   (여러 번 돌려도 같은 결과)

- 숫자 그림 1~25 : assets/auric/textures/item/stack_<n>.png (16x16, 흰 3x5 숫자 + 1칸 그림자, 왼쪽 위)
  모델 auric:item/stack_<n> (item/generated, GUI 에서 살짝 앞으로 → 무기 그림 위에 그려짐)
- 시리즈 무기 · 도구 아이템 정의를 감쌈 :
    GUI (인벤토리 · 슬롯바) 일 때만 composite [원래 모델, 숫자] / 그 밖 (손 · 땅 등) 은 원래 모델 그대로
    숫자 = custom_model_data floats[0] (플러그인 auric/StackNumber 가 스택 수를 적음) 을 range_dispatch 로 1~25, 0 이면 아무것도 안 그림
    색 = 시리즈마다 tints constant (흰 숫자에 곱해짐, 그림자는 같은 색의 어두운 톤)
"""
import json
import os
import struct
import sys
import zlib

rp = sys.argv[1]
A = os.path.join(rp, 'assets', 'auric')
MAXN = 25

# 숫자 색 (hptextbar 색과 비슷, 슬롯 회색에 묻히는 색은 밝게)
COLOR = {
    'resin': 0xE8A23A, 'tear': 0xE6F0FF, 'frost': 0x9FE4FF, 'prismarine': 0x4FC8B0, 'jade': 0x4CD07A,
    'magma': 0xFF6A2A, 'berry': 0xF05068, 'amethyst': 0xB57CFF, 'echo': 0x4FD8E8, 'moon': 0x9C9CF0,
    'slime': 0x8CE070, 'honey': 0xF6B02E, 'wheat': 0xE0CC80, 'quartz': 0xF4EEE8, 'lapis': 0x7AA8FF,
}   # 별 · 체리 · 당근은 스택이 없음
KINDS = ['sword', 'axe', 'pickaxe', 'shovel', 'hoe', 'spear', 'bow', 'crossbow', 'greatsword', 'darksword', 'lightsword']

F = {'0': ['111', '101', '101', '101', '111'], '1': ['010', '110', '010', '010', '111'], '2': ['111', '001', '111', '100', '111'],
     '3': ['111', '001', '111', '001', '111'], '4': ['101', '101', '111', '001', '001'], '5': ['111', '100', '111', '001', '111'],
     '6': ['111', '100', '111', '101', '111'], '7': ['111', '001', '010', '010', '010'], '8': ['111', '101', '111', '101', '111'],
     '9': ['111', '101', '111', '001', '111']}


def save(img, path):
    raw = b''.join(b'\x00' + bytes(v for x in range(16) for v in (img[y][x] or (0, 0, 0, 0))) for y in range(16))

    def ch(t, d):
        return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)

    open(path, 'wb').write(b'\x89PNG\r\n\x1a\n' + ch(b'IHDR', struct.pack('>IIBBBBB', 16, 16, 8, 6, 0, 0, 0))
                           + ch(b'IDAT', zlib.compress(raw, 9)) + ch(b'IEND', b''))


T = os.path.join(A, 'textures', 'item')
M = os.path.join(A, 'models', 'item')
for n in range(1, MAXN + 1):
    txt = str(n)
    img = [[None] * 16 for _ in range(16)]
    x0, y0 = 0, 0                           # 왼쪽 위 (내구도 막대 = 아래쪽이라 안 겹침)
    for layer, col in ((1, (63, 63, 63, 255)), (0, (255, 255, 255, 255))):
        dx = x0
        for c in txt:
            for yy in range(5):
                for xx in range(3):
                    if F[c][yy][xx] == '1':
                        img[y0 + yy + layer][dx + xx + layer] = col
            dx += 4
    save(img, os.path.join(T, 'stack_%d.png' % n))
    json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'auric:item/stack_%d' % n},
               'display': {'gui': {'translation': [0, 0, 2]}}},
              open(os.path.join(M, 'stack_%d.json' % n), 'w', encoding='utf-8'))


def number(color):
    return {'type': 'minecraft:range_dispatch', 'property': 'minecraft:custom_model_data', 'index': 0,
            'entries': [{'threshold': n, 'model': {'type': 'minecraft:model', 'model': 'auric:item/stack_%d' % n,
                                                  'tints': [{'type': 'minecraft:constant', 'value': color}]}}
                        for n in range(1, MAXN + 1)],
            'fallback': {'type': 'minecraft:empty'}}


def is_wrapped(m):
    try:
        c = m['cases'][0]['model']
        return m['property'] == 'minecraft:display_context' and c['type'] == 'minecraft:composite'             and c['models'][1]['type'] == 'minecraft:range_dispatch' and 'stack_1' in json.dumps(c['models'][1])
    except (KeyError, IndexError, TypeError):
        return False


done = 0
for s, color in COLOR.items():
    for k in KINDS:
        p = os.path.join(A, 'items', '%s_%s.json' % (s, k))
        if not os.path.exists(p):
            continue
        d = json.load(open(p, encoding='utf-8'))
        orig = d['model']
        if is_wrapped(orig):                         # 이미 감싼 것 → 원래 모델만 꺼내서 다시
            orig = orig['fallback']
        d['model'] = {'type': 'minecraft:select', 'property': 'minecraft:display_context',
                      'cases': [{'when': ['gui'], 'model': {'type': 'minecraft:composite', 'models': [orig, number(color)]}}],
                      'fallback': orig}
        json.dump(d, open(p, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
        done += 1
print('stack numbers: wrapped', done, 'item definitions')
