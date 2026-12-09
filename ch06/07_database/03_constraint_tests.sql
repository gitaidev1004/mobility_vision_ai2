-- ===========================================================================
-- 제약이 실제로 위반을 거부하는지 확인한다.
--   psql -h localhost -p 5432 -U parking -d rental_db -f 03_constraint_tests.sql
--
-- 제약은 걸어 두는 것으로 끝이 아니다. 걸어 둔 제약이 정말 막는지, 막을 때
-- 어떤 메시지가 나오는지를 눈으로 봐야 한다. 운영 중에 이 메시지가 로그에
-- 찍히면 바로 원인을 알 수 있다.
-- ===========================================================================
\set ON_ERROR_STOP off

\echo '── 1. 같은 차량에 진행 중 계약을 하나 더 넣는다 ─────────────────'
INSERT INTO rental_contract
    (contract_no, vehicle_id, customer_id, reserved_plate, rent_from, rent_to, status)
VALUES ('RC-2026-9001', 1, 2, '34허1721',
        TIMESTAMPTZ '2026-04-01 10:00+09', TIMESTAMPTZ '2026-04-02 10:00+09',
        'RESERVED');

\echo ''
\echo '── 2. 부분 유일 인덱스를 풀고 기간 겹침만 시험한다 ──────────────'
BEGIN;
DROP INDEX uk_contract_active;
SAVEPOINT before_overlap;
-- 2-1 기간이 겹치는 예약 → 배타 제약이 막는다
INSERT INTO rental_contract
    (contract_no, vehicle_id, customer_id, reserved_plate, rent_from, rent_to, status)
VALUES ('RC-2026-9002', 1, 2, '34허1721',
        TIMESTAMPTZ '2026-03-15 09:00+09', TIMESTAMPTZ '2026-03-17 09:00+09',
        'RESERVED');
ROLLBACK TO before_overlap;
-- 2-2 기간이 겹치지 않는 예약 → 통과한다
INSERT INTO rental_contract
    (contract_no, vehicle_id, customer_id, reserved_plate, rent_from, rent_to, status)
VALUES ('RC-2026-9003', 1, 2, '34허1721',
        TIMESTAMPTZ '2026-03-16 10:00+09', TIMESTAMPTZ '2026-03-18 10:00+09',
        'RESERVED');
\echo '   (위 INSERT 가 성공하면 배타 제약은 겹침만 막고 있다는 뜻이다)'
ROLLBACK;

\echo ''
\echo '── 3. 대여 종료가 시작보다 빠른 예약 ────────────────────────────'
INSERT INTO rental_contract
    (contract_no, vehicle_id, customer_id, reserved_plate, rent_from, rent_to, status)
VALUES ('RC-2026-9004', 7, 3, '27하5538',
        TIMESTAMPTZ '2026-04-10 10:00+09', TIMESTAMPTZ '2026-04-09 10:00+09',
        'RESERVED');

\echo ''
\echo '── 4. 반납 시각이 인수 시각보다 빠른 계약 ───────────────────────'
UPDATE rental_contract
   SET returned_at = TIMESTAMPTZ '2026-03-09 10:00+09'
 WHERE contract_no = 'RC-2026-0003';

\echo ''
\echo '── 5. 상태는 PICKED_UP 인데 인수 시각이 비어 있다 ───────────────'
INSERT INTO rental_contract
    (contract_no, vehicle_id, customer_id, reserved_plate, rent_from, rent_to, status)
VALUES ('RC-2026-9005', 7, 3, '27하5538',
        TIMESTAMPTZ '2026-04-10 10:00+09', TIMESTAMPTZ '2026-04-12 10:00+09',
        'PICKED_UP');

\echo ''
\echo '── 6. 같은 계약에 인수 이벤트를 두 번 기록한다 ──────────────────'
INSERT INTO handover_event
    (contract_id, handover_type, occurred_at, recognized_plate, match_verdict,
     detect_confidence, ocr_confidence, operator)
VALUES (2, 'PICKUP', TIMESTAMPTZ '2026-03-13 09:30+09', '61호3045', 'EXACT',
        0.94, 0.86, '영업소-김');

\echo ''
\echo '── 7. 신뢰도가 1을 넘는 이벤트 ──────────────────────────────────'
INSERT INTO handover_event
    (contract_id, handover_type, occurred_at, recognized_plate, match_verdict,
     detect_confidence, ocr_confidence, operator)
VALUES (1, 'PICKUP', now(), '34허1721', 'EXACT', 1.4, 0.86, '영업소-김');

\echo ''
\echo '── 8. 같은 계약에 확인 요청을 두 건 띄운다 ──────────────────────'
INSERT INTO plate_verification
    (contract_id, handover_type, reserved_plate, recognized_plate, verdict,
     diff_summary, detect_confidence, ocr_confidence, status)
VALUES (6, 'PICKUP', '34허1727', '34허1722', 'LIKELY',
        '7번째 글자 7 ↔ 2 (숫자 차이)', 0.93, 0.81, 'PENDING');

\echo ''
\echo '── 9. 근거 없이 확인 요청을 승인한다 ────────────────────────────'
UPDATE plate_verification
   SET status = 'APPROVED', decided_at = now(), decided_by = '영업소-김'
 WHERE id = 1;

\echo ''
\echo '── 10. 반납 점검의 연료량을 120%로 적는다 ───────────────────────'
INSERT INTO inspection_record
    (contract_id, handover_type, odometer_km, fuel_percent, inspector, inspected_at)
VALUES (2, 'RETURN', 9000, 120, '영업소-김', now());

\echo ''
\echo '── 11. 한 점검에 같은 항목을 두 번 적는다 ───────────────────────'
INSERT INTO inspection_line (record_id, inspection_item, item_condition, photo_count)
VALUES (1, 'EXTERIOR_LEFT', 'DENT', 1);

\echo ''
\echo '── 12. 경로 규칙을 어긴 사진을 넣는다 ───────────────────────────'
INSERT INTO vehicle_photo
    (contract_id, handover_type, inspection_item, storage_path, byte_size,
     taken_at, uploaded_by)
VALUES (3, 'RETURN', 'TIRE', 'RC-2026-0003/RETURN/../../etc/passwd.jpg',
        1024, now(), '영업소-박');

\echo ''
\echo '── 13. 공백이 섞인 차량번호를 등록한다 ──────────────────────────'
INSERT INTO rental_vehicle (plate_number, model_name, grade, model_year, odometer_km)
VALUES ('34허 1721', '아반떼 CN7', '준중형', 2024, 100);

\echo ''
\echo '── 14. 주행거리를 음수로 적는다 ─────────────────────────────────'
INSERT INTO inspection_record
    (contract_id, handover_type, odometer_km, fuel_percent, inspector, inspected_at)
VALUES (2, 'RETURN', -5, 60, '영업소-김', now());

\echo ''
\echo '── 제약 시험이 끝났다. 저장된 행 수는 그대로여야 한다 ───────────'
SELECT (SELECT count(*) FROM rental_contract)     AS 계약,
       (SELECT count(*) FROM handover_event)      AS 이벤트,
       (SELECT count(*) FROM plate_verification)  AS 확인요청,
       (SELECT count(*) FROM inspection_record)   AS 점검,
       (SELECT count(*) FROM inspection_line)     AS 점검항목,
       (SELECT count(*) FROM vehicle_photo)       AS 사진,
       (SELECT count(*) FROM rental_vehicle)      AS 차량;
