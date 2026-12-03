"""94번 성전사 망치 리소스팩 합치기 (Claude, 2026-12-04)
python -I tools/crusader_rp.py <원래 팩.zip> <Duskforge_Resource.zip> <결과.zip>
사용자 모델 (duskforge:war_hammer) 을 그대로 넣고, 손에 든 모습만 손잡이를 쥐게 바꿈 (pepero_rp.py 의 hold 와 같은 방식)
"""
import json, math, sys, zipfile

base, hammer, out = sys.argv[1:4]
P = ('assets/duskforge/items/war_hammer.json', 'assets/duskforge/models/item/war_hammer.json', 'assets/duskforge/textures/block/war_hammer.png')
GRIP_Y = -8                     # 손잡이 감은 부분 (모델 y -12.6 ~ 3.6, 아래 끝 -15.7, 머리 19 ~ 31). 플러그인 GRIP = -1 블록과 같은 곳
THIRD_SCALE, FIRST_SCALE = 0.7, 0.4

add = {}
with zipfile.ZipFile(hammer) as z:
    for p in P:
        add[p] = z.read(p)


def hold(tilt, grip, scale):
    """손잡이 (모델 y = GRIP_Y, x = z = 8) 가 grip 자리에 오고, 머리가 tilt 도 기울게. grip = 바닐라 검의 손잡이 자리"""
    a, d = math.radians(tilt), (8 - GRIP_Y) * scale
    return {'rotation': [tilt, 0, 0], 'translation': [round(v, 3) for v in (grip[0], grip[1] + d * math.cos(a), grip[2] + d * math.sin(a))],
            'scale': [scale] * 3}


third, first = hold(10, (0, -1.3, 1.4), THIRD_SCALE), hold(-25, (1.13, -0.9, -0.35), FIRST_SCALE)
p = P[1]
m = json.loads(add[p])
m['display'].update({'thirdperson_righthand': third, 'thirdperson_lefthand': third, 'firstperson_righthand': first, 'firstperson_lefthand': first})
add[p] = json.dumps(m, separators=(',', ':')).encode()

with zipfile.ZipFile(base) as a, zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED) as b:
    for i in a.infolist():
        if i.filename not in add:
            b.writestr(i, a.read(i), zipfile.ZIP_DEFLATED)
    for p, d in add.items():
        b.writestr(zipfile.ZipInfo(p, (2026, 12, 4, 0, 0, 0)), d, zipfile.ZIP_DEFLATED)
print(len(add), 'files added', third, first)
