-- ---------------------------------------------------------------------------
-- 실시간 주차 공간 및 혼잡도 안내 서비스 — 스키마
--   PostgreSQL 16
--   psql -h /tmp -p 5444 -U parking -d occupancy_db -f 01_create_tables.sql
--
-- 설계의 뼈대는 두 줄기다.
--   (1) 주차장 → 층 → 구역 → 주차면 의 정적 계층
--   (2) 스캔 → 면별 판정 → 면 현재 상태 → 상태 변경 이력 의 동적 흐름
-- 둘을 잇는 고리가 parking_slot.slot_id 하나뿐이도록 묶어 두면, 카메라를
-- 바꾸거나 면을 늘려도 집계 질의를 고치지 않아도 된다.
-- ---------------------------------------------------------------------------

DROP TABLE IF EXISTS hourly_demand_stat    CASCADE;
DROP TABLE IF EXISTS floor_congestion_snap CASCADE;
DROP TABLE IF EXISTS occupancy_mismatch    CASCADE;
DROP TABLE IF EXISTS entry_exit_event      CASCADE;
DROP TABLE IF EXISTS occupancy_detection   CASCADE;
DROP TABLE IF EXISTS occupancy_scan        CASCADE;
DROP TABLE IF EXISTS slot_status_history   CASCADE;
DROP TABLE IF EXISTS slot_status           CASCADE;
DROP TABLE IF EXISTS parking_slot          CASCADE;
DROP TABLE IF EXISTS parking_zone          CASCADE;
DROP TABLE IF EXISTS parking_floor         CASCADE;
DROP TABLE IF EXISTS parking_lot           CASCADE;

-- ---------------------------------------------------------------------------
-- 1. 정적 계층 : 주차장 · 층 · 구역 · 주차면
-- ---------------------------------------------------------------------------

CREATE TABLE parking_lot (
    lot_id        BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lot_code      VARCHAR(32)  NOT NULL,
    lot_name      VARCHAR(100) NOT NULL,
    address       VARCHAR(200),
    total_floors  INTEGER      NOT NULL,
    opened_at     DATE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_lot_code UNIQUE (lot_code),
    CONSTRAINT ck_lot_floors CHECK (total_floors BETWEEN 1 AND 20)
);

CREATE TABLE parking_floor (
    floor_id     BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lot_id       BIGINT       NOT NULL REFERENCES parking_lot(lot_id)
                                       ON DELETE CASCADE,
    floor_no     INTEGER      NOT NULL,
    floor_label  VARCHAR(10)  NOT NULL,
    total_slots  INTEGER      NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_floor_no UNIQUE (lot_id, floor_no),
    CONSTRAINT ck_floor_no CHECK (floor_no BETWEEN 1 AND 20)
);

CREATE TABLE parking_zone (
    zone_id     BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    floor_id    BIGINT       NOT NULL REFERENCES parking_floor(floor_id)
                                      ON DELETE CASCADE,
    zone_code   VARCHAR(10)  NOT NULL,
    zone_name   VARCHAR(50)  NOT NULL,
    -- 구역 하나가 카메라 한 대가 보는 범위와 일치한다. 그래야 "3층 B구역
    -- 카메라 장애"가 "그 10면의 상태를 믿을 수 없다"로 곧장 번역된다.
    camera_id   VARCHAR(32)  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_zone_code UNIQUE (floor_id, zone_code),
    CONSTRAINT uk_zone_camera UNIQUE (camera_id)
);

CREATE TABLE parking_slot (
    slot_id      BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lot_id       BIGINT       NOT NULL REFERENCES parking_lot(lot_id)
                                       ON DELETE CASCADE,
    zone_id      BIGINT       NOT NULL REFERENCES parking_zone(zone_id)
                                       ON DELETE CASCADE,
    slot_code    VARCHAR(20)  NOT NULL,
    -- 주차면 종류. 잔여 공간은 종류별로 따로 안내해야 한다. 전체 12면이
    -- 남았어도 장애인 전용이 0면이면 그 이용자에게는 만차다.
    slot_type    VARCHAR(10)  NOT NULL DEFAULT 'NORMAL',
    -- 화면 좌표 네 점. 카메라 시점 때문에 직사각형이 아니므로 다각형으로 둔다.
    -- jsonb 로 두면 점 개수가 늘어도 스키마를 바꾸지 않는다.
    slot_polygon JSONB        NOT NULL,
    -- 바닥 평면 기준 위치. 카메라를 옮겨도 이 값은 바뀌지 않는다.
    ground_x_m   NUMERIC(6,2),
    ground_y_m   NUMERIC(6,2),
    display_order INTEGER     NOT NULL DEFAULT 0,
    active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_slot_type
        CHECK (slot_type IN ('NORMAL', 'DISABLED', 'EV')),
    CONSTRAINT ck_slot_polygon
        CHECK (jsonb_array_length(slot_polygon) >= 3)
);

-- 같은 주차장 안에서 주차면 번호는 유일하다. 번호가 겹치면 안내 화면이
-- 엉뚱한 자리를 가리키고, 그 사고는 데이터가 들어간 뒤에는 되돌리기 어렵다.
CREATE UNIQUE INDEX uk_slot_code ON parking_slot (lot_id, slot_code);
CREATE INDEX idx_slot_zone ON parking_slot (zone_id) WHERE active;

-- ---------------------------------------------------------------------------
-- 2. 동적 흐름 : 스캔 · 면별 판정
-- ---------------------------------------------------------------------------

CREATE TABLE occupancy_scan (
    scan_id       BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lot_id        BIGINT       NOT NULL REFERENCES parking_lot(lot_id)
                                         ON DELETE CASCADE,
    zone_id       BIGINT       NOT NULL REFERENCES parking_zone(zone_id)
                                         ON DELETE CASCADE,
    camera_id     VARCHAR(32)  NOT NULL,
    -- 촬영 시각과 분석 시각을 따로 둔다. 분석이 밀리면 두 값이 벌어지고,
    -- 그 간격이 4.5 (8)에서 보는 불일치의 세 번째 원인이다.
    captured_at   TIMESTAMPTZ  NOT NULL,
    scanned_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    image_path    VARCHAR(200),
    model_name    VARCHAR(50)  NOT NULL DEFAULT 'blob-bgdiff',
    condition_tag VARCHAR(10),
    slot_count     INTEGER     NOT NULL DEFAULT 0,
    occupied_count INTEGER     NOT NULL DEFAULT 0,
    free_count     INTEGER     NOT NULL DEFAULT 0,
    uncertain_count INTEGER    NOT NULL DEFAULT 0,
    elapsed_ms    INTEGER      NOT NULL DEFAULT 0,
    CONSTRAINT ck_scan_counts
        CHECK (occupied_count + free_count + uncertain_count = slot_count),
    CONSTRAINT ck_scan_order CHECK (captured_at <= scanned_at),
    -- 미래 시각 스캔을 거부한다. 카메라의 시계가 틀어지면 '아직 오지 않은'
    -- 스캔이 들어오고, 그 한 건이 최신 상태로 자리를 잡아 이후 정상 스캔을
    -- 전부 과거로 만들어 버린다.
    --
    -- CHECK 안에서 now() 를 쓰는 것은 보통 피한다. 제약이 시점에 따라
    -- 달라지면 덤프를 되살릴 때 과거 행이 거부될 수 있기 때문이다. 다만
    -- 이 제약은 **상한**이므로 안전하다. 오늘 넣은 행은 1년 뒤에도 여전히
    -- now() 보다 과거다. 반대로 하한(now() - interval '1 day')을 걸면
    -- 복원이 통째로 실패한다.
    CONSTRAINT ck_scan_future
        CHECK (scanned_at <= now() + interval '1 minute')
);

CREATE INDEX idx_scan_zone_time ON occupancy_scan (zone_id, captured_at DESC);
CREATE INDEX idx_scan_lot_time  ON occupancy_scan (lot_id, captured_at DESC);

CREATE TABLE occupancy_detection (
    detection_id   BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    scan_id        BIGINT      NOT NULL REFERENCES occupancy_scan(scan_id)
                                        ON DELETE CASCADE,
    slot_id        BIGINT      NOT NULL REFERENCES parking_slot(slot_id)
                                          ON DELETE CASCADE,
    -- 조정 전후를 모두 남긴다. 선 침범으로 0 이 된 면도 원래 얼마나 덮였는지
    -- 알아야 나중에 "왜 비었다고 했나"를 설명할 수 있다.
    raw_ioa        NUMERIC(6,4) NOT NULL,
    ioa            NUMERIC(6,4) NOT NULL,
    state          VARCHAR(12)  NOT NULL,
    straddling     BOOLEAN      NOT NULL DEFAULT FALSE,
    merged         BOOLEAN      NOT NULL DEFAULT FALSE,
    vehicle_box    JSONB,
    detect_conf    NUMERIC(5,4),
    -- 번호판은 점유 판정과 **분리**돼 들어온다. 이 열이 NULL 이어도 state 는
    -- 멀쩡하다. 두 신호를 한 열에 섞지 않는 것이 이 설계의 핵심이다.
    plate_number   VARCHAR(20),
    plate_conf     NUMERIC(5,4),
    CONSTRAINT ck_detection_ioa   CHECK (ioa >= 0 AND ioa <= 1),
    CONSTRAINT ck_detection_raw   CHECK (raw_ioa >= 0 AND raw_ioa <= 1),
    CONSTRAINT ck_detection_state
        CHECK (state IN ('FREE', 'OCCUPIED', 'UNCERTAIN')),
    CONSTRAINT uk_detection_slot UNIQUE (scan_id, slot_id)
);

CREATE INDEX idx_detection_slot ON occupancy_detection (slot_id, detection_id DESC);

-- ---------------------------------------------------------------------------
-- 3. 면 현재 상태와 변경 이력
-- ---------------------------------------------------------------------------

CREATE TABLE slot_status (
    slot_id       BIGINT       PRIMARY KEY REFERENCES parking_slot(slot_id)
                                           ON DELETE CASCADE,
    -- lot_id 와 floor_no 를 여기에 복제해 둔다. 정규화 원칙에는 어긋나지만,
    -- 잔여 공간 집계는 1초에 수십 번 들어오는 질의라 조인 세 번을 아끼는
    -- 값어치가 중복 관리 비용보다 크다. 두 값은 면이 만들어진 뒤 바뀌지 않는다.
    lot_id        BIGINT       NOT NULL REFERENCES parking_lot(lot_id)
                                         ON DELETE CASCADE,
    floor_no      INTEGER      NOT NULL,
    zone_id       BIGINT       NOT NULL REFERENCES parking_zone(zone_id)
                                         ON DELETE CASCADE,
    slot_type     VARCHAR(10)  NOT NULL DEFAULT 'NORMAL',
    state         VARCHAR(12)  NOT NULL DEFAULT 'FREE',
    straddling    BOOLEAN      NOT NULL DEFAULT FALSE,
    since_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    last_scan_id  BIGINT       REFERENCES occupancy_scan(scan_id),
    last_ioa      NUMERIC(6,4),
    plate_number  VARCHAR(20),
    -- 연속 프레임 확정을 서버 재시작 뒤에도 이어 가려면 중간 상태도 저장한다.
    pending_state VARCHAR(12),
    pending_count INTEGER      NOT NULL DEFAULT 0,
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_status_state
        CHECK (state IN ('FREE', 'OCCUPIED', 'UNCERTAIN')),
    CONSTRAINT ck_status_ioa CHECK (last_ioa IS NULL
                                    OR (last_ioa >= 0 AND last_ioa <= 1))
);

-- 잔여 공간 집계는 거의 언제나 "비어 있는 면만" 센다. 부분 인덱스로 만들면
-- 꽉 찬 주차장에서 인덱스가 거의 비어 있어 아주 작고 빠르다.
CREATE INDEX idx_slot_free ON slot_status (lot_id, floor_no) WHERE state = 'FREE';
CREATE INDEX idx_status_zone ON slot_status (zone_id, state);

CREATE TABLE slot_status_history (
    history_id  BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    slot_id     BIGINT       NOT NULL REFERENCES parking_slot(slot_id)
                                      ON DELETE CASCADE,
    prev_state  VARCHAR(12)  NOT NULL,
    next_state  VARCHAR(12)  NOT NULL,
    changed_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    scan_id     BIGINT       REFERENCES occupancy_scan(scan_id),
    source      VARCHAR(16)  NOT NULL DEFAULT 'SCAN',
    reason      VARCHAR(100),
    CONSTRAINT ck_history_change CHECK (prev_state <> next_state),
    CONSTRAINT ck_history_source
        CHECK (source IN ('SCAN', 'ENTRY', 'EXIT', 'MANUAL', 'RESET'))
);

CREATE INDEX idx_history_slot_time
    ON slot_status_history (slot_id, changed_at DESC);
CREATE INDEX idx_history_time ON slot_status_history (changed_at DESC);

-- ---------------------------------------------------------------------------
-- 4. 입출차 이벤트 — 점유 판정과 **독립된** 두 번째 진실
-- ---------------------------------------------------------------------------

CREATE TABLE entry_exit_event (
    event_id      BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lot_id        BIGINT       NOT NULL REFERENCES parking_lot(lot_id)
                                         ON DELETE CASCADE,
    plate_number  VARCHAR(20)  NOT NULL,
    event_type    VARCHAR(8)   NOT NULL,
    event_at      TIMESTAMPTZ  NOT NULL,
    gate_code     VARCHAR(20)  NOT NULL,
    recog_conf    NUMERIC(5,4),
    -- 어느 면에 세웠는지는 나중에 점유 판정으로 알아낸다. 입차 시점에는
    -- 모르는 것이 정상이므로 NULL 을 허용한다.
    matched_slot_id BIGINT     REFERENCES parking_slot(slot_id)
                                          ON DELETE SET NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_event_type CHECK (event_type IN ('ENTRY', 'EXIT'))
);

CREATE INDEX idx_event_lot_time ON entry_exit_event (lot_id, event_at DESC);
CREATE INDEX idx_event_plate ON entry_exit_event (plate_number, event_at DESC);

-- ---------------------------------------------------------------------------
-- 5. 불일치 · 집계
-- ---------------------------------------------------------------------------

CREATE TABLE occupancy_mismatch (
    mismatch_id   BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lot_id        BIGINT       NOT NULL REFERENCES parking_lot(lot_id)
                                         ON DELETE CASCADE,
    detected_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    slot_based    INTEGER      NOT NULL,
    event_based   INTEGER      NOT NULL,
    delta         INTEGER      NOT NULL,
    cause_code    VARCHAR(24)  NOT NULL,
    resolved      BOOLEAN      NOT NULL DEFAULT FALSE,
    note          VARCHAR(200),
    CONSTRAINT ck_mismatch_delta CHECK (delta = slot_based - event_based),
    CONSTRAINT ck_mismatch_cause CHECK (cause_code IN
        ('UNREAD_ENTRY', 'OUTSIDE_SLOT', 'SCAN_DELAY', 'UNKNOWN'))
);

CREATE INDEX idx_mismatch_open ON occupancy_mismatch (lot_id, detected_at DESC)
    WHERE NOT resolved;

CREATE TABLE floor_congestion_snap (
    snapshot_id   BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lot_id        BIGINT       NOT NULL REFERENCES parking_lot(lot_id)
                                         ON DELETE CASCADE,
    floor_no      INTEGER      NOT NULL,
    captured_at   TIMESTAMPTZ  NOT NULL,
    total_slots   INTEGER      NOT NULL,
    occupied_slots INTEGER     NOT NULL,
    uncertain_slots INTEGER    NOT NULL DEFAULT 0,
    occupancy_rate NUMERIC(5,4) NOT NULL,
    level         VARCHAR(10)  NOT NULL,
    CONSTRAINT uk_congestion UNIQUE (lot_id, floor_no, captured_at),
    CONSTRAINT ck_congestion_rate
        CHECK (occupancy_rate >= 0 AND occupancy_rate <= 1),
    CONSTRAINT ck_congestion_level
        CHECK (level IN ('SMOOTH', 'NORMAL', 'BUSY', 'FULL'))
);

CREATE INDEX idx_congestion_time
    ON floor_congestion_snap (lot_id, captured_at DESC);

CREATE TABLE hourly_demand_stat (
    stat_id       BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lot_id        BIGINT       NOT NULL REFERENCES parking_lot(lot_id)
                                         ON DELETE CASCADE,
    stat_date     DATE         NOT NULL,
    hour_of_day   INTEGER      NOT NULL,
    entry_count   INTEGER      NOT NULL DEFAULT 0,
    exit_count    INTEGER      NOT NULL DEFAULT 0,
    peak_occupied INTEGER      NOT NULL DEFAULT 0,
    avg_rate      NUMERIC(5,4) NOT NULL DEFAULT 0,
    CONSTRAINT uk_demand UNIQUE (lot_id, stat_date, hour_of_day),
    CONSTRAINT ck_demand_hour CHECK (hour_of_day BETWEEN 0 AND 23)
);
