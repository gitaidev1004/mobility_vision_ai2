-- ---------------------------------------------------------------------------
-- 잔여 공간 · 혼잡도 · 수요 집계 질의 모음
--   psql -h /tmp -p 5444 -U parking -d occupancy_db -f 03_query_examples.sql
--
-- 이 파일의 질의가 그대로 Spring Data JPA 의 @Query 가 된다. SQL 을 먼저
-- 다듬어 두면 JPQL 로 옮길 때 실행 계획이 망가졌는지 바로 알 수 있다.
-- ---------------------------------------------------------------------------

\echo '=== 1. 주차장 전체 잔여 공간 (종류별) ==========================='
-- 잔여 공간은 **면 상태 집계**로 구한다. 입출차 기록으로 구한 재차 대수와
-- 다를 수 있고, 그 차이를 찾아내는 것이 4.5 (8)의 일이다.
-- UNCERTAIN 은 잔여로 세지 않는다. 안내한 자리에 가 보니 차가 있더라는
-- 불만이, 한 자리 덜 안내한 것보다 훨씬 크기 때문이다.
SELECT s.slot_type,
       count(*)                                         AS total,
       count(*) FILTER (WHERE s.state = 'FREE')         AS free,
       count(*) FILTER (WHERE s.state = 'OCCUPIED')     AS occupied,
       count(*) FILTER (WHERE s.state = 'UNCERTAIN')    AS uncertain,
       round(count(*) FILTER (WHERE s.state = 'OCCUPIED')::numeric
             / count(*) * 100, 1)                       AS occupancy_pct
  FROM slot_status s
 WHERE s.lot_id = 1
 GROUP BY s.slot_type
 ORDER BY s.slot_type;

\echo ''
\echo '=== 2. 층별 잔여 공간과 혼잡도 등급 ============================='
-- 혼잡도 등급은 점유율 구간으로 나눈다. 숫자보다 등급이 먼저 읽히므로
-- 안내 화면은 등급을 크게, 숫자를 작게 보여 준다.
SELECT f.floor_label,
       count(*)                                      AS total,
       count(*) FILTER (WHERE s.state = 'FREE')      AS free,
       round(count(*) FILTER (WHERE s.state = 'OCCUPIED')::numeric
             / count(*), 4)                          AS rate,
       CASE
         WHEN count(*) FILTER (WHERE s.state = 'OCCUPIED')::numeric
              / count(*) >= 0.92 THEN 'FULL'
         WHEN count(*) FILTER (WHERE s.state = 'OCCUPIED')::numeric
              / count(*) >= 0.75 THEN 'BUSY'
         WHEN count(*) FILTER (WHERE s.state = 'OCCUPIED')::numeric
              / count(*) >= 0.45 THEN 'NORMAL'
         ELSE 'SMOOTH'
       END                                           AS level
  FROM slot_status s
  JOIN parking_floor f ON f.lot_id = s.lot_id AND f.floor_no = s.floor_no
 WHERE s.lot_id = 1
 GROUP BY f.floor_label, f.floor_no
 ORDER BY f.floor_no;

\echo ''
\echo '=== 3. 구역별 점유율 (카메라 단위 품질 점검) ===================='
-- uncertain 이 몰린 구역은 카메라를 의심해야 한다. 점유율이 아니라
-- 보류 비율이 장애를 알려 주는 신호다.
SELECT f.floor_label, z.zone_code, z.camera_id,
       count(*)                                      AS total,
       count(*) FILTER (WHERE s.state = 'OCCUPIED')  AS occupied,
       count(*) FILTER (WHERE s.state = 'UNCERTAIN') AS uncertain,
       round(count(*) FILTER (WHERE s.state = 'OCCUPIED')::numeric
             / count(*) * 100, 1)                    AS occupancy_pct
  FROM slot_status s
  JOIN parking_zone z  ON z.zone_id  = s.zone_id
  JOIN parking_floor f ON f.floor_id = z.floor_id
 WHERE s.lot_id = 1
 GROUP BY f.floor_label, f.floor_no, z.zone_code, z.camera_id
 ORDER BY f.floor_no, z.zone_code;

\echo ''
\echo '=== 4. 시간대별 주차 수요 (입차·출차·순증) ======================'
-- 순증(net)의 누적이 그 시각의 재차 대수다. 이 값과 면 상태 집계가
-- 어긋나는 지점을 찾는 것이 다음 질의다.
SELECT hour,
       entry, exit_count,
       entry - exit_count                                AS net,
       sum(entry - exit_count) OVER (ORDER BY hour)      AS parked
  FROM (
        SELECT extract(hour FROM event_at AT TIME ZONE 'Asia/Seoul')::int AS hour,
               count(*) FILTER (WHERE event_type = 'ENTRY') AS entry,
               count(*) FILTER (WHERE event_type = 'EXIT')  AS exit_count
          FROM entry_exit_event
         WHERE lot_id = 1
           AND event_at >= TIMESTAMPTZ '2026-04-14 00:00:00+09'
           AND event_at <  TIMESTAMPTZ '2026-04-15 00:00:00+09'
         GROUP BY 1
       ) AS hourly
 ORDER BY hour;

\echo ''
\echo '=== 5. 면 상태 집계와 입출차 기록의 불일치 ======================'
-- 왼쪽은 "면이 몇 개 찼는가", 오른쪽은 "몇 대가 아직 안 나갔는가"다.
-- 두 값은 **다른 방법으로 센 같은 것**이므로 어긋나면 어딘가 잘못됐다.
WITH slot_side AS (
    SELECT count(*) FILTER (WHERE state = 'OCCUPIED') AS slot_based
      FROM slot_status WHERE lot_id = 1
), event_side AS (
    SELECT count(*) FILTER (WHERE event_type = 'ENTRY')
         - count(*) FILTER (WHERE event_type = 'EXIT') AS event_based
      FROM entry_exit_event
     WHERE lot_id = 1
       AND event_at < TIMESTAMPTZ '2026-04-14 14:30:00+09'
)
SELECT s.slot_based,
       e.event_based,
       s.slot_based - e.event_based AS delta,
       CASE
         WHEN s.slot_based - e.event_based > 0 THEN 'UNREAD_ENTRY'
         WHEN s.slot_based - e.event_based < 0 THEN 'OUTSIDE_SLOT'
         ELSE 'NONE'
       END AS likely_cause
  FROM slot_side s, event_side e;

\echo ''
\echo '=== 6. 오래 머문 면 (장기 주차 · 상태 고착 의심) ================'
-- 상태가 12시간 넘게 그대로인 면은 둘 중 하나다. 진짜 장기 주차이거나,
-- 스캔이 끊겨 상태가 굳어 버린 것이다. 운영자가 구분해 줘야 한다.
-- 기준 시각을 상수로 둔다. 시드 데이터가 2026-04-14 자정이므로 now() 를
-- 쓰면 교재를 읽는 시점에 따라 결과가 달라진다. 운영 질의에서는 now() 를 쓴다.
SELECT p.slot_code, s.state, s.plate_number,
       date_trunc('minute',
                  TIMESTAMPTZ '2026-04-14 14:30:00+09' - s.since_at) AS held_for
  FROM slot_status s
  JOIN parking_slot p ON p.slot_id = s.slot_id
 WHERE s.lot_id = 1
   AND s.state = 'OCCUPIED'
 ORDER BY s.since_at
 LIMIT 8;

\echo ''
\echo '=== 7. 혼잡도 스냅샷으로 본 층별 하루 추이 (2시간 간격) ========='
SELECT to_char(captured_at AT TIME ZONE 'Asia/Seoul', 'HH24:MI') AS at_time,
       max(occupancy_rate) FILTER (WHERE floor_no = 1) AS b1,
       max(occupancy_rate) FILTER (WHERE floor_no = 2) AS b2,
       max(occupancy_rate) FILTER (WHERE floor_no = 3) AS b3
  FROM floor_congestion_snap
 WHERE lot_id = 1
   AND extract(minute FROM captured_at AT TIME ZONE 'Asia/Seoul') = 0
   AND extract(hour   FROM captured_at AT TIME ZONE 'Asia/Seoul') % 2 = 0
 GROUP BY captured_at
 ORDER BY captured_at;
