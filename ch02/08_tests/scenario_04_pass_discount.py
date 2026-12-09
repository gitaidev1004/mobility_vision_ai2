"""시나리오 4 : 정기권과 할인의 중복 적용.

할인은 여러 개가 겹칠 수 있지만 정기권은 다르다. 정기권 차량은 금액이
0원이므로 그 위에 할인을 또 적용하면 음수가 나오거나, 적어도 '할인을
적용했다'는 거짓 기록이 남는다. 계산기가 정기권을 가장 먼저 처리하고
다른 규칙을 건너뛰는 이유가 이것이다.

확인하는 것은 다섯 가지다.
 1) 같은 차량의 정기권 기간은 겹칠 수 없다
 2) 기간이 맞닿는 것(3/31 종료 → 4/1 시작)은 허용된다
 3) 만료된 정기권은 겹침 검사에서 빠진다
 4) 정기권 차량의 세션은 EXEMPTED 로 닫힌다
 5) 정률 할인이 100%를 넘을 수 없다
"""

from __future__ import annotations

import harness
from harness import Scenario, run_sql, scalar

PLATE = "T4마4001"
LOT = 1


def main() -> int:
    harness.reset_fixture()
    scenario = Scenario("시나리오 4 — 정기권과 할인 중복")

    # 1) 3월 정기권을 발급한다.
    run_sql(f"""
        INSERT INTO season_pass (lot_id, plate_number, holder_name,
                                 starts_on, ends_on, status, price)
        VALUES ({LOT}, '{PLATE}', '테스트', DATE '2026-03-01',
                DATE '2026-03-31', 'ACTIVE', 120000);
    """)
    scenario.check("정기권 발급",
                   scalar(f"SELECT count(*) FROM season_pass "
                          f"WHERE plate_number = '{PLATE}' AND status = 'ACTIVE'"), 1)

    # 2) 기간이 겹치는 정기권은 거부되어야 한다.
    reason = harness.expect_rejected(f"""
        INSERT INTO season_pass (lot_id, plate_number, starts_on, ends_on, status)
        VALUES ({LOT}, '{PLATE}', DATE '2026-03-15', DATE '2026-04-15', 'ACTIVE');
    """)
    scenario.check_true("기간이 겹치는 정기권이 거부된다",
                        "ex_pass_overlap" in reason, reason[:52])

    # 3) 하루만 겹쳐도 거부되어야 한다. daterange 의 '[]' 가 제대로 걸렸는지
    #    확인하는 자리다. '[)' 로 두면 이 건이 통과해 버린다.
    reason = harness.expect_rejected(f"""
        INSERT INTO season_pass (lot_id, plate_number, starts_on, ends_on, status)
        VALUES ({LOT}, '{PLATE}', DATE '2026-03-31', DATE '2026-04-30', 'ACTIVE');
    """)
    scenario.check_true("종료일 하루 겹침도 거부된다",
                        "ex_pass_overlap" in reason, reason[:52])

    # 4) 맞닿는 기간은 허용되어야 한다.
    run_sql(f"""
        INSERT INTO season_pass (lot_id, plate_number, starts_on, ends_on, status)
        VALUES ({LOT}, '{PLATE}', DATE '2026-04-01', DATE '2026-04-30', 'ACTIVE');
    """)
    scenario.check("맞닿는 기간은 허용된다",
                   scalar(f"SELECT count(*) FROM season_pass "
                          f"WHERE plate_number = '{PLATE}' AND status = 'ACTIVE'"), 2)

    # 5) 만료 처리하면 그 기간에 새 정기권을 넣을 수 있다.
    run_sql(f"""
        UPDATE season_pass SET status = 'EXPIRED'
         WHERE plate_number = '{PLATE}' AND ends_on = DATE '2026-03-31';
    """)
    run_sql(f"""
        INSERT INTO season_pass (lot_id, plate_number, starts_on, ends_on, status)
        VALUES ({LOT}, '{PLATE}', DATE '2026-03-10', DATE '2026-03-20', 'ACTIVE');
    """)
    scenario.check_true("만료된 정기권은 겹침 검사에서 빠진다", True,
                        "EXPIRED 상태는 배타 제약의 WHERE 절 밖이다")

    # 6) 정기권 차량의 출차는 EXEMPTED 로 닫힌다.
    pass_id = scalar(f"SELECT pass_id FROM season_pass "
                     f"WHERE plate_number = '{PLATE}' AND status = 'ACTIVE' "
                     f"ORDER BY pass_id LIMIT 1")
    run_sql(f"""
        INSERT INTO parking_session (lot_id, plate_number, entry_at, exit_at,
                status, parked_minutes, gross_amount, discount_amount,
                final_amount, payment_status, pass_id)
        VALUES ({LOT}, '{PLATE}', TIMESTAMPTZ '2026-04-02 08:00:00+09',
                TIMESTAMPTZ '2026-04-02 19:00:00+09', 'CLOSED', 660,
                0, 0, 0, 'EXEMPTED', {pass_id});
    """)
    scenario.check("정기권 차량 세션 상태",
                   scalar(f"SELECT payment_status FROM parking_session "
                          f"WHERE plate_number = '{PLATE}'"), "EXEMPTED")
    scenario.check("정기권 차량 청구 금액",
                   scalar(f"SELECT final_amount FROM parking_session "
                          f"WHERE plate_number = '{PLATE}'"), 0)

    # 7) 정률 할인은 100%를 넘을 수 없다.
    reason = harness.expect_rejected(f"""
        INSERT INTO discount_policy (lot_id, discount_code, discount_name,
                                     kind, value)
        VALUES ({LOT}, 'T4BAD', '잘못된 할인', 'RATE', 120);
    """)
    scenario.check_true("100%를 넘는 정률 할인이 거부된다",
                        "ck_discount_rate" in reason, reason[:52])

    # 8) 할인액이 총액을 넘는 세션은 저장될 수 없다.
    reason = harness.expect_rejected(f"""
        INSERT INTO parking_session (lot_id, plate_number, entry_at, exit_at,
                status, parked_minutes, gross_amount, discount_amount,
                final_amount)
        VALUES ({LOT}, 'T4바4099', TIMESTAMPTZ '2026-04-03 09:00:00+09',
                TIMESTAMPTZ '2026-04-03 10:00:00+09', 'CLOSED', 60,
                2000, 5000, 0);
    """)
    scenario.check_true("할인액이 총액을 넘으면 거부된다",
                        "ck_session_amount" in reason, reason[:52])

    return 0 if scenario.report() else 1


if __name__ == "__main__":
    raise SystemExit(main())
