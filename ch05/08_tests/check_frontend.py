"""프런트엔드 문법 검사.

Vite 를 돌릴 수 없는 환경에서도 `.vue` 의 `<script>` 블록과 `.js` 파일이
문법적으로 올바른지는 확인할 수 있다. `node --check` 는 파싱만 하므로
의존 패키지가 없어도 된다.

`.vue` 를 그대로 넘기면 안 된다. 템플릿과 스타일이 섞여 있어 자바스크립트
파서가 첫 줄에서 멈춘다. `<script>` 안쪽만 뽑아 `.mjs` 로 저장한 뒤
검사한다. ESM 확장자를 쓰는 이유는 `import` 구문 때문이다.

실행
    python3 08_tests/check_frontend.py
"""

from __future__ import annotations

import re
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent / "06_frontend"
SCRIPT_RE = re.compile(r"<script[^>]*>(.*?)</script>", re.S)


def extract(path: Path) -> str | None:
    """`.vue` 에서 `<script>` 안쪽만 뽑는다."""
    match = SCRIPT_RE.search(path.read_text(encoding="utf-8"))
    return match.group(1) if match else None


def check(source: str, label: str) -> tuple[bool, str]:
    """임시 `.mjs` 로 저장해 node --check 를 돌린다."""
    with tempfile.NamedTemporaryFile("w", suffix=".mjs", delete=False,
                                     encoding="utf-8") as handle:
        handle.write(source)
        temp = handle.name
    try:
        proc = subprocess.run(["node", "--check", temp],
                              capture_output=True, text=True)
        if proc.returncode == 0:
            return True, ""
        # 오류 메시지에 임시 파일 경로가 나오면 읽기 어렵다. 원래 이름으로 바꾼다.
        return False, proc.stderr.replace(temp, label).strip().split("\n")[0]
    finally:
        Path(temp).unlink(missing_ok=True)


def main() -> int:
    targets: list[tuple[Path, str]] = []
    for path in sorted(ROOT.rglob("*.js")):
        if "node_modules" in path.parts:
            continue
        targets.append((path, path.read_text(encoding="utf-8")))
    for path in sorted(ROOT.rglob("*.vue")):
        body = extract(path)
        if body is None:
            print(f"  건너뜀 {path.name} — <script> 블록 없음")
            continue
        targets.append((path, body))

    failed = 0
    for path, source in targets:
        label = str(path.relative_to(ROOT))
        ok, detail = check(source, label)
        mark = "OK  " if ok else "FAIL"
        print(f"  [{mark}] {label}")
        if not ok:
            print(f"         {detail}")
            failed += 1

    print()
    print(f"총 {len(targets)}개 파일 중 통과 {len(targets) - failed}개, "
          f"실패 {failed}개")
    return 0 if failed == 0 else 1


if __name__ == "__main__":
    raise SystemExit(main())
