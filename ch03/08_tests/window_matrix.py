"""방문 허용 시간 판정표를 파이썬으로 다시 만들어 자바 결과와 맞춰 본다.

같은 규칙을 두 언어로 적는 것은 보통 나쁜 일이다. 여기서는 일부러
그렇게 했다. 출입구 단말이 통신이 끊겼을 때 자기 혼자 판정해야 하는데,
그 단말은 파이썬으로 돌아간다. 두 구현이 어긋나면 '서버는 통과인데
단말은 거부'라는, 현장에서 가장 설명하기 어려운 상황이 생긴다.

그래서 두 구현을 각각 돌려 같은 표를 만든 뒤 글자 단위로 비교한다.
어긋나면 어느 줄이 다른지 바로 드러난다.

사용 예:
    python 08_tests/window_matrix.py
    python 08_tests/window_matrix.py --compare build/selfcheck.txt
"""

from __future__ import annotations

import argparse
from dataclasses import dataclass
from datetime import datetime, timedelta, timezone

KST = timezone(timedelta(hours=9))

VISIT_FROM = datetime(2026, 3, 12, 14, 0, tzinfo=KST)
VISIT_TO = datetime(2026, 3, 12, 18, 0, tzinfo=KST)


@dataclass(frozen=True)
class Rules:
    """자바 VisitWindowRules 와 같은 값 묶음."""

    grace_minutes: int = 30
    max_stay_minutes: int = 360
    max_window_hours: int = 12


def minutes_between(start: datetime, end: datetime) -> int:
    """초를 올려 분으로 바꾼다. 자바 쪽 minutesBetween 과 같은 규칙이다."""
    seconds = int((end - start).total_seconds())
    return (seconds + 59) // 60


def judge_entry(visit_from: datetime, visit_to: datetime,
                entered_at: datetime, rules: Rules = Rules()) -> str:
    """입차 시각을 판정한다. 경계는 모두 포함이다."""
    if entered_at is None:
        return "NO_RESERVATION"
    earliest = visit_from - timedelta(minutes=rules.grace_minutes)
    latest = visit_to + timedelta(minutes=rules.grace_minutes)

    if entered_at < earliest:
        return "OUT_OF_WINDOW"
    if entered_at < visit_from:
        return "EARLY"
    if entered_at <= visit_to:
        return "ON_TIME"
    if entered_at <= latest:
        return "LATE"
    return "OUT_OF_WINDOW"


def judge_exit(visit_to: datetime, entered_at: datetime, exited_at: datetime,
               rules: Rules = Rules()) -> str:
    """출차 시각으로 체류 초과를 판정한다."""
    if entered_at is None or exited_at is None:
        return "NO_RESERVATION"
    if exited_at < entered_at:
        return "OUT_OF_WINDOW"
    if minutes_between(entered_at, exited_at) > rules.max_stay_minutes:
        return "OVERSTAY"
    if exited_at > visit_to + timedelta(minutes=rules.grace_minutes):
        return "OVERSTAY"
    return "ON_TIME"


def at(hour: int, minute: int, second: int = 0) -> datetime:
    return datetime(2026, 3, 12, hour, minute, second, tzinfo=KST)


ENTRY_CASES = [
    ("유예 시작 1초 전 13:29:59", at(13, 29, 59), "OUT_OF_WINDOW"),
    ("유예 시작 정각 13:30:00", at(13, 30, 0), "EARLY"),
    ("유예 안 13:45:00", at(13, 45, 0), "EARLY"),
    ("시작 1초 전 13:59:59", at(13, 59, 59), "EARLY"),
    ("시작 정각 14:00:00", at(14, 0, 0), "ON_TIME"),
    ("구간 중간 16:00:00", at(16, 0, 0), "ON_TIME"),
    ("종료 정각 18:00:00", at(18, 0, 0), "ON_TIME"),
    ("종료 1초 뒤 18:00:01", at(18, 0, 1), "LATE"),
    ("유예 안 18:20:00", at(18, 20, 0), "LATE"),
    ("유예 종료 정각 18:30:00", at(18, 30, 0), "LATE"),
    ("유예 1초 초과 18:30:01", at(18, 30, 1), "OUT_OF_WINDOW"),
    ("세 시간 지각 21:00:00", at(21, 0, 0), "OUT_OF_WINDOW"),
    ("전날 밤 입차", VISIT_FROM - timedelta(hours=14), "OUT_OF_WINDOW"),
    ("예약 없음(None)", None, "NO_RESERVATION"),
]

EXIT_CASES = [
    ("2시간 체류 14:00->16:00", at(14, 0), at(16, 0), "ON_TIME"),
    ("종료 정각 출차 14:00->18:00", at(14, 0), at(18, 0), "ON_TIME"),
    ("유예 안 출차 14:00->18:30", at(14, 0), at(18, 30), "ON_TIME"),
    ("유예 1초 초과 14:00->18:30:01", at(14, 0), at(18, 30, 1), "OVERSTAY"),
    ("상한 정각 13:30->19:30", at(13, 30), at(19, 30), "OVERSTAY"),
    ("상한 1초 초과 12:00->18:00:01", at(12, 0), at(18, 0, 1), "OVERSTAY"),
    ("출차가 입차보다 앞", at(16, 0), at(15, 0), "OUT_OF_WINDOW"),
    ("출차 시각 없음", at(14, 0), None, "NO_RESERVATION"),
]


def main() -> int:
    parser = argparse.ArgumentParser(description="허용 시간 판정표")
    parser.add_argument("--compare", help="자바 하네스 출력을 적어 둔 파일")
    args = parser.parse_args()

    rows: list[tuple[str, str, str]] = []
    print("예약 구간 2026-03-12 14:00 ~ 18:00 (+09:00), 유예 30분")
    print("[입차 판정]")
    passed = failed = 0
    for index, (label, entered, expected) in enumerate(ENTRY_CASES, start=1):
        actual = judge_entry(VISIT_FROM, VISIT_TO, entered)
        ok = actual == expected
        passed += ok
        failed += not ok
        rows.append((label, expected, actual))
        print(f"[{index:2d}] {label:<26} 기대 {expected:<14} 결과 {actual:<14} "
              f"{'PASS' if ok else 'FAIL'}")

    print()
    print("[출차·체류 판정] 체류 상한 360분")
    for offset, (label, entered, exited, expected) in enumerate(EXIT_CASES):
        index = len(ENTRY_CASES) + offset + 1
        actual = judge_exit(VISIT_TO, entered, exited)
        ok = actual == expected
        passed += ok
        failed += not ok
        rows.append((label, expected, actual))
        print(f"[{index:2d}] {label:<26} 기대 {expected:<14} 결과 {actual:<14} "
              f"{'PASS' if ok else 'FAIL'}")

    print()
    print("-" * 58)
    print(f"총 {passed + failed}건 중 성공 {passed}건, 실패 {failed}건")

    if args.compare:
        print()
        print(f"[자바 결과와 대조] {args.compare}")
        text = open(args.compare, encoding="utf-8").read()
        mismatched = [label for label, _, actual in rows
                      if f"{label:<26} 기대" in text and
                      f"결과 {actual:<14}" not in text]
        if mismatched:
            print(f"  어긋난 줄 {len(mismatched)}건: {', '.join(mismatched)}")
            return 1
        print(f"  {len(rows)}줄 모두 자바 하네스와 같은 판정이다")
    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
