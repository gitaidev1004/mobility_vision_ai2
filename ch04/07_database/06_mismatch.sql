-- ---------------------------------------------------------------------------
-- 점유 데이터와 입출차 데이터의 불일치 검출
--   psql -h /tmp -p 5444 -U parking -d occupancy_db -f 06_mismatch.sql
--
-- 잔여 공간은 면 상태로 세고, 재차 대수는 입출차 기록으로 센다. 두 숫자는
-- 같은 것을 다른 방법으로 센 값이므로 원칙적으로 같아야 한다. 그런데 실제
-- 운영에서는 거의 언제나 다르다. 이 차이를 없애려 들지 말고 **측정하고
-- 분류해 기록하는 것**이 옳다. 차이의 크기와 방향이 곧 장애 신호다.
--
-- 원인은 셋으로 갈린다.
--
--   UNREAD_ENTRY  면은 찼는데 입차 기록이 없다
--                 → 번호판 미인식 입차. 면 쪽이 더 크다(delta > 0)
--   OUTSIDE_SLOT  입차 기록은 있는데 면이 안 찼다
--                 → 통로·면 밖 주차, 또는 면 판정 미탐. 면 쪽이 작다(delta < 0)
--   SCAN_DELAY    스캔이 밀려 면 상태가 과거에 멈춰 있다
--                 → 방향과 무관. 최신 스캔 시각으로만 알 수 있다
-- ---------------------------------------------------------------------------

\echo '=== 1. 두 숫자를 나란히 센다 ===================================='
WITH as_of AS (
    SELECT TIMESTAMPTZ '2026-04-14 14:30:00+09' AS at_time
), slot_side AS (
    SELECT count(*) FILTER (WHERE state = 'OCCUPIED')  AS slot_based,
           count(*) FILTER (WHERE state = 'UNCERTAIN') AS uncertain
      FROM slot_status WHERE lot_id = 1
), event_side AS (
    SELECT count(*) FILTER (WHERE event_type = 'ENTRY')
         - count(*) FILTER (WHERE event_type = 'EXIT') AS event_based
      FROM entry_exit_event, as_of
     WHERE lot_id = 1 AND event_at < as_of.at_time
)
SELECT s.slot_based, s.uncertain, e.event_based,
       s.slot_based - e.event_based AS delta
  FROM slot_side s, event_side e;

\echo ''
\echo '=== 2. 원인을 나눠 기록한다 ====================================='
-- 불일치는 지우는 것이 아니라 쌓아 두는 것이다. 하루치를 모아 보면
-- "점심마다 +8 이 난다" 같은 규칙이 보이고, 그게 진짜 원인을 가리킨다.
WITH as_of AS (
    SELECT TIMESTAMPTZ '2026-04-14 14:30:00+09' AS at_time
), counted AS (
    SELECT (SELECT count(*) FILTER (WHERE state = 'OCCUPIED')
              FROM slot_status WHERE lot_id = 1) AS slot_based,
           (SELECT count(*) FILTER (WHERE event_type = 'ENTRY')
                 - count(*) FILTER (WHERE event_type = 'EXIT')
              FROM entry_exit_event, as_of
             WHERE lot_id = 1 AND event_at < as_of.at_time) AS event_based,
           -- 가장 최근 스캔이 언제였는지. 5분 넘게 조용하면 스캔 지연이다.
           (SELECT max(captured_at) FROM occupancy_scan WHERE lot_id = 1)
             AS last_scan
      FROM as_of
)
INSERT INTO occupancy_mismatch (lot_id, detected_at, slot_based, event_based,
                                delta, cause_code, note)
SELECT 1, (SELECT at_time FROM as_of), slot_based, event_based,
       slot_based - event_based,
       CASE
         WHEN last_scan IS NULL
           OR last_scan < (SELECT at_time FROM as_of) - interval '5 minutes'
              THEN 'SCAN_DELAY'
         WHEN slot_based - event_based > 0 THEN 'UNREAD_ENTRY'
         WHEN slot_based - event_based < 0 THEN 'OUTSIDE_SLOT'
         ELSE 'UNKNOWN'
       END,
       '면 집계와 입출차 집계의 정기 대조'
  FROM counted
 WHERE slot_based <> event_based;

SELECT mismatch_id, slot_based, event_based, delta, cause_code, resolved
  FROM occupancy_mismatch ORDER BY mismatch_id DESC LIMIT 5;

\echo ''
\echo '=== 3. 면 단위로 범인을 좁힌다 =================================='
-- 전체 숫자만으로는 어느 면이 문제인지 모른다. 점유로 잡혔는데 번호판을
-- 끝내 못 읽은 면이 UNREAD_ENTRY 의 가장 유력한 후보다.
SELECT p.slot_code, s.state, s.last_ioa,
       CASE WHEN s.plate_number IS NULL THEN '번호 미확보' ELSE s.plate_number END
         AS plate
  FROM slot_status s
  JOIN parking_slot p ON p.slot_id = s.slot_id
 WHERE s.lot_id = 1
   AND s.state = 'OCCUPIED'
   AND s.plate_number IS NULL
 ORDER BY p.slot_code
 LIMIT 10;

\echo ''
\echo '=== 4. 반대 방향: 입차했는데 아직 어느 면에도 못 붙은 차 ========'
-- matched_slot_id 가 비어 있는 입차는 "들어는 왔는데 어디 섰는지 모르는" 차다.
-- 통로 주차이거나, 그 구역 카메라가 죽어 면 판정이 안 올라온 경우다.
SELECT e.plate_number, e.event_at, e.gate_code, e.recog_conf
  FROM entry_exit_event e
 WHERE e.lot_id = 1
   AND e.event_type = 'ENTRY'
   AND e.matched_slot_id IS NULL
   AND e.event_at < TIMESTAMPTZ '2026-04-14 14:30:00+09'
   AND NOT EXISTS (
         SELECT 1 FROM entry_exit_event x
          WHERE x.lot_id = e.lot_id
            AND x.plate_number = e.plate_number
            AND x.event_type = 'EXIT'
            AND x.event_at > e.event_at)
 ORDER BY e.event_at
 LIMIT 8;

\echo ''
\echo '=== 5. 구역별 보류 비율 — 카메라 장애를 가장 먼저 알려 준다 ====='
SELECT z.camera_id,
       count(*) AS total,
       count(*) FILTER (WHERE s.state = 'UNCERTAIN') AS uncertain,
       round(count(*) FILTER (WHERE s.state = 'UNCERTAIN')::numeric
             / count(*) * 100, 1) AS uncertain_pct
  FROM slot_status s
  JOIN parking_zone z ON z.zone_id = s.zone_id
 WHERE s.lot_id = 1
 GROUP BY z.camera_id
 ORDER BY uncertain_pct DESC, z.camera_id
 LIMIT 5;
