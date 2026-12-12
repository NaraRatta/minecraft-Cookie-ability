#!/bin/bash
# tools/pc.sh 번호...  : tools/patch_specs/번호.txt 로 변환
cd "$(dirname "$0")/.."
for n in "$@"; do
  f=$(ls src/main/java/org/ratta/minecraftCookieAbility/ability/abilities/Ability$(printf %02d $n)_*.java 2>/dev/null || ls src/main/java/org/ratta/minecraftCookieAbility/ability/abilities/Ability${n}_*.java)
  python3 -I tools/patch_convert.py convert "$f" tools/patch_specs/$n.txt || echo "!! $n 실패"
done
