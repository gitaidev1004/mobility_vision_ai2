"""시나리오 5 : 미정산 내역과 결제 상태 검증.

미정산은 '출차는 했는데 돈을 못 받은 건'이다. 이 정의를 질의로 정확히
표현하지 못하면 집계가 조용히 틀어진다. 흔한 실수가 `payment_status <> 'PAID'`
로 쓰는 것이다. 그러면 정기권 면제(EXEMPTED)와 결제 실패(FAILED)까지 섞여
들어와 미정산 금액이 실제보다 커진다.

확인하는 것은 다섯 가지다.
 1) 미정산 질의가 CLOSED + UNPAID 만 집어낸다
 2) 면제 건은 미정산에 포함되지 않는다
 3) 주차 중(OPEN)인 차량도 미정산이 아니다
 4) 정산하면 목록에서 빠진다
 5) 미정산 질의가 부분 인덱스를 탄다
"""

from __future__ import annotations

import harness
from harness import Scenario, query, run_sql, scalar

LOT = 1
UNPAID_SQL = (f"SELECT count(*), coalesce(sum(final_amount), 0) "
              f"FROM parking_session WHERE lot_id = {LOT} "
              f"AND status = 'CLOSED' AND payment_status = 'UNPAID' "
              f"AND plate_number LIKE 'T5%'")


def main() -> int:
    harness.reset_fixture()
    scenario = Scenario("시나리오 5 — 미정산 내역과 결제 상태")

    # 서로 다른 상태의 세션 네 건을 만든다.
    run_sql(f"""
        INSERT INTO parking_session (lot_id, plate_number, entry_at, exit_at,
                status, parked_minutes, gross_amount, discount_amount,
                final_amount, payment_status) VALUES
        -- 미정산 두 건
        ({LOT}, 'T5가5001', TIMESTAMPTZ '2026-03-22 08:00:00+09',
         TIMESTAMPTZ '2026-03-22 13:15:00+09', 'CLOSED', 315, 15000, 0, 15000, 'UNPAID'),
        ({LOT}, 'T5나5002', TIMESTAMPTZ '2026-03-22 09:30:00+09',
         TIMESTAMPTZ '2026-03-22 11:30:00+09', 'CLOSED', 120, 5000, 0, 5000, 'UNPAID'),
        -- 정산 완료
        ({LOT}, 'T5다5003', TIMESTAMPTZ '2026-03-22 10:00:00+09',
         TIMESTAMPTZ '2026-03-22 12:00:00+09', 'CLOSED', 120, 5000, 0, 5000, 'PAID'),
        -- 정기권 면제
        ({LOT}, 'T5라5004', TIMESTAMPTZ '2026-03-22 07:00:00+09',
         TIMESTAMPTZ '2026-03-22 18:00:00+09', 'CLOSED', 660, 0, 0, 0, 'EXEMPTED');
        -- 아직 주차 중
        INSERT INTO parking_session (lot_id, plate_number, entry_at, status)
        VALUES ({LOT}, 'T5마5005', TIMESTAMPTZ '2026-03-22 14:00:00+09', 'OPEN');
    """)

    row = query(UNPAID_SQL)[0]
    scenario.check("미정산 건수", row[0], 2)
    scenario.check("미정산 합계 금액", row[1], 20000)

    # 잘못된 질의와 비교해 차이를 드러낸다.
    wrong = query(f"SELECT count(*) FROM parking_session WHERE lot_id = {LOT} "
                  f"AND payment_status <> 'PAID' AND plate_number LIKE 'T5%'")[0]
    scenario.check_true("잘못된 질의는 더 많이 집어낸다",
                        int(wrong[0]) > int(row[0]),
                        f"<> 'PAID' 로 쓰면 {wrong[0]}건 (면제·주차중까지 포함)")

    scenario.check("면제 건은 미정산이 아니다",
                   scalar(f"SELECT count(*) FROM parking_session "
                          f"WHERE plate_number = 'T5라5004' "
                          f"AND payment_status = 'UNPAID'"), 0)
    scenario.check("주차 중 차량은 미정산이 아니다",
                   scalar(f"SELECT count(*) FROM parking_session "
                          f"WHERE plate_number = 'T5마5005' AND status = 'CLOSED'"), 0)

    # 한 건을 정산한다.
    session_id = scalar("SELECT session_id FROM parking_session "
                        "WHERE plate_number = 'T5가5001'")
    run_sql(f"""
        INSERT INTO payment (session_id, amount, method, status, approval_no)
        VALUES ({session_id}, 15000, 'CASH', 'PAID', 'TEST-CASH-001');
        UPDATE parking_session SET payment_status = 'PAID'
         WHERE session_id = {session_id};
    """)
    row = query(UNPAID_SQL)[0]
    scenario.check("정산 후 미정산 건수", row[0], 1)
    scenario.check("정산 후 미정산 금액", row[1], 5000)

    # 결제 실패 기록은 남기되 미정산 상태는 유지되어야 한다.
    session_id = scalar("SELECT session_id FROM parking_session "
                        "WHERE plate_number = 'T5나5002'")
    run_sql(f"""
        INSERT INTO payment (session_id, amount, method, status, memo)
        VALUES ({session_id}, 5000, 'CARD', 'FAILED', '한도 초과');
    """)
    scenario.check("결제 실패 후에도 미정산 유지",
                   scalar(f"SELECT payment_status FROM parking_session "
                          f"WHERE session_id = {session_id}"), "UNPAID")
    scenario.check("실패 기록은 여러 건 남을 수 있다",
                   scalar(f"SELECT count(*) FROM payment "
                          f"WHERE session_id = {session_id}"), 1)

    # 실패 기록을 하나 더 넣어도 제약에 걸리지 않아야 한다.
    run_sql(f"""
        INSERT INTO payment (session_id, amount, method, status, memo)
        VALUES ({session_id}, 5000, 'CARD', 'FAILED', '통신 오류');
    """)
    scenario.check("실패 기록 두 건", 
                   scalar(f"SELECT count(*) FROM payment "
                          f"WHERE session_id = {session_id} AND status = 'FAILED'"), 2)

    # 부분 인덱스를 타는지 확인한다.
    plan = run_sql(f"""
        EXPLAIN (COSTS OFF) SELECT session_id FROM parking_session
         WHERE lot_id = {LOT} AND status = 'CLOSED'
           AND payment_status = 'UNPAID' ORDER BY exit_at DESC;
    """)
    scenario.check_true("미정산 질의가 부분 인덱스를 탄다",
                        "idx_session_unpaid" in plan,
                        plan.splitlines()[0][:52])

    return 0 if scenario.report() else 1


if __name__ == "__main__":
    raise SystemExit(main())
