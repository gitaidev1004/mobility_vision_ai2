-- ---------------------------------------------------------------------------
-- 2장 : 운영 화면이 실제로 쓰는 질의 모음
-- 실행: psql -U parking -d parking_db -f 07_database/03_query_examples.sql
--
-- 화면을 만들기 전에 질의를 먼저 손으로 돌려 본다. 화면에서 느리면 원인이
-- 질의인지 렌더링인지 가리기 어렵지만, 여기서 느리면 원인은 하나뿐이다.
-- ---------------------------------------------------------------------------

\echo '=== 1. 현재 주차 중인 차량 (열린 세션) ==='
SELECT s.session_id,
       s.plate_number AS 차량번호,
       to_char(s.entry_at AT TIME ZONE 'Asia/Seoul', 'MM-DD HH24:MI') AS 입차,
       -- 경과 시간은 질의에서 계산한다. 화면마다 따로 계산하면 기준 시각이
       -- 조금씩 달라져 목록과 상세의 값이 어긋난다.
       floor(EXTRACT(EPOCH FROM (now() - s.entry_at)) / 60)::int AS 경과분,
       v.model_name AS 차종
FROM parking_session s
LEFT JOIN vehicle v ON v.vehicle_id = s.vehicle_id
WHERE s.lot_id = 1 AND s.status = 'OPEN'
ORDER BY s.entry_at;

\echo ''
\echo '=== 2. 미정산 내역 (부분 인덱스 idx_session_unpaid 를 탄다) ==='
SELECT s.session_id,
       s.plate_number AS 차량번호,
       to_char(s.exit_at AT TIME ZONE 'Asia/Seoul', 'MM-DD HH24:MI') AS 출차,
       s.parked_minutes AS 주차분,
       to_char(s.final_amount, 'FM999,999') AS 청구액,
       s.plate_corrected AS 번호수정
FROM parking_session s
WHERE s.lot_id = 1 AND s.status = 'CLOSED' AND s.payment_status = 'UNPAID'
ORDER BY s.exit_at DESC;

\echo ''
\echo '=== 3. 차량번호로 주차 이력 조회 ==='
SELECT to_char(entry_at AT TIME ZONE 'Asia/Seoul', 'YYYY-MM-DD HH24:MI') AS 입차,
       to_char(exit_at  AT TIME ZONE 'Asia/Seoul', 'HH24:MI') AS 출차,
       parked_minutes AS 주차분,
       final_amount AS 청구액,
       payment_status AS 정산
FROM parking_session
WHERE plate_number = '12가3456'
ORDER BY entry_at DESC
LIMIT 10;

\echo ''
\echo '=== 4. 일별 매출 집계 ==='
SELECT to_char(exit_at AT TIME ZONE 'Asia/Seoul', 'YYYY-MM-DD') AS 일자,
       count(*) AS 출차건수,
       sum(final_amount) AS 매출,
       sum(discount_amount) AS 할인액,
       count(*) FILTER (WHERE payment_status = 'UNPAID') AS 미정산,
       count(*) FILTER (WHERE payment_status = 'EXEMPTED') AS 면제
FROM parking_session
WHERE lot_id = 1 AND status = 'CLOSED'
GROUP BY 1
ORDER BY 1 DESC;

\echo ''
\echo '=== 5. 대시보드 요약 (화면 상단 KPI 한 줄) ==='
SELECT
  (SELECT count(*) FROM parking_session
    WHERE lot_id = 1 AND status = 'OPEN') AS 현재주차,
  (SELECT total_spots FROM parking_lot WHERE lot_id = 1)
    - (SELECT count(*) FROM parking_session
        WHERE lot_id = 1 AND status = 'OPEN') AS 잔여면수,
  (SELECT coalesce(sum(final_amount), 0) FROM parking_session
    WHERE lot_id = 1 AND status = 'CLOSED'
      AND exit_at >= date_trunc('day', now())) AS 금일매출,
  (SELECT count(*) FROM parking_session
    WHERE lot_id = 1 AND status = 'CLOSED'
      AND payment_status = 'UNPAID') AS 미정산건수;

\echo ''
\echo '=== 6. 유효한 정기권 조회 (출차 시 면제 판정에 쓴다) ==='
SELECT plate_number AS 차량번호, holder_name AS 소유자,
       starts_on AS 시작일, ends_on AS 종료일,
       (DATE '2026-03-14' BETWEEN starts_on AND ends_on) AS 당일유효
FROM season_pass
WHERE lot_id = 1 AND status = 'ACTIVE'
ORDER BY ends_on DESC;

\echo ''
\echo '=== 7. AI 인식 품질 : 처리 구분별 건수와 평균 신뢰도 ==='
SELECT decision AS 처리구분,
       count(*) AS 건수,
       round(avg(detect_confidence), 3) AS 평균탐지,
       round(avg(ocr_confidence), 3) AS 평균인식,
       round(avg(elapsed_ms), 1) AS 평균ms
FROM recognition_log
WHERE lot_id = 1
GROUP BY decision
ORDER BY 건수 DESC;

\echo ''
\echo '=== 8. 미정산 질의의 실행 계획 (부분 인덱스를 쓰는지 확인) ==='
EXPLAIN (COSTS OFF)
SELECT session_id, plate_number, final_amount
FROM parking_session
WHERE lot_id = 1 AND status = 'CLOSED' AND payment_status = 'UNPAID'
ORDER BY exit_at DESC;
