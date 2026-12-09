"""충전 예약·입차·충전·출차 통합 시나리오.

5.7 (6)의 시나리오를 실제로 돌린다. 모의 충전기 서버에 요청을 보내
상태를 밀어 올리고, 매 단계에서 장기 점유 판정 입력을 만들어 순수 자바
판정기에 넘긴다. 판정 규칙을 파이썬으로 다시 구현하지 않는다. 같은
규칙을 두 언어로 들고 있으면 반드시 어긋난다.

시나리오는 여섯 구간이다.

    1. 예약한 차가 도착해 충전을 시작한다        → NONE
    2. 충전이 끝나고 커넥터가 꽂힌 채 남는다      → GRACE
    3. 허용 체류를 넘긴다                        → CANDIDATE
    4. 충전기 통신이 끊긴다                      → UNKNOWN
    5. 통신이 돌아온다                           → CANDIDATE
    6. 커넥터를 뽑고 차가 떠난다                  → NONE

4번 구간이 이 장의 핵심이다. 차는 그대로 서 있는데 판정이 CANDIDATE 에서
UNKNOWN 으로 내려간다. 사실이 바뀐 것이 아니라 **우리가 아는 정도**가
바뀐 것이고, 시스템은 그 차이를 판정값으로 드러내야 한다.

실행
    python3 09_charger_sim/server.py            # 다른 터미널
    python3 08_tests/overstay_scenario.py
"""

from __future__ import annotations

import os
import subprocess
import sys
import time
from datetime import datetime, timedelta, timezone

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
sys.path.insert(0, os.path.join(ROOT, "04_ai_server", "app", "charger"))

from charger_client import ChargerClient, ChargerError, RetryPolicy  # noqa: E402
from gap_tracker import GapTracker  # noqa: E402
from mapper import to_occupancy_input  # noqa: E402

KST = timezone(timedelta(hours=9))
BASE = os.getenv("CHARGER_BASE_URL", "http://127.0.0.1:8701")
TARGET = "CHG-A-01"
BACKEND = os.path.join(ROOT, "05_backend")
CLASSES = os.path.join(BACKEND, "build", "selfcheck")

#: 모의 서버의 시간 배율. 실제 1초가 모의 60초다.
TIME_SCALE = 60.0


def judge_all(rows: list[tuple[str, str, str, str, str, int, bool, bool]]
              ) -> list[dict]:
    """판정 입력을 한 번에 자바 판정기로 넘긴다.

    JVM 을 한 번만 띄운다. 입력마다 프로세스를 새로 만들면 판정 자체보다
    기동 시간이 수십 배 길어진다.
    """
    payload = "\n".join(
        "\t".join([label, kind, ended, seen, now, str(gap),
                   "1" if confirmed else "0", "1" if registered else "0"])
        for label, kind, ended, seen, now, gap, confirmed, registered in rows)

    env = dict(os.environ)
    env["JAVA_TOOL_OPTIONS"] = ""
    proc = subprocess.run(
        ["java", "-Dstdout.encoding=UTF-8", "-cp", CLASSES, "OverstayBatch"],
        input=payload, text=True, capture_output=True, env=env, check=False)
    if proc.returncode != 0:
        raise RuntimeError(f"판정기 실행 실패: {proc.stderr.strip()}")

    out = []
    for line in proc.stdout.splitlines():
        cell = line.split("\t")
        if len(cell) < 7:
            continue
        out.append({"label": cell[0], "verdict": cell[1],
                    "dwell": int(cell[2]), "grace": int(cell[3]),
                    "over": int(cell[4]), "fee": int(cell[5]),
                    "reason": cell[6]})
    return out


def banner(text: str) -> None:
    print(f"\n{'─' * 74}\n{text}\n{'─' * 74}")


def snapshot(client: ChargerClient, tracker: GapTracker, label: str,
             rows: list, *, outage: bool = False) -> None:
    """현재 상태를 읽어 판정 입력 한 줄을 만든다."""
    try:
        status = client.status(TARGET)
        sim_now = status.reported_at or datetime.now(KST)
        tracker.ok(TARGET, moment=sim_now)
        gap = int(tracker.gap_sec(TARGET, now=sim_now))
        seen = sim_now if status.is_plugged else _last_seen(rows)
        job = to_occupancy_input(status, last_seen_at=seen, data_gap_sec=gap)
        state = status.state
    except ChargerError as exc:
        # 통신이 끊긴 구간. 마지막으로 알던 값을 그대로 들고 간다.
        tracker.fail(TARGET, type(exc).__name__)
        sim_now = _advance_sim(rows)
        gap = int(tracker.gap_sec(TARGET, now=sim_now))
        job = None
        state = f"무응답({type(exc).__name__})"

    if job is None:
        # 충전기가 죽어도 카메라는 멀쩡하다. 두 출처가 독립이라는 것이
        # 이 장의 전제이고, 이 두 줄이 그 전제를 코드로 드러낸다. 통신이
        # 끊긴 동안에도 관측 시각은 계속 갱신된다. 그래서 판정기는
        # "차는 분명히 있는데 충전 상태를 모르는" 상황을 받게 된다.
        ended = _last_ended(rows)
        seen_text = sim_now.isoformat(timespec="seconds")
        rows.append((label, "FAST", ended, seen_text,
                     sim_now.isoformat(timespec="seconds"), gap, False, True))
    else:
        rows.append((label, job.charger_kind,
                     _iso(job.charge_ended_at), _iso(job.last_seen_at),
                     sim_now.isoformat(timespec="seconds"),
                     job.data_gap_sec, False, True))
    print(f"  {label:<22} 충전기 {state:<22} 누락 {gap:>4}초")


def _iso(moment) -> str:
    return moment.isoformat(timespec="seconds") if moment else "-"


def _last_ended(rows) -> str:
    for row in reversed(rows):
        if row[2] != "-":
            return row[2]
    return "-"


def _last_seen_text(rows) -> str:
    for row in reversed(rows):
        if row[3] != "-":
            return row[3]
    return "-"


def _last_seen(rows):
    text = _last_seen_text(rows)
    return None if text == "-" else datetime.fromisoformat(text)


#: 무응답 한 번이 뜻하는 모의 경과 시간(초). 폴링 주기가 5분이라고 본다.
OUTAGE_STEP_SEC = 300


def _advance_sim(rows) -> datetime:
    """무응답 구간에서는 모의 시각을 직접 밀어 준다.

    응답이 없으니 충전기가 알려 주는 시각도 없다. 폴링 주기만큼 밀어
    주어야 누락 시간이 실제로 쌓인다. 밀어 주지 않으면 몇 시간이 지나도
    누락이 0초로 남아 UNKNOWN 분기에 영영 닿지 못한다.
    """
    if not rows:
        return datetime.now(KST)
    base = datetime.fromisoformat(rows[-1][4])
    return base + timedelta(seconds=OUTAGE_STEP_SEC)


def main() -> int:
    if not os.path.isdir(CLASSES):
        print(f"판정기 클래스가 없다: {CLASSES}")
        print("먼저 05_backend 에서 javac 로 컴파일한다.")
        return 1

    client = ChargerClient(BASE, policy=RetryPolicy(attempts=2, timeout_sec=1.5),
                           seed=3)
    tracker = GapTracker(threshold_sec=600)
    rows: list = []

    banner("준비 — 모의 충전기 서버 초기화")
    try:
        client.reset()
    except ChargerError as exc:
        print(f"  서버에 연결할 수 없다: {exc}")
        print("  먼저 'python3 09_charger_sim/server.py' 를 실행한다.")
        return 1
    # 결함 주입을 꺼 둔다. 4번 구간에서만 일부러 켠다.
    client._request("POST", "/control/faults",
                    {"timeoutRate": 0.0, "faultRate": 0.0})
    print("  충전기 초기화 · 결함 주입 해제")

    banner("구간 1 — 예약 차량 도착, 충전 시작")
    client.start(TARGET, plate="12가3456")
    time.sleep(1.2)                       # 모의 72초: PREPARING → CHARGING
    snapshot(client, tracker, "1. 충전 중", rows)

    banner("구간 2 — 충전 종료, 커넥터 꽂힌 채 대기")
    time.sleep(1.0)
    client.stop(TARGET)
    snapshot(client, tracker, "2. 완료 직후", rows)
    time.sleep(8.0)                       # 모의 8분
    snapshot(client, tracker, "3. 완료 후 8분", rows)

    banner("구간 3 — 허용 체류 15분 초과")
    time.sleep(9.0)                       # 모의 9분 더 → 17분
    snapshot(client, tracker, "4. 완료 후 17분", rows)

    banner("구간 4 — 충전기 통신 두절")
    client._request("POST", "/control/faults",
                    {"timeoutRate": 1.0, "faultRate": 0.0})
    print("  타임아웃 확률을 100% 로 올려 통신 두절을 만든다")
    for turn in range(3):
        snapshot(client, tracker, f"5-{turn + 1}. 무응답", rows)

    banner("구간 5 — 통신 복구")
    client._request("POST", "/control/faults",
                    {"timeoutRate": 0.0, "faultRate": 0.0})
    print("  타임아웃 확률을 0% 로 되돌린다")
    snapshot(client, tracker, "6. 복구 직후", rows)

    banner("구간 6 — 커넥터 분리, 출차")
    client.unplug(TARGET)
    time.sleep(4.0)                       # 모의 4분 동안 차가 안 보인다
    snapshot(client, tracker, "7. 출차 후", rows)

    banner("장기 점유 판정 (순수 자바 판정기)")
    results = judge_all(rows)
    print(f"  {'구간':<24}{'판정':<11}{'체류':>5}{'허용':>5}"
          f"{'초과':>5}{'과태료':>9}  사유")
    print("  " + "─" * 72)
    for item in results:
        print(f"  {_pad(item['label'], 24)}{item['verdict']:<11}"
              f"{item['dwell']:>5}{item['grace']:>5}{item['over']:>5}"
              f"{item['fee']:>9,}  {item['reason']}")

    banner("확인")
    verdicts = [r["verdict"] for r in results]
    checks = [
        ("충전 중에는 판정하지 않는다", verdicts[0] == "NONE"),
        ("완료 직후는 유예다", verdicts[1] == "GRACE"),
        ("허용 시간 안은 유예다", verdicts[2] == "GRACE"),
        ("허용 시간을 넘기면 후보다", verdicts[3] == "CANDIDATE"),
        ("누락 300초는 아직 후보다", verdicts[4] == "CANDIDATE"),
        ("누락 600초 정각도 아직 후보다", verdicts[5] == "CANDIDATE"),
        ("누락 900초에서 UNKNOWN 으로 내려간다", verdicts[6] == "UNKNOWN"),
        ("복구되면 다시 후보가 된다", verdicts[7] == "CANDIDATE"),
        ("차가 떠나면 해당 없음이다", verdicts[8] == "NONE"),
    ]
    passed = 0
    for text, ok in checks:
        passed += ok
        print(f"  [{'PASS' if ok else 'FAIL'}] {text}")
    print(f"\n  총 {len(checks)}건 중 {passed}건 통과")
    print(f"  {client.report()}")
    print(f"  {tracker.report()}")
    return 0 if passed == len(checks) else 2


def _pad(text: str, columns: int) -> str:
    width = sum(1 if ord(ch) < 0x1100 else 2 for ch in text)
    return text + " " * max(1, columns - width)


if __name__ == "__main__":
    raise SystemExit(main())
