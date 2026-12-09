-- =====================================================================
-- 제약이 실제로 위반을 거부하는지 확인한다.
--
-- 각 블록은 일부러 틀린 데이터를 넣는다. 성공하면 안 되고, 오류 메시지가
-- 나와야 맞다. 트랜잭션으로 감싸 ROLLBACK 하므로 데이터는 그대로 남는다.
--
-- 실행
--   psql -h /tmp -p 5444 -U parking -d charging_db -f 03_constraint_checks.sql
-- =====================================================================

\set ON_ERROR_STOP off
\timing off

\echo '=== 1. 같은 충전기에 살아 있는 세션 두 개 (uk_session_active) ==='
BEGIN;
INSERT INTO charge_session (session_code, charger_id, plate_number, status)
SELECT 'CS-DUP-0001', charger_id, '78라9012', 'PREPARING'
FROM charger WHERE charger_code = 'CHG-A-01';
ROLLBACK;

\echo ''
\echo '=== 2. 닫힌 세션은 몇 개든 쌓인다 (부분 인덱스의 WHERE 절) ==='
BEGIN;
INSERT INTO charge_session (session_code, charger_id, plate_number, status,
                            started_at, ended_at, unplugged_at, energy_wh)
SELECT 'CS-OLD-0001', charger_id, '78라9012', 'CLOSED',
       now() - INTERVAL '3 hours', now() - INTERVAL '2 hours',
       now() - INTERVAL '115 minutes', 22400
FROM charger WHERE charger_code = 'CHG-A-01';
\echo '  -> 위는 성공해야 맞다. 같은 충전기라도 CLOSED 는 제약 대상이 아니다.'
ROLLBACK;

\echo ''
\echo '=== 3. 예약 시간 겹침 (ex_reservation_overlap) ==='
BEGIN;
INSERT INTO reservation (charger_id, vehicle_id, reserved_from, reserved_to,
                         status)
SELECT c.charger_id, v.vehicle_id,
       date_trunc('hour', now()) + INTERVAL '80 min',
       date_trunc('hour', now()) + INTERVAL '120 min', 'RESERVED'
FROM charger c, ev_vehicle v
WHERE c.charger_code = 'CHG-A-01' AND v.plate_number = '78라9012';
ROLLBACK;

\echo ''
\echo '=== 4. 취소된 예약과는 겹쳐도 된다 (제약의 WHERE 절) ==='
BEGIN;
UPDATE reservation SET status = 'CANCELLED', cancelled_at = now(),
                       cancel_reason = '이용자 요청'
WHERE reservation_id = (
    SELECT r.reservation_id FROM reservation r
    JOIN charger c ON c.charger_id = r.charger_id
    WHERE c.charger_code = 'CHG-A-01' AND r.status = 'RESERVED'
    ORDER BY r.reserved_from LIMIT 1);
INSERT INTO reservation (charger_id, vehicle_id, reserved_from, reserved_to,
                         status)
SELECT c.charger_id, v.vehicle_id,
       date_trunc('hour', now()) + INTERVAL '80 min',
       date_trunc('hour', now()) + INTERVAL '120 min', 'RESERVED'
FROM charger c, ev_vehicle v
WHERE c.charger_code = 'CHG-A-01' AND v.plate_number = '78라9012';
\echo '  -> 취소 상태로 바꾼 뒤에는 같은 시간대 예약이 들어간다.'
ROLLBACK;

\echo ''
\echo '=== 5. 종료가 시작보다 앞선 세션 (ck_sess_order) ==='
BEGIN;
INSERT INTO charge_session (session_code, charger_id, plate_number, status,
                            started_at, ended_at)
SELECT 'CS-BAD-0002', charger_id, '78라9012', 'CLOSED',
       now(), now() - INTERVAL '10 minutes'
FROM charger WHERE charger_code = 'CHG-A-03';
ROLLBACK;

\echo ''
\echo '=== 6. 커넥터 분리가 전류 차단보다 앞섬 (ck_sess_unplug) ==='
BEGIN;
INSERT INTO charge_session (session_code, charger_id, plate_number, status,
                            started_at, ended_at, unplugged_at)
SELECT 'CS-BAD-0003', charger_id, '78라9012', 'CLOSED',
       now() - INTERVAL '60 min', now() - INTERVAL '10 min',
       now() - INTERVAL '20 min'
FROM charger WHERE charger_code = 'CHG-A-03';
ROLLBACK;

\echo ''
\echo '=== 7. 음수 충전량 (ck_sess_energy) ==='
BEGIN;
UPDATE charge_session SET energy_wh = -500
WHERE session_code = 'CS-20260514-0001';
ROLLBACK;

\echo ''
\echo '=== 8. 10원 단위가 아닌 과태료 (ck_judge_fee) ==='
BEGIN;
INSERT INTO overstay_judgement (charger_id, verdict, dwell_minutes,
                                grace_minutes, over_minutes, fee_amount, reason)
SELECT charger_id, 'CANDIDATE', 20, 15, 5, 6503, '절사 안 한 금액'
FROM charger WHERE charger_code = 'CHG-A-03';
ROLLBACK;

\echo ''
\echo '=== 9. UNKNOWN 판정에 금액을 매김 (ck_judge_billable) ==='
BEGIN;
INSERT INTO overstay_judgement (charger_id, verdict, dwell_minutes,
                                grace_minutes, over_minutes, data_gap_sec,
                                fee_amount, reason)
SELECT charger_id, 'UNKNOWN', 0, 15, 0, 900, 5300, '응답 누락인데 과태료'
FROM charger WHERE charger_code = 'CHG-A-03';
ROLLBACK;

\echo ''
\echo '=== 10. 같은 세션에 같은 단계 알림 두 번 (uk_noti_once) ==='
BEGIN;
INSERT INTO overstay_notification (judgement_id, session_id, stage, channel,
                                   target)
SELECT n.judgement_id, n.session_id, 'FIRST', 'PUSH', '010-4567-8901'
FROM overstay_notification n LIMIT 1;
ROLLBACK;

\echo ''
\echo '=== 11. 4시간을 넘는 예약 (ck_res_span) ==='
BEGIN;
INSERT INTO reservation (charger_id, vehicle_id, reserved_from, reserved_to,
                         status)
SELECT c.charger_id, v.vehicle_id,
       now() + INTERVAL '1 day', now() + INTERVAL '1 day 5 hours', 'RESERVED'
FROM charger c, ev_vehicle v
WHERE c.charger_code = 'CHG-A-03' AND v.plate_number = '78라9012';
ROLLBACK;

\echo ''
\echo '=== 12. 전이표에 없는 충전기 상태 (ck_charger_state) ==='
BEGIN;
UPDATE charger SET state = 'SUSPENDED_EV' WHERE charger_code = 'CHG-A-03';
ROLLBACK;

\echo ''
\echo '=== 확인 종료. 데이터는 ROLLBACK 으로 원래대로 남아 있다. ==='
SELECT (SELECT count(*) FROM charge_session)       AS 세션,
       (SELECT count(*) FROM reservation)          AS 예약,
       (SELECT count(*) FROM overstay_judgement)   AS 판정,
       (SELECT count(*) FROM overstay_notification) AS 알림;
