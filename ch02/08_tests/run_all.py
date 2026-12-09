"""모든 통합 시나리오를 차례로 돌리고 결과를 모아 보고한다.

시나리오를 따로 돌려도 되지만, 한 번에 돌려야 하는 이유가 있다. 요금 규칙을
고치면 계산기 시나리오뿐 아니라 미정산 집계와 대시보드 숫자까지 함께
달라진다. 하나만 돌려 통과한 것을 보고 안심하면, 나머지가 깨진 것을 다음
날에야 알게 된다.

사용 예:
    python 08_tests/run_all.py
"""

from __future__ import annotations

import subprocess
import sys
import time
from pathlib import Path

HERE = Path(__file__).resolve().parent

SCENARIOS = [
    ("scenario_01_entry_exit.py", "입차부터 출차·정산까지"),
    ("scenario_02_misread_fix.py", "오인식과 수동 수정"),
    ("scenario_03_fee_boundary.py", "요금 계산 경계값"),
    ("scenario_04_pass_discount.py", "정기권과 할인 중복"),
    ("scenario_05_unpaid.py", "미정산 내역과 결제 상태"),
    ("scenario_06_dashboard.py", "대시보드 데이터 검증"),
    ("scenario_07_vision.py", "인식 파이프라인 회귀"),
]


def main() -> int:
    print("=" * 72)
    print(" AI 스마트 주차장 — 통합 시나리오")
    print("=" * 72)

    results: list[tuple[str, bool, float, str]] = []
    for filename, title in SCENARIOS:
        started = time.perf_counter()
        completed = subprocess.run(
            [sys.executable, str(HERE / filename)],
            capture_output=True, text=True, cwd=HERE)
        elapsed = time.perf_counter() - started

        # 각 시나리오의 요약 줄만 뽑아 모은다. 전체 출력은 실패했을 때만 쓴다.
        summary = ""
        for line in completed.stdout.splitlines():
            if line.strip().startswith("총 ") and "단계" in line:
                summary = line.strip()
        ok = completed.returncode == 0
        results.append((title, ok, elapsed, summary))

        mark = "PASS" if ok else "FAIL"
        print(f"\n[{mark}] {title}  ({elapsed:.1f}초)")
        print(f"       {summary}")
        if not ok:
            # 실패한 단계만 보여 준다. 전체를 쏟아 내면 원인을 찾기 어렵다.
            for line in completed.stdout.splitlines():
                if "FAIL" in line:
                    print(f"       {line.strip()}")
            if completed.stderr.strip():
                print(f"       stderr: {completed.stderr.strip()[:200]}")

    passed = sum(1 for _, ok, _, _ in results if ok)
    total_time = sum(elapsed for _, _, elapsed, _ in results)

    print("\n" + "=" * 72)
    print(f" 시나리오 {len(results)}건 중 성공 {passed}건, "
          f"실패 {len(results) - passed}건  (총 {total_time:.1f}초)")
    print("=" * 72)
    return 0 if passed == len(results) else 1


if __name__ == "__main__":
    raise SystemExit(main())
