"""점유 판정 결과에 번호판 인식 결과를 덧붙인다.

이 모듈의 존재 이유는 **무엇을 하지 않는가**로 설명하는 편이 빠르다.

* 번호판이 읽히지 않았다고 해서 그 면을 비었다고 바꾸지 않는다.
* 번호판이 읽혔다고 해서 그 면을 점유로 바꾸지 않는다.

점유 여부는 `occupancy.py` 가 주차면 다각형과 차량 박스만으로 이미 정했다.
여기서 하는 일은 "점유로 판정된 면에 선 차가 누구인가"를 채워 넣는 것뿐이다.
두 판단을 섞으면 비 오는 날 번호판을 못 읽는 순간 주차장이 통째로 비어 보인다.
반대로 옆 통로를 지나가는 차의 번호판을 읽고 빈 면을 찼다고 표시하기도 한다.
그래서 이 교재는 두 신호를 끝까지 분리해 둔다.

번호판 탐지·인식 자체는 1장에서 만든 것을 그대로 쓴다. 여기서는 인식 결과가
이미 (번호판 박스, 문자열, 신뢰도) 형태로 들어온다고 보고 결합만 다룬다.
"""

from __future__ import annotations

from dataclasses import dataclass

import plate_rules
from confidence_policy import Decision, decide
from geometry import Rect, polygon_area
from occupancy import OccupancyReading, SlotShape, SlotState


@dataclass(frozen=True)
class PlateDetection:
    """번호판 인식 한 건. 1장 파이프라인의 출력 형식 그대로다."""

    rect: Rect
    text: str
    detect_confidence: float
    ocr_confidence: float


@dataclass
class SlotOccupant:
    """주차면 한 칸에 최종적으로 붙는 정보."""

    slot_code: str
    state: SlotState
    plate_number: str = ""
    plate_valid: bool = False
    decision: str = ""
    score: float = 0.0
    note: str = ""

    def as_dict(self) -> dict[str, object]:
        return {
            "slot_code": self.slot_code,
            "state": self.state.value,
            "plate_number": self.plate_number,
            "plate_valid": self.plate_valid,
            "decision": self.decision,
            "score": round(self.score, 4),
            "note": self.note,
        }


def _center(rect: Rect) -> tuple[float, float]:
    x1, y1, x2, y2 = rect
    return ((x1 + x2) / 2.0, (y1 + y2) / 2.0)


def _contains(polygon: list[tuple[float, float]],
              point: tuple[float, float]) -> bool:
    """점이 다각형 안에 있는지 교차수(ray casting)로 센다.

    주차면은 볼록하므로 외적 부호만 봐도 되지만, 라벨링 도구가 오목한 네 점을
    돌려주는 사고가 실제로 일어난다. 교차수 방식은 오목한 다각형에서도 맞다.
    """
    x, y = point
    inside = False
    count = len(polygon)
    for index in range(count):
        x1, y1 = polygon[index]
        x2, y2 = polygon[(index + 1) % count]
        if (y1 > y) != (y2 > y):
            crossing = x1 + (y - y1) / (y2 - y1) * (x2 - x1)
            if x < crossing:
                inside = not inside
    return inside


def link(shapes: list[SlotShape], readings: list[OccupancyReading],
         plates: list[PlateDetection]) -> list[SlotOccupant]:
    """점유 결과와 번호판 인식 결과를 합친다.

    번호판은 차체 앞뒤 면에 붙어 있으므로, 번호판 박스의 중심이 어느 주차면
    다각형 안에 드는지로 소속을 정한다. 한 면에 번호판이 둘 이상 들어오면
    종합 점수가 높은 쪽만 남긴다. 통로를 지나가는 차의 번호판은 어느 면
    안에도 들지 않으므로 자연히 버려진다.
    """
    shape_by_code = {shape.slot_code: shape for shape in shapes}
    best: dict[str, tuple[float, PlateDetection, object]] = {}

    for plate in plates:
        point = _center(plate.rect)
        for shape in shapes:
            if not _contains(shape.polygon, point):
                continue
            check = plate_rules.check(plate.text)
            policy = decide(plate.detect_confidence, plate.ocr_confidence,
                            check.valid)
            previous = best.get(shape.slot_code)
            if previous is None or policy.score > previous[0]:
                best[shape.slot_code] = (policy.score, plate, policy)
            break

    occupants: list[SlotOccupant] = []
    for reading in readings:
        occupant = SlotOccupant(slot_code=reading.slot_code,
                                state=reading.state)
        found = best.get(reading.slot_code)

        if reading.state is not SlotState.OCCUPIED:
            # 점유가 아닌 면에 번호판이 붙는 일은 통로 주차나 판정 오류를
            # 뜻한다. 번호는 버리지 않고 기록해 두되 상태는 건드리지 않는다.
            if found is not None:
                occupant.note = ("점유로 판정되지 않은 면에서 번호판이 읽혔다. "
                                 "통로 주차 또는 판정 오류로 확인이 필요하다.")
                occupant.plate_number = plate_rules.normalize(found[1].text)
            occupants.append(occupant)
            continue

        if found is None:
            occupant.decision = Decision.REVIEW.value
            occupant.note = "차는 있으나 번호판을 읽지 못했다."
            occupants.append(occupant)
            continue

        score, plate, policy = found
        check = plate_rules.check(plate.text)
        occupant.plate_number = check.normalized
        occupant.plate_valid = check.valid
        occupant.decision = policy.decision.value
        occupant.score = score
        if not check.valid:
            occupant.note = f"번호판 형식 확인 필요({check.reason})"
        occupants.append(occupant)
    return occupants


def summarize(occupants: list[SlotOccupant]) -> dict[str, int]:
    """결합 결과를 운영 지표로 요약한다.

    `occupied_without_plate` 가 핵심 지표다. 차는 분명히 있는데 번호를 모르는
    면의 수이며, 이 값이 갑자기 늘면 카메라 초점이나 조명을 의심해야 한다.
    점유 판정 자체는 멀쩡하므로 잔여 공간 안내는 계속 정확하다는 점이 두
    신호를 분리해 둔 덕이다.
    """
    counts = {"occupied": 0, "with_plate": 0, "occupied_without_plate": 0,
              "invalid_plate": 0, "plate_on_free_slot": 0}
    for occupant in occupants:
        if occupant.state is SlotState.OCCUPIED:
            counts["occupied"] += 1
            if occupant.plate_number:
                counts["with_plate"] += 1
                if not occupant.plate_valid:
                    counts["invalid_plate"] += 1
            else:
                counts["occupied_without_plate"] += 1
        elif occupant.plate_number:
            counts["plate_on_free_slot"] += 1
    return counts


def plate_rate(counts: dict[str, int]) -> float:
    """점유 면 가운데 번호를 확보한 비율. 운영 품질 지표로 쓴다."""
    occupied = counts.get("occupied", 0)
    return counts.get("with_plate", 0) / occupied if occupied else 0.0


def slot_area_of(shapes: list[SlotShape], slot_code: str) -> float:
    """주차면 넓이. 번호판 크기가 면 넓이에 비해 타당한지 볼 때 쓴다."""
    for shape in shapes:
        if shape.slot_code == slot_code:
            return polygon_area(shape.polygon)
    return 0.0
