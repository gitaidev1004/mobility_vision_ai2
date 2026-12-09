-- ===========================================================================
-- 업무 질의 모음
--   psql -h localhost -p 5432 -U parking -d rental_db -f 04_query_examples.sql
--
-- 화면마다 필요한 질의를 미리 정리해 두면, 애플리케이션에서 N+1 질의를 만들
-- 일이 줄어든다. 특히 ④ 점검 비교는 애플리케이션에서도 하지만 SQL 로도
-- 뽑아 둔다. 정산 담당자가 엑셀로 받아 보는 경로가 따로 필요하기 때문이다.
-- ===========================================================================

\echo '── ① 오늘 인수 예정 목록 ────────────────────────────────────────'
SELECT c.contract_no       AS 계약번호,
       c.reserved_plate    AS 차량번호,
       v.model_name        AS 차종,
       cu.name             AS 고객,
       to_char(c.rent_from AT TIME ZONE 'Asia/Seoul', 'MM-DD HH24:MI') AS 인수예정,
       to_char(c.rent_to   AT TIME ZONE 'Asia/Seoul', 'MM-DD HH24:MI') AS 반납예정
  FROM rental_contract c
  JOIN rental_vehicle  v  ON v.id = c.vehicle_id
  JOIN rental_customer cu ON cu.id = c.customer_id
 WHERE c.status = 'RESERVED'
 ORDER BY c.rent_from;

\echo ''
\echo '── ② 처리 대기 중인 번호 확인 요청 ──────────────────────────────'
SELECT v.id                AS 요청번호,
       c.contract_no       AS 계약번호,
       v.reserved_plate    AS 예약번호,
       v.recognized_plate  AS 인식번호,
       v.diff_summary      AS 차이,
       round(v.detect_confidence::numeric, 3) AS 탐지,
       round(v.ocr_confidence::numeric, 3)    AS 인식,
       -- 대기 시간이 길어질수록 고객이 현장에서 기다리고 있다는 뜻이다.
       date_trunc('minute', now() - v.created_at) AS 대기시간
  FROM plate_verification v
  JOIN rental_contract c ON c.id = v.contract_id
 WHERE v.status = 'PENDING'
 ORDER BY v.created_at;

\echo ''
\echo '── ③ 판정별 분포와 사람 손이 간 비율 ────────────────────────────'
SELECT match_verdict AS 판정,
       count(*)      AS 건수,
       round(100.0 * count(*) / sum(count(*)) OVER (), 1) AS 비율,
       count(*) FILTER (WHERE manual_approved) AS 수동확인,
       round(avg(detect_confidence)::numeric, 3) AS 평균탐지,
       round(avg(ocr_confidence)::numeric, 3)    AS 평균인식
  FROM handover_event
 GROUP BY match_verdict
 ORDER BY 건수 DESC;

\echo ''
\echo '── ④ 인수·반납 점검 항목 비교 (계약 RC-2026-0003) ───────────────'
-- FULL OUTER JOIN 을 쓰는 이유는 한쪽에만 있는 항목(점검 누락)을 놓치지
-- 않기 위해서다. INNER JOIN 으로 묶으면 반납 때 빠뜨린 항목이 조용히 사라진다.
WITH pickup AS (
    SELECT l.inspection_item, l.item_condition, l.note
      FROM inspection_line l
      JOIN inspection_record r ON r.id = l.record_id
      JOIN rental_contract   c ON c.id = r.contract_id
     WHERE c.contract_no = 'RC-2026-0003' AND r.handover_type = 'PICKUP'
), ret AS (
    SELECT l.inspection_item, l.item_condition, l.note
      FROM inspection_line l
      JOIN inspection_record r ON r.id = l.record_id
      JOIN rental_contract   c ON c.id = r.contract_id
     WHERE c.contract_no = 'RC-2026-0003' AND r.handover_type = 'RETURN'
)
SELECT coalesce(p.inspection_item, t.inspection_item) AS 항목,
       coalesce(p.item_condition, '기록없음')         AS 인수,
       coalesce(t.item_condition, '기록없음')         AS 반납,
       CASE
           WHEN p.item_condition IS NULL THEN '인수 기록 없음'
           WHEN t.item_condition IS NULL THEN '반납 점검 누락'
           WHEN p.item_condition = t.item_condition THEN '변화 없음'
           -- 자바 비교기와 같은 기준을 쓴다. 오염(DIRTY)은 손상이 아니라
           -- 청소비 대상이므로 신규 손상으로 올리지 않는다.
           WHEN p.item_condition = 'OK'
                AND t.item_condition IN ('SCRATCH','DENT','BROKEN','MISSING')
                THEN '신규 손상'
           ELSE '상태 변화'
       END AS 판정,
       t.note AS 반납메모
  FROM pickup p
  FULL OUTER JOIN ret t ON t.inspection_item = p.inspection_item
 ORDER BY 항목;

\echo ''
\echo '── ⑤ 주행거리·연료 변화 요약 ────────────────────────────────────'
SELECT c.contract_no AS 계약번호,
       p.odometer_km AS 인수주행,
       r.odometer_km AS 반납주행,
       r.odometer_km - p.odometer_km AS 주행거리,
       r.fuel_percent - p.fuel_percent AS 연료변화,
       -- 연체는 분 단위로 본다. 렌터카는 30분 단위로 추가 요금이 붙는다.
       greatest(0, EXTRACT(EPOCH FROM (c.returned_at - c.rent_to)) / 60)::int AS 연체분
  FROM rental_contract c
  JOIN inspection_record p ON p.contract_id = c.id AND p.handover_type = 'PICKUP'
  JOIN inspection_record r ON r.contract_id = c.id AND r.handover_type = 'RETURN'
 ORDER BY c.contract_no;

\echo ''
\echo '── ⑥ 차량별 사진 보유 현황 ──────────────────────────────────────'
SELECT c.contract_no AS 계약번호,
       count(*) FILTER (WHERE ph.handover_type = 'PICKUP') AS 인수사진,
       count(*) FILTER (WHERE ph.handover_type = 'RETURN') AS 반납사진,
       -- 손상으로 기록했는데 사진이 없는 항목은 확인서를 만들 수 없다.
       (SELECT count(*)
          FROM inspection_line l
          JOIN inspection_record ir ON ir.id = l.record_id
         WHERE ir.contract_id = c.id
           AND l.item_condition <> 'OK' AND l.photo_count = 0) AS 사진없는손상
  FROM rental_contract c
  LEFT JOIN vehicle_photo ph ON ph.contract_id = c.id
 GROUP BY c.id, c.contract_no
 HAVING count(ph.id) > 0
 ORDER BY c.contract_no;

\echo ''
\echo '── ⑦ 번호가 한 글자만 다른 보유 차량 쌍 ─────────────────────────'
-- 확인 요청 화면이 "혹시 이 차 아닌가요?"를 제시할 때 쓰는 질의다.
-- 길이가 같고 서로 다른 글자가 정확히 하나인 쌍을 찾는다.
SELECT a.plate_number AS 차량1,
       b.plate_number AS 차량2,
       a.model_name   AS 차종1,
       b.model_name   AS 차종2
  FROM rental_vehicle a
  JOIN rental_vehicle b
    ON a.id < b.id
   AND length(a.plate_number) = length(b.plate_number)
   AND (SELECT count(*)
          FROM generate_series(1, length(a.plate_number)) AS g(i)
         WHERE substr(a.plate_number, g.i, 1) <> substr(b.plate_number, g.i, 1)) = 1
 ORDER BY a.plate_number;
