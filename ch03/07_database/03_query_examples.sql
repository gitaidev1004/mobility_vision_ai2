-- ---------------------------------------------------------------------------
-- 방문 관리에서 실제로 자주 쓰는 질의 모음
-- 실행: psql -U parking -d visit_db -f 07_database/03_query_examples.sql
-- ---------------------------------------------------------------------------

\echo '=== [1] 지금 입차 대조 대상이 되는 예약 ==='
-- 출입구 단말이 차 한 대를 찍을 때마다 도는 질의다. 부분 인덱스
-- ix_visit_active_window 가 그대로 쓰인다.
SELECT v.visit_id, h.building_no || '동 ' || h.unit_no || '호' AS 세대,
       v.plate_number,
       to_char(v.visit_from, 'MM-DD HH24:MI') AS 시작,
       to_char(v.visit_to,   'MM-DD HH24:MI') AS 종료,
       v.status
  FROM visit_reservation v
  JOIN household h ON h.household_id = v.household_id
 WHERE v.status IN ('REQUESTED', 'APPROVED')
   AND v.visit_from <= now() + interval '30 minutes'
   AND v.visit_to   >= now() - interval '30 minutes'
 ORDER BY v.visit_from;

\echo ''
\echo '=== [2] 세대별 등록 차량 수와 남은 자리 ==='
SELECT h.building_no || '동 ' || h.unit_no || '호' AS 세대,
       h.parking_quota AS 배정,
       count(rv.vehicle_id) FILTER (WHERE rv.status = 'ACTIVE') AS 등록,
       h.parking_quota - count(rv.vehicle_id)
           FILTER (WHERE rv.status = 'ACTIVE') AS 여유
  FROM household h
  LEFT JOIN resident_vehicle rv ON rv.household_id = h.household_id
 GROUP BY h.household_id, h.building_no, h.unit_no, h.parking_quota
 ORDER BY h.building_no, h.unit_no;

\echo ''
\echo '=== [3] 최근 30일 방문 이력과 입차 판정 ==='
SELECT v.visit_id, v.plate_number, v.status,
       coalesce(v.entry_verdict, '-') AS 판정,
       to_char(v.visit_from, 'MM-DD HH24:MI') AS 예정,
       to_char(v.entered_at, 'MM-DD HH24:MI') AS 입차,
       CASE WHEN v.entered_at IS NULL THEN NULL
            ELSE round(extract(epoch FROM v.entered_at - v.visit_from) / 60)
       END AS 차이분
  FROM visit_reservation v
 WHERE v.visit_from >= now() - interval '30 days'
 ORDER BY v.visit_from DESC;

\echo ''
\echo '=== [4] 예약 상태별 건수와 비율 ==='
SELECT status,
       count(*) AS 건수,
       round(100.0 * count(*) / sum(count(*)) OVER (), 1) AS 비율
  FROM visit_reservation
 GROUP BY status
 ORDER BY 건수 DESC;

\echo ''
\echo '=== [5] 미처리 알림을 급한 순서로 ==='
SELECT a.alert_id, a.alert_type, a.gate_code, a.plate_number,
       coalesce(a.candidates, '-') AS 유사후보,
       a.ocr_confidence AS 인식신뢰도,
       to_char(a.created_at, 'MM-DD HH24:MI') AS 발생
  FROM visit_alert a
 WHERE a.resolved = FALSE
 ORDER BY CASE a.alert_type
            WHEN 'UNREGISTERED' THEN 1
            WHEN 'OVERSTAY' THEN 3
            ELSE 2 END,
          a.created_at;

\echo ''
\echo '=== [6] 한 예약의 변경 내역(감사 로그) ==='
SELECT l.audit_id, l.action, l.actor_role,
       coalesce(l.before_value, '-') AS 이전,
       coalesce(l.after_value, '-')  AS 이후,
       coalesce(l.note, '-')         AS 비고
  FROM visit_audit_log l
 WHERE l.target_type = 'VISIT' AND l.target_id = 2
 ORDER BY l.created_at;

\echo ''
\echo '=== [7] 같은 차량번호로 들어온 방문 이력 (세대를 넘나드는 차 찾기) ==='
-- 한 대가 여러 세대의 손님으로 계속 들어온다면 배달이나 영업 차량일
-- 가능성이 높다. 그런 차는 상시 출입증으로 돌리는 편이 서로 편하다.
SELECT v.plate_number,
       count(DISTINCT v.household_id) AS 세대수,
       count(*) AS 방문건수,
       string_agg(DISTINCT h.building_no || '동', ', ') AS 방문세대
  FROM visit_reservation v
  JOIN household h ON h.household_id = v.household_id
 GROUP BY v.plate_number
HAVING count(*) >= 1
 ORDER BY 세대수 DESC, 방문건수 DESC
 LIMIT 10;

\echo ''
\echo '=== [8] 배타 제약이 쓰는 인덱스 확인 ==='
SELECT indexname, indexdef
  FROM pg_indexes
 WHERE tablename IN ('visit_reservation', 'resident_vehicle')
 ORDER BY tablename, indexname;

\echo ''
\echo '=== [9] 입차 대조 질의의 실행 계획 ==='
EXPLAIN (COSTS OFF)
SELECT v.visit_id FROM visit_reservation v
 WHERE v.status IN ('REQUESTED', 'APPROVED')
   AND v.plate_number = '41너2453'
   AND v.visit_from <= now() AND v.visit_to >= now();
