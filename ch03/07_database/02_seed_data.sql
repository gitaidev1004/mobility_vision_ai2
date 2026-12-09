-- ---------------------------------------------------------------------------
-- 3장 실습용 기초 데이터
-- 실행: psql -U parking -d visit_db -f 07_database/02_seed_data.sql
--
-- 시각은 모두 '지금'을 기준으로 상대 계산한다. 고정 날짜를 박아 두면
-- 며칠 뒤에 실습할 때 모든 예약이 지난 일정이 되어 입차 시나리오가
-- 하나도 돌지 않는다.
-- ---------------------------------------------------------------------------

TRUNCATE visit_audit_log, visit_alert, visit_reservation,
         resident_vehicle, app_user, household RESTART IDENTITY CASCADE;

-- ---------------------------------------------------------------------------
-- 세대 6개
-- ---------------------------------------------------------------------------
INSERT INTO household (building_no, unit_no, parking_quota, visit_quota) VALUES
    ('101', '701',  2, 10),
    ('101', '1203', 2, 10),
    ('102', '305',  1,  5),
    ('103', '902',  2, 10),
    ('103', '1504', 3, 20),
    ('104', '101',  1,  5);

-- ---------------------------------------------------------------------------
-- 사용자
--   비밀번호는 모두 'visit1234' 의 BCrypt 해시다. 실습 편의를 위해 같은
--   값을 넣었을 뿐이며, 운영에서는 계정마다 다른 비밀번호를 쓴다.
-- ---------------------------------------------------------------------------
INSERT INTO app_user
    (login_id, password_hash, user_name, phone_number, role, household_id) VALUES
    ('hong',    '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',
     '홍길동',   '010-1111-2222', 'RESIDENT', 1),
    ('hongwife','$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',
     '성춘향',   '010-1111-3333', 'RESIDENT', 1),
    ('kim',     '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',
     '김철수',   '010-2222-3333', 'RESIDENT', 2),
    ('lee',     '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',
     '이영희',   '010-3333-4444', 'RESIDENT', 4),
    ('park',    '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',
     '박민수',   '010-4444-5555', 'RESIDENT', 5),
    ('staff01', '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',
     '경비 김씨', '010-5555-6666', 'STAFF',    NULL),
    ('admin',   '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',
     '관리소장', '010-6666-7777', 'ADMIN',    NULL);

-- ---------------------------------------------------------------------------
-- 입주민 등록 차량
--   마지막 한 건은 이미 해제된 등록이다. 같은 번호를 다른 세대가 다시
--   등록할 수 있는지 확인하는 실습에 쓴다.
-- ---------------------------------------------------------------------------
INSERT INTO resident_vehicle
    (household_id, owner_id, plate_number, usage_type, model_name, color,
     status, removed_at) VALUES
    (1, 1, '47마3320', 'PRIVATE', '그랜저',   '검정', 'ACTIVE', NULL),
    (1, 2, '12가3456', 'PRIVATE', '아반떼',   '흰색', 'ACTIVE', NULL),
    (2, 3, '59라8972', 'PRIVATE', '쏘렌토',   '회색', 'ACTIVE', NULL),
    (4, 4, '26하8064', 'RENTAL',  'K5',       '흰색', 'ACTIVE', NULL),
    (5, 5, '78호3077', 'RENTAL',  '스타리아', '파랑', 'ACTIVE', NULL),
    (5, 5, '93조7893', 'PRIVATE', '레이',     '노랑', 'REMOVED', now() - interval '40 days');

-- ---------------------------------------------------------------------------
-- 방문 예약
--   1~2번 : 101동 701호. 권한 시험에 쓴다.
--   5번   : 103동 902호. 입주민이 남의 세대 예약을 보려는 시험에 쓴다.
-- ---------------------------------------------------------------------------
INSERT INTO visit_reservation
    (household_id, requested_by, plate_number, visitor_name, purpose,
     visit_from, visit_to, status, approved_by, approved_at, reject_reason) VALUES
    -- 1: 오늘 오후, 승인 대기
    (1, 1, '62나6980', '최방문', '집들이',
     now() + interval '2 hours', now() + interval '6 hours',
     'REQUESTED', NULL, NULL, NULL),
    -- 2: 지금 진행 중, 승인됨 (입차 시나리오에 쓴다)
    (1, 1, '41너2453', '정택배', '가전 설치',
     now() - interval '1 hour', now() + interval '3 hours',
     'APPROVED', 6, now() - interval '3 hours', NULL),
    -- 3: 어제 완료
    (2, 3, '21호4340', '이방문', '방문',
     now() - interval '1 day 4 hours', now() - interval '1 day',
     'COMPLETED', 6, now() - interval '1 day 6 hours', NULL),
    -- 4: 반려된 건. 반려 사유는 CHECK 제약 때문에 반드시 함께 넣어야 한다.
    (2, 3, '99허9999', '모름', NULL,
     now() + interval '1 day', now() + interval '1 day 3 hours',
     'REJECTED', 6, now() - interval '2 hours',
     '방문 차량번호를 확인할 수 없습니다.'),
    -- 5: 다른 세대(103동 902호)의 승인 대기 건
    (4, 4, '56보7124', '김손님', '병문안',
     now() + interval '3 hours', now() + interval '7 hours',
     'REQUESTED', NULL, NULL, NULL),
    -- 6: 지난주 기간 만료
    (5, 5, '72다7284', '택배', NULL,
     now() - interval '7 days', now() - interval '7 days' + interval '2 hours',
     'EXPIRED', NULL, NULL, NULL),
    -- 7: 지금 허용 시간 안인 승인 건. 입차 대조 질의가 이 행을 집는다.
    (5, 5, '18거1007', '한설치', '에어컨 설치',
     now() - interval '30 minutes', now() + interval '2 hours',
     'APPROVED', 6, now() - interval '5 hours', NULL);

-- 2번 예약은 이미 들어온 것으로 둔다. 출차 시나리오의 출발점이다.
UPDATE visit_reservation
   SET status = 'ENTERED', entered_at = now() - interval '30 minutes',
       entry_verdict = 'ON_TIME'
 WHERE visit_id = 2;

-- ---------------------------------------------------------------------------
-- 알림
-- ---------------------------------------------------------------------------
INSERT INTO visit_alert
    (alert_type, gate_code, plate_number, visit_id, detect_confidence,
     ocr_confidence, message, candidates) VALUES
    ('UNREGISTERED',   'GATE-01', '55머1234', NULL, 0.8800, 0.8100,
     '등록되지 않은 차량이 진입했습니다.', NULL),
    ('SIMILAR_PLATE',  'GATE-01', '26하8061', NULL, 0.9060, 0.7490,
     '한 글자 차이 후보가 있습니다. 번호를 확인해 주세요.', '26하8064'),
    ('LOW_CONFIDENCE', 'GATE-02', '06교1254', NULL, 0.9050, 0.2700,
     '번호를 읽지 못했습니다. 사진을 확인해 주세요.', NULL),
    ('OUT_OF_WINDOW',  'GATE-01', '72다7284', 6,    0.9210, 0.8800,
     '예약 종료보다 95분 늦었다(유예 30분 초과)', NULL);

-- ---------------------------------------------------------------------------
-- 감사 로그
-- ---------------------------------------------------------------------------
INSERT INTO visit_audit_log
    (action, target_type, target_id, actor_id, actor_role,
     before_value, after_value, note) VALUES
    ('CREATE',   'VISIT', 1, 1, 'RESIDENT', NULL, '62나6980 REQUESTED', '집들이'),
    ('CREATE',   'VISIT', 2, 1, 'RESIDENT', NULL, '41너2453 REQUESTED', '가전 설치'),
    ('APPROVE',  'VISIT', 2, 6, 'STAFF', 'REQUESTED', 'APPROVED', NULL),
    ('ENTRY',    'VISIT', 2, 6, 'STAFF', NULL, 'ON_TIME', '허용 시간 안에 입차했다'),
    ('REJECT',   'VISIT', 4, 6, 'STAFF', 'REQUESTED', 'REJECTED',
     '방문 차량번호를 확인할 수 없습니다.'),
    ('VEHICLE_REMOVE', 'VEHICLE', 6, 5, 'RESIDENT', '93조7893', 'REMOVED', NULL);

-- ---------------------------------------------------------------------------
-- 확인
-- ---------------------------------------------------------------------------
SELECT '세대' AS 구분, count(*) AS 건수 FROM household
UNION ALL SELECT '사용자', count(*) FROM app_user
UNION ALL SELECT '등록 차량', count(*) FROM resident_vehicle
UNION ALL SELECT '방문 예약', count(*) FROM visit_reservation
UNION ALL SELECT '알림', count(*) FROM visit_alert
UNION ALL SELECT '감사 로그', count(*) FROM visit_audit_log;
