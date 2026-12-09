-- ---------------------------------------------------------------------------
-- 1장 공통 테이블 : 사용자, 차량, AI 인식 로그
-- 실행: psql -U parking -d parking_db -f 07_database/02_create_tables.sql
--
-- 설계 원칙
--  1) 모든 시각 컬럼은 timestamptz(시간대 포함)로 저장한다.
--  2) 차량번호는 정규화된 형태로 저장하고 유일 제약을 건다.
--  3) AI 인식 결과는 업무 데이터와 분리된 로그 테이블에 남긴다.
-- ---------------------------------------------------------------------------

-- 기존 객체를 지우고 다시 만든다(실습 환경 전용).
DROP TABLE IF EXISTS recognition_log CASCADE;
DROP TABLE IF EXISTS vehicle CASCADE;
DROP TABLE IF EXISTS app_user CASCADE;
DROP TYPE IF EXISTS user_role CASCADE;
DROP TYPE IF EXISTS vehicle_usage CASCADE;
DROP TYPE IF EXISTS decision_code CASCADE;

-- 사용자 역할
CREATE TYPE user_role AS ENUM ('ADMIN', 'STAFF', 'RESIDENT', 'GUEST');

-- 차량 사용 구분
CREATE TYPE vehicle_usage AS ENUM ('PRIVATE', 'COMMERCIAL', 'RENTAL', 'UNKNOWN');

-- AI 인식 결과에 대한 후속 처리 구분
CREATE TYPE decision_code AS ENUM ('AUTO', 'REVIEW', 'RETAKE');

-- ---------------------------------------------------------------------------
-- 사용자
-- ---------------------------------------------------------------------------
CREATE TABLE app_user (
    user_id       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    login_id      VARCHAR(50)  NOT NULL,
    user_name     VARCHAR(50)  NOT NULL,
    phone_number  VARCHAR(20),
    role          user_role    NOT NULL DEFAULT 'GUEST',
    enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_app_user_login UNIQUE (login_id),
    CONSTRAINT ck_app_user_phone
        CHECK (phone_number IS NULL OR phone_number ~ '^[0-9-]{9,20}$')
);

COMMENT ON TABLE  app_user IS '시스템 사용자(관리자, 주차 요원, 입주민, 방문객)';
COMMENT ON COLUMN app_user.login_id IS '로그인 식별자(중복 불가)';

-- ---------------------------------------------------------------------------
-- 차량
-- ---------------------------------------------------------------------------
CREATE TABLE vehicle (
    vehicle_id    BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    plate_number  VARCHAR(20)   NOT NULL,
    owner_name    VARCHAR(50),
    owner_id      BIGINT,
    usage_type    vehicle_usage NOT NULL DEFAULT 'PRIVATE',
    model_name    VARCHAR(50),
    color         VARCHAR(20),
    registered    BOOLEAN       NOT NULL DEFAULT TRUE,
    memo          VARCHAR(200),
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uk_vehicle_plate UNIQUE (plate_number),
    CONSTRAINT fk_vehicle_owner FOREIGN KEY (owner_id)
        REFERENCES app_user (user_id) ON DELETE SET NULL,
    -- 정규화된 차량번호만 저장한다: 숫자 2~3자리 + 한글 1자 + 숫자 4자리
    CONSTRAINT ck_vehicle_plate_format
        CHECK (plate_number ~ '^[0-9]{2,3}[가-힣][0-9]{4}$'
               OR plate_number ~ '^[가-힣]{2}[0-9]{2}[가-힣][0-9]{4}$')
);

COMMENT ON TABLE  vehicle IS '등록 차량. 차량번호는 정규화된 형태로만 저장한다.';
COMMENT ON COLUMN vehicle.registered IS '등록 차량 여부(FALSE면 미등록 관찰 대상)';

CREATE INDEX idx_vehicle_owner ON vehicle (owner_id);
CREATE INDEX idx_vehicle_created_at ON vehicle (created_at DESC);

-- ---------------------------------------------------------------------------
-- AI 인식 로그
-- ---------------------------------------------------------------------------
CREATE TABLE recognition_log (
    log_id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    plate_number       VARCHAR(20),
    raw_text           VARCHAR(50),
    camera_id          VARCHAR(30)   NOT NULL,
    event_type         VARCHAR(10)   NOT NULL,
    detect_confidence  NUMERIC(5, 4) NOT NULL,
    ocr_confidence     NUMERIC(5, 4) NOT NULL,
    decision           decision_code NOT NULL,
    reason             VARCHAR(200),
    image_path         VARCHAR(300),
    elapsed_ms         NUMERIC(8, 2),
    vehicle_id         BIGINT,
    recognized_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT fk_log_vehicle FOREIGN KEY (vehicle_id)
        REFERENCES vehicle (vehicle_id) ON DELETE SET NULL,
    CONSTRAINT ck_log_event CHECK (event_type IN ('ENTRY', 'EXIT')),
    CONSTRAINT ck_log_detect_conf
        CHECK (detect_confidence >= 0 AND detect_confidence <= 1),
    CONSTRAINT ck_log_ocr_conf
        CHECK (ocr_confidence >= 0 AND ocr_confidence <= 1)
);

COMMENT ON TABLE recognition_log IS 'AI 추론 서버가 돌려준 인식 결과 원본 기록';

-- 차량번호와 시각으로 조회하는 일이 가장 많으므로 복합 인덱스를 만든다.
CREATE INDEX idx_log_plate_time
    ON recognition_log (plate_number, recognized_at DESC);
CREATE INDEX idx_log_decision
    ON recognition_log (decision)
    WHERE decision <> 'AUTO';   -- 확인이 필요한 건만 빠르게 찾는 부분 인덱스

-- ---------------------------------------------------------------------------
-- updated_at 자동 갱신 트리거
-- ---------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION set_updated_at() RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at := now();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_app_user_updated
    BEFORE UPDATE ON app_user
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TRIGGER trg_vehicle_updated
    BEFORE UPDATE ON vehicle
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
