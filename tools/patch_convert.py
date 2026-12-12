"""
능력 파일의 상수를 Patch.Val 로 바꾸는 도구 (/rk-patch 용)

사용 : python -I tools/patch_convert.py <AbilityNN_이름.java> <spec.txt>

spec.txt 형식 (한 줄에 하나, # 은 주석) :
    묶음 이름 | 상수1 상수2 ...
예 :
    right F | COOLDOWN BASE_DURATION DURATION_PER_AP
    riding left | EGG_DAMAGE_RATIO BASE_EGGS

하는 일
  - `private static final double X = 값; // 설명`  →  `private static final Patch.Val X = Patch.of(NN, "묶음", "x", 값, "설명");`
    (int · long → Patch.ofInt, 설명이 없으면 상수 이름)
  - 파일 안에서 X 를 쓰는 곳  →  X.d() (double) · X.i() (int) · X.l() (long)
  - 상수 선언은 spec 순서대로 '// ===== /rk-patch' 블록으로 모아 첫 상수 자리에 둠
  - spec 에 없는 상수는 그대로 (연출 · 물리 값)
"""
import re
import sys

src_path, spec_path = sys.argv[1], sys.argv[2]
src = open(src_path, encoding='utf-8').read()
m = re.search(r'Ability(\d+)_', src_path)
ability = int(m.group(1))

spec = []  # (category, name)
for line in open(spec_path, encoding='utf-8'):
    line = line.split('#', 1)[0].strip()
    if not line:
        continue
    cat, names = line.split('|', 1)
    for n in names.split():
        spec.append((cat.strip(), n))

decl_re = r'^([ \t]*)(?:private |public |protected )?static final (double|int|long|float) {name}\s*=\s*([^;]+);[ \t]*(?://[ \t]*(.*))?$'
lines = src.split('\n')
decls = {}
for cat, name in spec:
    rx = re.compile(decl_re.format(name=re.escape(name)))
    hits = [i for i, l in enumerate(lines) if rx.match(l)]
    if len(hits) != 1:
        sys.exit(f'{name}: 선언을 {len(hits)}개 찾음 (1개여야 함)')
    i = hits[0]
    indent, typ, expr, note = rx.match(lines[i]).groups()
    decls[name] = (i, indent, typ, expr.strip(), (note or name).strip())

first = min(d[0] for d in decls.values())
indent = decls[spec[0][1]][1]
block = [indent + '// ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) ====='];
for cat, name in spec:
    _, _, typ, expr, note = decls[name]
    note_s = note.replace('\\', '\\\\').replace('"', '\\"')
    fn = 'Patch.ofInt' if typ in ('int', 'long') else 'Patch.of'
    block.append(f'{indent}private static final Patch.Val {name} = {fn}({ability}, "{cat}", "{name.lower()}", {expr}, "{note_s}");')
block.append(indent + '// ===== 여기까지 =====')

remove = {d[0] for d in decls.values()}
out = []
for i, l in enumerate(lines):
    if i == first:
        out.extend(block)
    if i in remove:
        continue
    out.append(l)
src = '\n'.join(out)

# 쓰는 곳 바꾸기 (선언 블록 밖에서만)
suffix = {'double': '.d()', 'float': '.d()', 'int': '.i()', 'long': '.l()'}
head, rest = src.split(block[-1], 1)
pre, blk = head.split(block[0], 1)
for cat, name in spec:
    typ = decls[name][2]
    pat = re.compile(r'(?<![\w.])' + re.escape(name) + r'(?![\w(])')
    pre = pat.sub(name + suffix[typ], pre)
    rest = pat.sub(name + suffix[typ], rest)
src = pre + block[0] + blk + block[-1] + rest

if 'import org.ratta.minecraftCookieAbility.ability.Patch;' not in src:
    src = re.sub(r'(import org\.ratta\.minecraftCookieAbility\.ability\.[A-Za-z]+;\n)',
                 r'\1import org.ratta.minecraftCookieAbility.ability.Patch;\n', src, count=1)
open(src_path, 'w', encoding='utf-8').write(src)
print(f'{ability}번 : {len(spec)}개 변환')
