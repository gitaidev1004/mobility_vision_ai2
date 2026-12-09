-- =====================================================================
-- 업무 조회 예시
--
-- 화면 네 개가 쓰는 질의를 모아 두었다. 통계 질의를 자바에서 루프로
-- 돌리지 않고 SQL 로 내리는 이유는 데이터가 DB 안에 있기 때문이다.
-- 판정 이력 10만 행을 자바로 끌어올려 세는 것보다 세어서 받는 쪽이 빠르다.
-- =====================================================================

\echo '=== 1. 충전소 현황 대시보드 (충전기별 현재 상태) ==='
SELECT c.charger_code                               AS 충전기,
       c.bay_code                                   AS 구역,
       CASE c.kind WHEN 'FAST' THEN '급속' ELSE '완속' END AS 종류,
       c.state                                      AS 상태,
       s.plate_number                               AS 차량번호,
       CASE WHEN s.ended_at IS NULL THEN NULL
            ELSE floor(EXTRACT(EPOCH FROM (now() - s.ended_at)) / 60)::INT
       END                                          AS "완료후(분)",
       s.energy_wh                                  AS 충전량Wh,
       floor(EXTRACT(EPOCH FROM (now() - c.last_ok_at)))::INT AS "응답경과(초)"
FROM charger c
LEFT JOIN charge_session s
       ON s.charger_id = c.charger_id
      AND s.status IN ('PREPARING', 'CHARGING', 'FINISHING', 'UNKNOWN')
ORDER BY c.bay_code;

\echo ''
\echo '=== 2. 장기 점유 후보 목록 (최신 판정만) ==='
-- 판정은 이력으로 쌓이므로 충전기마다 가장 최근 한 건만 뽑아야 한다.
-- DISTINCT ON 은 PostgreSQL 전용이지만 윈도 함수보다 읽기 쉽고 빠르다.
SELECT DISTINCT ON (j.charger_id)
       c.charger_code                AS 충전기,
       j.verdict                      AS 판정,
       s.plate_number                 AS 차량번호,
       v.owner_name                   AS 소유자,
       j.dwell_minutes                AS 체류분,
       j.grace_minutes                AS 허용분,
       j.over_minutes                 AS 초과분,
       to_char(j.fee_amount, 'FM999,999') AS 과태료,
       j.reason                       AS 사유
FROM overstay_judgement j
JOIN charger c           ON c.charger_id = j.charger_id
LEFT JOIN charge_session s ON s.session_id = j.session_id
LEFT JOIN ev_vehicle v     ON v.vehicle_id = s.vehicle_id
ORDER BY j.charger_id, j.judged_at DESC;

\echo ''
\echo '=== 3. 확인 필요 목록 (UNKNOWN + 응답 누락 충전기) ==='
SELECT c.charger_code                                   AS 충전기,
       c.state                                          AS 보고상태,
       floor(EXTRACT(EPOCH FROM (now() - c.last_ok_at)))::INT AS "누락(초)",
       (SELECT p.outcome FROM charger_poll_log p
         WHERE p.charger_id = c.charger_id
         ORDER BY p.polled_at DESC LIMIT 1)             AS 최근결과,
       (SELECT p.error_detail FROM charger_poll_log p
         WHERE p.charger_id = c.charger_id
         ORDER BY p.polled_at DESC LIMIT 1)             AS 오류내용
FROM charger c
WHERE now() - c.last_ok_at > INTERVAL '10 minutes'
   OR c.state = 'FAULTED'
ORDER BY c.last_ok_at;

\echo ''
\echo '=== 4. 충전 이력과 체류 시간 ==='
SELECT s.session_code                  AS 세션,
       c.charger_code                  AS 충전기,
       s.plate_number                  AS 차량번호,
       to_char(s.started_at AT TIME ZONE 'Asia/Seoul', 'HH24:MI') AS 시작,
       to_char(s.ended_at   AT TIME ZONE 'Asia/Seoul', 'HH24:MI') AS 종료,
       CASE WHEN s.started_at IS NULL OR s.ended_at IS NULL THEN NULL
            ELSE floor(EXTRACT(EPOCH FROM (s.ended_at - s.started_at))
                       / 60)::INT
       END                             AS 충전분,
       CASE WHEN s.ended_at IS NULL THEN NULL
            ELSE floor(EXTRACT(EPOCH FROM
                 (COALESCE(s.unplugged_at, now()) - s.ended_at)) / 60)::INT
       END                             AS 완료후분,
       s.energy_wh                     AS 충전량Wh,
       s.status                        AS 상태
FROM charge_session s
JOIN charger c ON c.charger_id = s.charger_id
ORDER BY s.opened_at DESC;

\echo ''
\echo '=== 5. 충전기별 이용률 (관측 구간 기준) ==='
WITH span AS (
    SELECT min(opened_at) AS from_at, now() AS to_at FROM charge_session
),
used AS (
    SELECT s.charger_id,
           sum(EXTRACT(EPOCH FROM
               (COALESCE(s.ended_at, now()) - s.started_at))) AS charge_sec,
           sum(CASE WHEN s.ended_at IS NULL THEN 0
                    ELSE EXTRACT(EPOCH FROM
                         (COALESCE(s.unplugged_at, now()) - s.ended_at))
               END)                                           AS idle_sec
    FROM charge_session s
    WHERE s.started_at IS NOT NULL
    GROUP BY s.charger_id
)
SELECT c.charger_code                                      AS 충전기,
       CASE c.kind WHEN 'FAST' THEN '급속' ELSE '완속' END  AS 종류,
       round((COALESCE(u.charge_sec, 0) / EXTRACT(EPOCH FROM
             (sp.to_at - sp.from_at)) * 100)::NUMERIC, 1)   AS "충전률(%)",
       round((COALESCE(u.idle_sec, 0) / EXTRACT(EPOCH FROM
             (sp.to_at - sp.from_at)) * 100)::NUMERIC, 1)   AS "점유률(%)",
       floor(COALESCE(u.idle_sec, 0) / 60)::INT             AS "완료후점유(분)"
FROM charger c
CROSS JOIN span sp
LEFT JOIN used u ON u.charger_id = c.charger_id
ORDER BY 4 DESC, c.charger_code;

\echo ''
\echo '=== 6. 판정값 분포 (통계 화면) ==='
SELECT verdict                                              AS 판정,
       count(*)                                             AS 건수,
       round(100.0 * count(*) / sum(count(*)) OVER (), 1)   AS "비율(%)",
       COALESCE(max(over_minutes), 0)                       AS 최대초과분,
       COALESCE(sum(fee_amount), 0)                         AS 과태료합계
FROM overstay_judgement
GROUP BY verdict
ORDER BY 2 DESC;

\echo ''
\echo '=== 7. 예약과 실제 충전의 대조 (노쇼·무예약 적발) ==='
-- 단순 LEFT JOIN 으로 시간대만 맞춰 붙이면 안 된다. 허용 체류를 넘겨
-- 서 있는 차는 자기 예약 시간이 이미 지났고, 그 자리에는 다음 예약이
-- 걸려 있다. 그러면 자기 예약이 있는 차가 '무예약 이용'으로 잡힌다.
-- LATERAL 로 "번호가 같은 예약을 먼저" 고르게 해야 대조가 맞는다.
SELECT c.charger_code                AS 충전기,
       r.reservation_id              AS 예약번호,
       r.plate_number                AS 예약차량,
       s.plate_number                AS 실제차량,
       to_char(r.reserved_from AT TIME ZONE 'Asia/Seoul', 'HH24:MI') AS 예약시작,
       CASE
           WHEN s.session_id IS NULL AND r.status = 'RESERVED' THEN '미도착'
           WHEN s.session_id IS NULL                            THEN '세션없음'
           WHEN r.reservation_id IS NULL                        THEN '무예약 이용'
           WHEN r.plate_number IS DISTINCT FROM s.plate_number   THEN '차량 불일치'
           ELSE '일치'
       END                           AS 대조결과
FROM charger c
LEFT JOIN charge_session s
       ON s.charger_id = c.charger_id
      AND s.status IN ('PREPARING', 'CHARGING', 'FINISHING', 'UNKNOWN')
LEFT JOIN LATERAL (
    SELECT r2.reservation_id, r2.status, r2.reserved_from, v2.plate_number
    FROM reservation r2
    JOIN ev_vehicle v2 ON v2.vehicle_id = r2.vehicle_id
    WHERE r2.charger_id = c.charger_id
      AND r2.status IN ('RESERVED', 'CONFIRMED', 'ARRIVED')
      AND now() BETWEEN r2.reserved_from - INTERVAL '15 min'
                    AND r2.reserved_to + INTERVAL '60 min'
    -- 세션의 차량번호와 같은 예약을 최우선으로 고른다.
    ORDER BY (v2.plate_number = s.plate_number) DESC NULLS LAST,
             r2.reserved_from
    LIMIT 1
) r ON TRUE
WHERE r.reservation_id IS NOT NULL OR s.session_id IS NOT NULL
ORDER BY c.charger_code;
