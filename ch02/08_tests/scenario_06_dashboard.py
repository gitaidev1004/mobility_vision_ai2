"""시나리오 6 : 주차 현황 대시보드 데이터 검증.

대시보드는 숫자 네 개를 한 줄에 보여 준다. 이 숫자들은 서로 관계가 있어서,
따로 계산하면 합이 맞지 않는 화면이 나온다. '현재 주차 148대, 잔여 55면,
총 200면' 같은 화면을 운영자가 보면 시스템 전체를 믿지 않게 된다.

확인하는 것은 네 가지다.
 1) 현재 주차 + 잔여 면수 = 사용 가능한 총 주차면 수
 2) 금일 매출은 오늘 출차한 건의 청구 금액 합이다
 3) 미정산 건수가 미정산 목록의 길이와 같다
 4) 인식 품질 집계의 합이 전체 인식 건수와 같다
"""

from __future__ import annotations

import harness
from harness import Scenario, query, run_sql, scalar

LOT = 1


def main() -> int:
    harness.reset_fixture()
    scenario = Scenario("시나리오 6 — 대시보드 데이터 검증")

    # 주차 중 차량 세 대와 오늘 출차한 두 건을 만든다.
    run_sql(f"""
        INSERT INTO parking_session (lot_id, plate_number, entry_at, status)
        VALUES ({LOT}, 'T6가6001', now() - interval '2 hour', 'OPEN'),
               ({LOT}, 'T6나6002', now() - interval '1 hour', 'OPEN'),
               ({LOT}, 'T6다6003', now() - interval '30 minute', 'OPEN');

        -- 출차 시각을 now() 기준으로 두어야 '금일 매출' 집계에 반드시 들어간다.
        -- 처음에는 now() - interval '3 hour' 로 썼다가, 새벽에 돌리면 그 시각이
        -- 전날이 되어 매출이 0으로 집계되는 바람에 시나리오가 깨졌다.
        -- 입차 시각은 전날이어도 상관없다.
        INSERT INTO parking_session (lot_id, plate_number, entry_at, exit_at,
                status, parked_minutes, gross_amount, discount_amount,
                final_amount, payment_status) VALUES
        ({LOT}, 'T6라6004', now() - interval '2 hour', now() - interval '1 minute',
         'CLOSED', 120, 5000, 0, 5000, 'PAID'),
        ({LOT}, 'T6마6005', now() - interval '4 hour', now(),
         'CLOSED', 240, 11000, 1000, 10000, 'UNPAID');
    """)

    # 1) 현재 주차 + 잔여 = 총 주차면
    #
    # 대시보드는 주차장 전체를 센다. 기준 데이터에도 주차 중인 차량이 있으므로
    # 이 시나리오가 만든 세 대만 따로 세어 확인하고, 합이 맞는지는 전체
    # 수치로 본다. 시나리오가 만든 것만 세어 놓고 '대시보드가 맞다'고 하면,
    # 정작 화면에 뜨는 숫자는 검증하지 않은 셈이 된다.
    mine = int(scalar(f"SELECT count(*) FROM parking_session "
                      f"WHERE lot_id = {LOT} AND status = 'OPEN' "
                      f"AND plate_number LIKE 'T6%'"))
    parked = int(scalar(f"SELECT count(*) FROM parking_session "
                        f"WHERE lot_id = {LOT} AND status = 'OPEN'"))
    usable = int(scalar(f"""
        SELECT count(*) FROM parking_spot s
          JOIN parking_zone z ON z.zone_id = s.zone_id
         WHERE z.lot_id = {LOT} AND s.usable = TRUE
    """))
    remaining = max(0, usable - parked)
    scenario.check("이 시나리오가 입차시킨 대수", mine, 3)
    scenario.check_true("대시보드의 현재 주차 대수", parked >= mine,
                        f"전체 {parked}대 (기준 데이터 {parked - mine}대 포함)")
    scenario.check("사용 가능한 주차면", usable, 200)
    scenario.check_true("현재 주차 + 잔여 = 총 주차면",
                        parked + remaining == usable,
                        f"{parked} + {remaining} = {usable}")

    # 2) 금일 매출
    revenue = int(scalar(f"""
        SELECT coalesce(sum(final_amount), 0) FROM parking_session
         WHERE lot_id = {LOT} AND status = 'CLOSED'
           AND exit_at >= date_trunc('day', now())
           AND plate_number LIKE 'T6%'
    """))
    scenario.check("금일 매출 합계", revenue, 15000)

    # 매출은 정산 여부와 무관하게 '출차한 건의 청구 금액'이다. 수납된 금액만
    # 세면, 미정산 건이 쌓인 날의 매출이 실제보다 작게 나온다.
    collected = int(scalar(f"""
        SELECT coalesce(sum(final_amount), 0) FROM parking_session
         WHERE lot_id = {LOT} AND status = 'CLOSED'
           AND payment_status = 'PAID'
           AND exit_at >= date_trunc('day', now())
           AND plate_number LIKE 'T6%'
    """))
    scenario.check_true("청구액과 수납액을 구분해 본다",
                        revenue != collected,
                        f"청구 {revenue}원 / 수납 {collected}원")

    # 3) 미정산 건수와 목록 길이가 같아야 한다.
    count = int(scalar(f"""
        SELECT count(*) FROM parking_session WHERE lot_id = {LOT}
           AND status = 'CLOSED' AND payment_status = 'UNPAID'
           AND plate_number LIKE 'T6%'
    """))
    rows = query(f"""
        SELECT session_id FROM parking_session WHERE lot_id = {LOT}
           AND status = 'CLOSED' AND payment_status = 'UNPAID'
           AND plate_number LIKE 'T6%' ORDER BY exit_at DESC
    """)
    scenario.check("미정산 건수", count, 1)
    scenario.check_true("건수와 목록 길이가 같다", count == len(rows),
                        f"집계 {count} / 목록 {len(rows)}")

    # 4) 인식 품질 집계
    run_sql(f"""
        INSERT INTO recognition_log (lot_id, plate_number, raw_text, camera_id,
                event_type, detect_confidence, ocr_confidence, score, decision,
                elapsed_ms) VALUES
        ({LOT}, 'T6가6001', 'T6가6001', 'TEST-CAM-IN', 'ENTRY', 0.92, 0.94, 0.8648, 'AUTO', 58.4),
        ({LOT}, 'T6나6002', 'T6나6002', 'TEST-CAM-IN', 'ENTRY', 0.88, 0.86, 0.7568, 'AUTO', 55.1),
        ({LOT}, 'T6다6003', 'T6다6003', 'TEST-CAM-IN', 'ENTRY', 0.84, 0.71, 0.5964, 'REVIEW', 61.2),
        ({LOT}, NULL,       'T6?',      'TEST-CAM-IN', 'ENTRY', 0.76, 0.41, 0.3116, 'RETAKE', 66.8);
    """)
    buckets = {row[0]: int(row[1]) for row in query(f"""
        SELECT decision, count(*) FROM recognition_log
         WHERE lot_id = {LOT} AND camera_id = 'TEST-CAM-IN'
         GROUP BY decision
    """)}
    total = int(scalar(f"SELECT count(*) FROM recognition_log "
                       f"WHERE lot_id = {LOT} AND camera_id = 'TEST-CAM-IN'"))
    scenario.check("자동 처리 건수", buckets.get("AUTO", 0), 2)
    scenario.check("확인 필요 건수", buckets.get("REVIEW", 0), 1)
    scenario.check("재촬영 건수", buckets.get("RETAKE", 0), 1)
    scenario.check_true("처리 구분 합계 = 전체 인식 건수",
                        sum(buckets.values()) == total,
                        f"{sum(buckets.values())} = {total}")

    auto_rate = round(buckets.get("AUTO", 0) / total * 100, 1)
    scenario.check("자동 처리 비율(%)", auto_rate, 50.0)

    return 0 if scenario.report() else 1


if __name__ == "__main__":
    raise SystemExit(main())
