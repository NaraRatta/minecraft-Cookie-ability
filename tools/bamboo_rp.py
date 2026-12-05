# -*- coding: utf-8 -*-
"""
98 대나무 (사용자 제공 Bamboo_Stalk) 팩 손질 (2026-12-04)
1. 손에 든 자세 (3인칭) : 원래 = 거의 세로로 세운 지팡이 (가운데를 쥐어 밑이 땅에 닿음)
   → 검처럼 앞 위로 비스듬히, 아래쪽 1/4 을 쥠
2. bamboo_stalk:stalk_prop = 휘두르기 디스플레이 전용 모델. 잡는 곳 (y -1.6 px) 을 모델 가운데 (8,8,8) 로 옮기고
   좌표 한계 (-16~32) 에 맞게 크기 1/2 (서버가 디스플레이 크기를 2배로). → 회전 축 = 손 → 휘두를 때 끝이 흔들리지 않음

사용 : python -I bamboo_rp.py <기존 팩.zip> <새 팩.zip>
"""
import json
import sys
import zipfile

MODEL = 'assets/bamboo_stalk/models/item/stalk.json'
GRIP_Y = -1.6          # 모델에서 손이 잡는 높이 (px) — Ability98 GRIP_UP 0.6 블록과 같음
K = 0.5
import math
# 3인칭 표시 공간 (게임 사진으로 확인, 2026-12-05) : +X = 앞, +Y = 왼쪽, +Z = 위. 회전 = rotationXYZ (Z 먼저 → Y → X)
#   v55 [45,0,-6] 은 x 회전이 좌우로 기울여 대나무가 몸 앞을 가로지름 (사용자 사진). 세우기 = x 90, 앞으로 숙이기 = z 음수
#   원본 [84,0,-12] · 사진 (아래 35% 를 쥠) 으로 잰 손 위치 ≈ (-1, 1.7, 0) px
HAND = (-1.0, 1.7, 0.0)
HOLD_ROT, HOLD_SCALE, GRIP_FROM_END = (95, 0, -45), 0.65, 3.5   # 앞 위로 45도, 살짝 바깥쪽 — 임의로 정한 값


def _rot(v, rx, ry, rz):
    x, y, z = v
    a = math.radians(rz)
    x, y = x * math.cos(a) - y * math.sin(a), x * math.sin(a) + y * math.cos(a)
    a = math.radians(ry)
    x, z = x * math.cos(a) + z * math.sin(a), -x * math.sin(a) + z * math.cos(a)
    a = math.radians(rx)
    y, z = y * math.cos(a) - z * math.sin(a), y * math.sin(a) + z * math.cos(a)
    return x, y, z


_dir = _rot((0, 1, 0), *HOLD_ROT)
_s = 19.2 * HOLD_SCALE - GRIP_FROM_END          # 손 → 모델 가운데 (모델 길이 38.4 px)
HOLD = {'rotation': list(HOLD_ROT), 'translation': [round(HAND[i] + _s * _dir[i], 2) for i in range(3)],
        'scale': [HOLD_SCALE] * 3}


def main():
    src, dst = sys.argv[1:3]
    with zipfile.ZipFile(src) as zi:
        items = {it.filename: zi.read(it.filename) for it in zi.infolist()}
    m = json.loads(items[MODEL].decode('utf-8'))
    m['display']['thirdperson_righthand'] = HOLD
    m['display']['thirdperson_lefthand'] = HOLD
    print('hold', HOLD)
    items[MODEL] = json.dumps(m, ensure_ascii=False).encode('utf-8')

    prop = {k: v for k, v in m.items() if k not in ('elements', 'display')}
    pivot = (8.0, GRIP_Y, 8.0)
    els = []
    for e in m['elements']:
        assert 'rotation' not in e
        e = json.loads(json.dumps(e))
        for key in ('from', 'to'):
            e[key] = [round(8 + (e[key][i] - pivot[i]) * K, 4) for i in range(3)]
        for v in e['from'] + e['to']:
            assert -16 <= v <= 32, e
        els.append(e)
    prop['elements'] = els
    items['assets/bamboo_stalk/models/item/stalk_prop.json'] = json.dumps(prop, ensure_ascii=False).encode('utf-8')
    items['assets/bamboo_stalk/items/stalk_prop.json'] = json.dumps(
        {'model': {'type': 'minecraft:model', 'model': 'bamboo_stalk:item/stalk_prop'}}).encode('utf-8')
    with zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED) as zo:
        for name, data in items.items():
            zo.writestr(name, data)
    print('prop y', min(e['from'][1] for e in els), max(e['to'][1] for e in els))


if __name__ == '__main__':
    main()
