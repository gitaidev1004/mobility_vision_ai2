"""자바 업무 규칙과 파이썬 하네스가 같은 답을 내는지 확인한다.

번호 판정은 03_recognition/crosscheck_vectors.py 가 이미 확인한다. 여기서는
계약 상태 전이표를 맞춰 본다. 자바 하네스를 실제로 실행해 표를 받아 오고,
파이썬 하네스가 만든 표와 글자 단위로 비교한다.

    python 08_tests/crosscheck_rules.py
"""

from __future__ import annotations

import re
import subprocess
import sys
from pathlib import Path

from rental_core import TRANSITIONS, RuleError, next_status

BACKEND = Path(__file__).resolve().parent.parent / "05_backend"
ACTIONS = ["pickUp", "giveBack", "close", "cancel"]


def python_table() -> dict[tuple[str, str], str]:
    table: dict[tuple[str, str], str] = {}
    for status in TRANSITIONS:
        for action in ACTIONS:
            try:
                table[(status, action)] = next_status(status, action)
            except RuleError:
                table[(status, action)] = "거부"
    return table


def java_table() -> dict[tuple[str, str], str]:
    """자바 하네스를 실행해 전이표를 읽어 온다."""
    classes = BACKEND / "build" / "selfcheck"
    if not classes.exists():
        print("자바 하네스가 컴파일되어 있지 않다. 먼저 javac 로 빌드한다.")
        raise SystemExit(2)
    output = subprocess.run(
        ["java", "-Dstdout.encoding=UTF-8", "-cp", str(classes),
         "ContractStateSelfCheck"],
        capture_output=True, text=True, check=True).stdout

    table: dict[tuple[str, str], str] = {}
    for line in output.splitlines():
        parts = re.split(r"\s{2,}", line.strip())
        if len(parts) == 5 and parts[0] in TRANSITIONS:
            for action, value in zip(ACTIONS, parts[1:]):
                table[(parts[0], action)] = value
    return table


def main() -> int:
    left = java_table()
    right = python_table()
    mismatched = 0

    print(f"{'현재 상태':<12}{'행위':<10}{'자바':<12}{'파이썬':<12}")
    for key in sorted(right):
        java_value = left.get(key, "(없음)")
        same = java_value == right[key]
        mismatched += not same
        mark = "" if same else "   ← 불일치"
        print(f"{key[0]:<12}{key[1]:<10}{java_value:<12}{right[key]:<12}{mark}")

    print(f"\n전이 {len(right)}칸 비교: 일치 {len(right) - mismatched}칸, "
          f"불일치 {mismatched}칸")
    return 0 if mismatched == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
