-- =====================================================================
-- 전기차 충전 구역 장기 점유 관리 — 스키마
-- PostgreSQL 16
--
-- 이 스키마의 설계 의도는 두 가지다.
--
-- 1) 충전기가 알려 주는 사실과 카메라가 알려 주는 사실을 서로 다른
--    테이블에 둔다. charge_session 은 충전기에서 오고, vehicle_sighting
--    은 카메라에서 온다. 두 출처를 한 테이블에 섞으면, 한쪽이 없을 때
--    행을 만들 수 없게 되어 "모른다"를 기록할 자리가 사라진다.
--
-- 2) 업무 규칙을 애플리케이션에만 맡기지 않는다. 같은 충전기에 세션이
--    두 개 열리는 일, 예약 시간이 겹치는 일은 DB 가 거부한다. 서버를
--    여러 대로 늘리면 애플리케이션 잠금은 소용이 없기 때문이다.
-- =====================================================================

-- 예약 시간 겹침을 막는 배타 제약에 필요하다. gist 인덱스에서 정수
-- 컬럼과 범위 컬럼을 함께 쓰려면 이 확장이 있어야 한다.
CREATE EXTENSION IF NOT EXISTS btree_gist;

DROP TABLE IF EXISTS overstay_notification CASCADE;
DROP TABLE IF EXISTS overstay_judgement CASCADE;
DROP TABLE IF EXISTS charger_poll_log CASCADE;
DROP TABLE IF EXISTS session_meter CASCADE;
DROP TABLE IF EXISTS vehicle_sighting CASCADE;
DROP TABLE IF EXISTS charge_session CASCADE;
DROP TABLE IF EXISTS reservation CASCADE;
DROP TABLE IF EXISTS ev_vehicle CASCADE;
DROP TABLE IF EXISTS charger CASCADE;
DROP TABLE IF EXISTS station CASCADE;

-- ---------------------------------------------------------------------
-- 충전소
-- ---------------------------------------------------------------------
CREATE TABLE station (
    station_id      BIGSERIAL PRIMARY KEY,
    station_code    VARCHAR(20)  NOT NULL UNIQUE,
    name            VARCHAR(100) NOT NULL,
    address         VARCHAR(200) NOT NULL,
    operator        VARCHAR(60)  NOT NULL,
    open_from       TIME         NOT NULL DEFAULT '00:00',
    open_to         TIME         NOT NULL DEFAULT '24:00'::TIME,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

COMMENT ON TABLE station IS '충전소. 한 주소에 여러 충전기가 모인 단위.';

-- ---------------------------------------------------------------------
-- 충전기 (= 충전 구역 한 면)
--
-- 충전기와 구역을 따로 두지 않았다. 현장에서 한 충전기는 한 면을 쓰고,
-- 두 면을 함께 쓰는 설비는 이 교재 범위에 없다. 나중에 1:N 이 되면
-- bay 테이블을 떼어내야 하므로 bay_code 를 컬럼으로 남겨 두었다.
-- ---------------------------------------------------------------------
CREATE TABLE charger (
    charger_id      BIGSERIAL PRIMARY KEY,
    charger_code    VARCHAR(20)  NOT NULL UNIQUE,
    station_id      BIGINT       NOT NULL REFERENCES station (station_id),
    bay_code        VARCHAR(10)  NOT NULL,
    kind            VARCHAR(10)  NOT NULL,
    power_kw        NUMERIC(6,1) NOT NULL,
    connector       VARCHAR(20)  NOT NULL,
    state           VARCHAR(16)  NOT NULL DEFAULT 'AVAILABLE',
    state_changed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_ok_at      TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_charger_kind  CHECK (kind IN ('FAST', 'SLOW')),
    CONSTRAINT ck_charger_state CHECK (state IN ('AVAILABLE', 'PREPARING',
                                                 'CHARGING', 'FINISHING',
                                                 'FAULTED')),
    CONSTRAINT ck_charger_power CHECK (power_kw > 0),
    CONSTRAINT uk_charger_bay   UNIQUE (station_id, bay_code)
);

COMMENT ON COLUMN charger.last_ok_at IS
    '충전기 응답을 마지막으로 정상 수신한 시각. 장기 점유 UNKNOWN 판정의 근거.';

-- ---------------------------------------------------------------------
-- 등록 전기차
--
-- plate_number 를 정규화된 형태로만 저장한다. 공백과 하이픈이 섞인
-- 원문은 vehicle_sighting.raw_text 에 남긴다. 조회 키와 원문을 한
-- 컬럼에 담으면 같은 차가 두 행으로 들어온다.
-- ---------------------------------------------------------------------
CREATE TABLE ev_vehicle (
    vehicle_id      BIGSERIAL PRIMARY KEY,
    plate_number    VARCHAR(20)  NOT NULL UNIQUE,
    owner_name      VARCHAR(50)  NOT NULL,
    owner_phone     VARCHAR(20),
    model           VARCHAR(60),
    battery_kwh     NUMERIC(6,1),
    connector       VARCHAR(20),
    member_grade    VARCHAR(10)  NOT NULL DEFAULT 'NORMAL',
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_ev_grade   CHECK (member_grade IN ('NORMAL', 'MEMBER', 'STAFF')),
    CONSTRAINT ck_ev_battery CHECK (battery_kwh IS NULL OR battery_kwh > 0)
);

-- ---------------------------------------------------------------------
-- 충전 예약
--
-- 겹침 금지를 배타 제약으로 건다. 애플리케이션에서 "겹치는 예약이 있나"
-- 를 조회한 뒤 insert 하는 방식은 동시에 두 요청이 들어오면 둘 다
-- 통과한다. 조회와 삽입 사이에 다른 트랜잭션이 끼어들 틈이 있기
-- 때문이다. 제약을 걸어 두면 뒤에 온 쪽이 DB 에서 거부된다.
-- ---------------------------------------------------------------------
CREATE TABLE reservation (
    reservation_id  BIGSERIAL PRIMARY KEY,
    charger_id      BIGINT       NOT NULL REFERENCES charger (charger_id),
    vehicle_id      BIGINT       NOT NULL REFERENCES ev_vehicle (vehicle_id),
    reserved_from   TIMESTAMPTZ  NOT NULL,
    reserved_to     TIMESTAMPTZ  NOT NULL,
    status          VARCHAR(16)  NOT NULL DEFAULT 'RESERVED',
    arrived_at      TIMESTAMPTZ,
    cancelled_at    TIMESTAMPTZ,
    cancel_reason   VARCHAR(100),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_res_status CHECK (status IN ('RESERVED', 'CONFIRMED',
                                               'ARRIVED', 'CANCELLED',
                                               'NO_SHOW', 'CLOSED')),
    CONSTRAINT ck_res_range  CHECK (reserved_to > reserved_from),
    -- 예약은 최대 4시간까지만 받는다. 종일 예약으로 충전기를 묶는 것을 막는다.
    CONSTRAINT ck_res_span   CHECK (reserved_to - reserved_from
                                    <= INTERVAL '4 hours'),
    -- 같은 충전기의 살아 있는 예약끼리 시간이 겹치면 거부한다.
    CONSTRAINT ex_reservation_overlap EXCLUDE USING gist (
        charger_id WITH =,
        tstzrange(reserved_from, reserved_to) WITH &&
    ) WHERE (status IN ('RESERVED', 'CONFIRMED'))
);

CREATE INDEX ix_res_charger_from ON reservation (charger_id, reserved_from DESC);
CREATE INDEX ix_res_vehicle      ON reservation (vehicle_id, reserved_from DESC);

-- ---------------------------------------------------------------------
-- 충전 세션
--
-- started_at 은 전류가 흐른 시각, ended_at 은 전류가 멈춘 시각이다.
-- unplugged_at 은 커넥터를 뽑은 시각이고, 이 값이 ended_at 보다 한참
-- 늦으면 그 차이가 바로 장기 점유다. 세 시각을 한 컬럼으로 합치려는
-- 유혹을 참아야 한다.
-- ---------------------------------------------------------------------
CREATE TABLE charge_session (
    session_id      BIGSERIAL PRIMARY KEY,
    session_code    VARCHAR(30)  NOT NULL UNIQUE,
    charger_id      BIGINT       NOT NULL REFERENCES charger (charger_id),
    vehicle_id      BIGINT       REFERENCES ev_vehicle (vehicle_id),
    reservation_id  BIGINT       REFERENCES reservation (reservation_id),
    plate_number    VARCHAR(20),
    status          VARCHAR(16)  NOT NULL DEFAULT 'PREPARING',
    opened_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    started_at      TIMESTAMPTZ,
    ended_at        TIMESTAMPTZ,
    unplugged_at    TIMESTAMPTZ,
    energy_wh       INTEGER      NOT NULL DEFAULT 0,
    soc_percent     SMALLINT,
    end_reason      VARCHAR(20),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_sess_status CHECK (status IN ('PREPARING', 'CHARGING',
                                                'FINISHING', 'CLOSED',
                                                'ERROR', 'UNKNOWN')),
    -- 종료가 시작보다 앞설 수 없다. 충전기 시계가 뒤로 틀어지면 들어온다.
    CONSTRAINT ck_sess_order  CHECK (ended_at IS NULL
                                     OR started_at IS NULL
                                     OR ended_at >= started_at),
    -- 커넥터 분리는 전류 차단보다 앞설 수 없다.
    CONSTRAINT ck_sess_unplug CHECK (unplugged_at IS NULL
                                     OR ended_at IS NULL
                                     OR unplugged_at >= ended_at),
    -- 충전량은 음수가 될 수 없다. 적산계가 교체되면 음수 차이가 나온다.
    CONSTRAINT ck_sess_energy CHECK (energy_wh >= 0),
    CONSTRAINT ck_sess_soc    CHECK (soc_percent IS NULL
                                     OR soc_percent BETWEEN 0 AND 100)
);

-- 한 충전기에 살아 있는 세션은 하나뿐이다.
-- 부분 유일 인덱스를 쓰면 닫힌 세션은 몇 개든 쌓을 수 있다.
CREATE UNIQUE INDEX uk_session_active
    ON charge_session (charger_id)
    WHERE status IN ('PREPARING', 'CHARGING', 'FINISHING');

CREATE INDEX ix_sess_charger_opened ON charge_session (charger_id, opened_at DESC);
CREATE INDEX ix_sess_plate          ON charge_session (plate_number, opened_at DESC);
CREATE INDEX ix_sess_ended          ON charge_session (ended_at)
    WHERE ended_at IS NOT NULL AND unplugged_at IS NULL;

-- ---------------------------------------------------------------------
-- 충전량 샘플
--
-- 세션의 적산값만 들고 있으면 "언제부터 전류가 0 이었나"를 알 수 없다.
-- 폴링할 때마다 한 행을 남겨 두면 충전이 사실상 끝난 시점을 나중에
-- 역산할 수 있다. 충전기가 FINISHING 보고를 빼먹을 때 쓰는 보험이다.
-- ---------------------------------------------------------------------
CREATE TABLE session_meter (
    meter_id        BIGSERIAL PRIMARY KEY,
    session_id      BIGINT       NOT NULL REFERENCES charge_session (session_id)
                                 ON DELETE CASCADE,
    sampled_at      TIMESTAMPTZ  NOT NULL,
    energy_wh       INTEGER      NOT NULL,
    current_a       NUMERIC(6,1) NOT NULL DEFAULT 0,
    soc_percent     SMALLINT,
    CONSTRAINT ck_meter_energy  CHECK (energy_wh >= 0),
    CONSTRAINT ck_meter_current CHECK (current_a >= 0),
    CONSTRAINT uk_meter_sample  UNIQUE (session_id, sampled_at)
);

CREATE INDEX ix_meter_session ON session_meter (session_id, sampled_at DESC);

-- ---------------------------------------------------------------------
-- 차량 관측 (카메라)
--
-- 충전기와 완전히 독립된 테이블이다. 세션이 없어도 행이 들어온다.
-- 예약도 없고 충전도 안 하면서 구역에 서 있는 차가 바로 그런 경우다.
-- ---------------------------------------------------------------------
CREATE TABLE vehicle_sighting (
    sighting_id     BIGSERIAL PRIMARY KEY,
    charger_id      BIGINT       NOT NULL REFERENCES charger (charger_id),
    seen_at         TIMESTAMPTZ  NOT NULL,
    plate_number    VARCHAR(20),
    raw_text        VARCHAR(40),
    vehicle_id      BIGINT       REFERENCES ev_vehicle (vehicle_id),
    detect_conf     NUMERIC(4,3),
    ocr_conf        NUMERIC(4,3),
    cable_hint      VARCHAR(12)  NOT NULL DEFAULT 'UNSURE',
    decision        VARCHAR(10)  NOT NULL DEFAULT 'REVIEW',
    image_path      VARCHAR(200),
    CONSTRAINT ck_sight_conf CHECK (
        (detect_conf IS NULL OR detect_conf BETWEEN 0 AND 1)
        AND (ocr_conf IS NULL OR ocr_conf BETWEEN 0 AND 1)),
    CONSTRAINT ck_sight_cable CHECK (cable_hint IN ('LINKED', 'UNLINKED',
                                                    'UNSURE')),
    CONSTRAINT ck_sight_decision CHECK (decision IN ('AUTO', 'REVIEW', 'RETAKE'))
);

COMMENT ON COLUMN vehicle_sighting.cable_hint IS
    '영상으로 추정한 케이블 연결 보조 지표. 단독 판단 근거로 쓰지 않는다.';

CREATE INDEX ix_sight_charger_seen ON vehicle_sighting (charger_id, seen_at DESC);
CREATE INDEX ix_sight_plate        ON vehicle_sighting (plate_number, seen_at DESC);

-- ---------------------------------------------------------------------
-- 충전기 폴링 로그
--
-- 성공뿐 아니라 실패도 남긴다. 실패 기록이 없으면 "그때 통신이
-- 끊겼었다"를 증명할 수 없고, UNKNOWN 판정의 근거가 사라진다.
-- ---------------------------------------------------------------------
CREATE TABLE charger_poll_log (
    poll_id         BIGSERIAL PRIMARY KEY,
    charger_id      BIGINT       NOT NULL REFERENCES charger (charger_id),
    polled_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    outcome         VARCHAR(12)  NOT NULL,
    reported_state  VARCHAR(16),
    latency_ms      INTEGER,
    retry_count     SMALLINT     NOT NULL DEFAULT 0,
    error_detail    VARCHAR(200),
    CONSTRAINT ck_poll_outcome CHECK (outcome IN ('OK', 'TIMEOUT', 'REJECTED',
                                                  'UNAVAILABLE')),
    CONSTRAINT ck_poll_latency CHECK (latency_ms IS NULL OR latency_ms >= 0)
);

CREATE INDEX ix_poll_charger ON charger_poll_log (charger_id, polled_at DESC);

-- ---------------------------------------------------------------------
-- 장기 점유 판정 이력
--
-- 판정은 바뀐다. GRACE 였다가 CANDIDATE 가 되고, 관리자가 확인하면
-- CONFIRMED 가 된다. 세션에 현재 판정만 들고 있으면 "왜 그때는 후보가
-- 아니었나"에 답할 수 없다. 그래서 판정마다 한 행을 쌓는다.
-- ---------------------------------------------------------------------
CREATE TABLE overstay_judgement (
    judgement_id    BIGSERIAL PRIMARY KEY,
    session_id      BIGINT       REFERENCES charge_session (session_id),
    charger_id      BIGINT       NOT NULL REFERENCES charger (charger_id),
    judged_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    verdict         VARCHAR(12)  NOT NULL,
    charge_ended_at TIMESTAMPTZ,
    last_seen_at    TIMESTAMPTZ,
    dwell_minutes   INTEGER      NOT NULL DEFAULT 0,
    grace_minutes   INTEGER      NOT NULL,
    over_minutes    INTEGER      NOT NULL DEFAULT 0,
    data_gap_sec    INTEGER      NOT NULL DEFAULT 0,
    fee_amount      INTEGER      NOT NULL DEFAULT 0,
    reason          VARCHAR(200) NOT NULL,
    CONSTRAINT ck_judge_verdict CHECK (verdict IN ('NONE', 'GRACE', 'CANDIDATE',
                                                   'CONFIRMED', 'UNKNOWN')),
    CONSTRAINT ck_judge_minutes CHECK (dwell_minutes >= 0
                                       AND grace_minutes >= 0
                                       AND over_minutes >= 0),
    -- 금액은 정수(원)이고 10원 단위로만 떨어진다. 판정기와 DB 가 함께 막는다.
    CONSTRAINT ck_judge_fee     CHECK (fee_amount >= 0 AND fee_amount % 10 = 0),
    -- 확정이 아니면 금액을 청구하지 않는다는 규칙을 DB 에도 건다.
    CONSTRAINT ck_judge_billable CHECK (
        verdict = 'CONFIRMED' OR verdict = 'CANDIDATE' OR fee_amount = 0)
);

CREATE INDEX ix_judge_charger ON overstay_judgement (charger_id, judged_at DESC);
CREATE INDEX ix_judge_verdict ON overstay_judgement (verdict, judged_at DESC);

-- ---------------------------------------------------------------------
-- 장기 점유 알림
--
-- 같은 세션에 같은 단계의 알림을 두 번 보내지 않는다. 폴링이 1분마다
-- 돌므로, 막지 않으면 초과 상태가 유지되는 동안 분당 한 통씩 나간다.
-- ---------------------------------------------------------------------
CREATE TABLE overstay_notification (
    notification_id BIGSERIAL PRIMARY KEY,
    judgement_id    BIGINT       NOT NULL REFERENCES overstay_judgement
                                 (judgement_id),
    session_id      BIGINT       REFERENCES charge_session (session_id),
    stage           VARCHAR(12)  NOT NULL,
    channel         VARCHAR(12)  NOT NULL,
    target          VARCHAR(60)  NOT NULL,
    sent_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    acked_at        TIMESTAMPTZ,
    acked_by        VARCHAR(40),
    CONSTRAINT ck_noti_stage   CHECK (stage IN ('FIRST', 'SECOND', 'FINAL')),
    CONSTRAINT ck_noti_channel CHECK (channel IN ('SMS', 'PUSH', 'DASHBOARD')),
    CONSTRAINT ck_noti_ack     CHECK (acked_at IS NULL OR acked_at >= sent_at),
    CONSTRAINT uk_noti_once    UNIQUE (session_id, stage)
);

CREATE INDEX ix_noti_pending ON overstay_notification (sent_at DESC)
    WHERE acked_at IS NULL;
