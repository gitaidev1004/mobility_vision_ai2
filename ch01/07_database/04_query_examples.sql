-- ---------------------------------------------------------------------------
-- 업무에서 자주 쓰는 조회 예제
-- 실행: psql -U parking -d parking_db -f 07_database/04_query_examples.sql
-- ---------------------------------------------------------------------------

\echo '[1] 등록 차량과 소유자 조회'
SELECT v.plate_number   AS 차량번호,
       v.usage_type     AS 사용구분,
       v.model_name     AS 차종,
       u.user_name      AS 소유자,
       u.role           AS 역할
  FROM vehicle v
  LEFT JOIN app_user u ON u.user_id = v.owner_id
 ORDER BY v.plate_number;

\echo ''
\echo '[2] 차량번호로 최근 인식 이력 조회 (인덱스 idx_log_plate_time 사용)'
SELECT plate_number  AS 차량번호,
       event_type    AS 이벤트,
       decision      AS 처리구분,
       detect_confidence AS 탐지신뢰도,
       ocr_confidence    AS 인식신뢰도,
       to_char(recognized_at AT TIME ZONE 'Asia/Seoul',
               'YYYY-MM-DD HH24:MI:SS') AS 인식시각
  FROM recognition_log
 WHERE plate_number = '12가3456'
 ORDER BY recognized_at DESC
 LIMIT 10;

\echo ''
\echo '[3] 관리자 확인이 필요한 인식 건 (부분 인덱스 idx_log_decision 사용)'
SELECT log_id        AS 번호,
       coalesce(plate_number, '(미판독)') AS 차량번호,
       raw_text      AS "OCR원본",
       decision      AS 처리구분,
       reason        AS 사유
  FROM recognition_log
 WHERE decision <> 'AUTO'
 ORDER BY recognized_at DESC;

\echo ''
\echo '[4] 미등록 차량 판정 : 인식은 되었으나 등록 차량에 없는 번호'
SELECT DISTINCT l.plate_number AS 미등록차량번호
  FROM recognition_log l
  LEFT JOIN vehicle v ON v.plate_number = l.plate_number
 WHERE l.plate_number IS NOT NULL
   AND v.vehicle_id IS NULL;

\echo ''
\echo '[5] 처리 구분별 통계와 평균 신뢰도'
SELECT decision                          AS 처리구분,
       count(*)                          AS 건수,
       round(avg(detect_confidence), 3)  AS 평균탐지신뢰도,
       round(avg(ocr_confidence), 3)     AS 평균인식신뢰도,
       round(avg(elapsed_ms), 1)         AS 평균소요ms
  FROM recognition_log
 GROUP BY decision
 ORDER BY 건수 DESC;

\echo ''
\echo '[6] 시간대별 인식 건수 (운영 피크 시간 파악)'
SELECT extract(hour FROM recognized_at AT TIME ZONE 'Asia/Seoul')::int AS 시,
       count(*) AS 건수
  FROM recognition_log
 GROUP BY 1
 ORDER BY 1;

\echo ''
\echo '[7] 실행 계획 확인 : 인덱스를 실제로 타는지 점검'
EXPLAIN (COSTS OFF)
SELECT * FROM recognition_log
 WHERE plate_number = '12가3456'
 ORDER BY recognized_at DESC
 LIMIT 10;
