"""서버 없이 돌릴 수 있는 점검을 한 번에 실행한다.

pip 나 npm 이 막힌 환경에서도 여기 모인 다섯 가지는 전부 돈다.
코드를 고친 뒤 이것만 돌려 봐도 큰 실수는 거의 걸린다.

사용 예:
    python 08_tests/run_all.py
"""

from __future__ import annotations

import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

STEPS = [
    ("파이썬 전체 컴파일", [sys.executable, "-m", "compileall", "-q", "."]),
    ("차량번호 근사 일치 규칙", [sys.executable, "03_recognition/fuzzy_plate.py"]),
    ("등록·예약 대조 규칙", [sys.executable, "03_recognition/match_vehicle.py"]),
    ("허용 시간 판정표", [sys.executable, "08_tests/window_matrix.py"]),
    ("입차 시나리오", [sys.executable, "08_tests/scenario_entry.py"]),
    ("화면 코드 문법", [sys.executable, "08_tests/check_vue_syntax.py",
                        "06_frontend/src"]),
    ("데이터 정합성", [sys.executable, "08_tests/db_integrity_check.py"]),
]


def main() -> int:
    results = []
    for label, command in STEPS:
        print(f"\n===== {label} " + "=" * (50 - len(label)))
        result = subprocess.run(command, cwd=ROOT)
        results.append((label, result.returncode == 0))

    print("\n" + "=" * 60)
    for label, ok in results:
        print(f"  {'PASS' if ok else 'FAIL'}  {label}")
    failed = sum(1 for _, ok in results if not ok)
    print(f"총 {len(results)}개 중 통과 {len(results) - failed}개, 실패 {failed}개")
    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
