-- ---------------------------------------------------------------------------
-- 실습용 기초 데이터
-- 실행: psql -U parking -d parking_db -f 07_database/03_seed_data.sql
-- ---------------------------------------------------------------------------

-- 사용자
INSERT INTO app_user (login_id, user_name, phone_number, role) VALUES
    ('admin',    '최관리', '010-1000-1000', 'ADMIN'),
    ('staff01',  '김요원', '010-2000-2000', 'STAFF'),
    ('res101',   '이입주', '010-3000-3000', 'RESIDENT'),
    ('res102',   '박세대', '010-4000-4000', 'RESIDENT');

-- 차량 (owner_id 는 login_id 로 찾아 연결한다)
INSERT INTO vehicle (plate_number, owner_name, owner_id, usage_type, model_name, color)
SELECT '12가3456', '이입주', u.user_id, 'PRIVATE', '아반떼', '흰색'
  FROM app_user u WHERE u.login_id = 'res101';

INSERT INTO vehicle (plate_number, owner_name, owner_id, usage_type, model_name, color)
SELECT '34나7890', '박세대', u.user_id, 'PRIVATE', '쏘렌토', '검정'
  FROM app_user u WHERE u.login_id = 'res102';

INSERT INTO vehicle (plate_number, owner_name, usage_type, model_name, color) VALUES
    ('56바1234', '우리물류', 'COMMERCIAL', '포터',   '파랑'),
    ('78허5678', '렌터카',   'RENTAL',     'K5',     '은색'),
    ('123가4567', '방문객',   'PRIVATE',    '아이오닉', '회색');

-- AI 인식 로그 (정상 인식, 확인 필요, 재촬영 요청 세 가지 사례)
INSERT INTO recognition_log (
    plate_number, raw_text, camera_id, event_type,
    detect_confidence, ocr_confidence, decision, reason,
    image_path, elapsed_ms, vehicle_id, recognized_at
)
SELECT '12가3456', '12가3456', 'CAM-ENTRY-01', 'ENTRY',
       0.9120, 0.9340, 'AUTO', '자동 처리 기준 충족',
       'data/server/20261024/090112_CAM-ENTRY-01_ENTRY.jpg', 138.42,
       v.vehicle_id, now() - INTERVAL '2 hours'
  FROM vehicle v WHERE v.plate_number = '12가3456';

INSERT INTO recognition_log (
    plate_number, raw_text, camera_id, event_type,
    detect_confidence, ocr_confidence, decision, reason,
    image_path, elapsed_ms, recognized_at
) VALUES
    ('34나7890', '34나789O', 'CAM-ENTRY-01', 'ENTRY',
     0.6350, 0.8800, 'REVIEW', '기준 미달(탐지 0.64, 인식 0.88)',
     'data/server/20261024/091530_CAM-ENTRY-01_ENTRY.jpg', 151.08,
     now() - INTERVAL '90 minutes'),
    (NULL, '', 'CAM-EXIT-01', 'EXIT',
     0.2100, 0.0000, 'RETAKE', '번호판 탐지 신뢰도 부족(0.21)',
     'data/server/20261024/093844_CAM-EXIT-01_EXIT.jpg', 96.71,
     now() - INTERVAL '45 minutes'),
    -- 등록 차량 목록에 없는 번호: 미등록 차량 판정 실습에 사용한다.
    ('45두7788', '45두7788', 'CAM-ENTRY-02', 'ENTRY',
     0.8840, 0.9010, 'AUTO', '자동 처리 기준 충족',
     'data/server/20261024/094501_CAM-ENTRY-02_ENTRY.jpg', 129.55,
     now() - INTERVAL '20 minutes');

-- 등록 결과 확인
SELECT '사용자' AS 구분, count(*) AS 건수 FROM app_user
UNION ALL
SELECT '차량', count(*) FROM vehicle
UNION ALL
SELECT '인식 로그', count(*) FROM recognition_log;
