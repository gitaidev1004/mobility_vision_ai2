-- ---------------------------------------------------------------------------
-- 집계 질의가 인덱스를 타는지 실행 계획으로 확인한다.
--   psql -h /tmp -p 5444 -U parking -d occupancy_db -f 05_index_plans.sql
--
-- 인덱스를 만들었다고 해서 질의가 그 인덱스를 타는 것이 아니다. 플래너는
-- 비용을 계산해 더 싼 쪽을 고르고, 표가 작으면 전부 읽는 쪽이 늘 더 싸다.
-- 그래서 이 파일은 두 번 잰다. 시드 규모(80면)에서 한 번, 운영 규모로
-- 부풀린 뒤(32,080면) 한 번.
-- ---------------------------------------------------------------------------

\echo '=== A. 시드 규모(80면)에서의 잔여 공간 집계 ====================='
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF, TIMING OFF, SUMMARY OFF)
SELECT floor_no, count(*)
  FROM slot_status
 WHERE lot_id = 1 AND state = 'FREE'
 GROUP BY floor_no;

\echo ''
\echo '    → 80행짜리 표는 통째로 읽는 쪽이 싸다. 부분 인덱스가 있어도'
\echo '      플래너는 Seq Scan 을 고른다. 이것이 정상이고 올바른 선택이다.'
\echo ''

-- ---------------------------------------------------------------------------
-- 운영 규모로 부풀린다. 주차장 40곳 × 층 5 × 구역 4 × 면 40 = 32,000면.
-- 체인점형 주차장 운영사의 통합 관제 화면이 이 정도 규모다.
-- ---------------------------------------------------------------------------
\echo '=== B. 운영 규모(32,080면)로 부풀리는 중 ========================'

INSERT INTO parking_lot (lot_code, lot_name, total_floors)
SELECT 'LOT-BULK-' || lpad(n::text, 3, '0'), '대량 시험 주차장 ' || n, 5
  FROM generate_series(1, 40) AS n;

INSERT INTO parking_floor (lot_id, floor_no, floor_label, total_slots)
SELECT l.lot_id, f, 'B' || f, 160
  FROM parking_lot l, generate_series(1, 5) AS f
 WHERE l.lot_code LIKE 'LOT-BULK-%';

INSERT INTO parking_zone (floor_id, zone_code, zone_name, camera_id)
SELECT f.floor_id, chr(64 + z), 'Z' || z,
       'CAM-' || f.floor_id || '-' || z
  FROM parking_floor f
  JOIN parking_lot l ON l.lot_id = f.lot_id
  CROSS JOIN generate_series(1, 4) AS z
 WHERE l.lot_code LIKE 'LOT-BULK-%';

INSERT INTO parking_slot (lot_id, zone_id, slot_code, slot_type,
                          slot_polygon, display_order)
SELECT f.lot_id, z.zone_id,
       'B' || f.floor_no || '-' || z.zone_code || '-' || lpad(s::text, 2, '0'),
       CASE WHEN s <= 2 THEN 'DISABLED' WHEN s <= 5 THEN 'EV' ELSE 'NORMAL' END,
       '[[0,0],[10,0],[10,10],[0,10]]'::jsonb, s
  FROM parking_zone z
  JOIN parking_floor f ON f.floor_id = z.floor_id
  JOIN parking_lot l   ON l.lot_id   = f.lot_id
  CROSS JOIN generate_series(1, 40) AS s
 WHERE l.lot_code LIKE 'LOT-BULK-%';

-- 점유율 약 88%. 꽉 찬 주차장일수록 FREE 행이 적어 부분 인덱스가 작아진다.
INSERT INTO slot_status (slot_id, lot_id, floor_no, zone_id, slot_type,
                         state, last_ioa)
SELECT p.slot_id, p.lot_id, f.floor_no, p.zone_id, p.slot_type,
       CASE WHEN (p.slot_id % 100) < 88 THEN 'OCCUPIED' ELSE 'FREE' END,
       CASE WHEN (p.slot_id % 100) < 88 THEN 0.9100 ELSE 0.0200 END
  FROM parking_slot p
  JOIN parking_zone z  ON z.zone_id  = p.zone_id
  JOIN parking_floor f ON f.floor_id = z.floor_id
  JOIN parking_lot l   ON l.lot_id   = p.lot_id
 WHERE l.lot_code LIKE 'LOT-BULK-%';

ANALYZE parking_slot;
ANALYZE slot_status;

-- 부풀린 주차장 하나의 lot_id 를 변수로 잡는다. IDENTITY 로 매긴 번호는
-- 돌릴 때마다 달라지므로 상수를 박으면 0행이 나와 계획을 읽을 수 없다.
SELECT lot_id AS bulk_lot FROM parking_lot WHERE lot_code = 'LOT-BULK-020' \gset

SELECT count(*) AS total_slots,
       count(*) FILTER (WHERE state = 'FREE') AS free_slots
  FROM slot_status;

\echo ''
\echo '=== C. 운영 규모에서 한 주차장의 층별 잔여 공간 ================='
-- 부분 인덱스 idx_slot_free 는 state = 'FREE' 인 행만 담는다. 88% 가 찬
-- 주차장이면 인덱스가 전체 행의 12% 크기밖에 안 되고, 그래서 아주 빠르다.
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF, TIMING OFF, SUMMARY OFF)
SELECT floor_no, count(*)
  FROM slot_status
 WHERE lot_id = :bulk_lot AND state = 'FREE'
 GROUP BY floor_no;

\echo ''
\echo '=== D. 같은 질의를 부분 인덱스 없이 ============================='
BEGIN;
DROP INDEX idx_slot_free;
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF, TIMING OFF, SUMMARY OFF)
SELECT floor_no, count(*)
  FROM slot_status
 WHERE lot_id = :bulk_lot AND state = 'FREE'
 GROUP BY floor_no;
ROLLBACK;

\echo ''
\echo '=== E. 주차면 번호로 한 면 찾기 (uk_slot_code) =================='
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF, TIMING OFF, SUMMARY OFF)
SELECT slot_id, slot_type
  FROM parking_slot
 WHERE lot_id = :bulk_lot AND slot_code = 'B3-C-17';

\echo ''
\echo '=== F. 시간대별 수요 집계 (idx_event_lot_time) =================='
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF, TIMING OFF, SUMMARY OFF)
SELECT extract(hour FROM event_at AT TIME ZONE 'Asia/Seoul')::int AS hour,
       count(*) FILTER (WHERE event_type = 'ENTRY') AS entry
  FROM entry_exit_event
 WHERE lot_id = 1
   AND event_at >= TIMESTAMPTZ '2026-04-14 00:00:00+09'
   AND event_at <  TIMESTAMPTZ '2026-04-15 00:00:00+09'
 GROUP BY 1;

\echo ''
\echo '=== G. 부풀린 데이터를 지운다 ==================================='
DELETE FROM parking_lot WHERE lot_code LIKE 'LOT-BULK-%';
ANALYZE;
SELECT count(*) AS slots_left FROM slot_status;
