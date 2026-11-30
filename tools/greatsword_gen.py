"""
Auric 리소스팩 대검 12종 다시 그리기 (Claude, 2026-11-16)
사용법 : python -I greatsword_gen.py <리소스팩 폴더 (assets 가 있는 곳)> [미리보기.png]

32×32 텍스처를 대각선 좌표로 그림 (u = x - y : 손잡이 → 끝, s = x + y - 31 : 날 폭)
  꼭지 → 손잡이 (감은 띠) → 가드 → 넓은 날 (가운데 홈) → 뾰족한 끝, 재료마다 장식 (accent)
3D 모델은 1픽셀 = 1 모델 단위 → 바닐라 칼의 2배 길이. 손잡이 위치를 바닐라 칼 손잡이에 맞춰 옮김
"""
import json
import os
import struct
import sys
import zlib

N = 32
SHIFT_X, SHIFT_Y = -4, -3      # 손잡이를 바닐라 칼 손잡이 자리로

# (테두리, 어두움, 중간, 밝음, 가장 밝음), 손잡이 (어두움, 밝음), 가드 (어두움, 중간, 밝음)
P = {
    'stone': ([(28, 28, 30), (88, 88, 92), (124, 124, 128), (156, 156, 160), (196, 196, 200)], [(54, 38, 22), (92, 66, 38)], [(60, 60, 64), (100, 100, 104), (140, 140, 144)]),
    'copper': ([(56, 24, 14), (150, 74, 44), (196, 104, 66), (228, 140, 96), (250, 190, 150)], [(54, 38, 22), (92, 66, 38)], [(110, 52, 30), (170, 92, 58), (210, 130, 90)]),
    'iron': ([(40, 40, 46), (140, 140, 148), (186, 186, 194), (216, 216, 222), (248, 248, 252)], [(54, 38, 22), (92, 66, 38)], [(90, 90, 98), (150, 150, 158), (200, 200, 206)]),
    'gold': ([(78, 50, 6), (196, 140, 20), (232, 186, 40), (250, 220, 84), (255, 246, 170)], [(54, 38, 22), (92, 66, 38)], [(150, 100, 14), (214, 164, 30), (248, 214, 80)]),
    'diamond': ([(10, 50, 46), (32, 150, 132), (52, 212, 186), (120, 240, 222), (210, 255, 248)], [(54, 38, 22), (92, 66, 38)], [(150, 100, 14), (214, 164, 30), (248, 214, 80)]),
    'netherite': ([(16, 12, 14), (50, 42, 46), (72, 62, 66), (98, 86, 90), (132, 118, 122)], [(30, 22, 24), (60, 46, 50)], [(120, 80, 20), (190, 140, 40), (236, 196, 90)]),
    'amethyst': ([(40, 14, 70), (110, 62, 184), (152, 104, 228), (196, 160, 255), (240, 226, 255)], [(36, 18, 52), (90, 58, 130)], [(70, 40, 120), (130, 90, 200), (200, 170, 255)]),
    'echo': ([(4, 18, 26), (14, 46, 58), (22, 70, 84), (34, 98, 110), (70, 150, 156)], [(6, 14, 20), (22, 46, 60)], [(10, 30, 40), (30, 70, 86), (70, 130, 140)]),
    'resin': ([(52, 16, 6), (150, 58, 14), (196, 84, 20), (228, 112, 30), (250, 170, 90)], [(46, 22, 10), (96, 50, 24)], [(110, 40, 10), (180, 80, 20), (236, 140, 50)]),
    'prismarine': ([(14, 44, 40), (52, 118, 104), (84, 152, 136), (118, 184, 166), (190, 230, 214)], [(20, 50, 46), (50, 100, 90)], [(30, 80, 72), (70, 140, 126), (150, 210, 190)]),
    'blaze': ([(100, 14, 4), (214, 80, 10), (246, 146, 20), (255, 202, 44), (255, 246, 170)], [(70, 20, 6), (140, 50, 10)], [(120, 30, 6), (200, 80, 12), (250, 160, 30)]),
    'ender': ([(6, 4, 10), (26, 18, 40), (40, 28, 62), (64, 40, 96), (130, 76, 170)], [(10, 8, 16), (34, 24, 50)], [(20, 14, 30), (52, 36, 76), (110, 70, 150)]),
}
# 2026-11-16 (v5) : 별 · 눈물바랜 · 프로스트 · 비취 · 마그마 추가, 블레이즈 · 엔더 제외
P.update({
    'star': ([(20, 22, 60), (196, 160, 80), (232, 206, 130), (250, 234, 180), (255, 252, 230)], [(30, 30, 70), (64, 64, 128)], [(30, 34, 90), (64, 76, 156), (120, 140, 220)]),
    'tear': ([(52, 52, 66), (168, 170, 188), (204, 206, 220), (232, 232, 242), (255, 255, 255)], [(40, 40, 52), (84, 84, 104)], [(90, 92, 112), (150, 152, 172), (214, 214, 228)]),
    'frost': ([(18, 46, 88), (118, 176, 228), (168, 212, 245), (214, 236, 255), (255, 255, 255)], [(28, 48, 80), (70, 100, 140)], [(56, 104, 166), (128, 178, 230), (220, 240, 255)]),
    'jade': ([(8, 48, 28), (36, 136, 86), (66, 178, 118), (118, 220, 160), (200, 255, 222)], [(30, 40, 28), (64, 84, 52)], [(150, 110, 30), (210, 170, 60), (250, 222, 124)]),
    'magma': ([(70, 8, 4), (168, 30, 10), (218, 70, 20), (250, 128, 30), (255, 202, 84)], [(40, 14, 10), (82, 32, 22)], [(46, 20, 16), (88, 40, 30), (132, 72, 52)]),
})
P.update({
    'cherry': ([(70, 20, 44), (208, 92, 140), (236, 140, 180), (250, 190, 215), (255, 236, 244)], [(46, 20, 24), (92, 46, 50)], [(90, 40, 50), (150, 80, 90), (210, 140, 150)]),
    'berry': ([(60, 8, 16), (160, 24, 40), (204, 44, 60), (236, 90, 100), (255, 170, 170)], [(20, 50, 20), (50, 100, 40)], [(30, 80, 30), (60, 130, 50), (120, 190, 90)]),
})
P.update({
    'moon': ([(14, 12, 40), (70, 52, 150), (110, 84, 200), (170, 140, 235), (250, 230, 160)], [(20, 18, 44), (48, 40, 90)], [(150, 110, 30), (214, 170, 60), (250, 226, 130)]),
})
ORDER = ['stone', 'copper', 'iron', 'gold', 'diamond', 'netherite', 'amethyst', 'echo',
         'star', 'resin', 'tear', 'frost', 'prismarine', 'jade', 'magma', 'cherry', 'berry', 'moon']


def width(u):
    """날 반폭 (대각선 칸) — 끝으로 갈수록 좁아짐"""
    if u < -8:
        return -1
    if u <= -6:
        return 3
    if u <= 15:
        return 4
    return 4 - (u - 15) * 0.42


def hsh(x, y):
    return (x * 73856093 ^ y * 19349663) & 0xffff


def draw(mat):
    ramp, grip, guard = P[mat]
    G = [[None] * N for _ in range(N)]      # (부분, 색)
    for y in range(N):
        for x in range(N):
            u, s = x - y, x + y - 31
            if -29 <= u <= -25 and -2 <= s <= 2:
                G[y][x] = ('m', guard[2] if s < 0 else guard[1] if s == 0 else guard[0])
            elif -24 <= u <= -13 and s in (0, 1):
                band = ((u + 24) // 2) % 2
                G[y][x] = ('g', grip[1] if (s == 0) ^ (band == 1) else grip[0])
            elif -12 <= u <= -9 and abs(s) <= 9 - (1 if u in (-12, -9) and abs(s) >= 8 else 0):
                c = guard[2] if u == -12 else guard[1] if u in (-11, -10) else guard[0]
                G[y][x] = ('m', c)
            else:
                w = width(u)
                if w >= 0 and abs(s) <= w + 0.01:
                    sw = int(w + 0.01)
                    if s <= -sw:
                        c = ramp[4]
                    elif s < 0:
                        c = ramp[3]
                    elif s == 0:
                        c = ramp[2]
                    elif s >= sw:
                        c = ramp[1]
                    else:
                        c = ramp[2]
                    if s == 0 and -5 <= u <= 15:          # 가운데 홈
                        c = ramp[1]
                    G[y][x] = ('b', c)
    accent(mat, G, ramp, guard)
    # 테두리
    O = [row[:] for row in G]
    for y in range(N):
        for x in range(N):
            if G[y][x] is not None:
                continue
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                xx, yy = x + dx, y + dy
                if 0 <= xx < N and 0 <= yy < N and G[yy][xx] is not None:
                    part = G[yy][xx][0]
                    O[y][x] = (part, (ramp[0] if part in ('b',) else (guard[0] if part == 'm' else grip[0])))
                    if part == 'm':
                        O[y][x] = ('m', tuple(max(0, v - 40) for v in guard[0]))
                    break
    return O


def put(G, x, y, part, c):
    if 0 <= x < N and 0 <= y < N:
        G[y][x] = (part, c)


def blade_cells(G):
    return [(x, y) for y in range(N) for x in range(N) if G[y][x] and G[y][x][0] == 'b']


def accent(mat, G, ramp, guard):
    if mat == 'stone':
        for x, y in blade_cells(G):
            if hsh(x, y) % 5 == 0:
                G[y][x] = ('b', ramp[1])
    elif mat == 'copper':
        for x, y in blade_cells(G):
            if hsh(x, y) % 6 == 0 and x + y - 31 > -3:
                G[y][x] = ('b', (72, 160, 128))
    elif mat == 'iron':
        pass
    elif mat == 'gold':
        put(G, 10, 21, 'm', (200, 30, 40)); put(G, 10, 20, 'm', (240, 80, 80))
    elif mat == 'diamond':
        for x, y in blade_cells(G):
            u, s = x - y, x + y - 31
            if s < 0 and (u + s) % 7 == 0:
                G[y][x] = ('b', ramp[4])
        put(G, 10, 21, 'm', (40, 200, 180)); put(G, 10, 20, 'm', (160, 255, 240))
    elif mat == 'netherite':
        for x, y in blade_cells(G):
            if x - y in range(-5, 16) and x + y - 31 == 0:
                G[y][x] = ('b', (88, 46, 60))
    elif mat == 'amethyst':
        # 가드 양끝에 수정 조각
        for y in range(N):
            for x in range(N):
                u, s = x - y, x + y - 31
                if u in (-11, -10) and 10 <= abs(s) <= 12 - (1 if u == -11 else 0):
                    G[y][x] = ('m', (230, 210, 255) if abs(s) == 10 else (180, 140, 255))
        for x, y in blade_cells(G):
            if x + y - 31 == 0 and x - y in range(-5, 16):
                G[y][x] = ('b', ramp[4])
    elif mat == 'echo':
        for x, y in blade_cells(G):
            if x + y - 31 == 0 and x - y in range(-5, 16):
                G[y][x] = ('b', (60, 220, 230) if (x - y) % 4 else (180, 255, 255))
        put(G, 10, 21, 'm', (60, 220, 230))
    elif mat == 'resin':
        for u0 in (-2, 5, 11):
            # 아래쪽 날에서 흘러내리는 방울
            for k in range(N):
                x, y = k, k - u0
                if 0 <= y < N and G[y][x] and G[y][x][0] == 'b' and (y + 1 >= N or G[y + 1][x] is None):
                    put(G, x, y + 1, 'b', ramp[3])
                    put(G, x, y + 2, 'b', ramp[2])
                    break
        for x, y in blade_cells(G):
            if hsh(x, y) % 9 == 0:
                G[y][x] = ('b', (255, 214, 150))
    elif mat == 'prismarine':
        for x, y in blade_cells(G):
            u, s = x - y, x + y - 31
            if ((u // 3) + (s // 2)) % 2 == 0 and abs(s) < 4:
                G[y][x] = ('b', ramp[3] if s < 0 else ramp[2])
            if s == 0 and -5 <= u <= 15:
                G[y][x] = ('b', (170, 230, 210))
    elif mat == 'blaze':
        # 등 쪽 (왼쪽 위) 불꽃 톱니
        for x, y in list(blade_cells(G)):
            u, s = x - y, x + y - 31
            if s == -4 and u % 4 in (0, 1) and u < 18:
                put(G, x - 1, y, 'b', (255, 220, 70))
                if u % 4 == 0:
                    put(G, x - 1, y - 1, 'b', (255, 246, 170))
        for x, y in blade_cells(G):
            if x + y - 31 == 0 and x - y in range(-5, 16):
                G[y][x] = ('b', (255, 80, 20))
    elif mat == 'star':
        # 날 위 별빛 반짝임 + 가드 가운데 금빛 보석
        for x, y in blade_cells(G):
            u, s = x - y, x + y - 31
            if s == 0 and -5 <= u <= 15:
                G[y][x] = ('b', (120, 140, 220) if u % 5 else (255, 255, 255))
        for x, y in ((18, 9), (22, 6), (14, 14)):
            put(G, x, y, 'b', (255, 255, 255))
        put(G, 10, 21, 'm', (255, 214, 90)); put(G, 10, 20, 'm', (255, 246, 190))
    elif mat == 'tear':
        # 아래쪽 날에서 흐르는 눈물 방울 + 가운데 홈 옅은 하늘색
        for u0 in (0, 7, 13):
            for k in range(N):
                x, y = k, k - u0
                if 0 <= y < N and G[y][x] and G[y][x][0] == 'b' and (y + 1 >= N or G[y + 1][x] is None):
                    put(G, x, y + 1, 'b', (214, 236, 255))
                    put(G, x, y + 2, 'b', (170, 210, 245))
                    break
        for x, y in blade_cells(G):
            if x + y - 31 == 0 and x - y in range(-5, 16):
                G[y][x] = ('b', (176, 214, 240))
    elif mat == 'frost':
        # 등 쪽 얼음 가시
        for x, y in list(blade_cells(G)):
            u, s = x - y, x + y - 31
            if s == -4 and u % 5 == 0 and u < 18:
                put(G, x - 1, y, 'b', (230, 246, 255))
                put(G, x - 1, y - 1, 'b', (255, 255, 255))
        for x, y in blade_cells(G):
            if x + y - 31 == 0 and x - y in range(-5, 16):
                G[y][x] = ('b', (255, 255, 255) if (x - y) % 3 == 0 else (190, 226, 255))
    elif mat == 'jade':
        for x, y in blade_cells(G):
            if hsh(x, y) % 6 == 0:
                G[y][x] = ('b', (170, 240, 196))
        put(G, 10, 21, 'm', (40, 160, 100)); put(G, 10, 20, 'm', (150, 240, 190))
    elif mat == 'magma':
        # 검은 금 (식은 부분) + 빛나는 용암 줄기
        for x, y in blade_cells(G):
            u, s = x - y, x + y - 31
            if hsh(x, y) % 5 == 0 and s > 0:
                G[y][x] = ('b', (60, 18, 12))
            if s == 0 and -5 <= u <= 15:
                G[y][x] = ('b', (255, 220, 90))
    elif mat == 'cherry':
        # 흩날리는 꽃잎
        for x, y in blade_cells(G):
            if hsh(x, y) % 7 == 0:
                G[y][x] = ('b', (255, 246, 250))
            elif x + y - 31 == 0 and x - y in range(-5, 16):
                G[y][x] = ('b', (255, 170, 205))
        for x, y in ((24, 2), (27, 6), (20, 3)):
            if G[y][x] is None:
                put(G, x, y, 'b', (255, 200, 225))
    elif mat == 'berry':
        # 알알이 박힌 열매 (어두운 테두리 + 밝은 점)
        for x, y in blade_cells(G):
            u, s = x - y, x + y - 31
            if (u % 4 == 0) and abs(s) <= 2 and (u // 4 + s) % 2 == 0:
                G[y][x] = ('b', (255, 200, 200))
    elif mat == 'moon':
        # 밤하늘 : 가운데 홈은 달빛 노랑, 날 위 작은 별
        for x, y in blade_cells(G):
            u, s = x - y, x + y - 31
            if s == 0 and -5 <= u <= 15:
                G[y][x] = ('b', (250, 226, 130))
            elif hsh(x, y) % 9 == 0:
                G[y][x] = ('b', (255, 246, 200))
        put(G, 10, 21, 'm', (255, 240, 170)); put(G, 10, 20, 'm', (90, 70, 170))
    elif mat == 'ender':
        for x, y in blade_cells(G):
            if hsh(x, y) % 7 == 0:
                G[y][x] = ('b', (190, 90, 220))
        # 가드 가운데 엔더의 눈
        for x, y, c in ((10, 21, (10, 40, 30)), (10, 20, (120, 220, 180)), (11, 21, (40, 140, 110)), (9, 21, (40, 140, 110))):
            put(G, x, y, 'm', c)


DEPTH = {'b': 2.0, 'g': 2.4, 'm': 3.0}


def save_png(G, path):
    raw = b''.join(b'\x00' + bytes(v for x in range(N) for v in ((G[y][x][1] + (255,)) if G[y][x] else (0, 0, 0, 0))) for y in range(N))

    def chunk(t, d):
        return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)
    with open(path, 'wb') as f:
        f.write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', N, N, 8, 6, 0, 0, 0))
                + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))


DISPLAY = {
    'thirdperson_righthand': {'rotation': [0, -90, 55], 'translation': [0, 4, 0.5], 'scale': [0.85, 0.85, 0.85]},
    'thirdperson_lefthand': {'rotation': [0, 90, -55], 'translation': [0, 4, 0.5], 'scale': [0.85, 0.85, 0.85]},
    'firstperson_righthand': {'rotation': [0, -90, 25], 'translation': [1.13, 3.2, 1.13], 'scale': [0.68, 0.68, 0.68]},
    'firstperson_lefthand': {'rotation': [0, 90, -25], 'translation': [1.13, 3.2, 1.13], 'scale': [0.68, 0.68, 0.68]},
    'gui': {'rotation': [0, 0, 0], 'translation': [-2, -2.5, 0], 'scale': [0.5, 0.5, 0.5]},
    'ground': {'rotation': [0, 0, 0], 'translation': [-1, 1, 0], 'scale': [0.3, 0.3, 0.3]},
    'fixed': {'rotation': [0, 180, 0], 'translation': [2, -2.5, 0], 'scale': [0.5, 0.5, 0.5]},
    'head': {'rotation': [0, 180, 0], 'translation': [0, 13, 7], 'scale': [0.6, 0.6, 0.6]},
}


def build_model(G, tex):
    els = []
    for y in range(N):
        x = 0
        while x < N:
            if G[y][x] is None:
                x += 1
                continue
            x0, part = x, G[y][x][0]
            while x < N and G[y][x] is not None and G[y][x][0] == part:
                x += 1
            d = DEPTH[part]
            uv = lambda a, b, c, e: [a / 2, b / 2, c / 2, e / 2]   # 32px 텍스처 → UV 0~16
            faces = {
                'north': {'uv': uv(x, y, x0, y + 1), 'texture': '#0'},
                'south': {'uv': uv(x0, y, x, y + 1), 'texture': '#0'},
                'up': {'uv': uv(x0, y, x, y + 1), 'texture': '#0'},
                'down': {'uv': uv(x0, y, x, y + 1), 'texture': '#0'},
                'west': {'uv': uv(x0, y, x0 + 1, y + 1), 'texture': '#0'},
                'east': {'uv': uv(x - 1, y, x, y + 1), 'texture': '#0'},
            }
            els.append({'from': [x0 + SHIFT_X, N - 1 - y + SHIFT_Y, 8 - d / 2],
                        'to': [x + SHIFT_X, N - y + SHIFT_Y, 8 + d / 2], 'faces': faces})
    return {'textures': {'0': tex, 'particle': tex}, 'elements': els, 'display': DISPLAY}


def preview(grids, path, S=6):
    C = N * S + 8
    cols = 6
    W, H = C * cols, C * ((len(grids) + cols - 1) // cols)
    img = [[(40, 42, 54)] * W for _ in range(H)]
    for i, G in enumerate(grids):
        ox, oy = (i % cols) * C + 4, (i // cols) * C + 4
        for y in range(N):
            for x in range(N):
                if G[y][x]:
                    for yy in range(S):
                        for xx in range(S):
                            img[oy + y * S + yy][ox + x * S + xx] = G[y][x][1]
    raw = b''.join(b'\x00' + bytes(v for p in row for v in p) for row in img)

    def chunk(t, d):
        return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)
    open(path, 'wb').write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', W, H, 8, 2, 0, 0, 0))
                           + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))


if __name__ == '__main__':
    root = sys.argv[1]
    TEX = os.path.join(root, 'assets', 'auric', 'textures', 'item')
    MOD = os.path.join(root, 'assets', 'auric', 'models', 'item')
    ITM = os.path.join(root, 'assets', 'auric', 'items')
    grids = []
    for mat in ORDER:
        name = mat + '_greatsword'
        G = draw(mat)
        grids.append(G)
        save_png(G, os.path.join(TEX, name + '.png'))
        m = build_model(G, 'auric:item/' + name)
        json.dump(m, open(os.path.join(MOD, name + '.json'), 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
        json.dump({'model': {'type': 'minecraft:model', 'model': 'auric:item/' + name}},
                  open(os.path.join(ITM, name + '.json'), 'w', encoding='utf-8'))
        print(name, len(m['elements']), 'elements')
    if len(sys.argv) > 2:
        preview(grids, sys.argv[2])
