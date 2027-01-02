# patch.yml 이름이 같은 능력 안에서 겹치는지 검사. 겹치면 컴파일은 되지만 서버에서 플러그인이 안 켜짐 (2027-01-02, (272))
# 쓰는 법 (저장소 루트에서) : python tools/check_patch_names.py
import collections, pathlib, re, sys

found = collections.defaultdict(list)
for f in pathlib.Path("src/main/java").rglob("*.java"):
    text = re.sub(r"/\*.*?\*/", "", f.read_text(encoding="utf-8"), flags=re.S)
    for m in re.finditer(r'Patch\.of(?:Int)?\(\s*(\d+)\s*,\s*"[^"]*"\s*,\s*"([^"]+)"', text):
        found[m.groups()].append(f.name)
bad = {k: v for k, v in found.items() if len(v) > 1}
for (ability, key), files in bad.items():
    print(f"{ability}번 {key} : {', '.join(files)}")
print(f"이름 {len(found)}개, 중복 {len(bad)}개")
sys.exit(bool(bad))
