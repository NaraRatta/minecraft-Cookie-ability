"""block_display mcfunction 모델의 조각 수 줄이기 + 비교 미리보기.

사용: python display_reduce.py <원본 데이터팩 폴더> <출력 폴더> <비율 0~1> <미리보기 png 폴더>
  - 같은 블록 · 같은 회전끼리 붙어 있는 조각은 하나로 합침 (생기는 빈 공간이 적은 쌍부터)
  - 그래도 많으면 보이는 면적이 가장 작은 조각부터 지움
  - 합치기 비용 vs 지우기 비용을 같은 단위 (보이는 면적 변화) 로 비교해서 싼 쪽부터
"""
import math
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

LINE_RE = re.compile(r'block_state:\{id:"minecraft:([a-z_]+)"\}.*?translation:\[([^\]]*)\],left_rotation:\[([^\]]*)\],scale:\[([^\]]*)\]')


def fl(s):
    return [float(x.strip().rstrip('f')) for x in s.split(',')]


# ---------- 쿼터니언 ----------
def qrot(q, v):
    x, y, z, w = q
    vx, vy, vz = v
    # v' = q v q*
    tx = 2 * (y * vz - z * vy)
    ty = 2 * (z * vx - x * vz)
    tz = 2 * (x * vy - y * vx)
    return (vx + w * tx + (y * tz - z * ty),
            vy + w * ty + (z * tx - x * tz),
            vz + w * tz + (x * ty - y * tx))


def qinv(q):
    return (-q[0], -q[1], -q[2], q[3])


def qkey(q):
    if q[3] < 0:
        q = tuple(-c for c in q)
    return tuple(round(c, 3) for c in q)


class Box:
    __slots__ = ('block', 'q', 'lo', 'hi', 'tmpl')

    def __init__(self, block, q, lo, hi, tmpl):
        self.block, self.q, self.lo, self.hi, self.tmpl = block, q, lo, hi, tmpl

    def size(self):
        return [self.hi[i] - self.lo[i] for i in range(3)]

    def vol(self):
        s = self.size()
        return s[0] * s[1] * s[2]

    def face(self):            # 가장 넓은 면 넓이 = 보이는 정도
        a, b, c = sorted(self.size())
        return b * c

    def corners(self):
        out = []
        for i in range(8):
            p = [self.hi[k] if (i >> k) & 1 else self.lo[k] for k in range(3)]
            out.append(qrot(self.q, p))
        return out


def parse(path):
    boxes = []
    for line in open(path, encoding='utf-8'):
        m = LINE_RE.search(line)
        if not m:
            continue
        block = m.group(1)
        t, q, s = fl(m.group(2)), tuple(fl(m.group(3))), fl(m.group(4))
        n = math.sqrt(sum(c * c for c in q))
        q = tuple(c / n for c in q)
        c = qrot(qinv(q), t)                     # 회전된 좌표계에서의 시작 모서리
        lo = [min(c[i], c[i] + s[i]) for i in range(3)]
        hi = [max(c[i], c[i] + s[i]) for i in range(3)]
        boxes.append(Box(block, q, lo, hi, line.rstrip('\n')))
    return boxes


def union(a, b):
    return [min(a.lo[i], b.lo[i]) for i in range(3)], [max(a.hi[i], b.hi[i]) for i in range(3)]


def inter_vol(a, b):
    v = 1.0
    for i in range(3):
        d = min(a.hi[i], b.hi[i]) - max(a.lo[i], b.lo[i])
        if d <= 0:
            return 0.0
        v *= d
    return v


def merge_cost(a, b):
    """합치면 새로 생기는 '보이는 면적' (빈 공간 부피 ÷ 합친 상자의 가장 얇은 두께)"""
    lo, hi = union(a, b)
    size = [hi[i] - lo[i] for i in range(3)]
    gap = 0.0
    for i in range(3):                           # 너무 떨어진 쌍은 후보 X
        d = max(a.lo[i], b.lo[i]) - min(a.hi[i], b.hi[i])
        gap = max(gap, d)
    if gap > 0.03:
        return None
    vu = size[0] * size[1] * size[2]
    excess = vu - a.vol() - b.vol() + inter_vol(a, b)
    thin = max(min(size), 1e-4)
    # 두께가 크게 달라지는 합치기는 비싸게 (얇은 판 + 두꺼운 판)
    ta, tb = min(a.size()), min(b.size())
    tpen = abs(ta - tb) * max(sorted(size)[1], sorted(size)[2]) * 0.5
    return max(0.0, excess) / thin + tpen


def reduce(boxes, target):
    boxes = list(boxes)
    alive = {i: b for i, b in enumerate(boxes)}
    nid = len(boxes)
    groups = {}
    for i, b in alive.items():
        groups.setdefault((b.block, qkey(b.q)), set()).add(i)
    pair = {}

    def add_pairs(i):
        b = alive[i]
        for j in groups[(b.block, qkey(b.q))]:
            if j == i:
                continue
            c = merge_cost(b, alive[j])
            if c is not None:
                pair[(min(i, j), max(i, j))] = c

    for g in groups.values():
        ids = sorted(g)
        for x in range(len(ids)):
            for y in range(x + 1, len(ids)):
                c = merge_cost(alive[ids[x]], alive[ids[y]])
                if c is not None:
                    pair[(ids[x], ids[y])] = c
    # 포인트 색 (모델에서 드문 블록 = 청록 불빛 등) 은 잘 안 지워지게
    cnt = {}
    for b in boxes:
        cnt[b.block] = cnt.get(b.block, 0) + 1
    rare = {k for k, v in cnt.items() if v < len(boxes) * 0.05}

    vis = {}

    def dcost(b):
        v = vis.get(id(b))
        area = v if v is not None else b.face()
        return area * (4.0 if b.block in rare else 1.0)

    def refresh():
        vis.clear()
        vis.update(visibility(list(alive.values())))

    checked = set()

    def cover_penalty(i, j):
        """합친 상자가 다른 색 조각을 덮으면 (틀 안의 창 등) 그만큼 비싸게"""
        a, b = alive[i], alive[j]
        lo, hi = union(a, b)
        pen = 0.0
        for k, o in alive.items():
            if k in (i, j) or o.block == a.block or qkey(o.q) != qkey(a.q):
                continue
            c = [(o.lo[d] + o.hi[d]) / 2 for d in range(3)]
            if all(lo[d] - 1e-3 <= c[d] <= hi[d] + 1e-3 for d in range(3)):
                pen += dcost(o)
        return pen

    merges = deletes = 0
    refresh()
    since = 0
    while len(alive) > target:
        if since >= max(4, (len(alive) - target) // 3):
            refresh()
            since = 0
        since += 1
        while pair:                                  # 덮개 검사는 고를 때 늦게 (한 번만)
            k, v = min(pair.items(), key=lambda kv: kv[1])
            if k in checked:
                break
            checked.add(k)
            pair[k] = v + cover_penalty(*k)
        best_m = min(pair.items(), key=lambda kv: kv[1]) if pair else None
        del_i = min(alive, key=lambda k: dcost(alive[k]))
        del_c = dcost(alive[del_i])
        if best_m and best_m[1] <= del_c:
            (i, j), _ = best_m
            a, b = alive.pop(i), alive.pop(j)
            key = (a.block, qkey(a.q))
            groups[key] -= {i, j}
            for k in [k for k in pair if i in k or j in k]:
                del pair[k]
            lo, hi = union(a, b)
            alive[nid] = Box(a.block, a.q, lo, hi, a.tmpl)
            groups[key].add(nid)
            add_pairs(nid)
            nid += 1
            merges += 1
        else:
            b = alive.pop(del_i)
            groups[(b.block, qkey(b.q))].discard(del_i)
            for k in [k for k in pair if del_i in k]:
                del pair[k]
            deletes += 1
    return list(alive.values()), merges, deletes


def fmt(v):
    return ('%.5f' % v).rstrip('0').rstrip('.') + 'f' if abs(v) > 1e-9 else '0.0f'


def emit(b):
    t = qrot(b.q, b.lo)
    s = b.size()
    tr = 'translation:[%s,%s,%s]' % tuple(fmt(x) for x in t)
    sc = 'scale:[%s,%s,%s]' % tuple(fmt(x) for x in s)
    line = re.sub(r'translation:\[[^\]]*\]', tr, b.tmpl)
    return re.sub(r'scale:\[[^\]]*\]', sc, line)


# ---------- 미리보기 (순수 파이썬 래스터) ----------
COLORS = {
    'light_gray_concrete': (125, 125, 115), 'gray_concrete': (55, 58, 62), 'black_concrete': (8, 10, 15),
    'tuff': (108, 109, 102), 'smooth_quartz': (235, 229, 222), 'polished_andesite': (132, 135, 133),
    'cyan_concrete': (21, 119, 136), 'polished_blackstone': (53, 48, 56), 'iron_block': (220, 220, 220),
    'gold_block': (246, 208, 61), 'cyan_terracotta': (86, 91, 91),
}
FACES = [(0, 2, 6, 4), (1, 3, 7, 5), (0, 1, 5, 4), (2, 3, 7, 6), (0, 1, 3, 2), (4, 5, 7, 6)]


VIS_VIEWS = [(0, 0), (math.pi, 0), (math.pi / 2, 0), (-math.pi / 2, 0), (0, math.pi / 2), (0, -math.pi / 2),
             (0.6, -0.45), (-0.6, -0.45), (math.pi + 0.6, 0.45), (math.pi - 0.6, 0.45)]


def visibility(boxes):
    """여러 방향에서 그려서 조각마다 실제로 보이는 넓이 (평균) — 안에 숨은 조각 = 0"""
    out = {id(b): 0.0 for b in boxes}
    for view in VIS_VIEWS:
        bb = view_bbox(boxes, view)
        ext = max(bb[1] - bb[0], bb[3] - bb[2])
        px = 240 / ext                                   # 단위당 픽셀
        W = int((bb[1] - bb[0]) * px) + 20
        H = int((bb[3] - bb[2]) * px) + 20
        g, u = render(boxes, view, W, H, bb, ids=True)
        cnt = {}
        for row, urow in zip(g, u):
            for c, uc in zip(row, urow):
                if c is None:
                    continue
                # 지우면 밑에 드러나는 색과 얼마나 다른지 (같은 색이면 거의 0, 배경이면 1)
                if uc is None:
                    w = 1.0
                else:
                    a = COLORS.get(boxes[c].block, (128, 128, 128))
                    b = COLORS.get(boxes[uc].block, (128, 128, 128))
                    w = 0.15 + min(1.0, (abs(a[0] - b[0]) + abs(a[1] - b[1]) + abs(a[2] - b[2])) / 200)
                cnt[c] = cnt.get(c, 0) + w
        for i, n in cnt.items():
            out[id(boxes[i])] += n / (px * px) / len(VIS_VIEWS) * 2.0
    return out


def render(boxes, view, W, H, bbox, ids=False):
    yaw, pitch = view
    cy, sy, cp, sp = math.cos(yaw), math.sin(yaw), math.cos(pitch), math.sin(pitch)

    def proj(p):
        x, y, z = p
        x, z = x * cy - z * sy, x * sy + z * cy
        y, z = y * cp - z * sp, y * sp + z * cp
        return x, y, z
    polys = []
    for bi, b in enumerate(boxes):
        cs = [proj(c) for c in b.corners()]
        col = COLORS.get(b.block, (255, 0, 255))
        for fi, f in enumerate(FACES):
            pts = [cs[k] for k in f]
            ux, uy = pts[1][0] - pts[0][0], pts[1][1] - pts[0][1]
            vx, vy = pts[3][0] - pts[0][0], pts[3][1] - pts[0][1]
            ux2, uy2, uz2 = (pts[1][i] - pts[0][i] for i in range(3))
            vx2, vy2, vz2 = (pts[3][i] - pts[0][i] for i in range(3))
            nx, ny, nz = uy2 * vz2 - uz2 * vy2, uz2 * vx2 - ux2 * vz2, ux2 * vy2 - uy2 * vx2
            ln = math.sqrt(nx * nx + ny * ny + nz * nz) or 1
            shade = 0.55 + 0.45 * abs(ny / ln * 0.6 + nz / ln * 0.8)
            depth = sum(p[2] for p in pts) / 4
            polys.append((depth, [(p[0], p[1]) for p in pts], bi if ids else tuple(min(255, int(c * shade)) for c in col)))
    polys.sort(key=lambda t: -t[0])           # 먼 것부터 (z 큰 쪽이 뒤)
    allp = [pt for _, ps, _ in polys for pt in ps]
    minx, maxx = bbox[0], bbox[1]
    miny, maxy = bbox[2], bbox[3]
    sc = min((W - 20) / (maxx - minx), (H - 20) / (maxy - miny))
    ox = (W - (maxx - minx) * sc) / 2 - minx * sc
    oy = (H - (maxy - miny) * sc) / 2 + maxy * sc
    grid = [[None] * W for _ in range(H)]
    under = [[None] * W for _ in range(H)] if ids else None
    for _, ps, col in polys:
        sp_ = [(ox + x * sc, oy - y * sc) for x, y in ps]
        y0 = max(0, int(min(p[1] for p in sp_)))
        y1 = min(H - 1, int(max(p[1] for p in sp_)) + 1)
        for yy in range(y0, y1 + 1):
            yc = yy + 0.5
            xs = []
            for k in range(4):
                (xa, ya), (xb, yb) = sp_[k], sp_[(k + 1) % 4]
                if (ya <= yc < yb) or (yb <= yc < ya):
                    xs.append(xa + (yc - ya) * (xb - xa) / (yb - ya))
            xs.sort()
            for k in range(0, len(xs) - 1, 2):
                for xx in range(max(0, int(xs[k] + 0.5)), min(W, int(xs[k + 1] + 0.5))):
                    if ids:
                        prev = grid[yy][xx]
                        if prev is not None and prev != col:
                            under[yy][xx] = prev
                    grid[yy][xx] = col
    return (grid, under) if ids else grid


def fast_png(path, grid, bg):
    import struct
    import zlib
    h, w = len(grid), len(grid[0])
    raw = bytearray()
    for row in grid:
        raw.append(0)
        for c in row:
            raw.extend(c if c else bg)

    def chunk(t, dd):
        return struct.pack('>I', len(dd)) + t + dd + struct.pack('>I', zlib.crc32(t + dd) & 0xffffffff)
    open(path, 'wb').write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 2, 0, 0, 0))
                           + chunk(b'IDAT', zlib.compress(bytes(raw), 6)) + chunk(b'IEND', b''))


def view_bbox(boxes, view):
    yaw, pitch = view
    cy, sy, cp, sp = math.cos(yaw), math.sin(yaw), math.cos(pitch), math.sin(pitch)
    xs, ys = [], []
    for b in boxes:
        for x, y, z in b.corners():
            x, z = x * cy - z * sy, x * sy + z * cy
            y = y * cp - z * sp
            xs.append(x)
            ys.append(y)
    return min(xs), max(xs), min(ys), max(ys)


def main():
    src, dst, ratio, prev = sys.argv[1], sys.argv[2], float(sys.argv[3]), sys.argv[4]
    os.makedirs(prev, exist_ok=True)
    parts_root = os.path.join(src, 'data', 'vanilla_mesh', 'function', 'parts')
    for model in sorted(os.listdir(parts_root)):
        files = sorted(os.listdir(os.path.join(parts_root, model)))
        orig = []
        for f in files:
            orig += parse(os.path.join(parts_root, model, f))
        target = int(round(len(orig) * ratio))
        red, mg, dl = reduce(orig, target)
        print(f'{model}: {len(orig)} -> {len(red)} (합침 {mg}, 지움 {dl})')
        # 출력 : 파트 파일은 하나로 (명령 수가 줄었으니)
        out_dir = os.path.join(dst, 'data', 'vanilla_mesh', 'function', 'parts', model)
        os.makedirs(out_dir, exist_ok=True)
        for f in os.listdir(out_dir):
            os.remove(os.path.join(out_dir, f))
        lines = [emit(b) for b in red]
        chunk = 250
        names = []
        for k in range(0, len(lines), chunk):
            name = '%02d' % (k // chunk + 1)
            names.append(name)
            open(os.path.join(out_dir, name + '.mcfunction'), 'w', encoding='utf-8', newline='\n').write('\n'.join(lines[k:k + chunk]) + '\n')
        spawn = os.path.join(dst, 'data', 'vanilla_mesh', 'function', 'spawn', model + '.mcfunction')
        head = [l for l in open(os.path.join(src, 'data', 'vanilla_mesh', 'function', 'spawn', model + '.mcfunction'), encoding='utf-8') if l.startswith('#')]
        open(spawn, 'w', encoding='utf-8', newline='\n').write(''.join(head) + ''.join(f'function vanilla_mesh:parts/{model}/{n}\n' for n in names))
        # 미리보기 : 옆 · 비스듬히, 위 = 원본 / 아래 = 축소
        W, H = 900, 300
        rows = []
        for view in [(0.0, 0.0), (0.6, -0.45)]:
            bb = view_bbox(orig, view)
            a = render(orig, view, W, H, bb)
            b = render(red, view, W, H, bb)
            rows.append([ra + [None] * 10 + rb for ra, rb in zip(a, b)])
        grid = rows[0] + [[None] * len(rows[0][0])] * 10 + rows[1]
        fast_png(os.path.join(prev, f'{model}_compare.png'), grid, (244, 245, 246))
        print('  미리보기 저장', flush=True)


if __name__ == '__main__':
    main()
