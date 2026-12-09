"""주차면 배치 정의와 화면 좌표 생성.

주차면은 화면 픽셀이 아니라 **바닥 평면의 설계 치수**로 정의한다. 주차면 폭
2.5 m, 깊이 5.0 m, 통로 폭 5.0 m 는 도면에 적혀 있는 값이고 카메라를 어디에
달든 바뀌지 않는다. 화면 좌표는 호모그래피를 한 번 통과시켜 얻는다.

구조는 주차장 → 층 → 구역 → 주차면 네 단계다. 구역 하나가 카메라 한 대가
보는 범위와 일치하도록 끊었다. 이렇게 맞춰 두면 "3층 B구역 카메라가 죽었다"
는 장애가 "3층 B구역 10면의 상태를 신뢰할 수 없다"로 바로 번역된다.
"""

from __future__ import annotations

import json
from dataclasses import dataclass, field

import homography
from occupancy import SlotShape

SLOT_WIDTH_M = 2.5       # 주차면 폭(통로와 평행한 방향)
SLOT_DEPTH_M = 5.0       # 주차면 깊이
AISLE_WIDTH_M = 5.0      # 통로 폭
PAINT_MARGIN_M = 0.12    # 주차선 두께의 절반. 선 안쪽을 면으로 본다.
BANK_SLOTS = 5           # 한 뱅크(한쪽 줄)의 주차면 수
IMAGE_SIZE = (1280, 720)

# 구역 하나의 바닥 기준점 네 개와 그에 대응하는 화면 좌표.
# 카메라를 고쳐 달면 아래 네 쌍만 다시 재면 된다.
ZONE_GROUND_REFS: list[tuple[float, float]] = [
    (0.0, 0.0),
    (BANK_SLOTS * SLOT_WIDTH_M, 0.0),
    (BANK_SLOTS * SLOT_WIDTH_M, SLOT_DEPTH_M * 2 + AISLE_WIDTH_M),
    (0.0, SLOT_DEPTH_M * 2 + AISLE_WIDTH_M),
]
ZONE_IMAGE_REFS: list[tuple[float, float]] = [
    (120.0, 652.0),
    (1160.0, 652.0),
    (884.0, 150.0),
    (396.0, 150.0),
]

FLOORS: list[tuple[int, str, list[str]]] = [
    (1, "B1", ["A", "B", "C"]),
    (2, "B2", ["A", "B", "C"]),
    (3, "B3", ["A", "B"]),
]

# 장애인 전용·전기차 전용 주차면. 층·구역·번호로 지정한다.
DISABLED_SLOTS = {("B1", "A", 1), ("B1", "A", 2),
                  ("B2", "A", 1), ("B3", "A", 1)}
EV_SLOTS = {("B1", "B", 3), ("B1", "B", 4), ("B1", "B", 8), ("B1", "B", 9),
            ("B2", "B", 3), ("B2", "B", 4)}


@dataclass
class ZoneLayout:
    """구역 하나의 배치. 카메라 한 대가 보는 범위와 같다."""

    floor_no: int
    floor_label: str
    zone_code: str
    camera_id: str
    coefficients: list[float] = field(default_factory=list)

    def __post_init__(self) -> None:
        if not self.coefficients:
            self.coefficients = homography.solve(ZONE_GROUND_REFS,
                                                 ZONE_IMAGE_REFS)

    def ground_polygon(self, index: int) -> list[tuple[float, float]]:
        """`index` 번째 주차면의 바닥 평면 다각형.

        0~4 번은 가까운 뱅크, 5~9 번은 통로 건너 먼 뱅크다. 번호를 이렇게
        이어 붙이면 구역 안에서 번호가 한 바퀴 도는 실제 주차장 표기와 맞다.
        """
        bank, column = divmod(index, BANK_SLOTS)
        left = column * SLOT_WIDTH_M + PAINT_MARGIN_M
        right = (column + 1) * SLOT_WIDTH_M - PAINT_MARGIN_M
        near = 0.0 if bank == 0 else SLOT_DEPTH_M + AISLE_WIDTH_M
        top = near + PAINT_MARGIN_M
        bottom = near + SLOT_DEPTH_M - PAINT_MARGIN_M
        return [(left, top), (right, top), (right, bottom), (left, bottom)]

    def slot_type(self, number: int) -> str:
        key = (self.floor_label, self.zone_code, number)
        if key in DISABLED_SLOTS:
            return "DISABLED"
        if key in EV_SLOTS:
            return "EV"
        return "NORMAL"

    def slots(self) -> list[SlotShape]:
        """구역의 주차면 10개를 화면 좌표 다각형으로 돌려준다."""
        shapes: list[SlotShape] = []
        for index in range(BANK_SLOTS * 2):
            number = index + 1
            polygon = homography.project_polygon(self.coefficients,
                                                 self.ground_polygon(index))
            shapes.append(SlotShape(
                slot_code=f"{self.floor_label}-{self.zone_code}-{number:02d}",
                polygon=[(round(x, 2), round(y, 2)) for x, y in polygon],
                slot_type=self.slot_type(number),
                floor_no=self.floor_no,
                zone_code=self.zone_code,
            ))
        return shapes

    def recalibrate(self, image_refs: list[tuple[float, float]]) -> float:
        """카메라를 옮긴 뒤 기준점 네 개만 다시 찍어 변환을 갱신한다.

        주차면 정의(바닥 치수)는 손대지 않으므로, 이 한 번의 호출로 구역의
        10면 좌표가 모두 새 카메라 시점에 맞게 다시 계산된다. 돌려주는 값은
        기준점 재투영 오차이며, 0 에 가까워야 정상이다.
        """
        self.coefficients = homography.solve(ZONE_GROUND_REFS, image_refs)
        return homography.reprojection_error(self.coefficients,
                                             ZONE_GROUND_REFS, image_refs)


def all_zones() -> list[ZoneLayout]:
    """주차장 전체의 구역 목록. 층 3개, 구역 8개, 주차면 80면이다."""
    zones: list[ZoneLayout] = []
    for floor_no, floor_label, zone_codes in FLOORS:
        for zone_code in zone_codes:
            zones.append(ZoneLayout(
                floor_no=floor_no,
                floor_label=floor_label,
                zone_code=zone_code,
                camera_id=f"CAM-{floor_label}-{zone_code}",
            ))
    return zones


def all_slots() -> list[SlotShape]:
    """주차장 전체 주차면."""
    shapes: list[SlotShape] = []
    for zone in all_zones():
        shapes.extend(zone.slots())
    return shapes


def zone_of(slot_code: str) -> tuple[str, str, int]:
    """주차면 번호를 층 라벨·구역·번호로 쪼갠다."""
    floor_label, zone_code, number = slot_code.split("-")
    return floor_label, zone_code, int(number)


def type_counts(shapes: list[SlotShape] | None = None) -> dict[str, int]:
    """주차면 종류별 개수. 잔여 공간을 종류별로 안내할 때 분모가 된다."""
    counts: dict[str, int] = {"NORMAL": 0, "DISABLED": 0, "EV": 0}
    for shape in shapes if shapes is not None else all_slots():
        counts[shape.slot_type] = counts.get(shape.slot_type, 0) + 1
    return counts


def to_json(path: str) -> dict[str, object]:
    """배치를 JSON 으로 저장한다. AI 서버와 업무 서버가 같은 파일을 읽는다."""
    payload = {
        "lot_code": "LOT-GANGNAM-01",
        "image_size": list(IMAGE_SIZE),
        "slot_width_m": SLOT_WIDTH_M,
        "slot_depth_m": SLOT_DEPTH_M,
        "zones": [],
    }
    for zone in all_zones():
        payload["zones"].append({
            "floor_no": zone.floor_no,
            "floor_label": zone.floor_label,
            "zone_code": zone.zone_code,
            "camera_id": zone.camera_id,
            "homography": [round(value, 8) for value in zone.coefficients],
            "slots": [{"slot_code": shape.slot_code,
                       "slot_type": shape.slot_type,
                       "polygon": shape.polygon}
                      for shape in zone.slots()],
        })
    with open(path, "w", encoding="utf-8") as handle:
        json.dump(payload, handle, ensure_ascii=False, indent=2)
    return payload


def from_json(path: str) -> list[SlotShape]:
    """저장된 배치 파일을 읽어 주차면 목록으로 되돌린다."""
    with open(path, encoding="utf-8") as handle:
        payload = json.load(handle)
    shapes: list[SlotShape] = []
    for zone in payload["zones"]:
        for slot in zone["slots"]:
            shapes.append(SlotShape(
                slot_code=slot["slot_code"],
                polygon=[(point[0], point[1]) for point in slot["polygon"]],
                slot_type=slot["slot_type"],
                floor_no=zone["floor_no"],
                zone_code=zone["zone_code"],
            ))
    return shapes
