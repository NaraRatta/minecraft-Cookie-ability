"""92번 빼빼로 리소스팩 합치기 (Claude, 2026-12-03)
python -I tools/pepero_rp.py <원래 팩.zip> <Pepero 리소스팩.zip> <결과.zip>
사용자 모델 3종 (딸기 · 아몬드 · 누드) 을 그대로 넣고, 손에 든 모습만 바꾼 변형을 더함
  strawberry_pepero_staff_2 · _3 = 길이 120 · 140%,  almond_pepero_club_big = 강화 중 130%
"""
import json, sys, zipfile

base, pepero, out = sys.argv[1:4]
NAMES = ('strawberry_pepero_staff', 'almond_pepero_club', 'nude_pepero')
ATLAS = ('strawberry_atlas', 'almond_atlas', 'nude_atlas')
VARIANTS = (('strawberry_pepero_staff', '_2', (1, 1.2, 1)), ('strawberry_pepero_staff', '_3', (1, 1.4, 1)), ('almond_pepero_club', '_big', (1.3, 1.3, 1.3)))

add = {}
with zipfile.ZipFile(pepero) as z:
    for n in NAMES:
        for p in (f'assets/pepero/items/{n}.json', f'assets/pepero/models/item/{n}.json'):
            add[p] = z.read(p)
    for n in ATLAS:
        add[f'assets/pepero/textures/item/{n}.png'] = z.read(f'assets/pepero/textures/item/{n}.png')
for n, suffix, mul in VARIANTS:
    m = json.loads(add[f'assets/pepero/models/item/{n}.json'])
    disp = {k: dict(v, scale=[round(a * b, 4) for a, b in zip(v['scale'], mul)]) for k, v in m['display'].items() if 'hand' in k}
    add[f'assets/pepero/models/item/{n}{suffix}.json'] = json.dumps({'parent': f'pepero:item/{n}', 'display': disp}).encode()
    add[f'assets/pepero/items/{n}{suffix}.json'] = json.dumps({'model': {'type': 'minecraft:model', 'model': f'pepero:item/{n}{suffix}'}}).encode()

with zipfile.ZipFile(base) as a, zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED) as b:
    for i in a.infolist():
        if i.filename not in add:
            b.writestr(i, a.read(i), zipfile.ZIP_DEFLATED)
    for p, d in add.items():
        b.writestr(zipfile.ZipInfo(p, (2026, 12, 3, 0, 0, 0)), d, zipfile.ZIP_DEFLATED)
print(len(add), 'files added')
