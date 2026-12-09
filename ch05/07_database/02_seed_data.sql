-- =====================================================================
-- 시험용 기준 데이터
--
-- 급속 3대와 완속 3대를 섞어 둔다. 장기 점유 판정의 허용 체류 시간이
-- 종류마다 다르므로, 한 종류만 있으면 분기의 절반을 돌릴 수 없다.
-- 시각은 모두 상대값으로 넣어 언제 실행해도 같은 모양이 나오게 했다.
-- =====================================================================

INSERT INTO station (station_code, name, address, operator)
VALUES ('ST-001', '한빛아파트 지하주차장 충전소',
        '서울시 강서구 공항대로 100', '한빛에너지');

INSERT INTO charger (charger_code, station_id, bay_code, kind, power_kw,
                     connector, state, last_ok_at)
SELECT code, s.station_id, bay, kind, kw, conn, st, now() - gap
FROM station s,
     (VALUES ('CHG-A-01', 'A-01', 'FAST', 100.0, 'DC_COMBO', 'CHARGING',
              INTERVAL '20 seconds'),
             ('CHG-A-02', 'A-02', 'FAST', 100.0, 'DC_COMBO', 'FINISHING',
              INTERVAL '25 seconds'),
             ('CHG-A-03', 'A-03', 'FAST', 200.0, 'DC_COMBO', 'AVAILABLE',
              INTERVAL '18 seconds'),
             ('CHG-B-01', 'B-01', 'SLOW', 7.0, 'AC_TYPE2', 'CHARGING',
              INTERVAL '22 seconds'),
             ('CHG-B-02', 'B-02', 'SLOW', 7.0, 'AC_TYPE2', 'FAULTED',
              INTERVAL '14 minutes'),
             ('CHG-B-03', 'B-03', 'SLOW', 11.0, 'AC_TYPE2', 'AVAILABLE',
              INTERVAL '19 seconds')
     ) AS v(code, bay, kind, kw, conn, st, gap)
WHERE s.station_code = 'ST-001';

INSERT INTO ev_vehicle (plate_number, owner_name, owner_phone, model,
                        battery_kwh, connector, member_grade)
VALUES ('12가3456', '김민수', '010-2345-6789', '아이오닉5', 72.6,
        'DC_COMBO', 'MEMBER'),
       ('34나5678', '이서연', '010-3456-7890', 'EV6', 77.4,
        'DC_COMBO', 'MEMBER'),
       ('56다7890', '박지훈', '010-4567-8901', '니로EV', 64.8,
        'DC_COMBO', 'NORMAL'),
       ('78라9012', '최유진', '010-5678-9012', '볼트EUV', 66.0,
        'DC_COMBO', 'NORMAL'),
       ('90마1234', '정도윤', '010-6789-0123', '코나EV', 64.0,
        'AC_TYPE2', 'MEMBER'),
       ('11바2233', '한소희', '010-7890-1234', '테슬라 모델3', 60.0,
        'DC_COMBO', 'NORMAL'),
       ('22사3344', '오세훈', '010-8901-2345', '아이오닉6', 77.4,
        'DC_COMBO', 'STAFF');

-- 예약 네 건. 겹치지 않게 시간을 벌려 두었다.
INSERT INTO reservation (charger_id, vehicle_id, reserved_from, reserved_to,
                         status, arrived_at)
SELECT c.charger_id, v.vehicle_id,
       date_trunc('hour', now()) + f, date_trunc('hour', now()) + t,
       st, CASE WHEN st = 'ARRIVED' THEN date_trunc('hour', now()) + f
           END
FROM (VALUES ('CHG-A-01', '12가3456', INTERVAL '0 min', INTERVAL '40 min',
              'ARRIVED'),
             ('CHG-A-01', '34나5678', INTERVAL '60 min', INTERVAL '100 min',
              'RESERVED'),
             ('CHG-A-02', '56다7890', INTERVAL '-30 min', INTERVAL '10 min',
              'ARRIVED'),
             ('CHG-B-01', '90마1234', INTERVAL '0 min', INTERVAL '180 min',
              'CONFIRMED')
     ) AS r(code, plate, f, t, st)
JOIN charger c    ON c.charger_code = r.code
JOIN ev_vehicle v ON v.plate_number = r.plate;

-- 세션 네 건.
--   A-01 : 충전 중 (아직 종료 시각 없음)
--   A-02 : 충전 완료 후 23분 경과, 커넥터 꽂힌 채 — 장기 점유 후보
--   B-01 : 완속 충전 중
--   B-02 : 충전기 고장으로 상태 불명 — UNKNOWN 후보
INSERT INTO charge_session (session_code, charger_id, vehicle_id, plate_number,
                            status, opened_at, started_at, ended_at,
                            energy_wh, soc_percent)
SELECT s.code, c.charger_id, v.vehicle_id, s.plate, s.status,
       now() - s.opened, now() - s.started,
       CASE WHEN s.ended IS NULL THEN NULL ELSE now() - s.ended END,
       s.wh, s.soc
FROM (VALUES ('CS-20260514-0001', 'CHG-A-01', '12가3456', 'CHARGING',
              INTERVAL '26 min', INTERVAL '25 min', NULL::INTERVAL,
              31250, 55),
             ('CS-20260514-0002', 'CHG-A-02', '56다7890', 'FINISHING',
              INTERVAL '55 min', INTERVAL '54 min', INTERVAL '23 min',
              48300, 92),
             ('CS-20260514-0003', 'CHG-B-01', '90마1234', 'CHARGING',
              INTERVAL '95 min', INTERVAL '94 min', NULL::INTERVAL,
              10966, 29),
             ('CS-20260514-0004', 'CHG-B-02', '11바2233', 'UNKNOWN',
              INTERVAL '70 min', INTERVAL '69 min', NULL::INTERVAL,
              6420, 22)
     ) AS s(code, charger, plate, status, opened, started, ended, wh, soc)
JOIN charger c    ON c.charger_code = s.charger
JOIN ev_vehicle v ON v.plate_number = s.plate;

-- 카메라 관측. A-02 는 계속 보이고 있어 아직 떠나지 않았다는 근거가 된다.
INSERT INTO vehicle_sighting (charger_id, seen_at, plate_number, raw_text,
                              vehicle_id, detect_conf, ocr_conf, cable_hint,
                              decision, image_path)
SELECT c.charger_id, now() - g.gap, s.plate, s.raw, v.vehicle_id,
       s.dc, s.oc, s.hint, s.dec,
       'data/snapshots/' || lower(replace(s.charger, 'CHG-', '')) || '.jpg'
FROM (VALUES ('CHG-A-01', '12가3456', '12가 3456', 0.962, 0.941, 'LINKED',
              'AUTO'),
             ('CHG-A-02', '56다7890', '56다7890', 0.948, 0.903, 'LINKED',
              'AUTO'),
             ('CHG-B-01', '90마1234', '90마-1234', 0.933, 0.871, 'UNSURE',
              'AUTO'),
             ('CHG-B-02', '11바2233', '11바2Z33', 0.904, 0.612, 'UNSURE',
              'REVIEW'),
             ('CHG-B-03', NULL, '7ㅣ5478', 0.418, 0.233, 'UNLINKED',
              'RETAKE')
     ) AS s(charger, plate, raw, dc, oc, hint, dec)
JOIN charger c ON c.charger_code = s.charger
LEFT JOIN ev_vehicle v ON v.plate_number = s.plate
CROSS JOIN (VALUES (INTERVAL '35 seconds')) AS g(gap);

-- 폴링 로그. 성공과 실패를 섞어 둔다. B-02 는 14분째 응답이 없다.
INSERT INTO charger_poll_log (charger_id, polled_at, outcome, reported_state,
                              latency_ms, retry_count, error_detail)
SELECT c.charger_id, now() - p.gap, p.outcome, p.state, p.ms, p.retry, p.detail
FROM (VALUES ('CHG-A-01', INTERVAL '20 seconds', 'OK', 'CHARGING', 42, 0,
              NULL),
             ('CHG-A-02', INTERVAL '25 seconds', 'OK', 'FINISHING', 51, 0,
              NULL),
             ('CHG-A-02', INTERVAL '85 seconds', 'TIMEOUT', NULL, 2000, 2,
              'read timed out after 2000ms'),
             ('CHG-B-01', INTERVAL '22 seconds', 'OK', 'CHARGING', 38, 0,
              NULL),
             ('CHG-B-02', INTERVAL '14 minutes', 'OK', 'FAULTED', 64, 0,
              NULL),
             ('CHG-B-02', INTERVAL '60 seconds', 'UNAVAILABLE', NULL, NULL, 2,
              'connection refused'),
             ('CHG-B-03', INTERVAL '19 seconds', 'OK', 'AVAILABLE', 35, 0,
              NULL)
     ) AS p(code, gap, outcome, state, ms, retry, detail)
JOIN charger c ON c.charger_code = p.code;

-- 판정 이력. A-02 가 GRACE 를 지나 CANDIDATE 로 올라간 과정을 남긴다.
INSERT INTO overstay_judgement (session_id, charger_id, judged_at, verdict,
                                charge_ended_at, last_seen_at, dwell_minutes,
                                grace_minutes, over_minutes, data_gap_sec,
                                fee_amount, reason)
SELECT s.session_id, s.charger_id, now() - j.gap, j.verdict,
       s.ended_at, now() - j.gap, j.dwell, j.grace, j.over, j.dgap,
       j.fee, j.reason
FROM charge_session s,
     (VALUES (INTERVAL '18 min', 'GRACE', 5, 15, 0, 0, 0,
              '허용 체류 15분 이내'),
             (INTERVAL '11 min', 'GRACE', 12, 15, 0, 0, 0,
              '허용 체류 15분 이내'),
             (INTERVAL '6 min', 'CANDIDATE', 17, 15, 2, 0, 5600,
              '허용 체류 15분 초과 2분'),
             (INTERVAL '35 seconds', 'CANDIDATE', 23, 15, 8, 0, 7400,
              '허용 체류 15분 초과 8분')
     ) AS j(gap, verdict, dwell, grace, over, dgap, fee, reason)
WHERE s.session_code = 'CS-20260514-0002';

INSERT INTO overstay_judgement (session_id, charger_id, judged_at, verdict,
                                charge_ended_at, last_seen_at, dwell_minutes,
                                grace_minutes, over_minutes, data_gap_sec,
                                fee_amount, reason)
SELECT s.session_id, s.charger_id, now() - INTERVAL '40 seconds', 'UNKNOWN',
       NULL, now() - INTERVAL '45 seconds', 0, 60, 0, 840, 0,
       '충전기 응답 누락 840초(임계 600초)'
FROM charge_session s
WHERE s.session_code = 'CS-20260514-0004';

-- 알림. 후보가 된 뒤 1차 알림만 나갔고 아직 확인되지 않았다.
INSERT INTO overstay_notification (judgement_id, session_id, stage, channel,
                                   target, sent_at)
SELECT j.judgement_id, j.session_id, 'FIRST', 'SMS', '010-4567-8901',
       j.judged_at
FROM overstay_judgement j
JOIN charge_session s ON s.session_id = j.session_id
WHERE s.session_code = 'CS-20260514-0002'
  AND j.verdict = 'CANDIDATE'
ORDER BY j.judged_at
LIMIT 1;
