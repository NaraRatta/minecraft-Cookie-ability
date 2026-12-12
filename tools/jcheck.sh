#!/bin/bash
# Paper 라이브러리 없이 javac 로 문법 · 우리 코드끼리의 타입 오류만 걸러 봄 (클라우드용)
cd "$(dirname "$0")/.."
out=${TMPDIR:-/tmp}/jcheck; mkdir -p $out
javac -proc:none -Xmaxerrs 1000000 -d $out $(find src/main/java -name '*.java') 2>&1 \
 | grep -A2 -E '^src.*error' \
 | awk '/^src.*error/{h=$0; next} {print h" || "$0; h=""}' \
 | grep -vE 'does not exist|cannot find symbol|does not override|method does not override' \
 | grep -E '^src' | sort -u
