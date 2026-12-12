"""
능력 파일의 상수를 Patch.Val 로 바꾸는 도구 (/rk-patch 용)

사용 :
  python -I tools/patch_convert.py list <파일>                  : 상수 목록 + 코드에 직접 쓴 계수 후보 보기
  python -I tools/patch_convert.py convert <파일> <spec> [번호] : 변환 (번호 = 파일 이름에 번호가 없을 때)

spec 형식 (한 줄에 하나, # 은 주석) :
    묶음 이름 | 상수1 상수2 ...
예 :
    right F | COOLDOWN BASE_DURATION DURATION_PER_AP
    riding left | EGG_DAMAGE_RATIO BASE_EGGS

convert 가 하는 일
  - `static final double X = 값; // 설명` (한 줄에 여러 개 선언도 됨)
      →  `private static final Patch.Val X = Patch.of(NN, "묶음", "x", 값, "설명");`  (int · long → Patch.ofInt)
  - 파일 안에서 X 를 쓰는 곳 → X.d() (double · float) · X.i() (int) · X.l() (long)
  - 변환한 선언은 spec 순서대로 '// ===== /rk-patch' 블록으로 모아 첫 상수 자리에 둠
  - 안전 검사 (하나라도 걸리면 파일을 바꾸지 않음) :
      다른 static final 이 변환한 값으로 계산됨 (서버 켤 때 한 번만 계산 → patch 가 안 먹음),
      switch 의 case 로 쓰임, 변환한 값끼리 서로 참조
"""
import re
import sys

NUM = r'(double|int|long|float)'


def split_top(s, sep=','):
    out, depth, cur = [], 0, ''
    for ch in s:
        if ch in '([{':
            depth += 1
        elif ch in ')]}':
            depth -= 1
        if ch == sep and depth == 0:
            out.append(cur)
            cur = ''
        else:
            cur += ch
    out.append(cur)
    return out


DECL = re.compile(r'^([ \t]*)((?:private |public |protected )?static final ' + NUM + r'(\[\])? )(.+?);[ \t]*(?://[ \t]*(.*))?$')


def parse_decls(lines):
    """줄 번호 → (indent, prefix, type, [(name, expr)], comment)"""
    out = {}
    for i, l in enumerate(lines):
        m = DECL.match(l)
        if not m:
            continue
        indent, prefix, typ, arr, body, note = m.groups()
        if arr:
            typ += '[]'
        items = []
        ok = True
        for part in split_top(body):
            mm = re.match(r'\s*([A-Z][A-Z0-9_]*)\s*=\s*(.+?)\s*$', part, re.S)
            if not mm:
                ok = False
                break
            items.append((mm.group(1), mm.group(2)))
        if ok:
            out[i] = (indent, prefix, typ, items, (note or '').strip())
    return out


def class_doc(src):
    m = re.search(r'/\*\*(.*?)\*/\s*(?:@\w+\s*)*public (?:final )?class', src, re.S)
    if not m:
        return ''
    return '\n'.join(re.sub(r'^\s*\* ?', '', l) for l in m.group(1).strip('\n').split('\n'))


def cmd_list(path):
    src = open(path, encoding='utf-8').read()
    lines = src.split('\n')
    print(class_doc(src))
    print('----- 상수')
    for i, (indent, prefix, typ, items, note) in parse_decls(lines).items():
        names = ', '.join(f'{n}={e}' for n, e in items)
        print(f'{i + 1}: {typ} {names}' + (f'   // {note[:110]}' if note else ''))
    print('----- 코드에 직접 쓴 계수 후보')
    rx = re.compile(r'(getAttackDamage|getMagic|attackDamage|Cool\.[A-Z]+\s*,|setCooldown|abilityDamage)[^;]*?[^\w.]\d+\.\d+|[^\w.]\d+\.\d+\s*\*\s*(StatBridge|ap\b|atk\b|magic\b|damage\b)')
    for i, l in enumerate(lines):
        if rx.search(l) and 'static final' not in l:
            print(f'{i + 1}: {l.strip()[:170]}')


def arr_sub(name, base, text):
    """NAME[식] → NAME.d(식) · NAME.length → NAME.len(). 다른 식으로 쓰면 멈춤"""
    get = {'double': 'd', 'float': 'd', 'int': 'i', 'long': 'l'}[base]
    rx = re.compile(r'(?<![\w.])' + re.escape(name) + r'(?![\w(])')
    out, pos = '', 0
    for m in rx.finditer(text):
        if m.start() < pos:
            continue
        out += text[pos:m.start()]
        j = m.end()
        if text.startswith('.length', j) and not re.match(r'\w', text[j + 7:j + 8] or ' '):
            out += name + '.len()'
            pos = j + 7
        elif text[j:j + 1] == '[':
            depth, k = 0, j
            while True:
                if text[k] == '[':
                    depth += 1
                elif text[k] == ']':
                    depth -= 1
                    if depth == 0:
                        break
                k += 1
            inner = arr_sub(name, base, text[j + 1:k])
            out += f'{"(float) " if base == "float" else ""}{name}.{get}({inner})'
            pos = k + 1
        else:
            line = text[:m.start()].count('\n') + 1
            sys.exit(f'{name} 을 목록 그대로 씀 (변환 못 함) : ...{text[m.start():m.start() + 60]!r}')
    return out + text[pos:]


def cmd_convert(path, spec_path, ability=None):
    src = open(path, encoding='utf-8').read()
    if ability is None:
        m = re.search(r'Ability(\d+)_', path)
        ability = int(m.group(1))
    spec = []
    for line in open(spec_path, encoding='utf-8'):
        line = line.split('#', 1)[0].strip()
        if not line:
            continue
        cat, names = line.split('|', 1)
        for n in names.split():
            spec.append((cat.strip(), n))
    names = [n for _, n in spec]
    if len(set(names)) != len(names):
        sys.exit('spec 에 같은 이름이 두 번')

    lines = src.split('\n')
    decls = parse_decls(lines)
    found = {}
    for i, (indent, prefix, typ, items, note) in decls.items():
        for n, e in items:
            if n in names:
                if n in found:
                    sys.exit(f'{n}: 선언이 두 곳')
                found[n] = (i, indent, typ, e, note or n)
    missing = [n for n in names if n not in found]
    if missing:
        sys.exit('선언을 못 찾음 : ' + ' '.join(missing))

    word = {n: re.compile(r'(?<![\w.])' + re.escape(n) + r'(?![\w(])') for n in names}
    errors = []
    for n in names:
        for o in names:
            if o != n and word[o].search(found[n][3]):
                errors.append(f'{n} 의 기본값이 {o} 를 씀')
    # 남는 static final 이 변환한 값을 씀
    for i, (indent, prefix, typ, items, note) in decls.items():
        for n, e in items:
            if n in names:
                continue
            for o in names:
                if word[o].search(e):
                    errors.append(f'{i + 1}줄 {n} = {e}  ← {o} 로 계산 (서버 켤 때 한 번만)')
    for i, l in enumerate(lines):
        if i in decls:
            continue
        if re.search(r'static final', l) and not re.search(r'Patch\.', l):
            for o in names:
                if word[o].search(l):
                    errors.append(f'{i + 1}줄 static final 이 {o} 를 씀 : {l.strip()[:120]}')
        if re.match(r'^    (private|public|protected) ', l) and '(' not in l.split('=')[0] and 'static final' not in l and 'new Tokens(' not in l:
            for o in names:
                if word[o].search(l):
                    errors.append(f'{i + 1}줄 필드가 {o} 로 한 번만 계산 : {l.strip()[:120]}')
        for o in names:
            if re.search(r'\bcase\s+' + re.escape(o) + r'\b', l):
                errors.append(f'{i + 1}줄 case {o}')
    if errors:
        sys.exit('변환 안 함 :\n  ' + '\n  '.join(errors))

    first = min(found[n][0] for n in names)
    indent = found[spec[0][1]][1]
    head = indent + '// ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) ====='
    tail = indent + '// ===== 여기까지 ====='
    block = [head]
    for cat, n in spec:
        _, _, typ, expr, note = found[n]
        note_s = note.replace('\\', '\\\\').replace('"', '\\"')
        fn = 'Patch.ofInt' if typ in ('int', 'long') else 'Patch.of'
        if typ.endswith('[]'):
            base = typ[:-2]
            fn = 'Patch.ofIntList' if base in ('int', 'long') else 'Patch.ofList'
            expr = f'new {"double" if base == "float" else base}[]' + re.sub(r'(\d)[fF]\b', r'\1', expr)
        if typ == 'float':
            expr = re.sub(r'(\d)[fF]\b', r'\1', expr)
        block.append(f'{indent}private static final Patch.Val {n} = {fn}({ability}, "{cat}", "{n.lower()}", {expr}, "{note_s}");')
    block.append(tail)

    # 선언 줄에서 변환한 것만 빼기
    new_decl = {}
    for i in {found[n][0] for n in names}:
        ind, prefix, typ, items, note = decls[i]
        rest = [(n, e) for n, e in items if n not in names]
        if rest:
            body = ', '.join(f'{n} = {e}' for n, e in rest)
            new_decl[i] = f'{ind}{prefix}{body};' + (f'   // {note}' if note else '')
        else:
            new_decl[i] = None
    out = []
    for i, l in enumerate(lines):
        if i == first:
            out.extend(block)
        if i in new_decl:
            if new_decl[i] is not None:
                out.append(new_decl[i])
            continue
        out.append(l)
    src = '\n'.join(out)

    suffix = {'double': '.d()', 'float': '.d()', 'int': '.i()', 'long': '.l()'}
    pre, after = src.split(head, 1)
    blk, rest = after.split(tail, 1)
    for n in names:
        typ = found[n][2]
        if typ.endswith('[]'):
            pre = arr_sub(n, typ[:-2], pre)
            rest = arr_sub(n, typ[:-2], rest)
            continue
        rep = n + suffix[typ]
        if typ == 'float':
            rep = '(float) ' + rep
        pre = word[n].sub(rep, pre)
        rest = word[n].sub(rep, rest)
    src = pre + head + blk + tail + rest
    # Tokens 는 Patch.Val 을 그대로 받음 (쓸 때마다 읽음)
    src = re.sub(r'new Tokens\(([^;]*)\)', lambda m: 'new Tokens(' + re.sub(r'\b([A-Z][A-Z0-9_]*)\.[dil]\(\)', r'\1', m.group(1)) + ')', src)

    if 'import org.ratta.minecraftCookieAbility.ability.Patch;' not in src:
        if 'package org.ratta.minecraftCookieAbility.ability;' in src:
            pass
        elif re.search(r'import org\.ratta\.minecraftCookieAbility\.ability\.[A-Za-z]+;\n', src):
            src = re.sub(r'(import org\.ratta\.minecraftCookieAbility\.ability\.[A-Za-z]+;\n)',
                         r'\1import org.ratta.minecraftCookieAbility.ability.Patch;\n', src, count=1)
        else:
            src = re.sub(r'(package [\w.]+;\n)', r'\1\nimport org.ratta.minecraftCookieAbility.ability.Patch;\n', src, count=1)
    open(path, 'w', encoding='utf-8').write(src)
    print(f'{ability}번 : {len(spec)}개 변환')


if __name__ == '__main__':
    if sys.argv[1] == 'list':
        cmd_list(sys.argv[2])
    else:
        cmd_convert(sys.argv[2], sys.argv[3], int(sys.argv[4]) if len(sys.argv) > 4 else None)
