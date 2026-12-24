"""
능력 피해 계산표 데이터 만들기 (Claude, 2026-12-01)
사용법 : python -I tools/damage_table.py <ability-descriptions.yml> <HANDOFF.md> <출력.json> [출력.html] [템플릿 이름]
  템플릿 기본 = damage_calc_template.html, 합본 도감 (메모 칸) = ability_book_template.html (2026-12-04)
  출력.html 을 주면 tools/damage_calc_template.html 의 /*DATA*/ 자리에 데이터를 넣은 계산기 페이지도 만듦

ability-descriptions.yml 의 설명 줄에서 피해 계수를 뽑음 :
  - "공격력 N%" · "순수 공격력 N%" · "공격력의 N%" · "발당 N%" · "알당 N%" · "화살당 N%" · "N% 피해" · "피해 N%"  → 공격력 × N%
  - 바로 뒤 " + 마법 M%"                    → + 마법 × M%
  - 바로 뒤 " + 마법 A당 B" (단위 없음)       → + (마법 / A) × B
  - "피해 N + 마법 A당 B" · "마법 A당 B + 공격력 N%" 같은 고정 피해도 처리
  - 앞에 + · − 가 붙은 % (피해 +50% 같은 증가량), 이동 · 속도 · 체력 · 회복 · 확률 · 감소 문맥은 계수가 아님
애드온 (2026-12-25) : yml 옆 src/main/java 의 AbilityNN_*.java 에서 AddOn.of(이름, 아이콘, 설명…) 을 읽음 → 게임 문구 그대로.
HANDOFF.md 5번 표 (번호 · 이름 · 주요 키 · 쿨타임 칸) 도 같이 넣음.
"""
import glob
import json
import os
import re
import sys

KINDS = ("ad", "ap", "cdx", "cd", "cc", "ok", "g", "w", "d", "r")


def flatten(s):
    """색 · 마우스 표시 {종류:글자|설명|…} → 계수를 뽑을 평문 : 글자 (설명 설명) (2026-12-06)"""
    out, i = [], 0
    while i < len(s):
        if s[i] == "{":
            c = s.find(":", i)
            if 0 < c - i <= 4 and s[i + 1:c] in KINDS:
                parts, cur, depth, j = [], [], 0, c + 1
                while j < len(s):
                    ch = s[j]
                    if ch == "{":
                        depth += 1
                    if ch == "}":
                        if depth == 0:
                            break
                        depth -= 1
                    if ch == "|" and depth == 0:
                        parts.append("".join(cur)); cur = []; j += 1; continue
                    cur.append(ch); j += 1
                if j < len(s):
                    parts.append("".join(cur))
                    if s[i + 1:c] in ("d", "r"):
                        out.append("(" + " ".join(flatten(p) for p in parts) + ")")
                    else:
                        out.append(flatten(parts[0]))
                        if len(parts) > 1:
                            out.append(" (" + " ".join(flatten(p) for p in parts[1:]) + ")")
                    i = j + 1
                    continue
        out.append(s[i]); i += 1
    return "".join(out)
NUM = r"(\d+(?:\.\d+)?)"
UNIT_AFTER = re.compile(r"^\s*(m|초|칸|개|발|틱|블록|%|마리|번|회|단계|칸|레벨)")
NOT_DMG = ("받은", "분신", "막은", "이동", "속도", "체력", "회복", "확률", "감소", "흡혈", "방어", "넉백", "공격속도", "쿨타임", "가속", "과열", "탄퍼짐", "차지율", "배고픔", "할인", "환급", "수수료")


def unq(v):
    v = v.strip()
    if len(v) >= 2 and v[0] == '"' and v[-1] == '"':
        v = v[1:-1]
    return v.replace('\\"', '"')


def load_yml(path):
    """ability-descriptions.yml : name · lines · terms (k · c · lines) — 2026-12-06 용어 형식"""
    out = {}
    cur = term = mode = None
    for ln in open(path, encoding="utf-8"):
        ln = ln.rstrip("\n")
        m = re.match(r"^(\d+):\s*$", ln)
        if m:
            cur = {"id": int(m.group(1)), "name": "", "lines": [], "terms": {}}
            out[cur["id"]] = cur
            term = mode = None
            continue
        if cur is None:
            continue
        m = re.match(r"^  name:\s*(.+?)\s*$", ln)
        if m:
            cur["name"] = unq(m.group(1))
            continue
        if ln.strip() in ("lines:", "terms:") and ln.startswith("  ") and not ln.startswith("   "):
            mode = ln.strip()[:-1]
            continue
        if mode == "terms":
            m = re.match(r"^    - k:\s*(.+?)\s*$", ln)
            if m:
                term = cur["terms"][unq(m.group(1))] = {"lines": []}
                continue
            m = re.match(r"^      c:\s*(\S+)\s*$", ln)
            if m and term is not None:
                term["c"] = m.group(1)
                continue
        m = re.match(r'^\s+-\s+"(.*)"\s*$', ln)
        if m:
            v = m.group(1).replace('\\"', '"')
            if mode == "lines":
                cur["lines"].append(v)
            elif mode == "terms" and term is not None:
                term["lines"].append(v)
    return out


def is_dmg(k, t):
    """피해 용어 = 색이 공격력 · 마법이고 이름에 % 나 '피해' 가 있거나 설명에 '피해'"""
    return t.get("c") in ("ad", "ap") and ("%" in k or "피해" in k or "피해" in " ".join(t["lines"]))


QREF = re.compile(r"'([^']+)'")


def dmg_rows(a):
    """본문 줄마다 (용어 안까지 따라가며) 피해 용어 1줄 계산식에서 계수 — 같은 용어는 한 번"""
    terms, rows, done = a.get("terms", {}), [], set()
    for li, line in enumerate(a["lines"]):
        stack = [(line, None)]
        seen = set()
        while stack:
            text, parent = stack.pop(0)
            for m in QREF.finditer(text):
                k = m.group(1)
                if k not in terms or k in seen:
                    continue
                seen.add(k)
                t = terms[k]
                if is_dmg(k, t) and k not in done and t["lines"]:
                    done.add(k)
                    ctx = context(flatten(text), flatten(text[:m.start()]).__len__()) if parent is None else parent
                    for e in parse_line(flatten(t["lines"][0])):
                        e["ctx"] = (ctx + " " + k).strip()
                        e["line"] = li
                        rows.append(e)
                for sub in t["lines"]:
                    stack.append((sub, k))
    return rows


def load_table(path):
    rows = {}
    for ln in open(path, encoding="utf-8"):
        m = re.match(r"^\|\s*(\d+)\s*\|(.*)\|\s*$", ln)
        if not m:
            continue
        cells = [c.strip() for c in m.group(2).split("|")]
        if len(cells) >= 3:
            rows[int(m.group(1))] = {"name": cells[0], "keys": cells[1], "cool": cells[2]}
    return rows


STR = r'"(?:[^"\\]|\\.)*"'
ADDON = re.compile(r"AddOn\.of\(\s*(" + STR + r")\s*,\s*Material\.\w+\s*((?:,\s*" + STR + r"\s*)*)\)")


def load_addons(yml):
    """능력 번호 → [{name, lines}]. 게임 폭에 맞춰 끊은 줄은 문장 끝 (. 나 닫는 괄호) 까지 이어 붙임"""
    root = os.path.join(os.path.dirname(os.path.abspath(yml)), "..", "java")
    out = {}
    for path in glob.glob(os.path.join(root, "**", "Ability[0-9]*_*.java"), recursive=True):
        src = open(path, encoding="utf-8").read()
        got = []
        for m in ADDON.finditer(src):
            lines = []
            for s in map(json.loads, re.findall(STR, m.group(2))):
                if lines and not lines[-1].endswith((".", ")")):
                    lines[-1] += " " + s
                else:
                    lines.append(s)
            got.append({"name": json.loads(m.group(1)), "lines": lines})
        if len(got) != src.count("AddOn.of("):
            raise SystemExit("애드온을 다 못 읽음 : " + path)
        if got:
            out[int(re.match(r"Ability(\d+)_", os.path.basename(path)).group(1))] = got
    return out


TOKENS = [
    re.compile(r"(?:순수 )?공격력(?:의)? " + NUM + r"%"),
    re.compile(r"(?:발당|알당|화살당|발당 피해|알당 피해)(?:량)? " + NUM + r"%"),
    re.compile(NUM + r"% 피해"),
    re.compile(r"피해(?:량)? " + NUM + r"%"),
]
AP_PCT = re.compile(r"^\s*\+\s*마법 " + NUM + r"%")
AP_PER = re.compile(r"^\s*\+\s*마법 " + NUM + r"당 " + NUM)
FLAT = re.compile(r"피해 " + NUM + r" \+ 마법 " + NUM + r"당 " + NUM)
AP_FIRST = re.compile(r"마법 " + NUM + r"당 " + NUM + r" \+ 공격력 " + NUM + r"%")


def context(line, start):
    """계수 앞쪽 문맥 (기술 이름 쪽) — 앞 30자, 대괄호 키는 살림"""
    head = line[:start]
    cut = max(head.rfind(". "), head.rfind(" / "), head.rfind(", "))
    seg = head[cut + 2:] if cut >= 0 and len(head) - cut > 6 else head
    return seg.strip(" :,(")[-40:]


def parse_line(line):
    found = []
    used = []

    def overlaps(a, b):
        return any(not (b <= u0 or a >= u1) for u0, u1 in used)

    for m in AP_FIRST.finditer(line):
        a, b, atk = float(m.group(1)), float(m.group(2)), float(m.group(3))
        found.append({"atk": atk / 100, "apPct": 0, "apPer": [a, b], "flat": 0, "text": m.group(0), "ctx": context(line, m.start())})
        used.append((m.start(), m.end()))
    for m in FLAT.finditer(line):
        if overlaps(m.start(), m.end()):
            continue
        found.append({"atk": 0, "apPct": 0, "apPer": [float(m.group(2)), float(m.group(3))], "flat": float(m.group(1)),
                      "text": m.group(0), "ctx": context(line, m.start())})
        used.append((m.start(), m.end()))
    for rx in TOKENS:
        for m in rx.finditer(line):
            if overlaps(m.start(), m.end()):
                continue
            before = line[max(0, m.start() - 2):m.start()]
            if "+" in before or "−" in before or "-" in before[-1:]:
                continue                                   # 피해 +50% 같은 증가량
            pre = line[max(0, m.start() - 8):m.start()]
            if any(k in pre for k in NOT_DMG):
                continue
            pct = float(m.group(1))
            if pct <= 0:
                continue
            entry = {"atk": pct / 100, "apPct": 0, "apPer": None, "flat": 0, "text": m.group(0), "ctx": context(line, m.start())}
            rest = line[m.end():]
            mm = AP_PCT.match(rest)
            if mm:
                entry["apPct"] = float(mm.group(1)) / 100
                entry["text"] += mm.group(0)
            else:
                mm = AP_PER.match(rest)
                if mm and not UNIT_AFTER.match(rest[mm.end():]):
                    entry["apPer"] = [float(mm.group(1)), float(mm.group(2))]
                    entry["text"] += mm.group(0)
            found.append(entry)
            used.append((m.start(), m.end() + (len(mm.group(0)) if mm else 0)))
    found.sort(key=lambda e: line.find(e["text"].split(" +")[0]))
    return found


# 문장 모양이 달라 자동으로 못 뽑는 것 (손으로) — add = 더함, replace = 자동 대신. 2026-12-01
def E(ctx, atk=0.0, apPct=0.0, apPer=None, flat=0.0, note=""):
    return {"atk": atk, "apPct": apPct, "apPer": apPer, "flat": flat, "text": note or ctx, "ctx": ctx, "line": -1}


MANUAL = {
    9: ("add", [E("손도끼 차징 1초당", 0.15, note="공격력 × 15% × 차징 초 (1초 기준)")]),
    11: ("add", [E("송곳니 (고정)", 0, 0, [2, 0.5], 4, "4 + 마법 2당 0.5 고정 피해")]),
    32: ("add", [E("막기 반격 (막은 피해 부분 제외)", 0.40, note="공격력 40% + 막은 피해 × (10% + 마법 4당 1%)")]),
    38: ("replace_line", [E("해골 (3개)", 0, 0.5, None, 3, "3 + 마법 50%")]),
    39: ("add", [E("검 던지기 돌아오는 길", 0.10)]),
    64: ("add", [E("로노바 (날아간 거리 0m)", 0.50, note="공격력 × (50% + 1m 당 0.5% + 마법 2당 1%) — 거리 0m 기준, 마법은 아래 계산에 포함"),]),
    80: ("add", [E("통상 (연사 · 확산 우클릭 끝까지)", 1.25), E("관통 좌클릭 0단계", 0.75 * 0.75), E("관통 좌클릭 3단계", (0.75 + 0.3) * 0.75), E("관통 우클릭 끝까지 당김", 2.00),
                 E("연사 강사 알당 (3~6알)", 0.25), E("확산 강사 알당 (가까이, 2m 당 5% 감소)", 0.30), E("관통 강사 알당 (관통, 3번 나눠)", 0.40)]),
    92: ("add", [E("3 초코필드 다트 (화살 피해 기준)", 0.40)]),
}
# 2026-12-06 : 무기 · 모드 피해는 이제 용어 (terms) 에서 자동으로 읽음 → 42 · 71 · 72 · 78 · 84 · 89 손 계수 지움


def main():
    yml, handoff, out = sys.argv[1], sys.argv[2], sys.argv[3]
    abil = load_yml(yml)
    table = load_table(handoff)
    addons = load_addons(yml)
    data = []
    total = 0
    for i in sorted(abil):
        a = abil[i]
        rows = []
        rows = dmg_rows(a)
        if i in MANUAL:
            mode, extra = MANUAL[i]
            if mode == "replace_line":
                bad = {e["line"] for e in rows if any(k in e["text"] for k in ("50% 피해",))}
                rows = [e for e in rows if e["line"] not in bad]
            rows += [x for x in extra if x["atk"] or x["apPct"] or x["apPer"] or x["flat"] or x["text"]]
        total += len(rows)
        t = table.get(i, {})
        data.append({"id": i, "name": a["name"], "keys": t.get("keys", ""), "cool": t.get("cool", ""), "lines": a["lines"], "terms": a["terms"], "dmg": rows, "addons": addons.get(i, [])})
    json.dump(data, open(out, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    if len(sys.argv) > 4:
        name = sys.argv[5] if len(sys.argv) > 5 else "damage_calc_template.html"
        tpl = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), name), encoding="utf-8").read()
        js = json.dumps(data, ensure_ascii=False, separators=(",", ":")).replace("</", "<\\/")
        open(sys.argv[4], "w", encoding="utf-8").write(tpl.replace("/*DATA*/[]", js))
    print("abilities", len(data), "damage entries", total, "no-damage", sum(1 for d in data if not d["dmg"]), "add-ons", {k: len(v) for k, v in sorted(addons.items())})


if __name__ == "__main__":
    main()
