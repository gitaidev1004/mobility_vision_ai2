-- ---------------------------------------------------------------------------
-- 2장 : AI 스마트 주차장 통합 관리 시스템 스키마
-- 실행: psql -U parking -d parking_db -f 07_database/01_create_tables.sql
--
-- 설계 원칙
--  1) 모든 시각은 timestamptz 로 저장한다(자바 OffsetDateTime 과 짝을 이룬다).
--  2) 금액은 정수(원)다. NUMERIC 의 소수부도 쓰지 않는다.
--  3) 업무 규칙 중 '절대 깨지면 안 되는 것'은 애플리케이션뿐 아니라
--     데이터베이스 제약으로도 건다. 애플리케이션은 동시 요청에서 뚫린다.
-- ---------------------------------------------------------------------------

-- 기간이 겹치는지 검사하는 배타 제약에는 GiST 인덱스가 필요하다.
-- btree_gist 를 넣어야 lot_id(bigint) 같은 보통 타입도 GiST 에서 '=' 비교를
-- 할 수 있다. 이 확장이 없으면 정기권 기간 중복 제약을 만들 수 없다.
CREATE EXTENSION IF NOT EXISTS btree_gist;

-- 실습 환경 전용: 기존 객체를 모두 지우고 다시 만든다.
DROP TABLE IF EXISTS payment CASCADE;
DROP TABLE IF EXISTS recognition_log CASCADE;
DROP TABLE IF EXISTS parking_session CASCADE;
DROP TABLE IF EXISTS season_pass CASCADE;
DROP TABLE IF EXISTS discount_policy CASCADE;
DROP TABLE IF EXISTS fee_policy CASCADE;
DROP TABLE IF EXISTS parking_spot CASCADE;
DROP TABLE IF EXISTS parking_zone CASCADE;
DROP TABLE IF EXISTS parking_lot CASCADE;
DROP TABLE IF EXISTS vehicle CASCADE;
DROP TABLE IF EXISTS app_user CASCADE;

DROP TYPE IF EXISTS session_status CASCADE;
DROP TYPE IF EXISTS pass_status CASCADE;
DROP TYPE IF EXISTS payment_status CASCADE;
DROP TYPE IF EXISTS payment_method CASCADE;
DROP TYPE IF EXISTS discount_kind CASCADE;
DROP TYPE IF EXISTS spot_type CASCADE;
DROP TYPE IF EXISTS decision_code CASCADE;
DROP TYPE IF EXISTS vehicle_usage CASCADE;
DROP TYPE IF EXISTS user_role CASCADE;

-- ---------------------------------------------------------------------------
-- 열거 타입
-- ---------------------------------------------------------------------------
CREATE TYPE user_role      AS ENUM ('ADMIN', 'STAFF', 'RESIDENT', 'GUEST');
CREATE TYPE vehicle_usage  AS ENUM ('PRIVATE', 'COMMERCIAL', 'RENTAL', 'UNKNOWN');
CREATE TYPE decision_code  AS ENUM ('AUTO', 'REVIEW', 'RETAKE');

-- 주차 세션 상태. OPEN 은 '아직 나가지 않은 차'다.
CREATE TYPE session_status AS ENUM ('OPEN', 'CLOSED', 'CANCELLED');
CREATE TYPE pass_status    AS ENUM ('ACTIVE', 'EXPIRED', 'CANCELLED');
CREATE TYPE payment_status AS ENUM ('UNPAID', 'PAID', 'EXEMPTED', 'FAILED');
CREATE TYPE payment_method AS ENUM ('CARD', 'CASH', 'MOBILE', 'PASS', 'MANUAL');
CREATE TYPE discount_kind  AS ENUM ('RATE', 'AMOUNT', 'FREE_MINUTES');
CREATE TYPE spot_type      AS ENUM ('NORMAL', 'DISABLED', 'EV', 'COMPACT', 'WOMEN');

-- ---------------------------------------------------------------------------
-- 사용자 / 차량 : 1장에서 만든 테이블을 그대로 이어받는다.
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
    CONSTRAINT uk_app_user_login UNIQUE (login_id)
);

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
    CONSTRAINT ck_vehicle_plate_format
        CHECK (plate_number ~ '^[0-9]{2,3}[가-힣][0-9]{4}$'
               OR plate_number ~ '^[가-힣]{2}[0-9]{2}[가-힣][0-9]{4}$')
);

-- ---------------------------------------------------------------------------
-- 주차장 · 주차 구역 · 주차면
-- ---------------------------------------------------------------------------
CREATE TABLE parking_lot (
    lot_id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lot_code      VARCHAR(20)  NOT NULL,
    lot_name      VARCHAR(60)  NOT NULL,
    address       VARCHAR(200),
    total_spots   INTEGER      NOT NULL DEFAULT 0,
    open_time     TIME         NOT NULL DEFAULT '00:00',
    close_time    TIME         NOT NULL DEFAULT '24:00',
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_lot_code UNIQUE (lot_code),
    CONSTRAINT ck_lot_spots CHECK (total_spots >= 0)
);

COMMENT ON TABLE parking_lot IS '주차장. 한 시스템이 여러 주차장을 관리한다.';

CREATE TABLE parking_zone (
    zone_id       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lot_id        BIGINT       NOT NULL,
    zone_code     VARCHAR(20)  NOT NULL,
    zone_name     VARCHAR(60)  NOT NULL,
    floor_level   SMALLINT     NOT NULL DEFAULT 1,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT fk_zone_lot FOREIGN KEY (lot_id)
        REFERENCES parking_lot (lot_id) ON DELETE CASCADE,
    -- 구역 코드는 주차장 안에서만 유일하면 된다. 전역 유일로 걸면
    -- 두 번째 주차장에 'B1' 구역을 만들 수 없다.
    CONSTRAINT uk_zone_code UNIQUE (lot_id, zone_code)
);

CREATE TABLE parking_spot (
    spot_id       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    zone_id       BIGINT       NOT NULL,
    spot_code     VARCHAR(20)  NOT NULL,
    spot_type     spot_type    NOT NULL DEFAULT 'NORMAL',
    usable        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT fk_spot_zone FOREIGN KEY (zone_id)
        REFERENCES parking_zone (zone_id) ON DELETE CASCADE,
    CONSTRAINT uk_spot_code UNIQUE (zone_id, spot_code)
);

COMMENT ON TABLE parking_spot IS
    '주차면. 2장에서는 통계용으로만 쓰고, 점유 판정은 4장에서 다룬다.';

-- ---------------------------------------------------------------------------
-- 요금 정책 · 할인 정책
-- ---------------------------------------------------------------------------
CREATE TABLE fee_policy (
    policy_id     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lot_id        BIGINT       NOT NULL,
    policy_name   VARCHAR(60)  NOT NULL,
    base_minutes  INTEGER      NOT NULL,
    base_fee      INTEGER      NOT NULL,
    unit_minutes  INTEGER      NOT NULL,
    unit_fee      INTEGER      NOT NULL,
    daily_cap     INTEGER      NOT NULL DEFAULT 0,
    free_minutes  INTEGER      NOT NULL DEFAULT 0,
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT fk_fee_lot FOREIGN KEY (lot_id)
        REFERENCES parking_lot (lot_id) ON DELETE CASCADE,
    CONSTRAINT ck_fee_minutes CHECK (base_minutes >= 0 AND unit_minutes > 0),
    CONSTRAINT ck_fee_amount
        CHECK (base_fee >= 0 AND unit_fee >= 0 AND daily_cap >= 0
               AND free_minutes >= 0)
);

-- 한 주차장에 활성 정책은 하나만 둔다. 둘이 되면 어느 쪽으로 계산했는지
-- 영수증만 보고는 설명할 수 없다. 부분 유일 인덱스로 '활성인 행끼리만'
-- 유일하게 만든다.
CREATE UNIQUE INDEX uk_fee_policy_active
    ON fee_policy (lot_id) WHERE active;

CREATE TABLE discount_policy (
    discount_id   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lot_id        BIGINT        NOT NULL,
    discount_code VARCHAR(20)   NOT NULL,
    discount_name VARCHAR(60)   NOT NULL,
    kind          discount_kind NOT NULL,
    value         INTEGER       NOT NULL,
    active        BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT fk_discount_lot FOREIGN KEY (lot_id)
        REFERENCES parking_lot (lot_id) ON DELETE CASCADE,
    CONSTRAINT uk_discount_code UNIQUE (lot_id, discount_code),
    CONSTRAINT ck_discount_value CHECK (value >= 0),
    -- 정률 할인은 100%를 넘을 수 없다. 넘으면 음수 금액이 나온다.
    CONSTRAINT ck_discount_rate
        CHECK (kind <> 'RATE' OR value <= 100)
);

-- ---------------------------------------------------------------------------
-- 정기권
-- ---------------------------------------------------------------------------
CREATE TABLE season_pass (
    pass_id       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lot_id        BIGINT       NOT NULL,
    plate_number  VARCHAR(20)  NOT NULL,
    holder_name   VARCHAR(50),
    starts_on     DATE         NOT NULL,
    ends_on       DATE         NOT NULL,
    status        pass_status  NOT NULL DEFAULT 'ACTIVE',
    price         INTEGER      NOT NULL DEFAULT 0,
    memo          VARCHAR(200),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT fk_pass_lot FOREIGN KEY (lot_id)
        REFERENCES parking_lot (lot_id) ON DELETE CASCADE,
    CONSTRAINT ck_pass_period CHECK (ends_on >= starts_on),
    CONSTRAINT ck_pass_price CHECK (price >= 0)
);

-- 같은 차량의 정기권 기간이 겹치지 않게 한다.
--
-- 유일 제약으로는 이 규칙을 표현할 수 없다. '3월 1일~3월 31일'과
-- '3월 15일~4월 15일'은 서로 다른 행이지만 겹친다. 배타 제약(EXCLUDE)은
-- 두 행의 값을 연산자로 비교해 조건이 참이면 거부한다. 여기서는 주차장과
-- 차량번호가 같고(=) 기간이 겹치면(&&) 거부한다.
--
-- daterange 의 '[]' 는 양 끝을 포함한다는 뜻이다. 이것을 빼면 기본값이
-- '[)' 가 되어 3월 31일에 끝나는 정기권과 3월 31일에 시작하는 정기권이
-- 겹치지 않는 것으로 판정된다.
ALTER TABLE season_pass
    ADD CONSTRAINT ex_pass_overlap
    EXCLUDE USING gist (
        lot_id WITH =,
        plate_number WITH =,
        daterange(starts_on, ends_on, '[]') WITH &&
    ) WHERE (status = 'ACTIVE');

CREATE INDEX idx_pass_plate ON season_pass (plate_number, status);

-- ---------------------------------------------------------------------------
-- 주차 세션 : 입차에서 출차까지 한 건
-- ---------------------------------------------------------------------------
CREATE TABLE parking_session (
    session_id      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lot_id          BIGINT         NOT NULL,
    plate_number    VARCHAR(20)    NOT NULL,
    vehicle_id      BIGINT,
    entry_at        TIMESTAMPTZ    NOT NULL,
    exit_at         TIMESTAMPTZ,
    status          session_status NOT NULL DEFAULT 'OPEN',
    parked_minutes  INTEGER,
    gross_amount    INTEGER        NOT NULL DEFAULT 0,
    discount_amount INTEGER        NOT NULL DEFAULT 0,
    final_amount    INTEGER        NOT NULL DEFAULT 0,
    payment_status  payment_status NOT NULL DEFAULT 'UNPAID',
    pass_id         BIGINT,
    entry_log_id    BIGINT,
    exit_log_id     BIGINT,
    plate_corrected BOOLEAN        NOT NULL DEFAULT FALSE,
    memo            VARCHAR(200),
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT fk_session_lot FOREIGN KEY (lot_id)
        REFERENCES parking_lot (lot_id) ON DELETE CASCADE,
    CONSTRAINT fk_session_vehicle FOREIGN KEY (vehicle_id)
        REFERENCES vehicle (vehicle_id) ON DELETE SET NULL,
    CONSTRAINT fk_session_pass FOREIGN KEY (pass_id)
        REFERENCES season_pass (pass_id) ON DELETE SET NULL,

    -- 출차가 입차보다 빠를 수는 없다. 카메라 서버의 시계가 틀어지면
    -- 실제로 이런 값이 들어온다. 애플리케이션에서 막아도 배치나 수동
    -- 보정 스크립트가 직접 UPDATE 하면 그대로 들어가므로 여기서도 막는다.
    CONSTRAINT ck_session_time CHECK (exit_at IS NULL OR exit_at >= entry_at),

    -- 열린 세션에는 출차 시각과 금액이 있을 수 없다.
    CONSTRAINT ck_session_open_state
        CHECK (status <> 'OPEN' OR (exit_at IS NULL AND final_amount = 0)),
    -- 닫힌 세션에는 반드시 출차 시각이 있어야 한다.
    CONSTRAINT ck_session_closed_state
        CHECK (status <> 'CLOSED' OR exit_at IS NOT NULL),
    CONSTRAINT ck_session_amount
        CHECK (gross_amount >= 0 AND discount_amount >= 0 AND final_amount >= 0
               AND discount_amount <= gross_amount)
);

COMMENT ON TABLE parking_session IS '입차부터 출차·정산까지의 주차 한 건';
COMMENT ON COLUMN parking_session.plate_corrected IS
    '관리자가 차량번호를 손으로 고쳤는지 여부';

-- 같은 주차장에 같은 차량의 '열린 세션'은 하나뿐이다.
--
-- 이것이 중복 입차를 막는 핵심 장치다. 일반 유일 제약으로 걸면 지난주에
-- 이미 출차한 세션까지 걸려 같은 차가 두 번 다시 못 들어온다. WHERE 절을
-- 붙인 부분 유일 인덱스는 status 가 'OPEN' 인 행만 유일성을 따지므로,
-- 닫힌 세션은 얼마든지 쌓여도 된다.
CREATE UNIQUE INDEX uk_session_open_plate
    ON parking_session (lot_id, plate_number) WHERE status = 'OPEN';

-- 미정산 내역 조회용 부분 인덱스. 정산 담당자 화면은 UNPAID 인 CLOSED
-- 세션만 본다. 전체 세션의 1% 미만이므로 부분 인덱스가 훨씬 작고 빠르다.
CREATE INDEX idx_session_unpaid
    ON parking_session (lot_id, exit_at DESC)
    WHERE status = 'CLOSED' AND payment_status = 'UNPAID';

CREATE INDEX idx_session_plate_time
    ON parking_session (plate_number, entry_at DESC);
CREATE INDEX idx_session_entry_at ON parking_session (entry_at DESC);

-- ---------------------------------------------------------------------------
-- 결제 내역
-- ---------------------------------------------------------------------------
CREATE TABLE payment (
    payment_id    BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    session_id    BIGINT         NOT NULL,
    amount        INTEGER        NOT NULL,
    method        payment_method NOT NULL,
    status        payment_status NOT NULL DEFAULT 'PAID',
    approval_no   VARCHAR(40),
    paid_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    operator_id   BIGINT,
    memo          VARCHAR(200),
    created_at    TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT fk_payment_session FOREIGN KEY (session_id)
        REFERENCES parking_session (session_id) ON DELETE CASCADE,
    CONSTRAINT fk_payment_operator FOREIGN KEY (operator_id)
        REFERENCES app_user (user_id) ON DELETE SET NULL,
    CONSTRAINT ck_payment_amount CHECK (amount >= 0)
);

-- 한 세션에 성공한 결제는 하나뿐이다. 실패 기록은 여러 건 남아도 된다.
CREATE UNIQUE INDEX uk_payment_paid_session
    ON payment (session_id) WHERE status = 'PAID';

CREATE INDEX idx_payment_paid_at ON payment (paid_at DESC);

-- ---------------------------------------------------------------------------
-- AI 인식 로그
-- ---------------------------------------------------------------------------
CREATE TABLE recognition_log (
    log_id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lot_id             BIGINT,
    plate_number       VARCHAR(20),
    raw_text           VARCHAR(50),
    camera_id          VARCHAR(30)   NOT NULL,
    event_type         VARCHAR(10)   NOT NULL,
    detect_confidence  NUMERIC(5, 4) NOT NULL,
    ocr_confidence     NUMERIC(5, 4) NOT NULL,
    score              NUMERIC(5, 4) NOT NULL DEFAULT 0,
    decision           decision_code NOT NULL,
    reason             VARCHAR(200),
    image_path         VARCHAR(300),
    elapsed_ms         NUMERIC(8, 2),
    session_id         BIGINT,
    recognized_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT fk_log_session FOREIGN KEY (session_id)
        REFERENCES parking_session (session_id) ON DELETE SET NULL,
    CONSTRAINT ck_log_event CHECK (event_type IN ('ENTRY', 'EXIT')),
    CONSTRAINT ck_log_detect_conf
        CHECK (detect_confidence >= 0 AND detect_confidence <= 1),
    CONSTRAINT ck_log_ocr_conf
        CHECK (ocr_confidence >= 0 AND ocr_confidence <= 1)
);

CREATE INDEX idx_log_plate_time
    ON recognition_log (plate_number, recognized_at DESC);
-- 확인이 필요한 건만 빠르게 찾는 부분 인덱스
CREATE INDEX idx_log_decision
    ON recognition_log (recognized_at DESC) WHERE decision <> 'AUTO';

-- ---------------------------------------------------------------------------
-- updated_at 자동 갱신
-- ---------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION set_updated_at() RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at := now();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_vehicle_updated BEFORE UPDATE ON vehicle
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_session_updated BEFORE UPDATE ON parking_session
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_fee_policy_updated BEFORE UPDATE ON fee_policy
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_season_pass_updated BEFORE UPDATE ON season_pass
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
