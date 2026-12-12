"""다른 상수로 계산하는 static final 을 메서드로 바꿈 (patch 값으로 매번 계산)
사용 : python -I tools/derived_to_method.py <파일> <상수> <메서드이름>"""
import re, sys
path, name, meth = sys.argv[1:4]
s = open(path, encoding='utf-8').read()
m = re.search(r'\n([ \t]*)private static final (double|int|long) ' + re.escape(name) + r'\s*=\s*([^;]+);([^\n]*)', s)
if not m:
    sys.exit('못 찾음')
ind, typ, expr, tail = m.groups()
note = tail.strip().lstrip('/').strip()
rep = f'\n{ind}/** {note or name} — /rk-patch 값으로 매번 계산 */\n{ind}private static {typ} {meth}() {{\n{ind}    return {expr.strip()};\n{ind}}}'
s = s[:m.start()] + rep + s[m.end():]
s = re.sub(r'(?<![\w.])' + re.escape(name) + r'(?![\w(])', meth + '()', s)
open(path, 'w', encoding='utf-8').write(s)
print('ok', name, '->', meth + '()')
