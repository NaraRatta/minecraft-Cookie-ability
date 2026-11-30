"""
hunter_bows 활 모델 고치기 (Claude, 2026-12-01) — 80번 김바상 클래식 활 4종
사용법 : python -I hunter_bows_fix.py <원본 models/item 폴더> <출력 models/item 폴더>

원인 : 받은 모델은 바닐라 활 그림과 시위 · 활대가 반대쪽 (활대가 오른쪽 아래, 시위가 왼쪽 위) + 손 자세 (display) 가 바닐라와 달라서
       3인칭에서 시위가 몸 앞 (바깥) 에 보였음.
고침 :
  1. 모델을 z 축으로 180° 돌림 (그림 면 안에서) → 바닐라 bow.png 와 같은 방향 (활대 왼쪽 위 · 시위 / 오늬 오른쪽 아래, 화살 촉 왼쪽 위)
  2. 손잡이 (grip 큐브 가운데) 를 모델 가운데 (8, 8, 8) 로 옮김 → 크기를 바꿔도 손 위치 그대로
  3. 입체감 : 시위 · 화살 말고 모든 큐브의 두께 (z) 를 가운데 기준 THICK 배
  4. 손 자세 = 바닐라 bow.json 회전 그대로, 위치 = 바닐라 손잡이 자리가 오게 계산, 크기 = 바닐라 × SIZE × (활마다 원래 크기 비율)
"""
import json
import math
import os
import sys

THICK = 2.2          # 두께 배율 — 임의로 정한 값
SIZE = 2.0           # 손에 든 크기 (사용자 요청 2배)
VANILLA_GRIP = (5.0, 10.0, 8.0)    # 바닐라 bow.png 활대 가운데 (모델 px) — 그림에서 읽은 값
VAN = {
    "thirdperson_righthand": ([-80, 260, -40], [-1, -2, 2.5], 0.9),
    "thirdperson_lefthand": ([-80, -280, 40], [-1, -2, 2.5], 0.9),
    "firstperson_righthand": ([0, -90, 25], [1.13, 3.2, 1.13], 0.68),
    "firstperson_lefthand": ([0, 90, -25], [1.13, 3.2, 1.13], 0.68),
}
BASE_TP = 0.872      # 받은 팩에서 연사활 3인칭 크기 (활마다 크기 비율 기준)


def rot_xyz(deg, v):
    """Quaternionf.rotationXYZ(x, y, z) 를 v 에 적용 = Rx · Ry · Rz · v"""
    x, y, z = v
    rz = math.radians(deg[2])
    x, y = x * math.cos(rz) - y * math.sin(rz), x * math.sin(rz) + y * math.cos(rz)
    ry = math.radians(deg[1])
    x, z = x * math.cos(ry) + z * math.sin(ry), -x * math.sin(ry) + z * math.cos(ry)
    rx = math.radians(deg[0])
    y, z = y * math.cos(rx) - z * math.sin(rx), y * math.sin(rx) + z * math.cos(rx)
    return (x, y, z)


def grip_center(els):
    gs = [e for e in els if e["name"].startswith("grip")]
    if not gs:
        gs = els
    cx = sum((e["from"][0] + e["to"][0]) / 2 for e in gs) / len(gs)
    cy = sum((e["from"][1] + e["to"][1]) / 2 for e in gs) / len(gs)
    cz = sum((e["from"][2] + e["to"][2]) / 2 for e in gs) / len(gs)
    return cx, cy, cz


def fix(model, grip):
    gx, gy, gz = grip
    # 180° 돌린 뒤 손잡이 위치 = (16 - gx, 16 - gy) → (8, 8) 로 옮기는 양
    dx, dy, dz = 8 - (16 - gx), 8 - (16 - gy), 8 - gz
    for e in model["elements"]:
        f, t = e["from"], e["to"]
        nf = [16 - t[0] + dx, 16 - t[1] + dy, f[2] + dz]
        nt = [16 - f[0] + dx, 16 - f[1] + dy, t[2] + dz]
        thin = e["name"].startswith("string") or e["name"].startswith("arrow") or e["name"].startswith("nocking")
        if not thin:
            nf[2] = 8 + (nf[2] - 8) * THICK
            nt[2] = 8 + (nt[2] - 8) * THICK
        e["from"] = [round(v, 4) for v in nf]
        e["to"] = [round(v, 4) for v in nt]
        r = e.get("rotation")
        if r:
            o = r["origin"]
            no = [16 - o[0] + dx, 16 - o[1] + dy, o[2] + dz]
            if not thin:
                no[2] = 8 + (no[2] - 8) * THICK
            r["origin"] = [round(v, 4) for v in no]
        # 옆면 · 위아래 면은 180° 돌면 자리가 바뀜
        fc = e.get("faces", {})
        nfc = dict(fc)
        for a, b in (("east", "west"), ("up", "down")):
            if a in fc or b in fc:
                nfc.pop(a, None)
                nfc.pop(b, None)
                if b in fc:
                    nfc[a] = fc[b]
                if a in fc:
                    nfc[b] = fc[a]
        for k in ("north", "south"):
            if k in nfc:
                nfc[k] = dict(nfc[k])
                nfc[k]["rotation"] = (nfc[k].get("rotation", 0) + 180) % 360
        e["faces"] = nfc


def display(old, ratio):
    d = dict(old)
    for slot, (rot, tr, sc) in VAN.items():
        # 바닐라 손잡이가 오는 자리 (px) = T + R · (s · (g − 8))  → 우리 손잡이는 (8, 8, 8) 이므로 T 를 그 자리로
        g = [VANILLA_GRIP[i] - 8 for i in range(3)]
        if "lefthand" in slot:
            g[0] = -g[0]          # 왼손은 바닐라가 x 를 뒤집어 그림
        rg = rot_xyz(rot, [c * sc for c in g])
        t = [round(tr[i] + rg[i], 3) for i in range(3)]
        s = round(sc * SIZE * ratio, 3)
        d[slot] = {"rotation": rot, "translation": t, "scale": [s, s, s]}
    return d


def main():
    src, dst = sys.argv[1], sys.argv[2]
    os.makedirs(dst, exist_ok=True)
    for bow in ("rapid", "spread", "pierce", "heavy"):
        idle = json.load(open(os.path.join(src, bow + "_idle.json"), encoding="utf-8"))
        grip = grip_center(idle["elements"])          # 네 단계 모두 같은 손잡이 기준
        ratio = idle["display"]["thirdperson_righthand"]["scale"][0] / BASE_TP
        for st in ("idle", "pull_1", "pull_2", "pull_3"):
            name = f"{bow}_{st}.json"
            m = json.load(open(os.path.join(src, name), encoding="utf-8"))
            fix(m, grip)
            m["display"] = display(m.get("display", {}), ratio)
            for e in m["elements"]:
                for v in e["from"] + e["to"]:
                    assert -16 <= v <= 32, (name, e["name"], v)
            json.dump(m, open(os.path.join(dst, name), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
        print(bow, "grip", [round(v, 2) for v in grip], "ratio", round(ratio, 3))


if __name__ == "__main__":
    main()
