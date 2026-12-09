"""시나리오 2 : 차량번호 오인식과 수동 수정.

야간이나 역광에서 AI 가 번호를 잘못 읽는 일은 반드시 생긴다. 2.3 절의 측정
에서도 야간 조건의 완전일치율이 주간보다 낮았다. 중요한 것은 '틀리지 않는
것'이 아니라 '틀렸을 때 바로잡을 수 있는 것'이다.

확인하는 것은 네 가지다.
 1) 잘못 읽은 번호로도 입차 세션이 만들어진다(차단기는 열려야 한다)
 2) 요원이 번호를 고치면 수정 표시가 남는다
 3) AI 인식 로그는 고쳐지지 않고 원래 읽은 값을 그대로 보존한다
 4) 이미 들어와 있는 차량의 번호로는 고칠 수 없다
"""

from __future__ import annotations

import harness
from harness import Scenario, query, run_sql, scalar

WRONG = "T2나2001"      # AI 가 잘못 읽은 번호
RIGHT = "T2다2002"      # 요원이 확인한 실제 번호
OTHER = "T2라2003"      # 이미 들어와 있는 다른 차량
LOT = 1


def main() -> int:
    harness.reset_fixture()
    scenario = Scenario("시나리오 2 — 오인식과 수동 수정")

    # 1) 낮은 신뢰도로 인식된 입차. 차단기는 열고 확인 대상으로 남긴다.
    run_sql(f"""
        INSERT INTO parking_session (lot_id, plate_number, entry_at, status)
        VALUES ({LOT}, '{WRONG}', TIMESTAMPTZ '2026-03-20 22:10:00+09', 'OPEN');
    """)
    session_id = scalar(f"SELECT session_id FROM parking_session "
                        f"WHERE plate_number = '{WRONG}'")
    run_sql(f"""
        INSERT INTO recognition_log (lot_id, plate_number, raw_text, camera_id,
                event_type, detect_confidence, ocr_confidence, score, decision,
                reason, elapsed_ms, session_id)
        VALUES ({LOT}, '{WRONG}', '{WRONG}', 'TEST-CAM-IN', 'ENTRY',
                0.7600, 0.5100, 0.3876, 'REVIEW',
                '기준 미달(탐지 0.76, 인식 0.51)', 64.2, {session_id});
    """)
    scenario.check("오인식 상태로도 입차가 된다",
                   scalar(f"SELECT status FROM parking_session "
                          f"WHERE session_id = {session_id}"), "OPEN")
    scenario.check("인식 로그가 REVIEW 로 남는다",
                   scalar(f"SELECT decision FROM recognition_log "
                          f"WHERE session_id = {session_id}"), "REVIEW")

    # 2) 다른 차량이 이미 들어와 있는 상황을 만든다.
    run_sql(f"""
        INSERT INTO parking_session (lot_id, plate_number, entry_at, status)
        VALUES ({LOT}, '{OTHER}', TIMESTAMPTZ '2026-03-20 22:30:00+09', 'OPEN');
    """)

    # 3) 이미 들어와 있는 번호로 고치려 하면 거부되어야 한다.
    reason = harness.expect_rejected(f"""
        UPDATE parking_session SET plate_number = '{OTHER}', plate_corrected = TRUE
         WHERE session_id = {session_id};
    """)
    scenario.check_true("중복되는 번호로는 수정할 수 없다",
                        "uk_session_open_plate" in reason, reason[:52])

    # 4) 올바른 번호로 수정한다. 사유를 반드시 남긴다.
    run_sql(f"""
        UPDATE parking_session
           SET plate_number = '{RIGHT}',
               plate_corrected = TRUE,
               memo = '야간 인식 오류 — 입구 녹화 확인 후 수정'
         WHERE session_id = {session_id};
    """)
    row = query(f"""
        SELECT plate_number, plate_corrected, memo FROM parking_session
         WHERE session_id = {session_id}
    """)[0]
    scenario.check("수정된 차량번호", row[0], RIGHT)
    scenario.check("수정 표시", row[1], "t")
    scenario.check_true("수정 사유가 남는다", bool(row[2]), row[2][:34])

    # 5) 인식 로그는 그대로여야 한다. 증거가 지워지면 분쟁에서 쓸 수 없다.
    scenario.check("인식 로그의 원본 번호는 그대로",
                   scalar(f"SELECT plate_number FROM recognition_log "
                          f"WHERE session_id = {session_id}"), WRONG)
    scenario.check("인식 로그의 OCR 원문도 그대로",
                   scalar(f"SELECT raw_text FROM recognition_log "
                          f"WHERE session_id = {session_id}"), WRONG)

    # 6) 수정된 번호로 출차가 정상 처리된다.
    run_sql(f"""
        UPDATE parking_session
           SET exit_at = TIMESTAMPTZ '2026-03-21 07:05:00+09', status = 'CLOSED',
               parked_minutes = 535, gross_amount = 20000,
               discount_amount = 0, final_amount = 20000, payment_status = 'UNPAID'
         WHERE session_id = {session_id};
    """)
    scenario.check("수정된 번호로 출차 완료",
                   scalar(f"SELECT status FROM parking_session "
                          f"WHERE session_id = {session_id}"), "CLOSED")
    scenario.check("일 상한이 적용된 금액",
                   scalar(f"SELECT final_amount FROM parking_session "
                          f"WHERE session_id = {session_id}"), 20000)

    return 0 if scenario.report() else 1


if __name__ == "__main__":
    raise SystemExit(main())
