"""
hunter_bows 활 모델 고치기 (Claude, 2026-12-01) — 80번 김바상 클래식 활 4종
사용법 : python -I hunter_bows_fix.py <원본 models/item 폴더> <출력 models/item 폴더>

원인 : 받은 모델은 바닐라 활 그림과 시위 · 활대가 반대쪽 (활대가 오른쪽 아래, 시위가 왼쪽 위) + 손 자세 (display) 가 바닐라와 달라서
       3인칭에서 시위가 몸 앞 (바깥) 에 보였음.
고침 :
  1. 모델을 z 축으로 180° 돌림 (그림 면 안에서) → 바닐라 bow.png 와 같은 방향 (활대 왼쪽 위 · 시위 / 오늬 오른쪽 아래, 화살 촉 왼쪽 위)
  2. 손잡이 (grip 큐브 가운데) 를 모델 가운데 (8, 8, 8) 로 옮김 → 크기를 바꿔도 손 위치 그대로
  3. 동글동글 (2026-12-01 2차) : 활대 마디 = 폭 1.5배 + 단면 팔각 비슷 (넓적 · 길쭉 · 가운데 3겹), 장식은 앞 · 옆에, 시위 · 화살은 활대 가운데 면
  4. 손 자세 = 바닐라 bow.json 회전 그대로, 위치 = 바닐라 손잡이 자리가 오게 계산, 크기 = 바닐라 × SIZE × (활마다 원래 크기 비율)
"""
import json
import math
import os
import sys

ROUND_W = 1.5        # 활대 폭 배율 (둥근 막대) — 임의로 정한 값
OTHER_Z = 1.8        # 손잡이 등 나머지 두께 배율 — 임의로 정한 값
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
    # 1) 그림 면 안에서 180° (바닐라 방향) + 손잡이를 (8, 8) 로
    dx, dy = 8 - (16 - gx), 8 - (16 - gy)
    for e in model["elements"]:
        f, t = e["from"], e["to"]
        e["from"] = [16 - t[0] + dx, 16 - t[1] + dy, f[2]]
        e["to"] = [16 - f[0] + dx, 16 - f[1] + dy, t[2]]
        r = e.get("rotation")
        if r:
            o = r["origin"]
            r["origin"] = [16 - o[0] + dx, 16 - o[1] + dy, o[2]]
        fc = e.get("faces", {})
        nfc = dict(fc)
        for a, b in (("east", "west"), ("up", "down")):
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
    round_up(model)


def zc(e):
    return (e["from"][2] + e["to"][2]) / 2


def set_wd(e, w=None, z0=None, z1=None):
    """in-plane 폭 (회전 전 y) 을 가운데 기준 w 로, 깊이를 z0 ~ z1 로"""
    f, t = e["from"], e["to"]
    if w is not None:
        cy = (f[1] + t[1]) / 2
        f[1], t[1] = cy - w / 2, cy + w / 2
    if z0 is not None:
        f[2], t[2] = z0, z1


def round_up(model):
    """2) 동글동글 : 활대 마디 (core) = 폭 ROUND_W 배, 단면을 팔각에 가깝게 (넓적 · 길쭉 · 가운데 3겹), 장식은 둥근 활대 앞 · 옆에 붙임"""
    els = model["elements"]
    cores = [e for e in els if "_core_" in e["name"]]
    z0 = sum(zc(e) for e in cores) / len(cores)          # 활대 가운데 깊이 → 8
    width = {}
    for e in cores:
        width[e["name"].replace("_core_", "_")] = (e["to"][1] - e["from"][1]) * ROUND_W
    avg_w = sum(width.values()) / len(width)

    def seg_w(name):
        for k in ("_bevel_", "_raised_plate_", "_rivet_", "_side_rail_", "_fire_spike_", "_pink_spike_"):
            if k in name:
                return width.get(name.replace(k, "_"), avg_w)
        return avg_w

    out = []
    for e in els:
        n = e["name"]
        if "_core_" in n:
            w = width[n.replace("_core_", "_")]
            for tag, fw, fd in (("", 1.0, 0.62), ("_r1", 0.62, 1.0), ("_r2", 0.87, 0.87)):
                c = json.loads(json.dumps(e))
                c["name"] = n + tag
                set_wd(c, w * fw, 8 - w * fd / 2, 8 + w * fd / 2)
                out.append(c)
            continue
        w = seg_w(n)
        front = 8 + w * 0.5
        if "_bevel_" in n:
            set_wd(e, (e["to"][1] - e["from"][1]) * ROUND_W * 0.8, front - 0.15, front + 0.2)
        elif "_raised_plate_" in n:
            set_wd(e, None, front + 0.15, front + 0.35)
        elif "_rivet_" in n:
            set_wd(e, None, front + 0.1, front + 0.45)
        elif "_side_rail_" in n:
            set_wd(e, None, 8 - w * 0.35, 8 + w * 0.35)
        elif "_fire_spike_" in n:
            set_wd(e, None, 8 - w * 0.3, 8 + w * 0.3)
        elif "_pink_spike_" in n:
            set_wd(e, None, 8 - w * 0.15, 8 + w * 0.15)
        elif n.startswith(("string", "arrow", "nocking")):
            d = e["to"][2] - e["from"][2]
            set_wd(e, None, 8 - d / 2, 8 + d / 2)          # 시위 · 화살은 활대 가운데 면에
        else:                                                 # 손잡이 · 가죽 · 보석 · 발톱 등
            set_wd(e, None, 8 + (e["from"][2] - z0) * OTHER_Z, 8 + (e["to"][2] - z0) * OTHER_Z)
        out.append(e)
        if any(k in n for k in ("_bevel_", "_raised_plate_", "_rivet_")):   # 뒷면에도 같은 장식 (앞뒤 대칭)
            c = json.loads(json.dumps(e))
            c["name"] = n + "_back"
            set_wd(c, None, 16 - e["to"][2], 16 - e["from"][2])
            fc = c.get("faces", {})
            if "north" in fc or "south" in fc:
                nn, ss = fc.pop("north", None), fc.pop("south", None)
                if ss is not None: fc["north"] = ss
                if nn is not None: fc["south"] = nn
            out.append(c)
    for e in out:
        e["from"] = [round(v, 4) for v in e["from"]]
        e["to"] = [round(v, 4) for v in e["to"]]
        r = e.get("rotation")
        if r:
            o = r["origin"]
            r["origin"] = [round(o[0], 4), round(o[1], 4), round(zc(e), 4)]
    model["elements"] = out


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


# ===== 강사 (2026-12-01) : 가로로 눕힌 활 = 다 당긴 모델 (pull_3) 을 화살 축으로 90° 돌린 display =====
SIDE_DEG = 90


def mat_xyz(deg):
    cols = [rot_xyz(deg, v) for v in ((1, 0, 0), (0, 1, 0), (0, 0, 1))]
    return [[cols[c][r] for c in range(3)] for r in range(3)]


def mat_axis(axis, deg):
    x, y, z = axis
    n = math.sqrt(x * x + y * y + z * z)
    x, y, z = x / n, y / n, z / n
    c, s_, t = math.cos(math.radians(deg)), math.sin(math.radians(deg)), 1 - math.cos(math.radians(deg))
    return [[t * x * x + c, t * x * y - s_ * z, t * x * z + s_ * y],
            [t * x * y + s_ * z, t * y * y + c, t * y * z - s_ * x],
            [t * x * z - s_ * y, t * y * z + s_ * x, t * z * z + c]]


def mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def euler_xyz(m):
    """R = Rx(a) · Ry(b) · Rz(c) 로 나누기 (도)"""
    b = math.asin(max(-1, min(1, m[0][2])))
    a = math.atan2(-m[1][2], m[2][2])
    c = math.atan2(-m[0][1], m[0][0])
    return [round(math.degrees(v), 3) for v in (a, b, c)]


def arrow_axis(model):
    best = None
    for e in model["elements"]:
        if not e["name"].startswith("arrow"):
            continue
        ln = e["to"][0] - e["from"][0]
        if best is None or ln > best[0]:
            ang = e.get("rotation", {}).get("angle", 0) if e.get("rotation", {}).get("axis", "z") == "z" else 0
            best = (ln, ang)
    ang = math.radians(best[1] if best else 135)
    return (math.cos(ang), math.sin(ang), 0)


# 강사 자세 = 장전된 석궁 겨누기 (2026-12-01 2차) : 바닐라 crossbow.json display 기준.
# 석궁 그림은 앞 (발사 쪽) 이 오른쪽 위 (+X +Y), 우리 활은 화살 촉이 왼쪽 위 (−X +Y) → 그림 면 안에서 −90° 돌린 뒤 석궁 display 를 씌움 = 활이 가로로 누움
CROSSBOW = {
    "thirdperson_righthand": ([-90, 0, -60], [2, 0.1, -3], 0.9),
    "thirdperson_lefthand": ([-90, 0, 30], [2, 0.1, -3], 0.9),
    "firstperson_righthand": ([-90, 0, -55], [1.13, 3.2, 1.13], 0.68),
    "firstperson_lefthand": ([-90, 0, 35], [1.13, 3.2, 1.13], 0.68),
}
CROSSBOW_GRIP = (6.5, 7.5, 8.0)   # 석궁 그림에서 손으로 쥐는 개머리 가운데 (모델 px) — 그림에서 읽은 값
SIDE_SPIN = 0                     # 그림 면 안 회전 = 0 (바닐라 석궁과 같은 각도, 2026-12-01 싱글 테스트 A 로 확인)
SIDE_SIZE = 1.6                   # 겨눌 때 크기 (바닐라 석궁 × 1.6 × 활마다 비율) — 임의로 정한 값


def side_display(model, disp, ratio=1.0):
    out = dict(disp)
    for slot, (rot, tr, sc) in CROSSBOW.items():
        m = mul(mat_xyz(rot), mat_axis((0, 0, 1), SIDE_SPIN))
        r = euler_xyz(m)
        chk = mat_xyz(r)
        assert all(abs(chk[i][j] - m[i][j]) < 1e-3 for i in range(3) for j in range(3)), slot
        g = [CROSSBOW_GRIP[i] - 8 for i in range(3)]
        if "lefthand" in slot:
            g[0] = -g[0]
        rg = rot_xyz(rot, [c * sc for c in g])
        s_ = round(sc * SIDE_SIZE * ratio, 3)
        out[slot] = {"rotation": r, "translation": [round(tr[i] + rg[i], 3) for i in range(3)], "scale": [s_, s_, s_]}
    return out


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
            if st == "pull_3":
                side = {"parent": f"hunter_bows:item/{bow}_pull_3", "display": side_display(m, m["display"], ratio)}
                json.dump(side, open(os.path.join(dst, f"{bow}_side.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
        print(bow, "grip", [round(v, 2) for v in grip], "ratio", round(ratio, 3))


if __name__ == "__main__":
    main()
