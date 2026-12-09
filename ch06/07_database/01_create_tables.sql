-- ===========================================================================
-- 렌터카 인수·반납 자동화 서비스 — 테이블과 제약
--   PostgreSQL 16
--   psql -h localhost -p 5432 -U parking -d rental_db -f 01_create_tables.sql
--
-- 이 파일의 핵심은 테이블이 아니라 제약이다. 애플리케이션이 아무리 꼼꼼해도
-- 두 요청이 동시에 들어오면 검사와 저장 사이에 틈이 생긴다. 그 틈을 막는 것은
-- DB 뿐이다.
-- ===========================================================================

-- 배타 제약에 일반 비교 연산자(=)를 함께 쓰려면 btree_gist 가 필요하다.
CREATE EXTENSION IF NOT EXISTS btree_gist;

DROP TABLE IF EXISTS vehicle_photo CASCADE;
DROP TABLE IF EXISTS inspection_line CASCADE;
DROP TABLE IF EXISTS inspection_record CASCADE;
DROP TABLE IF EXISTS plate_verification CASCADE;
DROP TABLE IF EXISTS handover_event CASCADE;
DROP TABLE IF EXISTS rental_contract CASCADE;
DROP TABLE IF EXISTS rental_customer CASCADE;
DROP TABLE IF EXISTS rental_vehicle CASCADE;

-- ---------------------------------------------------------------------------
-- 차량
-- ---------------------------------------------------------------------------
CREATE TABLE rental_vehicle (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    plate_number    VARCHAR(16)  NOT NULL,
    model_name      VARCHAR(60)  NOT NULL,
    grade           VARCHAR(30)  NOT NULL,
    model_year      INTEGER      NOT NULL,
    odometer_km     INTEGER      NOT NULL DEFAULT 0,
    status          VARCHAR(20)  NOT NULL DEFAULT 'AVAILABLE',
    usage_type      VARCHAR(20)  NOT NULL DEFAULT 'RENTAL',
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_vehicle_plate UNIQUE (plate_number),
    -- 차량번호는 반드시 정규화된 형태로만 저장한다. 공백이 섞인 번호가 한 건만
    -- 들어가도 AI 가 읽은 번호와 영원히 만나지 못한다.
    CONSTRAINT ck_vehicle_plate_format
        CHECK (plate_number ~ '^[0-9]{2,3}[가-힣][0-9]{4}$'),
    CONSTRAINT ck_vehicle_odometer CHECK (odometer_km >= 0),
    CONSTRAINT ck_vehicle_status
        CHECK (status IN ('AVAILABLE','RESERVED','RENTED','MAINTENANCE','RETIRED'))
);

COMMENT ON TABLE rental_vehicle IS '보유 렌터카';
COMMENT ON COLUMN rental_vehicle.plate_number IS '정규화된 차량번호';

-- ---------------------------------------------------------------------------
-- 고객
-- ---------------------------------------------------------------------------
CREATE TABLE rental_customer (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name               VARCHAR(40) NOT NULL,
    phone              VARCHAR(20) NOT NULL,
    license_no         VARCHAR(30) NOT NULL,
    license_expire_on  DATE        NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uk_customer_phone UNIQUE (phone),
    -- 하이픈 유무로 같은 사람이 두 번 등록되는 일을 막는다.
    CONSTRAINT ck_customer_phone_digits CHECK (phone ~ '^[0-9]{9,11}$')
);

COMMENT ON TABLE rental_customer IS '렌터카 고객';

-- ---------------------------------------------------------------------------
-- 계약(예약 포함)
--   예약과 계약을 한 테이블에 두고 status 로 구분한다.
-- ---------------------------------------------------------------------------
CREATE TABLE rental_contract (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    contract_no     VARCHAR(20)  NOT NULL,
    vehicle_id      BIGINT       NOT NULL REFERENCES rental_vehicle(id),
    customer_id     BIGINT       NOT NULL REFERENCES rental_customer(id),
    reserved_plate  VARCHAR(16)  NOT NULL,
    rent_from       TIMESTAMPTZ  NOT NULL,
    rent_to         TIMESTAMPTZ  NOT NULL,
    picked_up_at    TIMESTAMPTZ,
    returned_at     TIMESTAMPTZ,
    closed_at       TIMESTAMPTZ,
    status          VARCHAR(20)  NOT NULL DEFAULT 'RESERVED',
    note            VARCHAR(300),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_contract_no UNIQUE (contract_no),
    CONSTRAINT ck_contract_status
        CHECK (status IN ('RESERVED','PICKED_UP','RETURNED','CLOSED','CANCELLED')),
    -- 대여 종료가 시작보다 빠른 예약은 존재할 수 없다.
    CONSTRAINT ck_contract_period CHECK (rent_to > rent_from),
    -- 반납이 인수보다 빠를 수는 없다. 두 값이 모두 있을 때만 검사한다.
    CONSTRAINT ck_contract_return_after_pickup
        CHECK (returned_at IS NULL OR picked_up_at IS NULL
               OR returned_at >= picked_up_at),
    -- 인수 없이 반납 시각만 남는 상태를 막는다.
    CONSTRAINT ck_contract_return_needs_pickup
        CHECK (returned_at IS NULL OR picked_up_at IS NOT NULL),
    -- 상태와 시각의 아귀를 맞춘다. 상태만 바꾸고 시각을 빠뜨리는 실수를 잡는다.
    CONSTRAINT ck_contract_state_time CHECK (
        (status = 'RESERVED'  AND picked_up_at IS NULL AND returned_at IS NULL)
     OR (status = 'CANCELLED' AND picked_up_at IS NULL AND returned_at IS NULL)
     OR (status = 'PICKED_UP' AND picked_up_at IS NOT NULL AND returned_at IS NULL)
     OR (status IN ('RETURNED','CLOSED') AND picked_up_at IS NOT NULL
         AND returned_at IS NOT NULL))
);

-- 한 차량에 진행 중인 계약은 하나뿐이다. 부분 유일 인덱스를 쓰면 종료된 계약은
-- 몇 건이든 쌓이면서도 진행 중 계약의 유일성만 지킬 수 있다.
CREATE UNIQUE INDEX uk_contract_active
    ON rental_contract (vehicle_id)
    WHERE status IN ('RESERVED', 'PICKED_UP');

-- 같은 차량의 예약 기간이 겹치지 않게 한다. 위의 부분 유일 인덱스가 이미
-- 진행 중 계약을 하나로 묶지만, 미래 예약을 여러 건 받는 운영으로 바꾸면
-- 그 인덱스를 풀어야 한다. 그때도 기간 겹침만은 막아야 하므로 배타 제약을
-- 함께 걸어 둔다.
ALTER TABLE rental_contract
    ADD CONSTRAINT ex_contract_period
    EXCLUDE USING gist (
        vehicle_id WITH =,
        tstzrange(rent_from, rent_to) WITH &&
    ) WHERE (status IN ('RESERVED', 'PICKED_UP'));

CREATE INDEX ix_contract_status_from ON rental_contract (status, rent_from);
CREATE INDEX ix_contract_customer ON rental_contract (customer_id, rent_from DESC);

COMMENT ON TABLE rental_contract IS '렌터카 계약(예약 상태로 시작한다)';
COMMENT ON CONSTRAINT ex_contract_period ON rental_contract
    IS '같은 차량의 예약 기간 겹침 금지';

-- ---------------------------------------------------------------------------
-- 인수·반납 이벤트
-- ---------------------------------------------------------------------------
CREATE TABLE handover_event (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    contract_id        BIGINT      NOT NULL REFERENCES rental_contract(id),
    handover_type      VARCHAR(10) NOT NULL,
    occurred_at        TIMESTAMPTZ NOT NULL,
    recognized_plate   VARCHAR(16),
    raw_text           VARCHAR(32),
    match_verdict      VARCHAR(12) NOT NULL,
    detect_confidence  DOUBLE PRECISION NOT NULL,
    ocr_confidence     DOUBLE PRECISION NOT NULL,
    manual_approved    BOOLEAN     NOT NULL DEFAULT FALSE,
    operator           VARCHAR(40) NOT NULL,
    note               VARCHAR(300),
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_handover_type CHECK (handover_type IN ('PICKUP','RETURN')),
    CONSTRAINT ck_handover_verdict
        CHECK (match_verdict IN ('EXACT','LIKELY','MISMATCH','UNREADABLE')),
    CONSTRAINT ck_handover_confidence
        CHECK (detect_confidence BETWEEN 0 AND 1 AND ocr_confidence BETWEEN 0 AND 1),
    -- 계약 하나에 인수 한 번, 반납 한 번. 중복 인수를 DB 가 마지막으로 막는다.
    CONSTRAINT uk_handover_once UNIQUE (contract_id, handover_type)
);

CREATE INDEX ix_handover_verdict ON handover_event (match_verdict, occurred_at DESC);

COMMENT ON TABLE handover_event IS '인수·반납 이벤트와 그때의 인식 근거';

-- ---------------------------------------------------------------------------
-- 차량번호 확인 요청
-- ---------------------------------------------------------------------------
CREATE TABLE plate_verification (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    contract_id        BIGINT      NOT NULL REFERENCES rental_contract(id),
    handover_type      VARCHAR(10) NOT NULL,
    reserved_plate     VARCHAR(16) NOT NULL,
    recognized_plate   VARCHAR(16) NOT NULL,
    raw_text           VARCHAR(32),
    verdict            VARCHAR(12) NOT NULL,
    diff_summary       VARCHAR(200) NOT NULL,
    detect_confidence  DOUBLE PRECISION NOT NULL,
    ocr_confidence     DOUBLE PRECISION NOT NULL,
    image_path         VARCHAR(200),
    status             VARCHAR(12) NOT NULL DEFAULT 'PENDING',
    decided_at         TIMESTAMPTZ,
    decided_by         VARCHAR(40),
    decision_note      VARCHAR(300),
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_verify_status CHECK (status IN ('PENDING','APPROVED','REJECTED')),
    CONSTRAINT ck_verify_type CHECK (handover_type IN ('PICKUP','RETURN')),
    -- 처리된 요청에는 반드시 처리자와 근거가 남는다. 근거 없는 승인을 막는다.
    CONSTRAINT ck_verify_decided CHECK (
        (status = 'PENDING' AND decided_at IS NULL AND decided_by IS NULL)
     OR (status <> 'PENDING' AND decided_at IS NOT NULL AND decided_by IS NOT NULL
         AND decision_note IS NOT NULL))
);

-- 계약 하나에 처리 대기 중인 확인 요청은 하나만 둔다. 같은 건을 두 번 올려
-- 한쪽만 승인되는 상황을 막는다.
CREATE UNIQUE INDEX uk_verification_pending
    ON plate_verification (contract_id)
    WHERE status = 'PENDING';

CREATE INDEX ix_verification_status ON plate_verification (status, created_at);

COMMENT ON TABLE plate_verification IS '차량번호 확인 요청과 담당자 판단 기록';

-- ---------------------------------------------------------------------------
-- 점검 기록
-- ---------------------------------------------------------------------------
CREATE TABLE inspection_record (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    contract_id    BIGINT      NOT NULL REFERENCES rental_contract(id),
    handover_type  VARCHAR(10) NOT NULL,
    odometer_km    INTEGER     NOT NULL,
    fuel_percent   INTEGER     NOT NULL,
    inspector      VARCHAR(40) NOT NULL,
    inspected_at   TIMESTAMPTZ NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_inspection_type CHECK (handover_type IN ('PICKUP','RETURN')),
    CONSTRAINT ck_inspection_odometer CHECK (odometer_km >= 0),
    CONSTRAINT ck_inspection_fuel CHECK (fuel_percent BETWEEN 0 AND 100),
    -- 계약 하나에 인수 점검 하나, 반납 점검 하나.
    CONSTRAINT uk_inspection_once UNIQUE (contract_id, handover_type)
);

CREATE TABLE inspection_line (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    record_id        BIGINT       NOT NULL REFERENCES inspection_record(id)
                                  ON DELETE CASCADE,
    inspection_item  VARCHAR(24)  NOT NULL,
    item_condition   VARCHAR(12)  NOT NULL,
    note             VARCHAR(200),
    photo_count      INTEGER      NOT NULL DEFAULT 0,
    CONSTRAINT ck_line_item CHECK (inspection_item IN
        ('EXTERIOR_FRONT','EXTERIOR_REAR','EXTERIOR_LEFT','EXTERIOR_RIGHT',
         'GLASS','TIRE','INTERIOR','ACCESSORY','ODOMETER','FUEL')),
    CONSTRAINT ck_line_condition CHECK (item_condition IN
        ('OK','DIRTY','SCRATCH','DENT','BROKEN','MISSING')),
    CONSTRAINT ck_line_photo CHECK (photo_count >= 0),
    -- 같은 점검에서 한 항목이 두 번 기록되면 비교 기준이 흔들린다.
    CONSTRAINT uk_line_item UNIQUE (record_id, inspection_item)
);

COMMENT ON TABLE inspection_record IS '인수·반납 시점의 차량 점검';
COMMENT ON TABLE inspection_line IS '점검 항목별 결과';

-- ---------------------------------------------------------------------------
-- 차량 사진 메타데이터
--   파일은 저장소에 두고 여기에는 경로만 둔다.
-- ---------------------------------------------------------------------------
CREATE TABLE vehicle_photo (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    contract_id      BIGINT       NOT NULL REFERENCES rental_contract(id),
    handover_type    VARCHAR(10)  NOT NULL,
    inspection_item  VARCHAR(24)  NOT NULL,
    storage_path     VARCHAR(200) NOT NULL,
    byte_size        BIGINT       NOT NULL,
    taken_at         TIMESTAMPTZ  NOT NULL,
    uploaded_by      VARCHAR(40)  NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_photo_path UNIQUE (storage_path),
    CONSTRAINT ck_photo_type CHECK (handover_type IN ('PICKUP','RETURN')),
    CONSTRAINT ck_photo_size CHECK (byte_size > 0),
    -- 경로 규칙을 DB 에서도 검사한다. 애플리케이션을 거치지 않고 배치가 직접
    -- 넣는 경우에도 규칙이 지켜져야 한다.
    CONSTRAINT ck_photo_path_rule CHECK (
        storage_path ~ '^RC-[0-9]{4}-[0-9]{4}/(PICKUP|RETURN)/[a-z_]+/[0-9a-f-]{36}\.jpg$')
);

CREATE INDEX ix_photo_contract ON vehicle_photo (contract_id, handover_type);

COMMENT ON TABLE vehicle_photo IS '차량 사진 메타데이터(경로만 보관)';
