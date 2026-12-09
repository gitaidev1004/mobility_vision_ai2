"""배치 정의와 합성 데이터에서 시드 SQL 을 만든다.

주차면 80개와 하루치 입출차·스캔 이력을 손으로 적을 수는 없다. 이 스크립트는
`data/layout/lot_layout.json` 과 `data/truth.json` 을 읽어 `02_seed_data.sql` 을
만든다. 배치를 고치면 시드도 같이 따라오므로 둘이 어긋날 일이 없다.

하루치 이력을 만들 때 일부러 **어긋난 데이터**를 섞는다.

* 입차 기록 없이 면만 찬 경우(번호판 미인식 입차)
* 출차 기록은 있는데 면이 아직 찬 경우(스캔 지연)
* 면은 비었는데 재차 중으로 남은 차(통로·면 밖 주차)

이 세 가지가 4.5 (8)의 불일치 검출이 실제로 잡아야 하는 대상이다. 깨끗한
데이터만 넣어 두면 검출 기능이 동작하는지 끝내 확인하지 못한다.

    python3 make_seed.py > 02_seed_data.sql
"""

from __future__ import annotations

import json
import os
import random
import sys
from datetime import date, datetime, timedelta, timezone

HERE = os.path.dirname(os.path.abspath(__file__))
DATA = os.path.join(HERE, "..", "data")
KST = timezone(timedelta(hours=9))

LOT_CODE = "LOT-GANGNAM-01"
LOT_NAME = "강남 센터빌딩 주차장"
BASE_DAY = date(2026, 4, 14)
HANGUL = "가나다라마거너더러머버서어저고노도로모보소오조구누두루무부수우주"

# 시간대별 입차 수요(0시~23시). 출근·점심·퇴근에 봉우리가 선다.
ENTRY_SHAPE = [1, 1, 0, 0, 1, 2, 6, 18, 34, 27, 19, 22,
               31, 26, 18, 16, 19, 28, 24, 15, 9, 6, 4, 2]
EXIT_SHAPE = [2, 1, 1, 0, 0, 1, 3, 6, 11, 14, 17, 21,
              29, 24, 17, 15, 21, 33, 30, 21, 13, 9, 6, 3]


def quote(value: str) -> str:
    return "'" + value.replace("'", "''") + "'"


def plate(rng: random.Random) -> str:
    return (f"{rng.randrange(10, 100):02d}"
            f"{HANGUL[rng.randrange(len(HANGUL))]}"
            f"{rng.randrange(1000, 10000):04d}")


def emit(layout: dict, truth: dict) -> None:
    rng = random.Random(20260414)
    out = sys.stdout.write

    out("-- 이 파일은 make_seed.py 가 만든다. 손으로 고치지 말 것.\n")
    out("-- psql -h /tmp -p 5444 -U parking -d occupancy_db "
        "-f 02_seed_data.sql\n\n")
    out("TRUNCATE hourly_demand_stat, floor_congestion_snap, "
        "occupancy_mismatch,\n")
    out("         entry_exit_event, occupancy_detection, occupancy_scan,\n")
    out("         slot_status_history, slot_status, parking_slot,\n")
    out("         parking_zone, parking_floor, parking_lot "
        "RESTART IDENTITY CASCADE;\n\n")

    # ---- 주차장 · 층 · 구역 · 주차면 -------------------------------------
    floors = sorted({(zone["floor_no"], zone["floor_label"])
                     for zone in layout["zones"]})
    out("INSERT INTO parking_lot (lot_code, lot_name, address, total_floors, "
        "opened_at)\n")
    out(f"VALUES ({quote(LOT_CODE)}, {quote(LOT_NAME)}, "
        f"{quote('서울시 강남구 테헤란로 152')}, {len(floors)}, "
        f"DATE '2021-03-02');\n\n")

    out("INSERT INTO parking_floor (lot_id, floor_no, floor_label, "
        "total_slots) VALUES\n")
    rows = []
    for floor_no, floor_label in floors:
        count = sum(len(zone["slots"]) for zone in layout["zones"]
                    if zone["floor_no"] == floor_no)
        rows.append(f"  (1, {floor_no}, {quote(floor_label)}, {count})")
    out(",\n".join(rows) + ";\n\n")

    out("INSERT INTO parking_zone (floor_id, zone_code, zone_name, camera_id) "
        "VALUES\n")
    rows = []
    for zone in layout["zones"]:
        name = f"{zone['floor_label']} {zone['zone_code']}구역"
        rows.append(f"  ({zone['floor_no']}, {quote(zone['zone_code'])}, "
                    f"{quote(name)}, {quote(zone['camera_id'])})")
    out(",\n".join(rows) + ";\n\n")

    out("INSERT INTO parking_slot (lot_id, zone_id, slot_code, slot_type, "
        "slot_polygon, display_order) VALUES\n")
    rows = []
    slot_index = 0
    slot_ids: dict[str, int] = {}
    for zone_index, zone in enumerate(layout["zones"], start=1):
        for order, slot in enumerate(zone["slots"], start=1):
            slot_index += 1
            slot_ids[slot["slot_code"]] = slot_index
            polygon = json.dumps(slot["polygon"])
            rows.append(f"  (1, {zone_index}, {quote(slot['slot_code'])}, "
                        f"{quote(slot['slot_type'])}, "
                        f"{quote(polygon)}::jsonb, {order})")
    out(",\n".join(rows) + ";\n\n")

    # ---- 면 현재 상태 -----------------------------------------------------
    # 가장 최근 스캔(각 구역 DAY_00)의 정답을 현재 상태로 쓴다.
    latest = {}
    for record in truth["records"]:
        if record["condition"] == "DAY" and record["image"].endswith("_00.png"):
            latest[record["camera_id"]] = record
    occupied_codes: set[str] = set()
    for record in latest.values():
        occupied_codes.update(record["occupied_slots"])

    out("INSERT INTO slot_status (slot_id, lot_id, floor_no, zone_id, "
        "slot_type, state, since_at, last_ioa, plate_number) VALUES\n")
    rows = []
    now_at = datetime(2026, 4, 14, 14, 30, tzinfo=KST)
    for zone_index, zone in enumerate(layout["zones"], start=1):
        for slot in zone["slots"]:
            code = slot["slot_code"]
            occupied = code in occupied_codes
            state = "OCCUPIED" if occupied else "FREE"
            since = now_at - timedelta(minutes=rng.randrange(5, 420))
            ioa = round(rng.uniform(0.74, 0.99), 4) if occupied \
                else round(rng.uniform(0.0, 0.06), 4)
            # 점유 면 가운데 일부는 번호를 끝내 못 읽는다. 그래도 상태는 멀쩡하다.
            number = (quote(plate(rng))
                      if occupied and rng.random() > 0.17 else "NULL")
            rows.append(f"  ({slot_ids[code]}, 1, {zone['floor_no']}, "
                        f"{zone_index}, {quote(slot['slot_type'])}, "
                        f"{quote(state)}, "
                        f"TIMESTAMPTZ {quote(since.isoformat())}, "
                        f"{ioa}, {number})")
    out(",\n".join(rows) + ";\n\n")

    # ---- 하루치 입출차 이벤트 --------------------------------------------
    out("INSERT INTO entry_exit_event (lot_id, plate_number, event_type, "
        "event_at, gate_code, recog_conf) VALUES\n")
    rows = []
    for hour in range(24):
        for kind, shape, gate in (("ENTRY", ENTRY_SHAPE, "GATE-IN-1"),
                                  ("EXIT", EXIT_SHAPE, "GATE-OUT-1")):
            count = shape[hour]
            for _ in range(count):
                moment = datetime(BASE_DAY.year, BASE_DAY.month, BASE_DAY.day,
                                  hour, rng.randrange(60),
                                  rng.randrange(60), tzinfo=KST)
                confidence = round(rng.uniform(0.62, 0.99), 4)
                rows.append(f"  (1, {quote(plate(rng))}, {quote(kind)}, "
                            f"TIMESTAMPTZ {quote(moment.isoformat())}, "
                            f"{quote(gate)}, {confidence})")
    out(",\n".join(rows) + ";\n\n")

    # ---- 층별 혼잡도 스냅샷(10분 간격 하루치) ----------------------------
    out("INSERT INTO floor_congestion_snap (lot_id, floor_no, captured_at, "
        "total_slots, occupied_slots, uncertain_slots, occupancy_rate, level) "
        "VALUES\n")
    rows = []
    floor_totals = {floor_no: sum(len(zone["slots"])
                                  for zone in layout["zones"]
                                  if zone["floor_no"] == floor_no)
                    for floor_no, _ in floors}
    for floor_no, _ in floors:
        total = floor_totals[floor_no]
        peak = {1: 0.95, 2: 0.78, 3: 0.46}[floor_no]
        for step in range(0, 24 * 6):
            moment = datetime(BASE_DAY.year, BASE_DAY.month, BASE_DAY.day,
                              tzinfo=KST) + timedelta(minutes=10 * step)
            hour = moment.hour + moment.minute / 60.0
            # 출근 뒤 차오르고 퇴근에 빠지는 모양을 두 봉우리로 만든다.
            curve = (0.30 + 0.62 * _bell(hour, 11.0, 3.4)
                     + 0.44 * _bell(hour, 18.5, 2.2))
            rate = max(0.02, min(0.99, curve * peak + rng.gauss(0, 0.02)))
            occupied = int(round(total * rate))
            uncertain = rng.randrange(0, 3)
            level = ("FULL" if rate >= 0.92 else "BUSY" if rate >= 0.75
                     else "NORMAL" if rate >= 0.45 else "SMOOTH")
            rows.append(f"  (1, {floor_no}, "
                        f"TIMESTAMPTZ {quote(moment.isoformat())}, "
                        f"{total}, {occupied}, {uncertain}, "
                        f"{occupied / total:.4f}, {quote(level)})")
    out(",\n".join(rows) + ";\n\n")

    # ---- 상태 변경 이력 ---------------------------------------------------
    out("INSERT INTO slot_status_history (slot_id, prev_state, next_state, "
        "changed_at, source, reason) VALUES\n")
    rows = []
    codes = sorted(slot_ids)
    for _ in range(320):
        code = codes[rng.randrange(len(codes))]
        moment = datetime(BASE_DAY.year, BASE_DAY.month, BASE_DAY.day,
                          rng.randrange(6, 23), rng.randrange(60),
                          tzinfo=KST)
        entering = rng.random() < 0.5
        prev_state, next_state = (("FREE", "OCCUPIED") if entering
                                  else ("OCCUPIED", "FREE"))
        source = "SCAN" if rng.random() < 0.88 else \
            ("ENTRY" if entering else "EXIT")
        reason = "연속 3프레임 확정" if source == "SCAN" else "입출차 이벤트 반영"
        rows.append(f"  ({slot_ids[code]}, {quote(prev_state)}, "
                    f"{quote(next_state)}, "
                    f"TIMESTAMPTZ {quote(moment.isoformat())}, "
                    f"{quote(source)}, {quote(reason)})")
    out(",\n".join(rows) + ";\n\n")

    out("ANALYZE;\n")


def _bell(value: float, center: float, width: float) -> float:
    return 2.718281828 ** (-((value - center) ** 2) / (2 * width * width))


if __name__ == "__main__":
    with open(os.path.join(DATA, "layout", "lot_layout.json"),
              encoding="utf-8") as handle:
        layout_data = json.load(handle)
    with open(os.path.join(DATA, "truth.json"), encoding="utf-8") as handle:
        truth_data = json.load(handle)
    emit(layout_data, truth_data)
