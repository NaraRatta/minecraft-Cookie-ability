"""
SwordForge2 무기 모델 → Auric 리소스팩 (Claude, 2026-11-20) — 무기만 가져옴 (사용자 확인 : 무기만 허용)
사용법 : python -I sf2_weapons_rp.py <SwordForge2 assets 폴더> <Auric 리소스팩 폴더> [미리보기 텍스처 폴더]

1. 바닐라 재료 대검 (돌 · 구리 · 철 · 금 · 다이아 · 네더라이트) → "장검" : 강철 도 (iron_katana) 모델, 회색 부분을 재료 색으로
   → models/item/<재료>_greatsword.json + textures/item/sf_long_<재료>.png
2. 시리즈 장검 18종 (2026-12-01, 예전 대검) → 강철 도 (iron_katana) 모델, 회색 부분을 시리즈 색으로
   → models/item/<시리즈>_greatsword.json + textures/item/sf_long_<시리즈>.png
3. 어두운 검 · 빛의 검 (별 · 자수정 · 메아리 · 달 · 마그마 · 비취) : 밤 (night) · 낮 (day) 모델, 별 = 원래 색, 나머지 = 시리즈 색
   → items · models/item/<시리즈>_darksword · _lightsword + textures/item/sf_dark_<시리즈> · sf_light_<시리즈>
색 바꾸기 = 고른 부분 (회색 / 빨강 / 보라 / 흰 회색) 의 밝기를 그 텍스처 안에서 0~1 로 맞춘 뒤 색 계단 (RAMP) 으로. 나머지 (손잡이 갈색 등) 는 그대로
"""
import colorsys
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from bde_common import read_png, write_png   # noqa: E402
import greatsword_gen as G                    # noqa: E402

SF, RP = sys.argv[1], sys.argv[2]
PREV = sys.argv[3] if len(sys.argv) > 3 else None
A = os.path.join(RP, 'assets', 'auric')
for d in ('items', 'models/item', 'textures/item'):
    os.makedirs(os.path.join(A, d), exist_ok=True)

# 색 계단 (어두움 → 밝음)
RAMP = {k: v[0] for k, v in G.P.items()}
RAMP.update({
    'slime': [(18, 52, 16), (52, 120, 40), (96, 176, 72), (142, 216, 110), (204, 250, 186)],
    'honey': [(58, 26, 4), (140, 70, 8), (214, 128, 20), (246, 176, 46), (255, 222, 120)],
    'wheat': [(52, 44, 20), (112, 96, 44), (166, 146, 74), (204, 186, 112), (230, 216, 156)],
    'carrot': [(72, 24, 4), (170, 66, 10), (228, 112, 24), (250, 150, 44), (255, 196, 120)],
    'quartz': [(96, 86, 82), (170, 160, 154), (214, 206, 200), (236, 232, 226), (252, 250, 247)],
    'lapis': [(6, 12, 48), (14, 34, 112), (24, 58, 160), (44, 88, 196), (96, 138, 226)],
})

VANILLA = ['stone', 'copper', 'iron', 'gold', 'diamond', 'netherite']
KATANA = ['resin', 'tear', 'frost', 'prismarine', 'cherry', 'berry', 'slime', 'honey', 'wheat', 'carrot', 'quartz', 'lapis']
# 2026-11-20 : 모든 시리즈 (네더라이트 이하 바닐라 재료는 X), 별도 별 색으로
DL = ['star', 'resin', 'tear', 'frost', 'prismarine', 'jade', 'magma', 'cherry', 'berry', 'amethyst', 'echo',
      'slime', 'honey', 'wheat', 'carrot', 'quartz', 'lapis', 'moon']


def tex(name):
    return read_png(os.path.join(SF, 'minecraft', 'textures', 'block', name + '.png'))


def model(name):
    return json.load(open(os.path.join(SF, 'minecraft', 'models', 'item', name + '.json'), encoding='utf-8'))


def ramp_at(r, t):
    t = max(0.0, min(1.0, t)) * (len(r) - 1)
    i = min(len(r) - 2, int(t))
    f = t - i
    return tuple(round(r[i][k] * (1 - f) + r[i + 1][k] * f) for k in range(3))


def pick(kind, c):
    h, s, v = colorsys.rgb_to_hsv(c[0] / 255, c[1] / 255, c[2] / 255)
    h *= 360
    if kind == 'gray':
        return s < 0.22 and v > 0.18
    if kind == 'red':
        return (h >= 335 or h <= 22) and s > 0.35 and v > 0.2
    if kind == 'purple':
        return 245 <= h <= 315 and s > 0.25
    if kind == 'white':
        return s < 0.25 and v > 0.3
    return False


def recolor(src, kind, r, top=1.0):
    w, h, px = src
    sel = [(x, y) for y in range(h) for x in range(w) if px[y][x][3] > 0 and pick(kind, px[y][x])]
    vs = [max(px[y][x][:3]) for x, y in sel]
    lo, hi = (min(vs), max(vs)) if vs else (0, 255)
    out = [[(c[:3] if c[3] > 0 else None) for c in row] for row in px]
    for x, y in sel:
        v = max(px[y][x][:3])
        out[y][x] = ramp_at(r, (v - lo) / max(1, hi - lo) * top)
    return out, [[c[3] for c in row] for row in px]


def lum(c):
    return 0.3 * c[0] + 0.59 * c[1] + 0.11 * c[2]


def recolor_dl(src, kind, r, others):
    """어두운 검 · 빛의 검 색 다듬기 (2026-11-20)
    고른 부분 (보라 / 흰 회색) = 눈에 보이는 밝기 (lum) 로 계단 5% ~ 85% 구간 → 극단 (거의 검정 · 흰색) 은 덜 씀
    others = 'whiten' : 나머지 중 흰 하이라이트 → 계단 끝 색으로 35% 물들임 (보라 칼에 흰 점이 튀지 않게)
             'accent' : 나머지 중 채도 있는 점 (빨간 장식 등) → 계단 어두운 쪽 색 (원래 밝기 따라 20~60%)"""
    w, h, px = src
    sel = set((x, y) for y in range(h) for x in range(w) if px[y][x][3] > 0 and pick(kind, px[y][x]))
    ls = [lum(px[y][x]) for x, y in sel]
    lo, hi = (min(ls), max(ls)) if ls else (0, 255)
    out = [[(c[:3] if c[3] > 0 else None) for c in row] for row in px]
    tip = ramp_at(r, 0.95)
    for y in range(h):
        for x in range(w):
            c = px[y][x]
            if c[3] == 0:
                continue
            if (x, y) in sel:
                f = (lum(c) - lo) / max(1, hi - lo)
                out[y][x] = ramp_at(r, 0.05 + 0.8 * f)
                continue
            hh, ss, vv = colorsys.rgb_to_hsv(c[0] / 255, c[1] / 255, c[2] / 255)
            if others == 'whiten' and ss < 0.2 and vv > 0.7:
                out[y][x] = tuple(round(c[k] * 0.65 + tip[k] * 0.35) for k in range(3))
            elif others == 'accent' and ss > 0.35 and vv > 0.2:
                out[y][x] = ramp_at(r, 0.2 + 0.4 * vv)
    return out, [[c[3] for c in row] for row in px]


def write_rgba(path, grid, alpha):
    """grid (RGB 또는 None) + 원래 알파 그대로"""
    import struct
    import zlib
    h, w = len(grid), len(grid[0])
    raw = b''
    for y in range(h):
        raw += b'\x00'
        for x in range(w):
            c = grid[y][x]
            raw += bytes(c) + bytes([alpha[y][x]]) if c else b'\x00\x00\x00\x00'

    def chunk(t, dd):
        return struct.pack('>I', len(dd)) + t + dd + struct.pack('>I', zlib.crc32(t + dd) & 0xffffffff)
    open(path, 'wb').write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0))
                           + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))


# 입체감 (2026-11-20) : 원본은 큐브가 전부 두께 1 (z 7.5~8.5) 인 납작한 판 → 칼날은 가운데 (등줄) 두껍고 가장자리 얇게,
# 가드 · 손잡이는 조금 두껍게. 큐브의 바깥 끝이 그 줄 칼날 가장자리에 가까울수록 얇음. (손잡이 끝 높이, 가드 끝 높이)
SCULPT = {'night': (6.5, 9.5, 0.78), 'day': (5.0, 7.0, 0.62)}    # (손잡이 끝, 가드 끝, 등줄 반두께)
GLOW = 7                                                        # 등줄 빛 (0~15) — 임의로 정한 값
EDGE, GUARD, HILT = 0.32, 0.7, 0.6                              # 반두께 (원본 0.5) — 조금씩만


def sculpt(m, hilt_top, guard_top, ridge):
    els = m['elements']
    for e in els:
        f, to = e['from'], e['to']
        y = (f[1] + to[1]) / 2
        if y < hilt_top:
            h = HILT
        elif y < guard_top:
            h = GUARD
        else:
            row = [o for o in els if o['from'][1] <= y + 0.75 and o['to'][1] >= y - 0.75]
            lo = min(o['from'][0] for o in row)
            hi = max(o['to'][0] for o in row)
            spine, hw = (lo + hi) / 2, max(0.3, (hi - lo) / 2)
            d = min(1.0, max(abs(f[0] - spine), abs(to[0] - spine)) / hw)
            h = EDGE + (ridge - EDGE) * (1 - d) ** 1.5
            if d < 0.35:
                e['light_emission'] = GLOW          # 등줄은 은은하게 빛남 (어두운 곳에서도 보이게)
        f[2], to[2] = 8 - h, 8 + h


def put_model(src_model, out_name, tex_ref):
    m = json.loads(json.dumps(model(src_model)))
    if src_model in SCULPT:
        sculpt(m, *SCULPT[src_model])
        band_tint(m)
    m['textures'] = {k: tex_ref for k in m.get('textures', {})}
    if 'particle' not in m['textures']:
        m['textures']['particle'] = tex_ref
    json.dump(m, open(os.path.join(A, 'models', 'item', out_name + '.json'), 'w', encoding='utf-8'), indent=1)


# 아래 (손잡이 쪽) 로 갈수록 색이 진해짐 (2026-11-20) : 큐브를 높이로 BANDS 칸에 나눠 면마다 tintindex, 아이템 정의의 고정 tint 로 곱함.
#   맨 위 (칼끝) = 흰색 (그대로) → 맨 아래 = 시리즈 진한 색 × DEEPEST 만큼 섞음
BANDS = 6
DEEPEST = 0.45                                       # — 임의로 정한 값 (2026-11-20 : 0.55 → 0.45)
DEEP = {}                                            # 시리즈별로 따로 정할 때만


def band_tint(m):
    els = m['elements']
    lo = min(e['from'][1] for e in els)
    hi = max(e['to'][1] for e in els)
    for e in els:
        y = (e['from'][1] + e['to'][1]) / 2
        b = min(BANDS - 1, int((hi - y) / (hi - lo) * BANDS))
        for fd in e['faces'].values():
            fd['tintindex'] = b


def deep_color(s, kind):
    if (s, kind) in DEEP:
        c = DEEP[(s, kind)]
    else:
        c = ramp_at(RAMP[s], 0.35)
    mx = max(c) or 1
    return tuple(min(255, round(v * 255 / mx)) for v in c)      # 색조는 그대로, 가장 밝은 채널을 255 로


def tints(s, kind):
    c = deep_color(s, kind)
    out = []
    for b in range(BANDS):
        f = DEEPEST * b / (BANDS - 1)
        r, g, bl = (round(255 * (1 - f) + c[k] * f) for k in range(3))
        out.append({'type': 'minecraft:constant', 'value': (r << 16) | (g << 8) | bl})
    return out


def put_item(name, tint=None):
    p = os.path.join(A, 'items', name + '.json')
    mdl = {'type': 'minecraft:model', 'model': 'auric:item/' + name}
    if tint:
        mdl['tints'] = tint
    json.dump({'model': mdl}, open(p, 'w', encoding='utf-8'))


made = []
# 1. 장검
src = tex('iron_short')
for mat in VANILLA:
    tname = 'sf_long_' + mat
    if mat == 'iron':
        g, a = [[(c[:3] if c[3] > 0 else None) for c in row] for row in src[2]], [[c[3] for c in row] for row in src[2]]
    else:
        g, a = recolor(src, 'gray', RAMP[mat])
    write_rgba(os.path.join(A, 'textures', 'item', tname + '.png'), g, a)
    put_model('iron_katana', mat + '_greatsword', 'auric:item/' + tname)
    made.append((mat + '_greatsword', 'iron_katana', tname))

# 2. 시리즈 장검 (2026-12-01 : 대검 → 장검, 18종 전부) = 바닐라 장검과 같은 강철 도 모양, 회색 부분을 시리즈 색으로
#    (예전 : 12종 핏빛 도 red_katana, 별 = 깨진 거울 대검, 자수정 · 메아리 · 달 · 마그마 · 비취 = 예전 대검 모양)
src = tex('iron_short')
for s in DL:
    tname = 'sf_long_' + s
    g, a = recolor(src, 'gray', RAMP[s])
    write_rgba(os.path.join(A, 'textures', 'item', tname + '.png'), g, a)
    put_model('iron_katana', s + '_greatsword', 'auric:item/' + tname)
    made.append((s + '_greatsword', 'iron_katana', tname))

# 3. 어두운 검 (밤) · 빛의 검 (낮)
for kind, smodel, stex, sel in (('darksword', 'night', 'night', 'purple'), ('lightsword', 'day', 'day', 'white')):
    src = tex(stex)
    for s in DL:
        tname = 'sf_%s_%s' % ('dark' if kind == 'darksword' else 'light', s)
        g, a = recolor_dl(src, sel, RAMP[s], 'whiten' if kind == 'darksword' else 'accent')
        write_rgba(os.path.join(A, 'textures', 'item', tname + '.png'), g, a)
        put_model(smodel, '%s_%s' % (s, kind), 'auric:item/' + tname)
        put_item('%s_%s' % (s, kind), tints(s, kind))
        made.append(('%s_%s' % (s, kind), smodel, tname))

print('made', len(made))
if PREV:
    json.dump(made, open(PREV, 'w', encoding='utf-8'))
