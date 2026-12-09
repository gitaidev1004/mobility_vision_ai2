"""시나리오 1 : 입차부터 출차·정산까지의 전체 흐름.

주차장 시스템에서 가장 기본이 되는 한 바퀴다. 이 시나리오가 통과하지 않으면
나머지는 볼 필요가 없다.

확인하는 것은 다섯 가지다.
 1) 입차하면 OPEN 세션이 하나 생긴다
 2) 주차 중인 차량은 중복 입차가 거부된다
 3) 출차하면 세션이 CLOSED 가 되고 금액이 확정된다
 4) 정산하면 결제 내역이 남고 세션이 PAID 가 된다
 5) 같은 차량이 다시 들어올 수 있다(닫힌 세션은 중복 검사 대상이 아니다)

마지막 항목이 중요하다. 부분 유일 인덱스의 WHERE 절을 빠뜨리면 여기서
걸린다. 한 번 들어왔던 차가 영원히 다시 못 들어오는 시스템이 된다.
"""

from __future__ import annotations

import harness
from harness import Scenario, query, run_sql, scalar

PLATE = "T1가1001"
LOT = 1


def main() -> int:
    harness.reset_fixture()
    scenario = Scenario("시나리오 1 — 입차부터 출차·정산까지")

    # 1) 입차
    run_sql(f"""
        INSERT INTO parking_session (lot_id, plate_number, entry_at, status)
        VALUES ({LOT}, '{PLATE}', TIMESTAMPTZ '2026-03-20 09:00:00+09', 'OPEN');
    """)
    scenario.check("입차 후 열린 세션 수",
                   scalar(f"SELECT count(*) FROM parking_session "
                          f"WHERE plate_number = '{PLATE}' AND status = 'OPEN'"),
                   1)

    # 2) 중복 입차는 거부되어야 한다
    reason = harness.expect_rejected(f"""
        INSERT INTO parking_session (lot_id, plate_number, entry_at, status)
        VALUES ({LOT}, '{PLATE}', now(), 'OPEN');
    """)
    scenario.check_true("중복 입차가 거부된다",
                        "uk_session_open_plate" in reason,
                        reason[:52])

    # 3) 출차. 2시간 주차이므로 무료 10분을 빼면 110분이 과금 대상이고,
    #    기본 30분 1,000원 + 추가 80분(8단위) 4,000원 = 5,000원이다.
    run_sql(f"""
        UPDATE parking_session
           SET exit_at = TIMESTAMPTZ '2026-03-20 11:00:00+09',
               status = 'CLOSED',
               parked_minutes = 120,
               gross_amount = 5000,
               discount_amount = 0,
               final_amount = 5000,
               payment_status = 'UNPAID'
         WHERE plate_number = '{PLATE}' AND status = 'OPEN';
    """)
    row = query(f"""
        SELECT status, parked_minutes, final_amount, payment_status
          FROM parking_session WHERE plate_number = '{PLATE}'
    """)[0]
    scenario.check("출차 후 상태", row[0], "CLOSED")
    scenario.check("주차 시간(분)", row[1], 120)
    scenario.check("청구 금액", row[2], 5000)
    scenario.check("정산 상태", row[3], "UNPAID")

    session_id = scalar(f"SELECT session_id FROM parking_session "
                        f"WHERE plate_number = '{PLATE}'")

    # 4) 정산
    run_sql(f"""
        INSERT INTO payment (session_id, amount, method, status, approval_no)
        VALUES ({session_id}, 5000, 'CARD', 'PAID', 'TEST-APPROVAL-001');
        UPDATE parking_session SET payment_status = 'PAID'
         WHERE session_id = {session_id};
    """)
    scenario.check("정산 후 세션 상태",
                   scalar(f"SELECT payment_status FROM parking_session "
                          f"WHERE session_id = {session_id}"), "PAID")
    scenario.check("결제 내역 건수",
                   scalar(f"SELECT count(*) FROM payment "
                          f"WHERE session_id = {session_id} AND status = 'PAID'"), 1)

    # 같은 세션에 성공 결제를 하나 더 넣으면 거부되어야 한다.
    reason = harness.expect_rejected(f"""
        INSERT INTO payment (session_id, amount, method, status)
        VALUES ({session_id}, 5000, 'CASH', 'PAID');
    """)
    scenario.check_true("이중 결제가 거부된다",
                        "uk_payment_paid_session" in reason, reason[:52])

    # 5) 같은 차량의 재입차는 허용되어야 한다
    run_sql(f"""
        INSERT INTO parking_session (lot_id, plate_number, entry_at, status)
        VALUES ({LOT}, '{PLATE}', TIMESTAMPTZ '2026-03-20 15:00:00+09', 'OPEN');
    """)
    scenario.check("재입차 후 전체 세션 수",
                   scalar(f"SELECT count(*) FROM parking_session "
                          f"WHERE plate_number = '{PLATE}'"), 2)
    scenario.check("그중 열린 세션은 하나",
                   scalar(f"SELECT count(*) FROM parking_session "
                          f"WHERE plate_number = '{PLATE}' AND status = 'OPEN'"), 1)

    return 0 if scenario.report() else 1


if __name__ == "__main__":
    raise SystemExit(main())
