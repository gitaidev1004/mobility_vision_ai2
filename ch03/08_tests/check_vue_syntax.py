"""`.vue` 파일의 <script> 블록만 뽑아 node --check 로 문법을 검사한다.

Vite 를 띄우지 못하는 환경에서도 화면 코드의 문법 오류는 잡아야 한다.
`.vue` 는 그 자체로 자바스크립트가 아니라서 node 가 바로 읽지 못하므로,
<script setup> 안쪽만 떼어 임시 .mjs 로 적은 뒤 검사한다.

템플릿의 오류는 이 방법으로 잡히지 않는다. 그 부분은 Vite 를 띄울 수
있는 환경에서 `npm run build` 로 확인한다.

사용 예:
    python 08_tests/check_vue_syntax.py 06_frontend/src
"""

from __future__ import annotations

import re
import subprocess
import sys
import tempfile
from pathlib import Path

SCRIPT_BLOCK = re.compile(r"<script[^>]*>(.*?)</script>", re.S)


def check_js(path: Path) -> tuple[bool, str]:
    result = subprocess.run(["node", "--check", str(path)],
                            capture_output=True, text=True)
    return result.returncode == 0, result.stderr.strip()


def check_vue(path: Path, work: Path) -> tuple[bool, str]:
    text = path.read_text(encoding="utf-8")
    blocks = SCRIPT_BLOCK.findall(text)
    if not blocks:
        return True, "script 블록 없음"
    temp = work / (path.stem + ".mjs")
    temp.write_text("\n".join(blocks), encoding="utf-8")
    return check_js(temp)


def main() -> int:
    root = Path(sys.argv[1] if len(sys.argv) > 1 else "06_frontend/src")
    targets = sorted(list(root.rglob("*.vue")) + list(root.rglob("*.js")))
    if not targets:
        print(f"검사할 파일이 없다: {root}")
        return 1

    failed = 0
    with tempfile.TemporaryDirectory() as temp_dir:
        work = Path(temp_dir)
        for path in targets:
            if path.suffix == ".vue":
                ok, detail = check_vue(path, work)
            else:
                ok, detail = check_js(path)
            mark = "OK  " if ok else "FAIL"
            failed += not ok
            print(f"{mark} {path.relative_to(root)}")
            if not ok:
                print(f"     {detail.splitlines()[0] if detail else ''}")

    print("-" * 56)
    print(f"총 {len(targets)}개 중 통과 {len(targets) - failed}개, 실패 {failed}개")
    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
