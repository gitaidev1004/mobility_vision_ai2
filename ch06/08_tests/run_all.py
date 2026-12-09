"""통합 시나리오를 한 번에 돌린다.

    python 08_tests/run_all.py
    python 08_tests/run_all.py --only 3

성공·실패를 건수로 보고하고, 하나라도 실패하면 종료 코드 1을 돌려준다.
CI 에 걸어 두면 규칙이 깨진 순간 빌드가 멈춘다.
"""

from __future__ import annotations

import argparse
import time
import traceback

from scenarios import SCENARIOS


def main() -> int:
    parser = argparse.ArgumentParser(description="렌터카 통합 시나리오")
    parser.add_argument("--only", type=int, default=0, help="시나리오 번호 하나만")
    args = parser.parse_args()

    targets = SCENARIOS if not args.only else [SCENARIOS[args.only - 1]]
    total_pass = total_fail = 0
    started = time.perf_counter()

    for title, run in targets:
        results: list[tuple[str, bool]] = []

        def check(note: str, condition: bool) -> None:
            results.append((note, bool(condition)))

        print(f"\n{title}")
        try:
            run(check)
        except Exception:                      # noqa: BLE001
            results.append(("시나리오가 예외로 끝났다", False))
            traceback.print_exc()

        for note, good in results:
            mark = "PASS" if good else "FAIL"
            print(f"   {note:<34} {mark}")
            total_pass += good
            total_fail += not good

    elapsed = (time.perf_counter() - started) * 1000
    print(f"\n시나리오 {len(targets)}개 · 검증 {total_pass + total_fail}건 중 "
          f"성공 {total_pass}건, 실패 {total_fail}건 ({elapsed:.0f}ms)")
    return 0 if total_fail == 0 else 1


if __name__ == "__main__":
    raise SystemExit(main())
