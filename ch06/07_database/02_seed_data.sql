-- ===========================================================================
-- 렌터카 인수·반납 서비스 — 실습용 기초 자료
--   psql -h localhost -p 5432 -U parking -d rental_db -f 02_seed_data.sql
--
-- 번호가 한 글자만 다른 차량을 일부러 넣어 둔다. 이 장의 모든 시나리오가
-- 그 두 대에서 나온다.
-- ===========================================================================

TRUNCATE vehicle_photo, inspection_line, inspection_record, plate_verification,
         handover_event, rental_contract, rental_customer, rental_vehicle
    RESTART IDENTITY CASCADE;

-- ---------------------------------------------------------------------------
-- 차량 8대
-- ---------------------------------------------------------------------------
INSERT INTO rental_vehicle
    (plate_number, model_name, grade, model_year, odometer_km, status, usage_type)
VALUES
    ('34허1721', '아반떼 CN7',  '준중형',   2024, 31250, 'AVAILABLE',   'RENTAL'),
    ('34허1727', '아반떼 CN7',  '준중형',   2024, 28410, 'AVAILABLE',   'RENTAL'),
    ('34하1721', '쏘나타 DN8',  '중형',     2023, 54900, 'AVAILABLE',   'RENTAL'),
    ('61호3045', 'K5 DL3',      '중형',     2025,  8120, 'AVAILABLE',   'RENTAL'),
    ('61호3845', 'K5 DL3',      '중형',     2025,  9640, 'AVAILABLE',   'RENTAL'),
    ('12허9080', '셀토스 SP2',  '소형 SUV', 2024, 41300, 'AVAILABLE',   'RENTAL'),
    ('27하5538', '카니발 KA4',  '승합',     2023, 77050, 'MAINTENANCE', 'RENTAL'),
    ('88호2210', '그랜저 GN7',  '준대형',   2025,  5430, 'AVAILABLE',   'RENTAL');

-- ---------------------------------------------------------------------------
-- 고객 5명
-- ---------------------------------------------------------------------------
INSERT INTO rental_customer (name, phone, license_no, license_expire_on)
VALUES
    ('김도윤', '01023456789', '11-23-456789-01', DATE '2029-05-31'),
    ('이서연', '01034567890', '12-34-567890-02', DATE '2027-11-30'),
    ('박지호', '01045678901', '13-45-678901-03', DATE '2026-12-31'),
    ('최수아', '01056789012', '14-56-789012-04', DATE '2030-03-15'),
    ('정민재', '01067890123', '15-67-890123-05', DATE '2026-04-30');

-- ---------------------------------------------------------------------------
-- 계약 6건 — 상태별로 하나씩 둔다.
--   시각은 Asia/Seoul(+09) 로 적되 저장은 timestamptz 로 한다.
-- ---------------------------------------------------------------------------
INSERT INTO rental_contract
    (contract_no, vehicle_id, customer_id, reserved_plate,
     rent_from, rent_to, picked_up_at, returned_at, closed_at, status, note)
VALUES
    -- ① 오늘 인수 예정
    ('RC-2026-0001', 1, 1, '34허1721',
     TIMESTAMPTZ '2026-03-14 10:00+09', TIMESTAMPTZ '2026-03-16 10:00+09',
     NULL, NULL, NULL, 'RESERVED', NULL),
    -- ② 대여 중
    ('RC-2026-0002', 4, 2, '61호3045',
     TIMESTAMPTZ '2026-03-13 09:00+09', TIMESTAMPTZ '2026-03-15 09:00+09',
     TIMESTAMPTZ '2026-03-13 09:12+09', NULL, NULL, 'PICKED_UP', NULL),
    -- ③ 반납 완료, 점검 확인 대기
    ('RC-2026-0003', 6, 3, '12허9080',
     TIMESTAMPTZ '2026-03-10 14:00+09', TIMESTAMPTZ '2026-03-13 14:00+09',
     TIMESTAMPTZ '2026-03-10 14:05+09', TIMESTAMPTZ '2026-03-13 13:42+09',
     NULL, 'RETURNED', NULL),
    -- ④ 종료된 계약
    ('RC-2026-0004', 8, 4, '88호2210',
     TIMESTAMPTZ '2026-03-02 11:00+09', TIMESTAMPTZ '2026-03-05 11:00+09',
     TIMESTAMPTZ '2026-03-02 11:08+09', TIMESTAMPTZ '2026-03-05 10:40+09',
     TIMESTAMPTZ '2026-03-05 12:00+09', 'CLOSED', NULL),
    -- ⑤ 취소된 예약
    ('RC-2026-0005', 3, 5, '34하1721',
     TIMESTAMPTZ '2026-03-20 09:00+09', TIMESTAMPTZ '2026-03-21 09:00+09',
     NULL, NULL, NULL, 'CANCELLED', '고객 일정 변경'),
    -- ⑥ 번호 불일치로 확인 요청이 걸린 예약
    ('RC-2026-0006', 2, 1, '34허1727',
     TIMESTAMPTZ '2026-03-14 15:00+09', TIMESTAMPTZ '2026-03-17 15:00+09',
     NULL, NULL, NULL, 'RESERVED', NULL);

-- ---------------------------------------------------------------------------
-- 인수·반납 이벤트
-- ---------------------------------------------------------------------------
INSERT INTO handover_event
    (contract_id, handover_type, occurred_at, recognized_plate, raw_text,
     match_verdict, detect_confidence, ocr_confidence, manual_approved, operator, note)
VALUES
    (2, 'PICKUP', TIMESTAMPTZ '2026-03-13 09:12+09', '61호3045', '61호3045',
     'EXACT', 0.948, 0.861, FALSE, '영업소-김', '번호 일치, 신뢰도 자동 처리 기준 충족'),
    (3, 'PICKUP', TIMESTAMPTZ '2026-03-10 14:05+09', '12허9080', '12허9080',
     'EXACT', 0.952, 0.874, FALSE, '영업소-박', '번호 일치, 신뢰도 자동 처리 기준 충족'),
    (3, 'RETURN', TIMESTAMPTZ '2026-03-13 13:42+09', '12허9080', '12허908O',
     'EXACT', 0.931, 0.822, FALSE, '영업소-박', '번호 일치, 신뢰도 자동 처리 기준 충족'),
    (4, 'PICKUP', TIMESTAMPTZ '2026-03-02 11:08+09', '88호2210', '88호2210',
     'LIKELY', 0.962, 0.748, TRUE,  '영업소-최', '번호는 일치하나 신뢰도 미달'),
    (4, 'RETURN', TIMESTAMPTZ '2026-03-05 10:40+09', '88호2210', '88호2210',
     'EXACT', 0.955, 0.869, FALSE, '영업소-최', '번호 일치, 신뢰도 자동 처리 기준 충족');

-- ---------------------------------------------------------------------------
-- 확인 요청 — 처리 대기 1건, 처리 완료 1건
-- ---------------------------------------------------------------------------
INSERT INTO plate_verification
    (contract_id, handover_type, reserved_plate, recognized_plate, raw_text,
     verdict, diff_summary, detect_confidence, ocr_confidence, image_path,
     status, decided_at, decided_by, decision_note)
VALUES
    (6, 'PICKUP', '34허1727', '34허1721', '34허1721', 'LIKELY',
     '7번째 글자 7 ↔ 1 (숫자 차이)', 0.944, 0.836,
     'RC-2026-0006/PICKUP/exterior_rear/7b1f2c3d-4e5a-4b6c-8d9e-0f1a2b3c4d5e.jpg',
     'PENDING', NULL, NULL, NULL),
    (4, 'PICKUP', '88호2210', '88호2210', '88호2210', 'LIKELY',
     '차이 없음', 0.962, 0.748,
     'RC-2026-0004/PICKUP/exterior_rear/2c3d4e5a-6b7c-4d8e-9f0a-1b2c3d4e5f60.jpg',
     'APPROVED', TIMESTAMPTZ '2026-03-02 11:07+09', '영업소-최',
     '차대번호 뒤 4자리 7721 일치 확인');

-- ---------------------------------------------------------------------------
-- 점검 기록 — 계약 3번의 인수·반납 한 쌍
-- ---------------------------------------------------------------------------
INSERT INTO inspection_record
    (contract_id, handover_type, odometer_km, fuel_percent, inspector, inspected_at)
VALUES
    (3, 'PICKUP', 41300, 92, '영업소-박', TIMESTAMPTZ '2026-03-10 14:02+09'),
    (3, 'RETURN', 42154, 47, '영업소-박', TIMESTAMPTZ '2026-03-13 13:45+09'),
    (4, 'PICKUP',  5430, 88, '영업소-최', TIMESTAMPTZ '2026-03-02 11:05+09'),
    (4, 'RETURN',  5902, 85, '영업소-최', TIMESTAMPTZ '2026-03-05 10:45+09');

INSERT INTO inspection_line (record_id, inspection_item, item_condition, note, photo_count)
VALUES
    -- 계약 3번 인수 점검
    (1, 'EXTERIOR_FRONT', 'OK',      '',                  1),
    (1, 'EXTERIOR_REAR',  'OK',      '',                  1),
    (1, 'EXTERIOR_LEFT',  'SCRATCH', '운전석 문 10cm',    2),
    (1, 'EXTERIOR_RIGHT', 'OK',      '',                  1),
    (1, 'GLASS',          'OK',      '',                  1),
    (1, 'TIRE',           'OK',      '',                  1),
    (1, 'INTERIOR',       'OK',      '',                  1),
    (1, 'ACCESSORY',      'OK',      '삼각대·공구 확인',  1),
    -- 계약 3번 반납 점검 — 좌측이 악화되고 후면에 신규 손상이 생겼다
    (2, 'EXTERIOR_FRONT', 'OK',      '',                  1),
    (2, 'EXTERIOR_REAR',  'DENT',    '범퍼 우측 함몰',    3),
    (2, 'EXTERIOR_LEFT',  'DENT',    '운전석 문 찌그러짐', 2),
    (2, 'EXTERIOR_RIGHT', 'OK',      '',                  1),
    (2, 'GLASS',          'OK',      '',                  1),
    (2, 'TIRE',           'OK',      '',                  1),
    (2, 'INTERIOR',       'DIRTY',   '뒷좌석 음료 자국',  2),
    (2, 'ACCESSORY',      'MISSING', '삼각대 없음',       1),
    -- 계약 4번 인수·반납 점검 — 변화 없음
    (3, 'EXTERIOR_FRONT', 'OK', '', 1),
    (3, 'EXTERIOR_REAR',  'OK', '', 1),
    (3, 'EXTERIOR_LEFT',  'OK', '', 1),
    (3, 'EXTERIOR_RIGHT', 'OK', '', 1),
    (3, 'GLASS',          'OK', '', 1),
    (3, 'TIRE',           'OK', '', 1),
    (3, 'INTERIOR',       'OK', '', 1),
    (3, 'ACCESSORY',      'OK', '', 1),
    (4, 'EXTERIOR_FRONT', 'OK', '', 1),
    (4, 'EXTERIOR_REAR',  'OK', '', 1),
    (4, 'EXTERIOR_LEFT',  'OK', '', 1),
    (4, 'EXTERIOR_RIGHT', 'OK', '', 1),
    (4, 'GLASS',          'OK', '', 1),
    (4, 'TIRE',           'OK', '', 1),
    (4, 'INTERIOR',       'OK', '', 1),
    (4, 'ACCESSORY',      'OK', '', 1);

-- ---------------------------------------------------------------------------
-- 사진 메타데이터 — 경로 규칙을 지킨 것만 들어간다
-- ---------------------------------------------------------------------------
INSERT INTO vehicle_photo
    (contract_id, handover_type, inspection_item, storage_path, byte_size,
     taken_at, uploaded_by)
VALUES
    (3, 'PICKUP', 'EXTERIOR_LEFT',
     'RC-2026-0003/PICKUP/exterior_left/11111111-2222-4333-8444-555555555555.jpg',
     1843200, TIMESTAMPTZ '2026-03-10 14:02+09', '영업소-박'),
    (3, 'RETURN', 'EXTERIOR_LEFT',
     'RC-2026-0003/RETURN/exterior_left/22222222-3333-4444-8555-666666666666.jpg',
     1920512, TIMESTAMPTZ '2026-03-13 13:45+09', '영업소-박'),
    (3, 'RETURN', 'EXTERIOR_REAR',
     'RC-2026-0003/RETURN/exterior_rear/33333333-4444-4555-8666-777777777777.jpg',
     2048000, TIMESTAMPTZ '2026-03-13 13:46+09', '영업소-박'),
    (3, 'RETURN', 'ODOMETER',
     'RC-2026-0003/RETURN/odometer/44444444-5555-4666-8777-888888888888.jpg',
     983040, TIMESTAMPTZ '2026-03-13 13:47+09', '영업소-박');

-- 확인용 집계
SELECT '차량' AS 구분, count(*) AS 건수 FROM rental_vehicle
UNION ALL SELECT '고객', count(*) FROM rental_customer
UNION ALL SELECT '계약', count(*) FROM rental_contract
UNION ALL SELECT '인수·반납 이벤트', count(*) FROM handover_event
UNION ALL SELECT '확인 요청', count(*) FROM plate_verification
UNION ALL SELECT '점검 기록', count(*) FROM inspection_record
UNION ALL SELECT '점검 항목', count(*) FROM inspection_line
UNION ALL SELECT '사진', count(*) FROM vehicle_photo;
