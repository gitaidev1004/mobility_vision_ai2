#!/usr/bin/env bash
# .vue 파일의 <script> 블록만 뽑아 node --check 로 문법을 검사한다.
# Vite 를 설치하지 못하는 환경에서도 오타는 잡을 수 있다.
set -u
ROOT="$(cd "$(dirname "$0")" && pwd)"
TMP="$(mktemp -d)"
fail=0
total=0

for file in $(find "$ROOT/src" -name "*.js" | sort); do
    total=$((total + 1))
    cp "$file" "$TMP/check.mjs"
    if ! node --check "$TMP/check.mjs"; then
        echo "FAIL $file"
        fail=$((fail + 1))
    fi
done

for file in $(find "$ROOT/src" -name "*.vue" | sort); do
    total=$((total + 1))
    sed -n '/<script setup>/,/<\/script>/p' "$file" \
        | sed '1d;$d' > "$TMP/check.mjs"
    if [ ! -s "$TMP/check.mjs" ]; then
        sed -n '/<script>/,/<\/script>/p' "$file" | sed '1d;$d' > "$TMP/check.mjs"
    fi
    if ! node --check "$TMP/check.mjs"; then
        echo "FAIL $file"
        fail=$((fail + 1))
    fi
done

node --check "$ROOT/vite.config.js" || fail=$((fail + 1))
echo "검사 $total개 · 실패 $fail개"
rm -rf "$TMP"
exit $fail
