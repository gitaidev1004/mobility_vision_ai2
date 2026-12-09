"""주차면 점유 판정 규칙.

이 모듈은 이 장에서 가장 중요한 규칙 하나를 담는다. **주차면 점유는 번호판
인식과 분리해 판정한다.** 입력은 주차면 다각형 목록과 차량 탐지 박스 목록뿐
이고, 번호판 문자열은 들어오지 않는다. 번호판은 "그 면에 선 차가 누구인가"를
덧붙일 때만 쓰며, 그 결합은 `plate_link.py` 가 담당한다.

판정 지표는 IoA 를 쓴다. 임계값은 두 개이고 그 사이는 UNCERTAIN 으로 남긴다.
한 프레임의 판정을 그대로 상태로 쓰지 않고 연속 N 프레임이 같아야 상태를
바꾸는 히스테리시스를 둔다. 그림자나 지나가는 보행자 때문에 상태가 1초에
몇 번씩 뒤집히는 일을 막기 위한 장치다.

프레임워크에 의존하지 않으므로 FastAPI 서버, 배치 평가 스크립트, 단위 테스트
어디에서나 그대로 쓴다. 같은 규칙의 자바 구현이
`05_backend/.../domain/occupancy/policy/OccupancyPolicy.java` 에 있다.
"""

from __future__ import annotations

from dataclasses import dataclass, field
from enum import Enum

from geometry import Polygon, Rect, ioa, polygon_area, rect_area


class SlotState(str, Enum):
    """주차면의 점유 상태.

    STRADDLING 을 네 번째 상태로 두지 않은 것은 의도한 설계다. 주차선에
    걸친 차는 "어느 면이 점유됐는지 모르는 상태"가 아니라 "점유된 면이
    확실하되 옆 면까지 침범한 상태"다. 상태는 세 가지로 두고 침범 여부는
    별도 표시로 붙이면, 잔여 공간 집계 질의가 state 만 보고 끝난다.
    """

    FREE = "FREE"              # 비어 있음
    OCCUPIED = "OCCUPIED"      # 점유됨
    UNCERTAIN = "UNCERTAIN"    # 판정 보류(두 임계값 사이)


@dataclass(frozen=True)
class OccupancyThresholds:
    """점유 판정 임계값. 주차장마다 이 값만 조정한다."""

    occupied_ioa: float = 0.55   # 이 값 이상이면 점유
    free_ioa: float = 0.20       # 이 값 이하면 비어 있음
    straddle_ioa: float = 0.35   # 두 면이 모두 이 값 이상이면 선 침범
    confirm_frames: int = 3      # 상태를 바꾸는 데 필요한 연속 프레임 수
    merge_area_ratio: float = 1.35  # 박스가 면보다 이 배 이상 크면 '두 대가 붙은 것'

    def validate(self) -> None:
        """임계값 사이의 관계가 깨지면 바로 알린다."""
        if not 0.0 < self.free_ioa < self.occupied_ioa <= 1.0:
            raise ValueError(
                f"free_ioa({self.free_ioa}) < occupied_ioa({self.occupied_ioa}) "
                "관계가 성립해야 한다")
        if self.confirm_frames < 1:
            raise ValueError("confirm_frames 는 1 이상이어야 한다")


@dataclass(frozen=True)
class SlotShape:
    """주차면 하나의 기하 정보."""

    slot_code: str
    polygon: Polygon
    slot_type: str = "NORMAL"     # NORMAL / DISABLED / EV
    floor_no: int = 1
    zone_code: str = "A"


@dataclass
class OccupancyReading:
    """주차면 한 개에 대한 한 프레임의 판정 결과."""

    slot_code: str
    state: SlotState
    raw_ioa: float               # 가장 많이 덮은 차량과의 IoA
    effective_ioa: float         # 선 침범 조정 뒤의 IoA
    straddling: bool = False     # 다른 면까지 침범한 차량이 걸쳐 있는가
    merged: bool = False         # 두 대가 한 덩어리로 탐지됐는가
    vehicle_index: int = -1      # 판정에 쓰인 차량 박스 번호(-1 은 없음)

    def label(self) -> str:
        """화면과 로그에 쓰는 표시 문자열."""
        if self.straddling:
            return "STRADDLING"
        return self.state.value

    def as_dict(self) -> dict[str, object]:
        return {
            "slot_code": self.slot_code,
            "state": self.state.value,
            "raw_ioa": round(self.raw_ioa, 4),
            "effective_ioa": round(self.effective_ioa, 4),
            "straddling": self.straddling,
            "merged": self.merged,
            "vehicle_index": self.vehicle_index,
        }


def classify(value: float, thresholds: OccupancyThresholds | None = None) -> SlotState:
    """IoA 하나를 세 상태 중 하나로 옮긴다."""
    limits = thresholds or OccupancyThresholds()
    if value >= limits.occupied_ioa:
        return SlotState.OCCUPIED
    if value <= limits.free_ioa:
        return SlotState.FREE
    return SlotState.UNCERTAIN


def evaluate_scan(slots: list[SlotShape], boxes: list[Rect],
                  thresholds: OccupancyThresholds | None = None
                  ) -> list[OccupancyReading]:
    """한 프레임의 주차면 전체를 판정한다.

    차량 한 대가 두 면을 걸쳐 섰을 때 두 면을 모두 점유로 잡으면 잔여 공간이
    실제보다 한 칸 적게 나온다. 반대로 둘 다 비었다고 보면 두 칸이 과다
    계상된다. 어느 쪽도 운영에 쓸 수 없으므로, 더 많이 덮은 면만 점유로 잡고
    양쪽에 침범 표시를 남긴다. 표시를 보고 운영자가 안내 방송을 내보낼 수
    있다는 점이 이 설계의 실제 효용이다.
    """
    limits = thresholds or OccupancyThresholds()
    limits.validate()

    # 1단계: 모든 (주차면, 차량) 쌍의 IoA 를 구한다.
    table: list[list[float]] = [
        [ioa(slot.polygon, box) for box in boxes] for slot in slots
    ]

    # 2단계: 차량마다 가장 많이 덮은 면을 고르고, 침범한 면을 표시한다.
    #
    # 두 면을 함께 덮은 박스가 언제나 '선에 걸친 한 대'인 것은 아니다. 옆
    # 칸에 바싹 붙여 세운 두 대가 한 덩어리로 탐지되는 일이 더 흔하다. 둘을
    # 구분하는 단서는 박스의 크기다. 한 대짜리 박스는 주차면보다 작지만,
    # 두 대가 붙은 박스는 면 하나를 훌쩍 넘는다.
    owner_of: dict[int, list[int]] = {}    # 차량 번호 -> 그 차량이 책임지는 면들
    straddled: set[int] = set()            # 침범 표시가 붙을 주차면 번호
    merged_slots: set[int] = set()         # 두 대가 붙어 탐지된 면
    for box_index, box in enumerate(boxes):
        column = [(table[slot_index][box_index], slot_index)
                  for slot_index in range(len(slots))]
        column.sort(key=lambda pair: (-pair[0], pair[1]))
        if not column or column[0][0] <= 0.0:
            continue
        best_slot = column[0][1]
        touched = [slot_index for value, slot_index in column
                   if value >= limits.straddle_ioa]
        if len(touched) < 2:
            owner_of[box_index] = [best_slot]
            continue
        box_area = rect_area(box)
        slot_area = polygon_area(slots[best_slot].polygon)
        if slot_area > 0 and box_area >= slot_area * limits.merge_area_ratio:
            # 박스가 면 하나보다 훨씬 크다 → 두 대가 붙어 한 덩어리가 됐다.
            # 이때는 덮인 면을 모두 점유로 본다. 한쪽을 지우면 꽉 찬 층에서
            # 잔여 공간이 실제보다 많게 나온다.
            owner_of[box_index] = touched
            merged_slots.update(touched)
        else:
            # 박스가 면 하나 크기다 → 한 대가 선에 걸쳐 섰다.
            owner_of[box_index] = [best_slot]
            straddled.update(touched)

    # 3단계: 주차면마다 자기가 주인인 차량 중 가장 큰 IoA 로 상태를 정한다.
    readings: list[OccupancyReading] = []
    for slot_index, slot in enumerate(slots):
        raw_value = max(table[slot_index], default=0.0)
        own_values = [(table[slot_index][box_index], box_index)
                      for box_index, owned in owner_of.items()
                      if slot_index in owned]
        if own_values:
            effective_value, box_index = max(own_values,
                                             key=lambda pair: pair[0])
        else:
            effective_value, box_index = 0.0, -1
        readings.append(OccupancyReading(
            slot_code=slot.slot_code,
            state=classify(effective_value, limits),
            raw_ioa=raw_value,
            effective_ioa=effective_value,
            straddling=slot_index in straddled,
            merged=slot_index in merged_slots,
            vehicle_index=box_index,
        ))
    return readings


@dataclass
class _SlotTrack:
    """주차면 하나의 히스테리시스 상태."""

    state: SlotState = SlotState.FREE
    pending: SlotState | None = None
    streak: int = 0
    changed_count: int = 0


@dataclass
class HysteresisTracker:
    """연속 N 프레임이 같아야 상태를 바꾸는 상태 기계.

    주차장 카메라는 2초에 한 번 찍는다. 그림자가 지나가거나 사람이 면을
    가로지르는 동안의 한두 프레임을 그대로 반영하면 안내 화면의 잔여 대수가
    쉬지 않고 깜박인다. 세 프레임(약 6초) 연속 같은 판정을 요구하면 깜박임은
    사라지고 실제 입출차 반영은 6초 늦어진다. 운영상 6초는 문제가 되지 않는다.
    """

    thresholds: OccupancyThresholds = field(default_factory=OccupancyThresholds)
    tracks: dict[str, _SlotTrack] = field(default_factory=dict)

    def feed(self, readings: list[OccupancyReading]) -> dict[str, SlotState]:
        """한 프레임의 판정을 넣고 확정된 상태 맵을 돌려준다."""
        confirmed: dict[str, SlotState] = {}
        for reading in readings:
            track = self.tracks.setdefault(reading.slot_code, _SlotTrack())
            # UNCERTAIN 은 상태 변경 후보로 쓰지 않는다. 판정 보류는 "지금
            # 모른다"는 뜻이므로 직전 확정 상태를 그대로 유지하는 쪽이 맞다.
            if reading.state is SlotState.UNCERTAIN \
                    or reading.state is track.state:
                # 판정 보류이거나 이미 그 상태면 연속 기록을 초기화한다.
                track.pending = None
                track.streak = 0
            else:
                if reading.state is track.pending:
                    track.streak += 1
                else:
                    track.pending = reading.state
                    track.streak = 1
                # confirm_frames 가 1 이면 첫 프레임에 바로 바뀐다.
                if track.streak >= self.thresholds.confirm_frames:
                    track.state = reading.state
                    track.pending = None
                    track.streak = 0
                    track.changed_count += 1
            confirmed[reading.slot_code] = track.state
        return confirmed

    def state_of(self, slot_code: str) -> SlotState:
        return self.tracks.get(slot_code, _SlotTrack()).state

    def change_count(self) -> int:
        """확정 상태가 바뀐 총 횟수. 깜박임 측정에 쓴다."""
        return sum(track.changed_count for track in self.tracks.values())


def summarize(readings: list[OccupancyReading],
              states: dict[str, SlotState] | None = None) -> dict[str, int]:
    """잔여 공간 안내에 쓰는 집계를 만든다.

    히스테리시스를 통과한 확정 상태(`states`)가 있으면 그것으로 센다. 없으면
    프레임 판정을 그대로 센다. 안내 화면은 언제나 확정 상태를 봐야 한다.
    """
    counts = {"total": len(readings), "occupied": 0, "free": 0,
              "uncertain": 0, "straddling": 0}
    for reading in readings:
        state = states.get(reading.slot_code, reading.state) if states \
            else reading.state
        if state is SlotState.OCCUPIED:
            counts["occupied"] += 1
        elif state is SlotState.FREE:
            counts["free"] += 1
        else:
            counts["uncertain"] += 1
        if reading.straddling:
            counts["straddling"] += 1
    return counts


def occupancy_rate(counts: dict[str, int]) -> float:
    """점유율. UNCERTAIN 은 분모에서 빼지 않는다.

    보류 면을 분모에서 빼면 카메라가 흐린 날 점유율이 갑자기 100%에 가까워
    진다. 분모를 전체 면 수로 고정하면 보류가 많을 때 점유율이 낮게 나오고,
    그쪽이 안내 화면에서 덜 위험하다.
    """
    total = counts.get("total", 0)
    if total <= 0:
        return 0.0
    return counts.get("occupied", 0) / total
