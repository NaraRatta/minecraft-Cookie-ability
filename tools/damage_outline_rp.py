# -*- coding: utf-8 -*-
"""피해 숫자 흰 테두리 글씨 (Claude, 2026-12-31) — hptextbar 가 씀
python tools/damage_outline_rp.py <원래 팩.zip (v70)> <결과.zip> [미리보기.png]
cookie_damage:num_normal (기본 글꼴 굵게 모양) · num_special (Cinzel Black, 팩 안의 ttf 로 그림)
  0-9 .            = 색 있는 숫자
  U+E010 ~ E01A    = 그 숫자의 테두리 (속이 빔 → 앞뒤 순서가 바뀌어도 숫자를 안 가림)
  U+E020 ~ E02A    = 테두리 폭만큼 되돌아감      U+E030 ~ E03A = 숫자 뒤 간격 맞춤      U+E040 = 맨 앞 맞춤
쓰는 순서 : E040, 그리고 글자마다 [테두리 · 되돌아감 (흰색)] [숫자 · 간격 (색)]
"""
import io
import json
import sys
import zipfile
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

CH = '0123456789.'
K = 4                 # 글꼴 1칸 = 4 텍셀
SS = 8                # 그릴 때 확대
PIX = {'0': '01110 10001 10011 10101 11001 10001 01110', '1': '00100 01100 00100 00100 00100 00100 11111',
       '2': '01110 10001 00001 00110 01000 10001 11111', '3': '01110 10001 00001 00110 00001 10001 01110',
       '4': '00011 00101 01001 10001 11111 00001 00001', '5': '11111 10000 11110 00001 00001 10001 01110',
       '6': '00110 01000 10000 11110 10001 10001 01110', '7': '11111 10001 00001 00010 00100 00100 00100',
       '8': '01110 10001 10001 01110 10001 10001 01110', '9': '01110 10001 10001 01111 00001 00010 01100',
       '.': '0 0 0 0 0 1 1'}


def disc(img, r):
    """둥글게 r 픽셀 넓히기"""
    out = img
    for dy in range(-r, r + 1):
        dx = int((r * r - dy * dy) ** 0.5)
        row = img
        done = 0
        while done < dx:                                   # 가로로 dx 만큼
            s = min(dx - done, max(1, done + 1))
            row = ImageChops.lighter(row, ImageChops.lighter(ImageChops.offset(row, s, 0), ImageChops.offset(row, -s, 0)))
            done += s
        out = ImageChops.lighter(out, ImageChops.offset(row, 0, dy))
    return out


def glyphs_normal():
    res = {}
    for c in CH:
        rows = PIX[c].split()
        w = len(rows[0]) + 1                               # 굵게 = 오른쪽으로 1칸 겹쳐 그림
        im = Image.new('L', (w * K * SS, 7 * K * SS))
        d = ImageDraw.Draw(im)
        for y, r in enumerate(rows):
            for x, v in enumerate(r):
                if v == '1':
                    d.rectangle([x * K * SS, y * K * SS, (x + 2) * K * SS - 1, (y + 1) * K * SS - 1], fill=255)
        res[c] = (im, 0)
    return res, 7 * K


def glyphs_special(ttf):
    f = ImageFont.truetype(io.BytesIO(ttf), 11 * K * SS)
    top = min(f.getbbox(c, anchor='ls')[1] for c in CH)
    bottom = max(f.getbbox(c, anchor='ls')[3] for c in CH)
    up = -(-(-top) // SS)                                  # 기준선 위 텍셀
    down = max(0, -(-bottom // SS))
    res = {}
    for c in CH:
        x0, _, x1, _ = f.getbbox(c, anchor='ls')
        im = Image.new('L', (x1 - x0, (up + down) * SS))
        ImageDraw.Draw(im).text((-x0, up * SS), c, fill=255, font=f, anchor='ls')
        res[c] = (im, 0)
    return res, up


def build(glyphs, up, line, gap):
    """line = 테두리 두께 (텍셀), gap = 글자 사이 (텍셀). → (그림, 폰트 json, 미리보기용 칸)"""
    m = line + 1
    tall = max(g.height for g, _ in glyphs.values()) // SS
    base = -(-(m + up) // K) * K                           # 기준선을 K 배수로
    cw = max(-(-g.width // SS) for g, _ in glyphs.values()) + 2 * m
    ch = -(-(base - up + tall + m) // K) * K
    sheet = Image.new('RGBA', (cw * len(CH), ch * 2))
    adv, info = {}, {}
    for i, c in enumerate(CH):
        big = Image.new('L', (cw * SS, ch * SS))
        big.paste(glyphs[c][0], (m * SS, (base - up) * SS))
        fat = disc(big, line * SS)
        inner = ImageChops.invert(disc(ImageChops.invert(big), SS))      # 숫자를 1텍셀 줄인 것 = 비울 곳
        ring = ImageChops.subtract(fat, inner)
        cells = [x.resize((cw, ch), Image.BOX) for x in (big, ring)]
        ink = -(-glyphs[c][0].width // SS)
        a = []
        for r, x in enumerate(cells):
            x = x.point(lambda v: 0 if v < 26 else v)      # 마크가 어차피 안 그림 (알파 0.1)
            rgba = Image.new('RGBA', (cw, ch), (255, 255, 255, 0))
            rgba.putalpha(x)
            sheet.paste(rgba, (i * cw, r * ch))
            a.append(int(0.5 + x.getbbox()[2] / K) + 1)    # 마크 bitmap 글꼴의 폭 계산
        adv[chr(0xE020 + i)] = -a[1]
        adv[chr(0xE030 + i)] = (ink + gap) / K - a[0]
        info[c] = (i, ink + gap)
    adv[chr(0xE040)] = -(m - gap / 2) / K
    return sheet, adv, info, (cw, ch, m, base)


def font_json(name, adv, ch, base):
    return {'providers': [
        {'type': 'space', 'advances': adv},
        {'type': 'bitmap', 'file': 'cookie_damage:font/%s.png' % name, 'height': ch // K, 'ascent': base // K,
         'chars': [CH, ''.join(chr(0xE010 + i) for i in range(len(CH)))]},
        {'type': 'reference', 'id': 'minecraft:default'}]}


def draw(sheet, info, dim, text, col, zoom, gap):
    cw, ch, m, _ = dim
    w = sum(info[c][1] for c in text) + 2 * m
    im = Image.new('RGBA', (w, ch))
    for row in (1, 0):
        x = 0
        for c in text:
            i, step = info[c]
            cell = sheet.crop((i * cw, row * ch, i * cw + cw, row * ch + ch))
            tint = Image.new('RGBA', cell.size, (255, 255, 255, 255) if row else col)
            tint.putalpha(cell.getchannel('A'))
            im.alpha_composite(tint, (x, 0))
            x += step
    return im.resize((int(w * zoom), int(ch * zoom)), Image.BILINEAR)


if __name__ == '__main__':
    src, dst = sys.argv[1:3]
    with zipfile.ZipFile(src) as a:
        if any('cookie_damage/font/num_' in n for n in a.namelist()):
            sys.exit('이미 테두리 글씨가 든 팩')
        ttf = a.read('assets/cookie_damage/font/cinzel.ttf')
        made = {}
        for name, (g, up), line, gap in (('num_normal', glyphs_normal(), 3, 4), ('num_special', glyphs_special(ttf), 4, 5)):
            made[name] = build(g, up, line, gap) + (gap,)
        with zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as b:
            for i in a.infolist():
                b.writestr(i, a.read(i), zipfile.ZIP_DEFLATED)
            for name, (sheet, adv, info, dim, gap) in made.items():
                png = io.BytesIO()
                sheet.save(png, 'PNG', optimize=True)
                js = json.dumps(font_json(name, adv, dim[1], dim[3]), indent=1).encode()
                for path, data in (('font/%s.json' % name, js), ('textures/font/%s.png' % name, png.getvalue())):
                    b.writestr(zipfile.ZipInfo('assets/cookie_damage/' + path, (2026, 12, 31, 0, 0, 0)), data, zipfile.ZIP_DEFLATED)
                print(name, sheet.size, dim, adv)
    if len(sys.argv) > 3:
        cols = [(0xFF, 0x55, 0x55), (0x9C, 0x9C, 0xF0), (0x4C, 0xD0, 0x7A), (0xF4, 0xEE, 0xE8), (0xFF, 0xE0, 0x8A)]
        bgs = [(40, 44, 40), (96, 140, 70), (130, 175, 255), (235, 240, 245)]
        pv = Image.new('RGBA', (1500, 760), (0, 0, 0, 255))
        for bi, bg in enumerate(bgs):
            ImageDraw.Draw(pv).rectangle([0, bi * 190, 1500, bi * 190 + 190], fill=bg)
            for ci, c in enumerate(cols):
                for r, (name, z, t) in enumerate((('num_special', 1.6, '1234.5'), ('num_normal', 1.4, '67890.2'))):
                    s, _, info, dim, gap = made[name]
                    pv.alpha_composite(draw(s, info, dim, t, c + (255,), z, gap), (10 + ci * 298, bi * 190 + 8 + r * 95))
        pv.save(sys.argv[3])
