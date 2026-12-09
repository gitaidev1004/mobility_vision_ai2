-- ---------------------------------------------------------------------------
-- 2장 : 실습용 기준 데이터
-- 실행: psql -U parking -d parking_db -f 07_database/02_seed_data.sql
--
-- 화면과 질의를 시험하려면 '그럴듯한 모양'의 데이터가 필요하다. 정산된 건과
-- 미정산 건, 정기권 차량과 일반 차량, 자동 처리된 건과 확인이 필요한 건을
-- 섞어 둔다. 한 종류만 넣으면 화면의 분기 처리가 시험되지 않는다.
-- ---------------------------------------------------------------------------

TRUNCATE payment, recognition_log, parking_session, season_pass,
         discount_policy, fee_policy, parking_spot, parking_zone,
         parking_lot, vehicle, app_user RESTART IDENTITY CASCADE;

-- 사용자
INSERT INTO app_user (login_id, user_name, phone_number, role) VALUES
 ('admin',  '김관리', '010-1000-1000', 'ADMIN'),
 ('staff1', '박요원', '010-2000-2000', 'STAFF'),
 ('staff2', '최요원', '010-2000-3000', 'STAFF'),
 ('res001', '이입주', '010-3000-1000', 'RESIDENT');

-- 주차장 / 구역 / 주차면
INSERT INTO parking_lot (lot_code, lot_name, address, total_spots) VALUES
 ('LOT-A', '본관 지하주차장', '서울시 강남구 테헤란로 100', 200);

INSERT INTO parking_zone (lot_id, zone_code, zone_name, floor_level) VALUES
 (1, 'B1', '지하 1층', -1),
 (1, 'B2', '지하 2층', -2);

-- 주차면은 구역마다 규칙적으로 만든다. generate_series 로 한 번에 넣는다.
INSERT INTO parking_spot (zone_id, spot_code, spot_type)
SELECT 1, 'B1-' || lpad(n::text, 3, '0'),
       CASE WHEN n <= 4 THEN 'DISABLED'::spot_type
            WHEN n <= 8 THEN 'EV'::spot_type
            ELSE 'NORMAL'::spot_type END
FROM generate_series(1, 100) AS n;

INSERT INTO parking_spot (zone_id, spot_code, spot_type)
SELECT 2, 'B2-' || lpad(n::text, 3, '0'), 'NORMAL'::spot_type
FROM generate_series(1, 100) AS n;

-- 요금 정책 : 30분 1,000원 / 10분 500원 / 일 20,000원 / 무료 10분
INSERT INTO fee_policy (lot_id, policy_name, base_minutes, base_fee,
                        unit_minutes, unit_fee, daily_cap, free_minutes, active)
VALUES (1, '기본 요금제', 30, 1000, 10, 500, 20000, 10, TRUE);

-- 지난 정책은 비활성으로 남겨 둔다. 활성 정책이 하나뿐이라는 제약 덕분에
-- active = TRUE 로는 더 넣을 수 없다.
INSERT INTO fee_policy (lot_id, policy_name, base_minutes, base_fee,
                        unit_minutes, unit_fee, daily_cap, free_minutes, active)
VALUES (1, '2025년 요금제(종료)', 30, 800, 10, 400, 16000, 10, FALSE);

-- 할인 정책
INSERT INTO discount_policy (lot_id, discount_code, discount_name, kind, value) VALUES
 (1, 'VISIT60',  '방문 차량 60분 무료', 'FREE_MINUTES', 60),
 (1, 'SHOP10',   '입점 상가 10% 할인',  'RATE',          10),
 (1, 'COUPON2K', '2,000원 할인 쿠폰',   'AMOUNT',      2000),
 (1, 'EVENT30',  '개장 기념 30% 할인',  'RATE',          30);

-- 차량
INSERT INTO vehicle (plate_number, owner_name, owner_id, usage_type, model_name, color) VALUES
 ('12가3456', '이입주', 4, 'PRIVATE',    '소나타',  '흰색'),
 ('34나5678', '정방문', NULL, 'PRIVATE',  '아반떼',  '검정'),
 ('45두7788', '한상가', NULL, 'PRIVATE',  '카니발',  '회색'),
 ('56허1234', '렌터카', NULL, 'RENTAL',   'K5',     '흰색'),
 ('78바4321', '화물운송', NULL, 'COMMERCIAL', '포터', '파랑'),
 ('99오1122', '윤정기', NULL, 'PRIVATE',  '그랜저',  '검정');

-- 정기권 : 기간이 겹치지 않게 넣는다. 겹치면 배타 제약이 거부한다.
INSERT INTO season_pass (lot_id, plate_number, holder_name, starts_on, ends_on,
                         status, price) VALUES
 (1, '99오1122', '윤정기', DATE '2026-03-01', DATE '2026-03-31', 'ACTIVE',  120000),
 (1, '12가3456', '이입주', DATE '2026-01-01', DATE '2026-01-31', 'EXPIRED', 120000);

-- ---------------------------------------------------------------------------
-- 주차 세션 : 닫힌 건(정산/미정산)과 열린 건을 섞는다.
-- ---------------------------------------------------------------------------
-- 1) 정산 완료된 2시간 주차
INSERT INTO parking_session (lot_id, plate_number, vehicle_id, entry_at, exit_at,
        status, parked_minutes, gross_amount, discount_amount, final_amount,
        payment_status)
VALUES (1, '12가3456', 1,
        TIMESTAMPTZ '2026-03-14 09:00:00+09', TIMESTAMPTZ '2026-03-14 11:00:00+09',
        'CLOSED', 120, 5000, 0, 5000, 'PAID');

-- 2) 할인 적용 후 정산 완료
INSERT INTO parking_session (lot_id, plate_number, vehicle_id, entry_at, exit_at,
        status, parked_minutes, gross_amount, discount_amount, final_amount,
        payment_status)
VALUES (1, '45두7788', 3,
        TIMESTAMPTZ '2026-03-14 10:10:00+09', TIMESTAMPTZ '2026-03-14 12:10:00+09',
        'CLOSED', 120, 5000, 500, 4500, 'PAID');

-- 3) 미정산 : 출차는 했는데 결제가 안 끝난 건
INSERT INTO parking_session (lot_id, plate_number, vehicle_id, entry_at, exit_at,
        status, parked_minutes, gross_amount, discount_amount, final_amount,
        payment_status)
VALUES (1, '34나5678', 2,
        TIMESTAMPTZ '2026-03-14 08:30:00+09', TIMESTAMPTZ '2026-03-14 13:45:00+09',
        'CLOSED', 315, 15000, 0, 15000, 'UNPAID');

-- 4) 미정산 : 번호를 손으로 고친 건
INSERT INTO parking_session (lot_id, plate_number, vehicle_id, entry_at, exit_at,
        status, parked_minutes, gross_amount, discount_amount, final_amount,
        payment_status, plate_corrected, memo)
VALUES (1, '78바4321', 5,
        TIMESTAMPTZ '2026-03-13 22:10:00+09', TIMESTAMPTZ '2026-03-14 07:05:00+09',
        'CLOSED', 535, 20000, 0, 20000, 'UNPAID', TRUE,
        '야간 인식 실패 — 요원이 78바4321 로 수정');

-- 5) 정기권 차량 : 면제 처리
INSERT INTO parking_session (lot_id, plate_number, vehicle_id, entry_at, exit_at,
        status, parked_minutes, gross_amount, discount_amount, final_amount,
        payment_status, pass_id)
VALUES (1, '99오1122', 6,
        TIMESTAMPTZ '2026-03-14 07:40:00+09', TIMESTAMPTZ '2026-03-14 18:20:00+09',
        'CLOSED', 640, 0, 0, 0, 'EXEMPTED', 1);

-- 6) 아직 나가지 않은 차량(열린 세션). 같은 차량의 열린 세션은 하나뿐이다.
INSERT INTO parking_session (lot_id, plate_number, vehicle_id, entry_at, status)
VALUES (1, '56허1234', 4, TIMESTAMPTZ '2026-03-14 13:05:00+09', 'OPEN');

INSERT INTO parking_session (lot_id, plate_number, entry_at, status)
VALUES (1, '21무9090', TIMESTAMPTZ '2026-03-14 14:28:00+09', 'OPEN');

-- 결제 내역
INSERT INTO payment (session_id, amount, method, status, approval_no, paid_at, operator_id) VALUES
 (1, 5000, 'CARD', 'PAID', 'A2026031411000', TIMESTAMPTZ '2026-03-14 11:00:40+09', 2),
 (2, 4500, 'MOBILE', 'PAID', 'A2026031412100', TIMESTAMPTZ '2026-03-14 12:10:25+09', 2),
 (5, 0, 'PASS', 'EXEMPTED', NULL, TIMESTAMPTZ '2026-03-14 18:20:10+09', NULL);

-- AI 인식 로그
INSERT INTO recognition_log (lot_id, plate_number, raw_text, camera_id, event_type,
        detect_confidence, ocr_confidence, score, decision, reason, elapsed_ms, session_id)
VALUES
 (1, '12가3456', '12가3456', 'CAM-IN-01',  'ENTRY', 0.9200, 0.9400, 0.8648, 'AUTO',   '자동 처리 기준 충족', 58.4, 1),
 (1, '12가3456', '12가3456', 'CAM-OUT-01', 'EXIT',  0.9000, 0.9100, 0.8190, 'AUTO',   '자동 처리 기준 충족', 55.1, 1),
 (1, '34나5678', '34나5678', 'CAM-IN-01',  'ENTRY', 0.8400, 0.7100, 0.5964, 'REVIEW', '기준 미달(탐지 0.84, 인식 0.71)', 61.2, 3),
 (1, '78바4321', '78H4321',  'CAM-IN-02',  'ENTRY', 0.7600, 0.4100, 0.3116, 'RETAKE', '문자 판독 신뢰도 부족(0.41)', 66.8, 4),
 (1, '56허1234', '56허1234', 'CAM-IN-01',  'ENTRY', 0.8800, 0.8600, 0.7568, 'AUTO',   '자동 처리 기준 충족', 57.9, 6),
 (1, '21무9090', '21무9090', 'CAM-IN-02',  'ENTRY', 0.8100, 0.8300, 0.6723, 'AUTO',   '자동 처리 기준 충족', 59.3, 7);

-- 넣은 결과를 확인한다.
SELECT '주차장' AS 구분, count(*) AS 건수 FROM parking_lot
UNION ALL SELECT '주차면',   count(*) FROM parking_spot
UNION ALL SELECT '차량',     count(*) FROM vehicle
UNION ALL SELECT '요금정책', count(*) FROM fee_policy
UNION ALL SELECT '할인정책', count(*) FROM discount_policy
UNION ALL SELECT '정기권',   count(*) FROM season_pass
UNION ALL SELECT '주차세션', count(*) FROM parking_session
UNION ALL SELECT '결제',     count(*) FROM payment
UNION ALL SELECT '인식로그', count(*) FROM recognition_log;
