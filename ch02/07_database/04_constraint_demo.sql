-- ---------------------------------------------------------------------------
-- 2장 : 데이터 정합성 제약이 실제로 동작하는지 확인한다.
-- 실행: psql -U parking -d parking_db -f 07_database/04_constraint_demo.sql
--
-- 제약을 걸어 놓고 "걸었으니 되겠지" 하고 넘어가면 안 된다. WHERE 절 하나만
-- 빠져도 제약은 조용히 아무것도 막지 않는다. 일부러 위반하는 질의를 넣어
-- 거부되는 것을 눈으로 확인한다.
--
-- 각 시험은 트랜잭션 안에서 하고 ROLLBACK 으로 되돌린다. 실패한 문장이
-- 트랜잭션을 깨뜨리므로, 한 번에 하나씩 BEGIN/ROLLBACK 으로 감싼다.
-- ---------------------------------------------------------------------------

\set ON_ERROR_STOP off
\echo '=== 1. 중복 입차 : 같은 주차장에 같은 차량의 열린 세션을 하나 더 ==='
BEGIN;
INSERT INTO parking_session (lot_id, plate_number, entry_at, status)
VALUES (1, '56허1234', now(), 'OPEN');
ROLLBACK;

\echo ''
\echo '=== 2. 출차가 입차보다 빠른 세션 ==='
BEGIN;
INSERT INTO parking_session (lot_id, plate_number, entry_at, exit_at, status,
                             parked_minutes, final_amount)
VALUES (1, '11가1111', TIMESTAMPTZ '2026-03-14 12:00:00+09',
        TIMESTAMPTZ '2026-03-14 11:00:00+09', 'CLOSED', 0, 0);
ROLLBACK;

\echo ''
\echo '=== 3. 정기권 기간 중복 : 3/1~3/31 이 있는데 3/15~4/15 를 추가 ==='
BEGIN;
INSERT INTO season_pass (lot_id, plate_number, holder_name, starts_on, ends_on,
                         status, price)
VALUES (1, '99오1122', '윤정기', DATE '2026-03-15', DATE '2026-04-15',
        'ACTIVE', 120000);
ROLLBACK;

\echo ''
\echo '=== 4. 정기권 기간 맞닿음 : 3/31 종료 뒤 4/1 시작은 허용되어야 한다 ==='
BEGIN;
INSERT INTO season_pass (lot_id, plate_number, holder_name, starts_on, ends_on,
                         status, price)
VALUES (1, '99오1122', '윤정기', DATE '2026-04-01', DATE '2026-04-30',
        'ACTIVE', 120000);
\echo '--> 허용됨(정상). 되돌린다.'
ROLLBACK;

\echo ''
\echo '=== 5. 활성 요금 정책 두 개 ==='
BEGIN;
INSERT INTO fee_policy (lot_id, policy_name, base_minutes, base_fee,
                        unit_minutes, unit_fee, daily_cap, free_minutes, active)
VALUES (1, '임시 정책', 30, 1200, 10, 600, 24000, 10, TRUE);
ROLLBACK;

\echo ''
\echo '=== 6. 정률 할인 100% 초과 ==='
BEGIN;
INSERT INTO discount_policy (lot_id, discount_code, discount_name, kind, value)
VALUES (1, 'BAD150', '150% 할인', 'RATE', 150);
ROLLBACK;

\echo ''
\echo '=== 7. 차량번호 형식 위반 ==='
BEGIN;
INSERT INTO vehicle (plate_number, owner_name) VALUES ('ABC-1234', '형식오류');
ROLLBACK;

\echo ''
\echo '=== 8. 할인액이 총액보다 큰 세션 ==='
BEGIN;
INSERT INTO parking_session (lot_id, plate_number, entry_at, exit_at, status,
                             parked_minutes, gross_amount, discount_amount,
                             final_amount)
VALUES (1, '22나2222', TIMESTAMPTZ '2026-03-14 09:00:00+09',
        TIMESTAMPTZ '2026-03-14 10:00:00+09', 'CLOSED', 60, 2000, 5000, 0);
ROLLBACK;

\echo ''
\echo '=== 9. 한 세션에 성공 결제 두 건 ==='
BEGIN;
INSERT INTO payment (session_id, amount, method, status)
VALUES (1, 5000, 'CASH', 'PAID');
ROLLBACK;

\echo ''
\echo '=== 10. 닫힌 세션인데 출차 시각이 없음 ==='
BEGIN;
INSERT INTO parking_session (lot_id, plate_number, entry_at, status, final_amount)
VALUES (1, '33다3333', now(), 'CLOSED', 1000);
ROLLBACK;

\echo ''
\echo '=== 확인 : 위 시험이 모두 되돌려졌으므로 건수는 그대로여야 한다 ==='
SELECT (SELECT count(*) FROM parking_session) AS 세션,
       (SELECT count(*) FROM season_pass)     AS 정기권,
       (SELECT count(*) FROM fee_policy)      AS 요금정책,
       (SELECT count(*) FROM payment)         AS 결제;
