"""충전기 폴링 작업자 실행 진입점.

    python3 charger_sync.py                       # 기본 10초 주기, 무한
    python3 charger_sync.py --rounds 6 --interval 2
    python3 charger_sync.py --base http://127.0.0.1:8702

모의 충전기 서버(09_charger_sim/server.py)가 떠 있어야 돈다. 5% 타임아웃이
섞여 들어오므로 몇 바퀴만 돌려도 재시도 로그를 실제로 볼 수 있다.
"""

from __future__ import annotations

import argparse
import logging
import os
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE / "app" / "charger"))

from charger_client import ChargerClient, ChargerError, RetryPolicy  # noqa: E402
from gap_tracker import GapTracker  # noqa: E402
from sync_worker import ChargerSyncWorker  # noqa: E402


def main() -> int:
    parser = argparse.ArgumentParser(description="충전기 폴링 작업자")
    parser.add_argument("--base", default=os.getenv("CHARGER_BASE_URL",
                                                    "http://127.0.0.1:8701"))
    parser.add_argument("--interval", type=float, default=10.0)
    parser.add_argument("--rounds", type=int, default=0)
    parser.add_argument("--budget", type=float, default=8.0)
    parser.add_argument("--gap-limit", type=int, default=600)
    args = parser.parse_args()

    logging.basicConfig(level=logging.INFO,
                        format="%(asctime)s %(levelname)-7s %(message)s",
                        datefmt="%H:%M:%S")

    client = ChargerClient(args.base,
                           policy=RetryPolicy(attempts=3, timeout_sec=2.0),
                           seed=11)
    try:
        chargers = [row["chargerId"] for row in client.list_chargers()]
    except ChargerError as exc:
        print(f"충전기 목록을 받지 못했다: {exc}")
        print("먼저 'python3 09_charger_sim/server.py' 를 실행한다.")
        return 1

    print(f"대상 충전기 {len(chargers)}대: {', '.join(chargers)}")
    worker = ChargerSyncWorker(client, chargers,
                               tracker=GapTracker(threshold_sec=args.gap_limit),
                               cycle_budget_sec=args.budget)

    history = worker.run_forever(interval_sec=args.interval,
                                 rounds=args.rounds)

    print()
    print("=" * 72)
    print("폴링 종료 요약")
    ok = sum(h.ok_count for h in history)
    fail = sum(len(h.failures) for h in history)
    skip = sum(len(h.skipped) for h in history)
    print(f"  바퀴 {len(history)}회 · 성공 {ok}건 · 실패 {fail}건 · "
          f"건너뜀 {skip}건")
    print(f"  {client.report()}")
    print(f"  {worker.tracker.report()}")

    stale = worker.tracker.stale_list()
    if stale:
        print("  임계 초과 충전기(UNKNOWN 판정 대상):")
        for charger_id, gap in stale:
            print(f"    {charger_id}  {gap:.0f}초")
    else:
        print("  임계를 넘긴 충전기 없음")

    print()
    print("마지막 바퀴의 판정 입력")
    for job in worker.build_inputs(history[-1]):
        ended = job.charge_ended_at.isoformat(timespec="seconds") \
            if job.charge_ended_at else "-"
        seen = job.last_seen_at.isoformat(timespec="seconds") \
            if job.last_seen_at else "-"
        print(f"  {job.charger_id:<10} {job.charger_kind:<5} "
              f"종료 {ended:<27} 관측 {seen:<27} 누락 {job.data_gap_sec}초")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
