#!/bin/sh
# .vue 파일의 <script> 블록만 뽑아 node --check 로 문법을 검사한다.
# Vite 없이도 문법 오류를 잡을 수 있어 커밋 전 점검에 쓴다.
set -e
fail=0
for file in $(find src -name '*.vue' | sort); do
  python3 - "$file" > /tmp/vue_check.mjs <<'PY'
import re, sys
text = open(sys.argv[1], encoding='utf-8').read()
blocks = re.findall(r'<script[^>]*>(.*?)</script>', text, re.S)
sys.stdout.write('\n'.join(blocks))
PY
  if node --check /tmp/vue_check.mjs 2>/dev/null; then
    echo "OK    $file"
  else
    echo "FAIL  $file"
    node --check /tmp/vue_check.mjs || true
    fail=1
  fi
done
for file in $(find src -name '*.js' | sort) vite.config.js; do
  node --check "$file" && echo "OK    $file"
done
exit $fail
