-- ---------------------------------------------------------------------------
-- 제약이 실제로 위반을 거부하는지 확인한다.
--   psql -h /tmp -p 5444 -U parking -d occupancy_db -f 04_constraint_tests.sql
--
-- 애플리케이션에서 막으면 되지 않느냐는 물음이 늘 나온다. 답은 "막아야 하고,
-- DB 도 막아야 한다"다. 운영 중에 SQL 을 손으로 날리는 일, 배치 스크립트가
-- 검증을 건너뛰는 일, 새 개발자가 검증 없는 저장 경로를 하나 더 만드는 일은
-- 반드시 일어난다. DB 제약은 그 모든 경로의 마지막 그물이다.
--
-- 각 블록은 의도적으로 실패한다. ROLLBACK 으로 흔적을 남기지 않는다.
-- ---------------------------------------------------------------------------

\set ON_ERROR_STOP off

\echo '--- (1) 같은 주차장에 같은 주차면 번호 → uk_slot_code 위반 -------'
BEGIN;
INSERT INTO parking_slot (lot_id, zone_id, slot_code, slot_type, slot_polygon)
VALUES (1, 1, 'B1-A-01', 'NORMAL', '[[0,0],[10,0],[10,10],[0,10]]'::jsonb);
ROLLBACK;

\echo ''
\echo '--- (2) 다른 주차장이면 같은 번호가 허용된다 --------------------'
BEGIN;
INSERT INTO parking_lot (lot_code, lot_name, total_floors)
VALUES ('LOT-TEST-02', '시험용 주차장', 2);
INSERT INTO parking_floor (lot_id, floor_no, floor_label)
VALUES (currval(pg_get_serial_sequence('parking_lot','lot_id')), 1, 'B1');
INSERT INTO parking_zone (floor_id, zone_code, zone_name, camera_id)
VALUES (currval(pg_get_serial_sequence('parking_floor','floor_id')),
        'A', '시험 A구역', 'CAM-TEST-A');
INSERT INTO parking_slot (lot_id, zone_id, slot_code, slot_type, slot_polygon)
VALUES (currval(pg_get_serial_sequence('parking_lot','lot_id')),
        currval(pg_get_serial_sequence('parking_zone','zone_id')),
        'B1-A-01', 'NORMAL', '[[0,0],[10,0],[10,10],[0,10]]'::jsonb);
\echo '    → 다른 lot_id 이므로 통과한다(유일성은 주차장 안에서만 성립)'
ROLLBACK;

\echo ''
\echo '--- (3) IoA 가 1 을 넘음 → ck_detection_ioa 위반 ----------------'
-- IoA 는 정의상 0~1 이다. 1.4 가 들어왔다면 면 넓이를 0 으로 나눴거나
-- 좌표계가 어긋난 것이고, 그대로 저장하면 점유율이 100%를 넘는다.
BEGIN;
INSERT INTO occupancy_scan (lot_id, zone_id, camera_id, captured_at)
VALUES (1, 1, 'CAM-B1-A', TIMESTAMPTZ '2026-04-14 14:00:00+09');
INSERT INTO occupancy_detection (scan_id, slot_id, raw_ioa, ioa, state)
VALUES (currval(pg_get_serial_sequence('occupancy_scan','scan_id')),
        1, 1.4000, 1.4000, 'OCCUPIED');
ROLLBACK;

\echo ''
\echo '--- (4) 음수 IoA → ck_detection_raw 위반 ------------------------'
BEGIN;
INSERT INTO occupancy_scan (lot_id, zone_id, camera_id, captured_at)
VALUES (1, 1, 'CAM-B1-A', TIMESTAMPTZ '2026-04-14 14:00:00+09');
INSERT INTO occupancy_detection (scan_id, slot_id, raw_ioa, ioa, state)
VALUES (currval(pg_get_serial_sequence('occupancy_scan','scan_id')),
        1, -0.0100, 0.0000, 'FREE');
ROLLBACK;

\echo ''
\echo '--- (5) 미래 시각 스캔 → ck_scan_future 위반 --------------------'
-- 카메라 시계가 하루 앞서 있으면 그 스캔이 영원히 '최신'이 되어, 이후
-- 정상 스캔이 모두 과거로 밀린다. 안내 화면이 어제 상태에서 멈춘다.
BEGIN;
INSERT INTO occupancy_scan (lot_id, zone_id, camera_id, captured_at, scanned_at)
VALUES (1, 1, 'CAM-B1-A', now() + interval '1 day', now() + interval '1 day');
ROLLBACK;

\echo ''
\echo '--- (6) 촬영이 분석보다 늦음 → ck_scan_order 위반 ---------------'
BEGIN;
INSERT INTO occupancy_scan (lot_id, zone_id, camera_id, captured_at, scanned_at)
VALUES (1, 1, 'CAM-B1-A',
        TIMESTAMPTZ '2026-04-14 14:05:00+09',
        TIMESTAMPTZ '2026-04-14 14:00:00+09');
ROLLBACK;

\echo ''
\echo '--- (7) 알 수 없는 상태값 → ck_status_state 위반 ----------------'
-- STRADDLING 을 상태로 넣으려는 시도가 여기서 막힌다. 선 침범은 상태가
-- 아니라 표시이며, straddling 열에 들어가야 한다.
BEGIN;
UPDATE slot_status SET state = 'STRADDLING' WHERE slot_id = 1;
ROLLBACK;

\echo ''
\echo '--- (8) 스캔 건수 합이 안 맞음 → ck_scan_counts 위반 ------------'
BEGIN;
INSERT INTO occupancy_scan (lot_id, zone_id, camera_id, captured_at,
                            slot_count, occupied_count, free_count,
                            uncertain_count)
VALUES (1, 1, 'CAM-B1-A', TIMESTAMPTZ '2026-04-14 14:00:00+09',
        10, 7, 2, 0);
ROLLBACK;

\echo ''
\echo '--- (9) 바뀌지 않은 상태 변경 이력 → ck_history_change 위반 -----'
-- 같은 상태로의 '변경'이 이력에 쌓이면 상태 변경 횟수 통계가 망가진다.
BEGIN;
INSERT INTO slot_status_history (slot_id, prev_state, next_state, source)
VALUES (1, 'OCCUPIED', 'OCCUPIED', 'SCAN');
ROLLBACK;

\echo ''
\echo '--- (10) 불일치 delta 가 계산과 다름 → ck_mismatch_delta 위반 ---'
BEGIN;
INSERT INTO occupancy_mismatch (lot_id, slot_based, event_based, delta,
                                cause_code)
VALUES (1, 50, 59, -3, 'SCAN_DELAY');
ROLLBACK;

\echo ''
\echo '--- (11) 정점이 두 개뿐인 주차면 → ck_slot_polygon 위반 ---------'
BEGIN;
INSERT INTO parking_slot (lot_id, zone_id, slot_code, slot_type, slot_polygon)
VALUES (1, 1, 'B1-A-99', 'NORMAL', '[[0,0],[10,10]]'::jsonb);
ROLLBACK;

\echo ''
\echo '--- (12) 같은 카메라를 두 구역에 → uk_zone_camera 위반 ----------'
BEGIN;
UPDATE parking_zone SET camera_id = 'CAM-B1-A' WHERE zone_id = 2;
ROLLBACK;

\echo ''
\echo '--- 모든 제약이 설계대로 거부했다. 데이터는 그대로다 ------------'
SELECT count(*) AS slots FROM parking_slot;
SELECT count(*) AS scans FROM occupancy_scan;
