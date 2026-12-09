"""모의 충전기 서버와 클라이언트의 왕복 시험.

09_charger_sim/server.py 를 먼저 띄워 두고 이 스크립트를 돌린다. 하는 일은
한 대의 충전기를 AVAILABLE 에서 CHARGING 까지 끌고 간 뒤 전류를 끊고,
커넥터가 꽂힌 채 남은 시간을 관찰하는 것이다. 그 사이 5% 타임아웃과 3%
고장이 섞여 들어오므로 재시도 로그가 실제로 찍힌다.

이 시험의 목적은 "정상 경로가 돌아간다"가 아니다. 통신이 끊긴 구간에서
우리가 들고 있는 값이 어떻게 변하는지 눈으로 보는 것이다. 마지막에
출력되는 데이터 누락 통계가 그 구간의 길이다.

실행
    python3 08_tests/charger_roundtrip.py
    python3 08_tests/charger_roundtrip.py http://127.0.0.1:8702
"""

from __future__ import annotations

import logging
import os
import sys
import time
from datetime import datetime, timedelta, timezone

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "04_ai_server", "app", "charger"))

from charger_client import ChargerClient, ChargerError, RetryPolicy  # noqa: E402
from gap_tracker import GapTracker  # noqa: E402
from mapper import display_label, session_state, to_occupancy_input  # noqa: E402

KST = timezone(timedelta(hours=9))
BASE = sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:8701"
TARGET = "CHG-A-01"

#: 폴링 간격(실제 초). 서버의 시간 배율이 60 이므로 모의 1분에 해당한다.
PACE_SEC = 1.0


def banner(text: str) -> None:
    print(f"\n--- {text} " + "-" * max(0, 56 - len(text)))


def poll(client: ChargerClient, tracker: GapTracker, label: str):
    """한 번 폴링하고 성공·실패를 누락 추적기에 기록한다.

    시각은 모두 충전기가 보고한 모의 시각을 기준으로 삼는다. 벽시계
    시각을 섞으면 시간 배율 때문에 종료 시각과 관측 시각이 몇 분씩
    어긋나 판정 입력이 엉뚱해진다. 현장에서도 마찬가지로 서버 시각이
    아니라 장비가 보고한 시각을 기준으로 맞춰야 한다.
    """
    try:
        status = client.status(TARGET)
        sim_now = status.reported_at or datetime.now(KST)
        tracker.ok(TARGET, moment=sim_now)
        gap = int(tracker.gap_sec(TARGET, now=sim_now))
        # 커넥터가 꽂혀 있는 동안은 카메라가 차량을 계속 보고 있다.
        seen = sim_now if status.is_plugged else None
        job = to_occupancy_input(status, last_seen_at=seen, data_gap_sec=gap)
        dwell = _dwell(status, sim_now)
        print(f"  {label:<8} {status.state:<10}"
              f"{display_label(status.state):<9}"
              f"전류 {status.current_a:>6.1f}A  "
              f"적산 {status.energy_wh:>6d}Wh  SOC {status.soc_percent:>3d}%  "
              f"완료후 {dwell:>5s}  세션 {session_state(status)}")
        return status, job
    except ChargerError as exc:
        tracker.fail(TARGET, type(exc).__name__)
        print(f"  {label:<8} 실패      {type(exc).__name__}: {exc}")
        return None, None


def _dwell(status, sim_now) -> str:
    """충전 완료 후 흐른 시간을 분 단위 문자열로. 아직 충전 중이면 '-'."""
    if status.ended_at is None or status.is_charging:
        return "-"
    minutes = int((sim_now - status.ended_at).total_seconds() // 60)
    return f"{minutes}분"


def main() -> int:
    logging.basicConfig(level=logging.WARNING,
                        format="    [retry] %(message)s")
    policy = RetryPolicy(attempts=3, timeout_sec=2.0, base_backoff=0.4)
    client = ChargerClient(BASE, policy=policy, seed=7)
    tracker = GapTracker(threshold_sec=600)

    banner("0. 서버 확인")
    try:
        health = client.health()
    except ChargerError as exc:
        print(f"  서버에 연결할 수 없다: {exc}")
        print("  먼저 'python3 09_charger_sim/server.py' 를 실행한다.")
        return 1
    print(f"  상태 {health['status']}  모의시각 {health['simTime']}")
    client.reset()
    print("  초기화 완료 — 모든 충전기를 AVAILABLE 로 되돌렸다")

    banner("1. 충전기 목록")
    for row in client.list_chargers():
        print(f"  {row['chargerId']:<10} {row['bayCode']:<6} "
              f"{row['kind']:<5} {row['powerKw']:>6.1f}kW  "
              f"{row['connector']:<10} {row['state']}")

    banner("2. 충전 시작 (AVAILABLE -> PREPARING)")
    try:
        started = client.start(TARGET, plate="12가3456")
        print(f"  세션 {started.session_id}  상태 {started.state}  "
              f"차량 {started.plate}")
    except ChargerError as exc:
        print(f"  시작 실패: {exc}")
        return 2

    banner("3. 폴링 (PREPARING -> CHARGING -> 적산)")
    print(f"  폴링 간격 {PACE_SEC:.1f}초 = 모의 {PACE_SEC * 60:.0f}초")
    for index in range(6):
        poll(client, tracker, f"폴링{index + 1}")
        time.sleep(PACE_SEC)

    banner("4. 충전 종료 (CHARGING -> FINISHING)")
    try:
        stopped = client.stop(TARGET)
        print(f"  종료 시각 {stopped.ended_at}  적산 {stopped.energy_wh}Wh  "
              f"SOC {stopped.soc_percent}%")
    except ChargerError as exc:
        print(f"  종료 실패: {exc}")

    banner("5. 커넥터 꽂힌 채 남은 구간 (장기 점유 후보 구간)")
    print("  급속 충전기의 허용 체류는 15분이다. 완료후 값이 그 선을 넘는 "
          "순간이 후보 전환 시점이다.")
    last = None
    for index in range(7):
        status, job = poll(client, tracker, f"점유{index + 1}")
        if job is not None:
            last = job
        time.sleep(PACE_SEC * 3)

    banner("6. 판정기 입력")
    if last is not None:
        print(f"  충전기      {last.charger_id} ({last.charger_kind})")
        print(f"  종료 시각    {last.charge_ended_at}")
        print(f"  마지막 관측  {last.last_seen_at.isoformat(timespec='seconds')}")
        print(f"  데이터 누락  {last.data_gap_sec}초")
        print(f"  하네스 인수  {' '.join(last.as_args())}")

    banner("7. 통계")
    print("  " + client.report())
    print("  " + tracker.report())
    inject = client.health()["inject"]
    print(f"  서버 주입    요청 {inject['calls']}건 중 타임아웃 "
          f"{inject['timeouts']}회 · 고장 {inject['faults']}회")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
