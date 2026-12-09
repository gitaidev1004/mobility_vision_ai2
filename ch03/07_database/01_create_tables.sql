-- ---------------------------------------------------------------------------
-- 3장 : 아파트 방문 차량 예약 및 입주민 주차 관리 스키마
-- 실행: psql -U parking -d visit_db -f 07_database/01_create_tables.sql
--
-- 설계 원칙
--  1) 모든 시각은 timestamptz 로 저장한다.
--  2) 업무 규칙 중 '데이터가 깨지면 되돌릴 수 없는 것'은 DB 제약으로도 건다.
--     - 같은 세대·같은 차량의 살아 있는 예약은 기간이 겹칠 수 없다(배타 제약)
--     - 사용 중인 입주민 차량번호는 단지 전체에서 유일해야 한다(부분 유일 인덱스)
--  3) 감사 로그는 수정·삭제하지 않는다. 권한으로 막는다.
-- ---------------------------------------------------------------------------

-- 기간이 겹치는지를 인덱스로 검사하려면 GiST 가 필요하고, 그 인덱스에
-- 'household_id = 같은 값' 같은 등호 조건을 함께 넣으려면 btree_gist 가
-- 있어야 한다. 기본 설치에는 없으므로 확장을 먼저 켠다.
CREATE EXTENSION IF NOT EXISTS btree_gist;

-- 실습 환경 전용. 의존 순서의 역순으로 지운다.
DROP TABLE IF EXISTS visit_audit_log CASCADE;
DROP TABLE IF EXISTS visit_alert CASCADE;
DROP TABLE IF EXISTS visit_reservation CASCADE;
DROP TABLE IF EXISTS resident_vehicle CASCADE;
DROP TABLE IF EXISTS app_user CASCADE;
DROP TABLE IF EXISTS household CASCADE;

-- ---------------------------------------------------------------------------
-- 세대
-- ---------------------------------------------------------------------------
CREATE TABLE household (
    household_id   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    building_no    VARCHAR(10)  NOT NULL,
    unit_no        VARCHAR(10)  NOT NULL,
    parking_quota  INTEGER      NOT NULL DEFAULT 2,
    visit_quota    INTEGER      NOT NULL DEFAULT 0,
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_household UNIQUE (building_no, unit_no),
    CONSTRAINT ck_household_quota CHECK (parking_quota BETWEEN 0 AND 10),
    CONSTRAINT ck_household_visit_quota CHECK (visit_quota >= 0)
);

COMMENT ON TABLE  household IS '세대(동·호수) 정보';
COMMENT ON COLUMN household.parking_quota IS '세대에 배정된 주차 대수. 차량 등록 상한';

-- ---------------------------------------------------------------------------
-- 사용자
-- ---------------------------------------------------------------------------
CREATE TABLE app_user (
    user_id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    login_id       VARCHAR(50)  NOT NULL,
    password_hash  VARCHAR(100) NOT NULL,
    user_name      VARCHAR(50)  NOT NULL,
    phone_number   VARCHAR(20),
    role           VARCHAR(20)  NOT NULL DEFAULT 'RESIDENT',
    household_id   BIGINT,
    enabled        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_app_user_login UNIQUE (login_id),
    CONSTRAINT fk_app_user_household FOREIGN KEY (household_id)
        REFERENCES household (household_id) ON DELETE SET NULL,
    CONSTRAINT ck_app_user_role CHECK (role IN ('RESIDENT', 'STAFF', 'ADMIN')),
    -- 입주민에게는 세대가 반드시 있어야 하고, 관리사무소 계정에는 없어야 한다.
    -- 이 한 줄이 '세대 없는 입주민'이라는 유령 데이터를 원천에서 막는다.
    CONSTRAINT ck_app_user_household CHECK (
        (role = 'RESIDENT' AND household_id IS NOT NULL)
        OR (role <> 'RESIDENT' AND household_id IS NULL)),
    CONSTRAINT ck_app_user_phone
        CHECK (phone_number IS NULL OR phone_number ~ '^[0-9-]{9,20}$')
);

COMMENT ON COLUMN app_user.password_hash IS 'BCrypt 해시. 평문은 저장하지 않는다';

-- ---------------------------------------------------------------------------
-- 입주민 등록 차량
-- ---------------------------------------------------------------------------
CREATE TABLE resident_vehicle (
    vehicle_id    BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    household_id  BIGINT       NOT NULL,
    owner_id      BIGINT       NOT NULL,
    plate_number  VARCHAR(20)  NOT NULL,
    usage_type    VARCHAR(20)  NOT NULL DEFAULT 'PRIVATE',
    model_name    VARCHAR(50),
    color         VARCHAR(20),
    status        VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    removed_at    TIMESTAMPTZ,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT fk_vehicle_household FOREIGN KEY (household_id)
        REFERENCES household (household_id) ON DELETE CASCADE,
    CONSTRAINT fk_vehicle_owner FOREIGN KEY (owner_id)
        REFERENCES app_user (user_id) ON DELETE CASCADE,
    CONSTRAINT ck_vehicle_status CHECK (status IN ('ACTIVE', 'REMOVED', 'BLOCKED')),
    -- 정규화된 차량번호만 저장한다. 공백이나 하이픈이 섞인 값이 들어오면
    -- 입차 대조가 문자열 비교로 끝나지 않는다.
    CONSTRAINT ck_vehicle_plate_format
        CHECK (plate_number ~ '^[0-9]{2,3}[가-힣][0-9]{4}$'
               OR plate_number ~ '^[가-힣]{2}[0-9]{2}[가-힣][0-9]{4}$'),
    -- 해제한 차량에는 해제 시각이 있어야 한다.
    CONSTRAINT ck_vehicle_removed
        CHECK ((status = 'REMOVED') = (removed_at IS NOT NULL))
);

-- 사용 중인 번호만 유일하게 만든다. 그냥 UNIQUE 를 걸면 이사 간 세대가
-- 쓰던 번호를 새 입주민이 다시 등록할 수 없다. WHERE 절이 붙은 부분
-- 유일 인덱스는 조건에 맞는 행끼리만 중복을 막는다.
CREATE UNIQUE INDEX uk_resident_vehicle
    ON resident_vehicle (plate_number) WHERE status = 'ACTIVE';

CREATE INDEX ix_vehicle_household ON resident_vehicle (household_id, status);

-- ---------------------------------------------------------------------------
-- 방문 차량 예약
-- ---------------------------------------------------------------------------
CREATE TABLE visit_reservation (
    visit_id       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    household_id   BIGINT       NOT NULL,
    requested_by   BIGINT       NOT NULL,
    plate_number   VARCHAR(20)  NOT NULL,
    visitor_name   VARCHAR(50),
    purpose        VARCHAR(100),
    visit_from     TIMESTAMPTZ  NOT NULL,
    visit_to       TIMESTAMPTZ  NOT NULL,
    status         VARCHAR(20)  NOT NULL DEFAULT 'REQUESTED',
    approved_by    BIGINT,
    approved_at    TIMESTAMPTZ,
    reject_reason  VARCHAR(200),
    entered_at     TIMESTAMPTZ,
    exited_at      TIMESTAMPTZ,
    entry_verdict  VARCHAR(20),
    version        BIGINT       NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT fk_visit_household FOREIGN KEY (household_id)
        REFERENCES household (household_id) ON DELETE CASCADE,
    CONSTRAINT fk_visit_requester FOREIGN KEY (requested_by)
        REFERENCES app_user (user_id) ON DELETE RESTRICT,
    CONSTRAINT fk_visit_approver FOREIGN KEY (approved_by)
        REFERENCES app_user (user_id) ON DELETE SET NULL,
    CONSTRAINT ck_visit_status CHECK (status IN
        ('REQUESTED', 'APPROVED', 'REJECTED', 'CANCELLED',
         'ENTERED', 'COMPLETED', 'EXPIRED')),
    CONSTRAINT ck_visit_plate_format
        CHECK (plate_number ~ '^[0-9]{2,3}[가-힣][0-9]{4}$'
               OR plate_number ~ '^[가-힣]{2}[0-9]{2}[가-힣][0-9]{4}$'),
    -- 종료가 시작보다 뒤여야 한다. 화면과 서비스에서 이미 막지만,
    -- 배치나 수동 SQL 로 들어오는 길이 늘 남아 있다.
    CONSTRAINT ck_visit_window CHECK (visit_to > visit_from),
    -- 승인 시각은 승인·반려 상태에서만 있을 수 있다. 취소된 예약에
    -- 승인 시각이 남아 있으면 '승인 뒤 취소'인지 '승인 기록이 잘못
    -- 남은 것'인지 구분할 수 없다.
    CONSTRAINT ck_visit_approved_at
        CHECK (approved_at IS NULL OR status IN
               ('APPROVED', 'REJECTED', 'ENTERED', 'COMPLETED', 'EXPIRED')),
    CONSTRAINT ck_visit_reject_reason
        CHECK (status <> 'REJECTED' OR reject_reason IS NOT NULL),
    CONSTRAINT ck_visit_exit_after_entry
        CHECK (exited_at IS NULL OR entered_at IS NULL OR exited_at >= entered_at),
    -- 같은 세대에 같은 차량번호로 살아 있는 예약의 기간이 겹치면 안 된다.
    -- && 는 '두 기간이 겹친다'는 연산자이고, tstzrange(a, b) 는 기본이
    -- 반열린 구간 [a, b) 이라 앞 예약의 종료와 뒤 예약의 시작이 같은
    -- 시각인 경우는 겹치지 않는 것으로 본다. 오전 손님이 나가는 시각에
    -- 오후 손님이 들어오는 일정이 막히지 않는다.
    CONSTRAINT ex_visit_overlap EXCLUDE USING gist (
        household_id WITH =,
        plate_number WITH =,
        tstzrange(visit_from, visit_to) WITH &&
    ) WHERE (status IN ('REQUESTED', 'APPROVED'))
);

COMMENT ON CONSTRAINT ex_visit_overlap ON visit_reservation IS
    '같은 세대·같은 차량의 살아 있는 예약은 기간이 겹칠 수 없다';

CREATE INDEX ix_visit_household_from
    ON visit_reservation (household_id, visit_from DESC);
CREATE INDEX ix_visit_status_from
    ON visit_reservation (status, visit_from);
-- 입차 대조는 '지금 시각이 구간 안에 들어가는 살아 있는 예약'을 찾는다.
-- 부분 인덱스로 만들면 끝난 예약이 쌓여도 인덱스가 커지지 않는다.
CREATE INDEX ix_visit_active_window
    ON visit_reservation (plate_number, visit_from, visit_to)
    WHERE status IN ('REQUESTED', 'APPROVED');

-- ---------------------------------------------------------------------------
-- 알림 (미등록 차량, 시간 초과, 저신뢰도)
-- ---------------------------------------------------------------------------
CREATE TABLE visit_alert (
    alert_id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    alert_type        VARCHAR(20)  NOT NULL,
    gate_code         VARCHAR(20)  NOT NULL,
    plate_number      VARCHAR(20),
    visit_id          BIGINT,
    detect_confidence NUMERIC(5, 4),
    ocr_confidence    NUMERIC(5, 4),
    message           VARCHAR(200) NOT NULL,
    candidates        VARCHAR(200),
    resolved          BOOLEAN      NOT NULL DEFAULT FALSE,
    resolved_by       BIGINT,
    resolved_at       TIMESTAMPTZ,
    resolve_note      VARCHAR(200),
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT fk_alert_visit FOREIGN KEY (visit_id)
        REFERENCES visit_reservation (visit_id) ON DELETE SET NULL,
    CONSTRAINT fk_alert_resolver FOREIGN KEY (resolved_by)
        REFERENCES app_user (user_id) ON DELETE SET NULL,
    CONSTRAINT ck_alert_type CHECK (alert_type IN
        ('UNREGISTERED', 'OUT_OF_WINDOW', 'OVERSTAY',
         'LOW_CONFIDENCE', 'SIMILAR_PLATE')),
    CONSTRAINT ck_alert_confidence CHECK (
        (detect_confidence IS NULL OR detect_confidence BETWEEN 0 AND 1)
        AND (ocr_confidence IS NULL OR ocr_confidence BETWEEN 0 AND 1)),
    -- 확인 처리한 알림에는 처리자와 처리 시각이 함께 있어야 한다.
    CONSTRAINT ck_alert_resolved CHECK (
        (resolved = FALSE AND resolved_at IS NULL AND resolved_by IS NULL)
        OR (resolved = TRUE AND resolved_at IS NOT NULL AND resolved_by IS NOT NULL))
);

CREATE INDEX ix_alert_open ON visit_alert (alert_type, created_at)
    WHERE resolved = FALSE;

-- ---------------------------------------------------------------------------
-- 감사 로그
-- ---------------------------------------------------------------------------
CREATE TABLE visit_audit_log (
    audit_id      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    action        VARCHAR(30)  NOT NULL,
    target_type   VARCHAR(20)  NOT NULL,
    target_id     BIGINT       NOT NULL,
    actor_id      BIGINT       NOT NULL,
    actor_role    VARCHAR(20)  NOT NULL,
    before_value  VARCHAR(500),
    after_value   VARCHAR(500),
    note          VARCHAR(200),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_audit_action CHECK (action IN
        ('CREATE', 'RESCHEDULE', 'CANCEL', 'APPROVE', 'REJECT',
         'ENTRY', 'EXIT', 'MANUAL_PLATE',
         'VEHICLE_REGISTER', 'VEHICLE_REMOVE')),
    CONSTRAINT ck_audit_target CHECK (target_type IN ('VISIT', 'VEHICLE', 'ALERT'))
);

COMMENT ON TABLE visit_audit_log IS
    '승인·반려·예약 변경 감사 로그. UPDATE 와 DELETE 는 권한으로 막는다';

CREATE INDEX ix_audit_target ON visit_audit_log (target_type, target_id, created_at);
CREATE INDEX ix_audit_actor ON visit_audit_log (actor_id, created_at DESC);

-- 감사 로그는 넣기만 하고 고치거나 지우지 못하게 한다. 애플리케이션 계정이
-- 뚫려도 흔적을 지울 수 없어야 로그가 의미를 가진다.
REVOKE UPDATE, DELETE ON visit_audit_log FROM PUBLIC;
