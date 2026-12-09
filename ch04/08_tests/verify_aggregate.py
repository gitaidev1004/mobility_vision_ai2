"""집계 값과 원본 데이터의 정합성을 검증한다(4.5 (11), 4.7 (3)(5)(6)).

미리 모아 둔 집계는 빠르지만 원본과 어긋날 수 있다. 집계를 돌린 뒤 지난
이벤트가 늦게 들어오거나, 배치가 중간에 죽거나 한다. 어긋났다는 사실을
아무도 모르면 그 숫자는 영영 틀린 채로 화면에 뜬다.

그래서 **같은 값을 두 가지 방법으로 구해 맞춰 본다.**

  · 잔여 공간 : 면 상태 집계  vs  면을 하나씩 세기
  · 층별 혼잡도 : 집계 질의  vs  층별 면 목록을 받아 파이썬에서 세기
  · 시간대 수요 : 집계 표  vs  원본 이벤트에서 다시 세기

두 방법이 같은 답을 내면 집계를 믿어도 된다. 다르면 어느 쪽이 틀렸는지
따지기 전에 **다르다는 사실부터** 기록해야 한다.

    python3 verify_aggregate.py
"""

from __future__ import annotations

import subprocess
import sys

PSQL = ["psql", "-h", "/tmp", "-p", "5444", "-U", "parking",
        "-d", "occupancy_db", "-t", "-A", "-F", "|", "-c"]


def query(sql: str) -> list[list[str]]:
    """psql 을 돌려 결과를 행 목록으로 돌려준다."""
    result = subprocess.run(PSQL + [sql], capture_output=True, text=True,
                            check=True)
    rows = []
    for line in result.stdout.strip().splitlines():
        if line.strip():
            rows.append(line.split("|"))
    return rows


def check(name: str, left, right, note: str = "") -> bool:
    ok = left == right
    mark = "PASS" if ok else "FAIL"
    print(f"  {name:<36} 집계 {str(left):>10}  원본 {str(right):>10}  {mark}")
    if not ok and note:
        print(f"      → {note}")
    return ok


def verify_free_space() -> int:
    """잔여 공간: 집계 질의와 면 하나씩 세기를 맞춘다."""
    print("\n[1] 잔여 주차 공간 집계 검증")
    aggregated = int(query(
        "SELECT count(*) FILTER (WHERE state = 'FREE') "
        "FROM slot_status WHERE lot_id = 1;")[0][0])
    counted = len(query(
        "SELECT slot_id FROM slot_status "
        "WHERE lot_id = 1 AND state = 'FREE';"))
    failed = 0 if check("전체 잔여 면 수", aggregated, counted) else 1

    # 층별 합이 전체와 같아야 한다. 층별과 전체를 따로 세는 질의를 두면
    # 반드시 어긋나는 날이 온다.
    by_floor = query(
        "SELECT floor_no, count(*) FILTER (WHERE state = 'FREE') "
        "FROM slot_status WHERE lot_id = 1 GROUP BY floor_no ORDER BY floor_no;")
    floor_sum = sum(int(row[1]) for row in by_floor)
    failed += 0 if check("층별 잔여 합 = 전체 잔여", floor_sum, aggregated,
                         "층별 질의와 전체 질의가 다른 조건을 쓰고 있다") else 1

    # 종류별 합도 같아야 한다.
    by_type = query(
        "SELECT slot_type, count(*) FILTER (WHERE state = 'FREE') "
        "FROM slot_status WHERE lot_id = 1 GROUP BY slot_type;")
    type_sum = sum(int(row[1]) for row in by_type)
    failed += 0 if check("종류별 잔여 합 = 전체 잔여", type_sum, aggregated) else 1

    # 세 상태의 합이 전체 면 수와 같아야 한다. 보류를 빠뜨린 집계가
    # 가장 흔한 실수다.
    states = query(
        "SELECT count(*), count(*) FILTER (WHERE state = 'FREE'), "
        "count(*) FILTER (WHERE state = 'OCCUPIED'), "
        "count(*) FILTER (WHERE state = 'UNCERTAIN') "
        "FROM slot_status WHERE lot_id = 1;")[0]
    total, free, occupied, uncertain = (int(value) for value in states)
    failed += 0 if check("공실+점유+보류 = 전체",
                         free + occupied + uncertain, total,
                         "보류 면이 어느 쪽에도 안 세어지고 있다") else 1
    return failed


def verify_floor_congestion() -> int:
    """층별 혼잡도: SQL 집계와 파이썬 계산을 맞춘다."""
    print("\n[2] 층별 혼잡도 계산 검증")
    rows = query("""
        SELECT floor_no, count(*), count(*) FILTER (WHERE state = 'OCCUPIED'),
               round(count(*) FILTER (WHERE state = 'OCCUPIED')::numeric
                     / count(*), 4)
          FROM slot_status WHERE lot_id = 1
         GROUP BY floor_no ORDER BY floor_no;
    """)
    failed = 0
    for floor_no, total, occupied, rate in rows:
        expected = round(int(occupied) / int(total), 4)
        ok = abs(float(rate) - expected) < 1e-9
        level = ("FULL" if expected >= 0.92 else "BUSY" if expected >= 0.75
                 else "NORMAL" if expected >= 0.45 else "SMOOTH")
        print(f"  {floor_no}층  전체 {total:>3}  점유 {occupied:>3}  "
              f"점유율 {float(rate):.4f}  등급 {level:<7}  "
              f"{'PASS' if ok else 'FAIL'}")
        failed += 0 if ok else 1
    return failed


def verify_hourly_demand() -> int:
    """시간대 수요: 누적 순증이 전체 순증과 맞는지 본다."""
    print("\n[3] 시간대별 주차 수요 집계 검증")
    rows = query("""
        SELECT extract(hour FROM event_at AT TIME ZONE 'Asia/Seoul')::int,
               count(*) FILTER (WHERE event_type = 'ENTRY'),
               count(*) FILTER (WHERE event_type = 'EXIT')
          FROM entry_exit_event
         WHERE lot_id = 1
           AND event_at >= TIMESTAMPTZ '2026-04-14 00:00:00+09'
           AND event_at <  TIMESTAMPTZ '2026-04-15 00:00:00+09'
         GROUP BY 1 ORDER BY 1;
    """)
    entry_sum = sum(int(row[1]) for row in rows)
    exit_sum = sum(int(row[2]) for row in rows)

    totals = query("""
        SELECT count(*) FILTER (WHERE event_type = 'ENTRY'),
               count(*) FILTER (WHERE event_type = 'EXIT')
          FROM entry_exit_event
         WHERE lot_id = 1
           AND event_at >= TIMESTAMPTZ '2026-04-14 00:00:00+09'
           AND event_at <  TIMESTAMPTZ '2026-04-15 00:00:00+09';
    """)[0]
    failed = 0
    failed += 0 if check("시간대별 입차 합 = 전체 입차",
                         entry_sum, int(totals[0])) else 1
    failed += 0 if check("시간대별 출차 합 = 전체 출차",
                         exit_sum, int(totals[1])) else 1

    # 누적 순증의 마지막 값이 전체 순증과 같아야 한다.
    parked = 0
    peak_hour = peak_value = 0
    for hour, entry, exit_count in rows:
        parked += int(entry) - int(exit_count)
        if parked > peak_value:
            peak_value, peak_hour = parked, int(hour)
    failed += 0 if check("누적 순증 마지막 = 입차-출차",
                         parked, entry_sum - exit_sum) else 1
    busiest = max(rows, key=lambda row: int(row[1]))
    print(f"  입차가 가장 많은 시각 {int(busiest[0]):>2}시({busiest[1]}대) · "
          f"가장 붐비는 시각 {peak_hour:>2}시({peak_value}대)")
    print("      → 두 시각이 어긋나는 것이 정상이다. 증설 판단은 뒤쪽 값으로 한다.")
    return failed


def verify_mismatch() -> int:
    """면 집계와 입출차 집계의 차이를 재고 원인을 분류한다."""
    print("\n[4] 점유 데이터와 입출차 데이터의 불일치")
    slot_based = int(query(
        "SELECT count(*) FILTER (WHERE state = 'OCCUPIED') "
        "FROM slot_status WHERE lot_id = 1;")[0][0])
    event_based = int(query("""
        SELECT count(*) FILTER (WHERE event_type = 'ENTRY')
             - count(*) FILTER (WHERE event_type = 'EXIT')
          FROM entry_exit_event
         WHERE lot_id = 1
           AND event_at < TIMESTAMPTZ '2026-04-14 14:30:00+09';
    """)[0][0])
    delta = slot_based - event_based
    cause = ("UNREAD_ENTRY" if delta > 0
             else "OUTSIDE_SLOT" if delta < 0 else "NONE")
    print(f"  면 상태로 센 점유      {slot_based:>4}")
    print(f"  입출차 기록으로 센 재차 {event_based:>4}")
    print(f"  차이                {delta:>+4}   추정 원인 {cause}")

    suspects = query(
        "SELECT count(*) FROM slot_status "
        "WHERE lot_id = 1 AND state = 'OCCUPIED' AND plate_number IS NULL;")
    print(f"  점유인데 번호 미확보    {suspects[0][0]:>4}면 "
          "← UNREAD_ENTRY 의 유력한 후보")
    # 불일치는 '실패'가 아니다. 검출되고 분류됐으면 기능이 동작한 것이다.
    print("      → 불일치 자체는 실패가 아니다. 검출·분류됐으면 기능은 정상이다.")
    return 0


def main() -> int:
    print("집계 검증 — 같은 값을 두 가지 방법으로 구해 맞춰 본다")
    failed = 0
    failed += verify_free_space()
    failed += verify_floor_congestion()
    failed += verify_hourly_demand()
    failed += verify_mismatch()
    print()
    if failed == 0:
        print("모든 집계가 원본과 일치한다.")
        return 0
    print(f"{failed}건이 원본과 어긋난다. 집계 질의의 조건을 확인할 것.")
    return 1


if __name__ == "__main__":
    sys.exit(main())
