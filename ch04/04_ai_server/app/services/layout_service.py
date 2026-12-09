"""주차면 배치를 메모리에 올려 두고 카메라별로 꺼내 쓴다.

주차면 좌표는 분석 때마다 파일을 읽을 만큼 자주 바뀌지 않는다. 한 번 올려
두고 재보정 요청이 올 때만 갱신한다. 반대로 **좌표가 바뀐 시각**은 반드시
기억해야 한다. 그 시각 이전의 스캔은 옛 좌표로 채점된 것이라 그대로 비교하면
안 되기 때문이다.
"""
from __future__ import annotations

import json
import os
from dataclasses import dataclass, field
from datetime import datetime, timezone

from ..errors import AnalysisError, OccupancyError
from ..vision import homography
from ..vision.occupancy import SlotShape


@dataclass
class ZoneLayout:
    """카메라 한 대가 보는 구역의 배치."""

    camera_id: str
    floor_no: int
    zone_code: str
    slots: list[SlotShape]
    coefficients: list[float] = field(default_factory=list)
    updated_at: datetime = field(
        default_factory=lambda: datetime.now(timezone.utc))


class LayoutService:
    """카메라 ID 로 주차면 배치를 찾아 준다."""

    def __init__(self) -> None:
        self._zones: dict[str, ZoneLayout] = {}
        self._image_size: tuple[int, int] = (0, 0)
        self._lot_code = ""

    # ---- 조회 ------------------------------------------------------------
    @property
    def loaded(self) -> bool:
        return bool(self._zones)

    @property
    def camera_count(self) -> int:
        return len(self._zones)

    @property
    def slot_count(self) -> int:
        return sum(len(zone.slots) for zone in self._zones.values())

    @property
    def image_size(self) -> tuple[int, int]:
        return self._image_size

    def zone_of(self, camera_id: str) -> ZoneLayout:
        zone = self._zones.get(camera_id)
        if zone is None:
            raise AnalysisError(
                OccupancyError.UNKNOWN_CAMERA,
                f"등록되지 않은 카메라다: {camera_id}", 404)
        return zone

    def cameras(self) -> list[str]:
        return sorted(self._zones)

    # ---- 적재 ------------------------------------------------------------
    def load_file(self, path: str) -> int:
        """배치 JSON 파일을 읽어 올린다. 서버가 뜰 때 한 번 부른다."""
        if not os.path.exists(path):
            return 0
        with open(path, encoding="utf-8") as handle:
            payload = json.load(handle)
        self._lot_code = payload.get("lot_code", "")
        size = payload.get("image_size", [0, 0])
        self._image_size = (int(size[0]), int(size[1]))
        for zone in payload["zones"]:
            shapes = [
                SlotShape(slot_code=slot["slot_code"],
                          polygon=[(point[0], point[1])
                                   for point in slot["polygon"]],
                          slot_type=slot["slot_type"],
                          floor_no=zone["floor_no"],
                          zone_code=zone["zone_code"])
                for slot in zone["slots"]
            ]
            self._zones[zone["camera_id"]] = ZoneLayout(
                camera_id=zone["camera_id"],
                floor_no=zone["floor_no"],
                zone_code=zone["zone_code"],
                slots=shapes,
                coefficients=zone.get("homography", []),
            )
        return self.slot_count

    def replace(self, lot_code: str, size: tuple[int, int],
                zones: list[ZoneLayout]) -> int:
        """배치를 통째로 갈아 끼운다. 관리 화면의 '배치 저장'이 부른다."""
        self._lot_code = lot_code
        self._image_size = size
        self._zones = {zone.camera_id: zone for zone in zones}
        return self.slot_count

    # ---- 재보정 ----------------------------------------------------------
    def recalibrate(self, camera_id: str,
                    image_refs: list[tuple[float, float]],
                    ground_refs: list[tuple[float, float]]) -> float:
        """기준점 네 개로 변환을 다시 구하고 면 좌표를 전부 다시 계산한다.

        주차면 정의는 바닥 평면 치수이므로 손대지 않는다. 카메라를 옮겼을 때
        고쳐야 할 것이 네 점뿐이라는 점이 이 설계의 값어치다. 면마다 네 점씩
        400번을 다시 찍는 일과 비교하면 차이가 분명하다.
        """
        zone = self.zone_of(camera_id)
        coefficients = homography.solve(ground_refs, image_refs)
        error = homography.reprojection_error(coefficients, ground_refs,
                                              image_refs)
        updated: list[SlotShape] = []
        for index, shape in enumerate(zone.slots):
            ground = _ground_polygon(index, ground_refs)
            polygon = homography.project_polygon(coefficients, ground)
            updated.append(SlotShape(
                slot_code=shape.slot_code,
                polygon=[(round(x, 2), round(y, 2)) for x, y in polygon],
                slot_type=shape.slot_type,
                floor_no=shape.floor_no,
                zone_code=shape.zone_code,
            ))
        zone.slots = updated
        zone.coefficients = coefficients
        zone.updated_at = datetime.now(timezone.utc)
        return error


def _ground_polygon(index: int, ground_refs: list[tuple[float, float]],
                    slot_width: float = 2.5, slot_depth: float = 5.0,
                    aisle: float = 5.0, bank_slots: int = 5
                    ) -> list[tuple[float, float]]:
    """주차면 번호에서 바닥 평면 다각형을 되돌린다."""
    margin = 0.12
    bank, column = divmod(index, bank_slots)
    left = column * slot_width + margin
    right = (column + 1) * slot_width - margin
    near = 0.0 if bank == 0 else slot_depth + aisle
    return [(left, near + margin), (right, near + margin),
            (right, near + slot_depth - margin),
            (left, near + slot_depth - margin)]
