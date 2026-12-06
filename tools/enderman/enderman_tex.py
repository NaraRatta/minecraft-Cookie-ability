# 엔더맨 텍스처 "별빛 그림자" — 바닐라와 같은 투명 영역 (모양) 은 그대로, 색 · 무늬만 바꿈
import sys, random
sys.path.insert(0, '.')
import png

_, _, van = png.read('assets/minecraft/textures/entity/enderman/enderman.png')
W, H = 64, 32
rnd = random.Random(2612)

def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))

TOP = (34, 26, 52)      # 윗부분 (남보라)
BASE = (22, 17, 36)     # 몸
DEEP = (12, 9, 20)      # 아래 · 그늘
TRIM = (122, 78, 196)   # 보라 테두리 선
STAR = (196, 170, 255)  # 별빛 점
GLOW = (150, 92, 230)   # 끝부분 은은한 빛

out = [[(0, 0, 0, 0)] * W for _ in range(H)]

def put(x, y, c, a=255):
    if van[y][x][3] == 0:
        return
    out[y][x] = (c[0], c[1], c[2], a)

def noise(c, k=4):
    d = rnd.randint(-k, k)
    return tuple(max(0, min(255, v + d)) for v in c)

# ---- 머리 (0,0)-(32,16) : 8x8x8 ----
for y in range(16):
    for x in range(32):
        t = 0.0 if y < 8 else (y - 8) / 7
        c = mix(TOP, BASE, t * 0.8)
        put(x, y, noise(c, 3))
# 앞면 (8..16, 8..16) : 아래로 갈수록 어두운 얼굴 + 눈 자리 + 눈 밑 보라 결
for y in range(8, 16):
    for x in range(8, 16):
        c = mix((30, 22, 46), DEEP, (y - 8) / 7)
        put(x, y, noise(c, 2))
for x in (8, 9, 10, 13, 14, 15):
    put(x, 12, (245, 225, 255) if x in (9, 14) else (200, 150, 250))   # 눈 (가운데 흰 보라)
for x in (9, 14):
    put(x, 13, (120, 70, 190))          # 눈 아래 번지는 빛
# 머리 테두리 (각 면 아래 줄) 보라 선
for x in range(0, 32):
    put(x, 15, mix(TRIM, DEEP, 0.55))

# ---- 턱 · 머리 껍데기 (0,16)-(32,32) : 바닐라 모양 유지, 어둡게 ----
for y in range(16, 32):
    for x in range(32):
        c = mix(BASE, DEEP, (y - 16) / 15)
        put(x, y, noise(c, 3))

# ---- 몸 (32,16)-(56,32) : 8x12x4, 망토 느낌 ----
for y in range(16, 32):
    for x in range(32, 56):
        t = (y - 20) / 11 if y >= 20 else 0
        c = mix(TOP, DEEP, max(0, t))
        put(x, y, noise(c, 3))
# 앞면 (36..44, 20..32) 가운데 보라 선 + 깃
for y in range(20, 32):
    put(39, y, mix(TRIM, DEEP, (y - 20) / 14))
    put(40, y, mix(TRIM, DEEP, (y - 20) / 14 + 0.15))
for x in range(36, 44):
    put(x, 20, mix(TRIM, TOP, 0.35))
# 뒷면 (48..56, 20..32) 깃
for x in range(48, 56):
    put(x, 20, mix(TRIM, TOP, 0.5))

# ---- 팔 · 다리 (56,0)-(64,32) : 2x30x2, 위는 몸 색 → 아래로 점점 어둡게, 끝 3칸만 은은한 보라 ----
for y in range(32):
    for x in range(56, 64):
        if y < 2:
            c = TOP
        else:
            t = (y - 2) / 29
            c = mix(BASE, DEEP, min(1, t * 1.3))
            if y >= 29:
                c = mix(c, GLOW, (y - 28) / 6)
        put(x, y, noise(c, 2))

# ---- 별빛 점 (몸 · 팔다리 · 머리 위에 드문드문) ----
cells = [(x, y) for y in range(H) for x in range(W) if out[y][x][3] > 0]
for x, y in rnd.sample(cells, 26):
    if 8 <= x < 16 and 8 <= y < 16:
        continue                      # 얼굴은 깨끗하게
    put(x, y, mix(STAR, out[y][x], rnd.uniform(0.15, 0.55)))

png.write('out/enderman.png', out)

# ---- 빛나는 눈 (emissive) ----
eyes = [[(0, 0, 0, 0)] * W for _ in range(H)]
for x in (8, 9, 10, 13, 14, 15):
    eyes[12][x] = (250, 220, 255, 255) if x in (9, 14) else (214, 120, 255, 255)
for x in (9, 14):
    eyes[13][x] = (170, 70, 240, 200)
png.write('out/enderman_eyes.png', eyes)
png.write('out/preview_x12.png', png.scale(out, 12))
print('ok')
