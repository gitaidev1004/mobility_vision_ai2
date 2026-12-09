-- ---------------------------------------------------------------------------
-- 보관 기간이 지난 자료 정리
-- 실행: psql -U parking -d visit_db -f 07_database/05_retention.sql
--
-- 행을 통째로 지우지 않고 식별 정보만 지운다. 통째로 지우면 월별 방문 건수
-- 통계가 과거로 갈수록 줄어들어 추세를 잘못 읽게 된다.
-- ---------------------------------------------------------------------------

-- 3년이 지난 방문 이력에서 식별 정보만 지우고 통계용 골격은 남긴다.
UPDATE visit_reservation
   SET plate_number = '00가0000',
       visitor_name = NULL,
       purpose      = NULL
 WHERE visit_from < now() - interval '3 years'
   AND plate_number <> '00가0000';

-- 확인 처리된 알림은 1년 뒤 지운다. 미처리 알림은 남긴다.
-- 1년이 지나도록 아무도 확인하지 않은 알림이 있다면 그것은 보관 기간의
-- 문제가 아니라 운영의 문제이고, 지워 버리면 그 사실까지 사라진다.
DELETE FROM visit_alert
 WHERE resolved = TRUE AND resolved_at < now() - interval '1 year';

-- 감사 로그는 지우지 않는다. REVOKE 로 DELETE 권한 자체가 없다.

\echo '정리 후 남은 건수'
SELECT '방문 예약' AS 구분, count(*) AS 건수 FROM visit_reservation
UNION ALL SELECT '식별 정보 삭제됨', count(*) FROM visit_reservation
       WHERE plate_number = '00가0000'
UNION ALL SELECT '알림', count(*) FROM visit_alert;
