"""
78번 사격수 4번 칸 팬텀 모델 (Claude, 2026-11-24)
사용법 : python -E -P phantom_gen.py <shooter_vandal.txt> <출력 shooter_phantom.txt>

벤달 모델 (금색 소총) 을 바탕으로
  · 색 바꾸기 : 금 → 장밋빛 금 (흰 테라코타), 검정 → 남보라, 회색 → 자주, 흰 판 → 분홍, 청록 발광 → 자홍 발광
  · 분홍 꽃잎 날개 추가 : 개머리 위 · 아래, 총열 아래, 탄창 끝, 총구 위 (얇은 판을 조금씩 휘어 이어 붙임, 끝은 흰 분홍)
총구 = -X, 위 = +Y (벤달과 같음 → 손잡이 · 크기 설정도 벤달과 같이 쓰면 됨)
"""
import math
import sys

RECOLOR = {
    'GOLD_BLOCK': 'WHITE_TERRACOTTA',
    'BLACK_CONCRETE': 'BLUE_TERRACOTTA',
    'POLISHED_BLACKSTONE': 'BLUE_TERRACOTTA',
    'GRAY_CONCRETE': 'PURPLE_TERRACOTTA',
    'TUFF': 'PURPLE_TERRACOTTA',
    'POLISHED_ANDESITE': 'MAGENTA_TERRACOTTA',
    'IRON_BLOCK': 'PINK_CONCRETE',
    'SMOOTH_QUARTZ': 'PINK_CONCRETE',
    'CYAN_CONCRETE': 'MAGENTA_CONCRETE',
}

# 꽃잎 : (시작 x, y, 시작 각도°, 휘는 정도°/조각, 조각 길이, 시작 두께(높이), 조각 수)
#   각도 : 0° = 뒤 (+X), 90° = 위, 180° = 앞 (총구 쪽 -X)
PETALS = [
    (-19.5, 16.2, 172, 4, 3.0, 1.4, 4),     # 총구 위 → 앞으로 길게
    (-19.0, 14.6, 188, -4, 2.6, 1.2, 4),    # 총구 아래 → 앞으로
    (1.0, 17.6, 22, -7, 3.0, 1.5, 4),       # 몸통 위 날개 → 뒤 위로 휘며 누움
    (4.5, 17.4, 32, -9, 2.6, 1.3, 4),
    (22.0, 15.5, 12, -9, 2.8, 1.4, 4),      # 개머리 끝 → 뒤로 말림
    (22.0, 11.5, -18, -10, 2.6, 1.3, 4),
    (-13.0, 12.9, 238, 14, 2.4, 1.3, 4),    # 손잡이 아래 → 아래로 늘어지며 뒤로 말림
    (-7.0, 5.0, 250, 16, 1.9, 1.1, 3),      # 탄창 끝
]


def petal(x, y, ang, bend, seg, h, n):
    out = []
    for i in range(n):
        a = math.radians(ang + bend * i)
        hh = h * (1 - 0.22 * i)
        th = 0.6
        mat = 'PINK_CONCRETE' if i < n - 1 else 'PINK_WOOL'
        if i == 0:
            mat = 'MAGENTA_TERRACOTTA'
        q = (0.0, 0.0, math.sin(a / 2), math.cos(a / 2))
        # 로컬 상자 [0,seg]x[-hh/2,hh/2]x[-th/2,th/2] → 회전 후 (x,y) 에서 시작
        ox, oy = 0.0, -hh / 2
        cx = x + ox * math.cos(a) - oy * math.sin(a)
        cy = y + ox * math.sin(a) + oy * math.cos(a)
        out.append((cx, cy, -th / 2, q, (seg + 0.3, hh, th), mat, 0))
        x += seg * math.cos(a)
        y += seg * math.sin(a)
    return out


def main():
    src, dst = sys.argv[1], sys.argv[2]
    lines = ['# 팬텀 — 벤달 모델 색 바꾸기 + 분홍 꽃잎 날개 (tools/phantom_gen.py, Claude). 한 줄 = 큐브 하나, 단위 px (16 = 1블록), Y 위',
             '# 모서리 위치(xyz) 회전 쿼터니언(xyzw) 크기(xyz) 블록 발광(0/1)']
    for ln in open(src, encoding='utf-8'):
        if ln.startswith('#') or not ln.strip():
            continue
        v = ln.split()
        v[10] = RECOLOR.get(v[10], v[10])
        lines.append(' '.join(v))
    for p in PETALS:
        for cx, cy, cz, q, s, mat, glow in petal(*p):
            lines.append('%.4f %.4f %.4f %.4f %.4f %.4f %.4f %.4f %.4f %.4f %s %d' % (cx, cy, cz, *q, *s, mat, glow))
    open(dst, 'w', encoding='utf-8').write('\n'.join(lines) + '\n')
    print(len(lines) - 2, 'cubes')


if __name__ == '__main__':
    main()
