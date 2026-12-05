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
# 3인칭 표시 공간 : 회전 x 0 = 앞으로 눕힘, 84 = 세로 (원본). 원본 사진으로 잰 손 위치 ≈ (0, 1.8, 0.7) px.
# v54 (55도, 가운데에서 5px 아래를 쥠) 도 앞에서 보면 세로 지팡이 → v55 : 45도 앞 위로, 끝에서 3.5px 를 쥠, 크기 0.65 (길이 약 1.56 블록)
HOLD_DEG, HOLD_SCALE, GRIP_FROM_END = 45, 0.65, 3.5
_half = 19.2 * HOLD_SCALE                       # 모델 길이 38.4 px 의 절반 × 크기
_s = _half - GRIP_FROM_END                      # 손 → 모델 가운데 거리
_c, _n = __import__('math').cos(__import__('math').radians(HOLD_DEG)), __import__('math').sin(__import__('math').radians(HOLD_DEG))
HOLD = {'rotation': [HOLD_DEG, 0, -6], 'translation': [0, round(1.8 + _s * _c, 2), round(0.7 + _s * _n, 2)],
        'scale': [HOLD_SCALE] * 3}             # 임의로 정한 값


def main():
    src, dst = sys.argv[1:3]
    with zipfile.ZipFile(src) as zi:
        items = {it.filename: zi.read(it.filename) for it in zi.infolist()}
    m = json.loads(items[MODEL].decode('utf-8'))
    m['display']['thirdperson_righthand'] = HOLD
    m['display']['thirdperson_lefthand'] = {**HOLD, 'rotation': [HOLD_DEG, 0, 6]}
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
