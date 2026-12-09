-- ---------------------------------------------------------------------------
-- 데이터 정합성 제약이 실제로 위반을 거부하는지 확인한다.
-- 실행: psql -U parking -d visit_db -f 07_database/04_constraint_tests.sql
--
-- 제약을 걸어 놓고 '걸었으니 되겠지' 하고 넘어가면, 조건을 한 글자
-- 잘못 적어 아무것도 막지 못하는 제약이 운영에 그대로 올라간다.
-- 각 제약마다 반드시 실패해야 하는 INSERT 를 한 번씩 던져 본다.
--
-- ON_ERROR_STOP 을 끈다. 여기서는 오류가 나는 것이 정상이다.
-- ---------------------------------------------------------------------------
\set ON_ERROR_STOP off
\set QUIET off

\echo '=== [1] 같은 세대·같은 차량의 기간이 겹치는 예약 (배타 제약) ==='
-- 1번 예약: 101동 701호 / 62나6980 / 지금+2h ~ 지금+6h (REQUESTED)
-- 그 한가운데에 겹치는 예약을 넣어 본다.
INSERT INTO visit_reservation
    (household_id, requested_by, plate_number, visit_from, visit_to, status)
VALUES (1, 1, '62나6980', now() + interval '4 hours',
        now() + interval '8 hours', 'REQUESTED');

\echo ''
\echo '=== [2] 경계가 맞닿는 예약은 허용되어야 한다 ==='
-- 앞 예약의 종료 시각에 시작하는 예약. tstzrange 가 반열린 구간이므로
-- 겹치지 않는 것으로 본다.
INSERT INTO visit_reservation
    (household_id, requested_by, plate_number, visit_from, visit_to, status)
VALUES (1, 1, '62나6980', now() + interval '6 hours',
        now() + interval '9 hours', 'REQUESTED');

\echo ''
\echo '=== [3] 취소된 예약과는 겹쳐도 된다 ==='
UPDATE visit_reservation SET status = 'CANCELLED'
 WHERE plate_number = '62나6980' AND visit_from > now() + interval '5 hours';
INSERT INTO visit_reservation
    (household_id, requested_by, plate_number, visit_from, visit_to, status)
VALUES (1, 1, '62나6980', now() + interval '7 hours',
        now() + interval '8 hours', 'REQUESTED');

\echo ''
\echo '=== [4] 사용 중인 차량번호 중복 등록 (부분 유일 인덱스) ==='
-- 47마3320 은 101동 701호가 ACTIVE 로 쓰고 있다.
INSERT INTO resident_vehicle
    (household_id, owner_id, plate_number, model_name, status)
VALUES (4, 4, '47마3320', '카니발', 'ACTIVE');

\echo ''
\echo '=== [5] 해제된 번호는 다른 세대가 다시 등록할 수 있다 ==='
-- 93조7893 은 103동 1504호가 REMOVED 로 남겨 둔 번호다.
INSERT INTO resident_vehicle
    (household_id, owner_id, plate_number, model_name, status)
VALUES (4, 4, '93조7893', '모닝', 'ACTIVE');

\echo ''
\echo '=== [6] 종료가 시작보다 앞선 예약 (CHECK ck_visit_window) ==='
INSERT INTO visit_reservation
    (household_id, requested_by, plate_number, visit_from, visit_to, status)
VALUES (1, 1, '11가1111', now() + interval '5 hours',
        now() + interval '2 hours', 'REQUESTED');

\echo ''
\echo '=== [7] 승인 대기인데 승인 시각이 있는 예약 (CHECK ck_visit_approved_at) ==='
INSERT INTO visit_reservation
    (household_id, requested_by, plate_number, visit_from, visit_to,
     status, approved_at)
VALUES (1, 1, '22나2222', now() + interval '2 days',
        now() + interval '2 days 2 hours', 'REQUESTED', now());

\echo ''
\echo '=== [8] 반려인데 사유가 없는 예약 (CHECK ck_visit_reject_reason) ==='
INSERT INTO visit_reservation
    (household_id, requested_by, plate_number, visit_from, visit_to, status)
VALUES (1, 1, '33다3333', now() + interval '3 days',
        now() + interval '3 days 2 hours', 'REJECTED');

\echo ''
\echo '=== [9] 정규화되지 않은 차량번호 (CHECK ck_visit_plate_format) ==='
INSERT INTO visit_reservation
    (household_id, requested_by, plate_number, visit_from, visit_to, status)
VALUES (1, 1, '12 가 3456', now() + interval '4 days',
        now() + interval '4 days 2 hours', 'REQUESTED');

\echo ''
\echo '=== [10] 세대 없는 입주민 계정 (CHECK ck_app_user_household) ==='
INSERT INTO app_user (login_id, password_hash, user_name, role, household_id)
VALUES ('ghost', '$2a$10$abcdefghijklmnopqrstuv', '유령', 'RESIDENT', NULL);

\echo ''
\echo '=== [11] 세대가 붙은 관리자 계정 (같은 CHECK) ==='
INSERT INTO app_user (login_id, password_hash, user_name, role, household_id)
VALUES ('admin2', '$2a$10$abcdefghijklmnopqrstuv', '소장2', 'ADMIN', 1);

\echo ''
\echo '=== [12] 처리자 없이 확인 처리된 알림 (CHECK ck_alert_resolved) ==='
INSERT INTO visit_alert
    (alert_type, gate_code, plate_number, message, resolved, resolved_at)
VALUES ('UNREGISTERED', 'GATE-01', '77사7777', '시험', TRUE, now());

\echo ''
\echo '=== [13] 신뢰도가 1을 넘는 알림 (CHECK ck_alert_confidence) ==='
INSERT INTO visit_alert
    (alert_type, gate_code, plate_number, message, ocr_confidence)
VALUES ('LOW_CONFIDENCE', 'GATE-01', '88아8888', '시험', 1.5);

\echo ''
\echo '=== 정리: 시험 중에 들어간 행을 지운다 ==='
DELETE FROM resident_vehicle WHERE plate_number = '93조7893' AND household_id = 4;
DELETE FROM visit_reservation WHERE plate_number = '62나6980'
   AND visit_from > now() + interval '5 hours';
UPDATE visit_reservation SET status = 'REQUESTED'
 WHERE plate_number = '62나6980' AND status = 'CANCELLED';

\echo ''
\echo '=== 최종 상태 ==='
SELECT visit_id, household_id, plate_number, status,
       to_char(visit_from, 'MM-DD HH24:MI') AS 시작,
       to_char(visit_to,   'MM-DD HH24:MI') AS 종료
  FROM visit_reservation ORDER BY visit_id;
