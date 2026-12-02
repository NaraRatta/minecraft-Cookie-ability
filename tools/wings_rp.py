"""날개 (88 악마 · 89 빛) 리소스를 리소스팩 폴더에 넣기 (Claude, 2026-12-02. 예전 WingTextures.java 대신)
사용법 : python -I tools/wings_rp.py <리소스팩 폴더>   (프로젝트 루트에서)

그림 = GPT (Codex) 가 그린 왼쪽 날개 1024x1024 : tools/light_wing_C.png (사용자 선택 C) · tools/demon_wing.png
좌표 : 가로 -0.12 ~ 2.88 (몸 → 바깥), 세로 1.5 ~ -1.5, 몸에 붙는 점 = (0, 0)
한쪽을 세로선 CUT 에서 세 조각으로 자른 평평한 판 (겹치지 않음 → 반투명 이음매 X). 모델은 절반 크기라 Wings.java 가 2배로 그림
"""
import json
import os
import shutil
import sys

X0, Y1, SPAN = -0.12, 1.5, 3.0
CUT = [X0, 0.80, 1.70, X0 + SPAN]                 # Wings.java 의 CUT 과 같게
WINGS = {'wing': 'light_wing_C.png', 'demon_wing': 'demon_wing.png'}

here = os.path.dirname(os.path.abspath(__file__))
A = os.path.join(sys.argv[1], 'assets', 'auric')
for d in ('items', 'models/item', 'textures/item'):
    os.makedirs(os.path.join(A, d), exist_ok=True)


def model(tex, part, left):
    a, b = CUT[part], CUT[part + 1]
    pivot = 0 if part == 0 else a
    u0, u1 = round((a - X0) / SPAN * 16, 5), round((b - X0) / SPAN * 16, 5)
    x0, x1 = 8 + (a - pivot) * 8, 8 + (b - pivot) * 8
    if not left:
        x0, x1 = 16 - x1, 16 - x0
    # 남쪽 면 u=0 은 x 작은 쪽, 북쪽 면 u=0 은 x 큰 쪽. 그림의 왼쪽 = 몸쪽
    fwd, rev = [u0, 0, u1, 16], [u1, 0, u0, 16]
    return {'textures': {'0': tex, 'particle': tex}, 'elements': [{
        'from': [round(x0, 4), 8 + (Y1 - SPAN) * 8, 8], 'to': [round(x1, 4), 8 + Y1 * 8, 8], 'shade': False, 'light_emission': 15,
        'faces': {'south': {'texture': '#0', 'uv': fwd if left else rev}, 'north': {'texture': '#0', 'uv': rev if left else fwd}}}]}


for name, png in WINGS.items():
    shutil.copyfile(os.path.join(here, png), os.path.join(A, 'textures', 'item', name + '_full.png'))
    for part in range(3):
        for side in 'lr':
            n = '%s_%d_%s' % (name, part, side)
            json.dump(model('auric:item/%s_full' % name, part, side == 'l'), open(os.path.join(A, 'models', 'item', n + '.json'), 'w'))
            json.dump({'model': {'type': 'minecraft:model', 'model': 'auric:item/' + n}}, open(os.path.join(A, 'items', n + '.json'), 'w'))
print('ok', list(WINGS))
