"""인수·반납 촬영 계획표.

촬영 조건과 "예약 번호 / 실제 차량번호" 짝을 미리 표로 적어 두고, 그 표대로
합성 이미지를 만든다. 계획표를 코드로 두는 이유는 평가 단계에서 정답
(같은 차인가 다른 차인가)이 필요하기 때문이다. 이미지 파일 이름에 정답을
숨겨 두면 나중에 반드시 꼬인다.
"""

from __future__ import annotations

from dataclasses import dataclass, asdict

from fleet import unique_fleet


@dataclass(frozen=True)
class Condition:
    """촬영 조건 한 가지."""

    name: str
    scene: str        # INDOOR(실내 주차장) / OUTDOOR(야외 주차장)
    light: str        # DAY(주간) / NIGHT(야간)
    tilt_deg: float   # 카메라 기울어짐(도)
    blur: int         # 가우시안 흐림 커널(0이면 없음)


CONDITIONS: list[Condition] = [
    Condition("indoor_day", "INDOOR", "DAY", 0.0, 0),
    Condition("outdoor_day_tilt", "OUTDOOR", "DAY", 7.0, 0),
    Condition("indoor_night", "INDOOR", "NIGHT", 2.0, 3),
    Condition("outdoor_night_tilt", "OUTDOOR", "NIGHT", 11.0, 5),
    Condition("indoor_day_blur", "INDOOR", "DAY", 3.0, 7),
]


@dataclass(frozen=True)
class Capture:
    """촬영 한 건. 예약 번호와 실제 차량번호가 다를 수 있다."""

    case_id: str
    contract_no: str
    reserved_plate: str      # 예약·계약에 적힌 번호
    actual_plate: str        # 카메라 앞에 실제로 서 있는 차의 번호
    condition: str           # Condition.name
    truth: str               # SAME / DIFF_ONE_CHAR / DIFF_HANGUL / DIFF_FULL

    @property
    def same_vehicle(self) -> bool:
        """정답. 같은 차인가."""
        return self.truth == "SAME"

    def file_name(self) -> str:
        return f"{self.case_id}_{self.condition}.jpg"


def build_plan() -> list[Capture]:
    """촬영 계획표를 만든다. 호출할 때마다 같은 결과가 나와야 한다."""
    fleet = unique_fleet()
    plan: list[Capture] = []
    serial = 0

    def add(reserved: str, actual: str, truth: str, condition: Condition) -> None:
        nonlocal serial
        serial += 1
        plan.append(Capture(f"c{serial:02d}", f"RC-2026-{serial:04d}",
                            reserved, actual, condition.name, truth))

    # ① 같은 차를 찍은 정상 촬영 25건(차량 5대 × 조건 5가지)
    for vehicle in fleet[:5]:
        for condition in CONDITIONS:
            add(vehicle.plate, vehicle.plate, "SAME", condition)

    # ② 번호가 한 글자만 다른 실제 다른 차 8건
    one_char = [("34허1721", "34허1727"), ("34허1727", "34허1721"),
                ("61호3045", "61호3845"), ("61호3845", "61호3045"),
                ("12허9080", "12허9086"), ("12허9086", "12허9080"),
                ("45허3013", "45허3013"), ("59호1353", "59호1353")]
    for index, (reserved, actual) in enumerate(one_char):
        truth = "SAME" if reserved == actual else "DIFF_ONE_CHAR"
        add(reserved, actual, truth, CONDITIONS[index % len(CONDITIONS)])

    # ③ 용도 문자만 다른 차 4건. 사람 눈에도 가장 놓치기 쉬운 짝이다.
    hangul_pairs = [("34허1721", "34하1721"), ("34하1721", "34허1721"),
                    ("61호3045", "61호3045"), ("88호2210", "88호2210")]
    for index, (reserved, actual) in enumerate(hangul_pairs):
        truth = "SAME" if reserved == actual else "DIFF_HANGUL"
        add(reserved, actual, truth, CONDITIONS[(index + 2) % len(CONDITIONS)])

    # ④ 전혀 다른 차 4건. 담당자가 주차 구역을 잘못 찾아간 경우다.
    full_pairs = [("34허1721", "27하5538"), ("88호2210", "45허3013"),
                  ("12허9080", "59호1353"), ("27하5538", "61호3845")]
    for index, (reserved, actual) in enumerate(full_pairs):
        add(reserved, actual, "DIFF_FULL", CONDITIONS[(index + 1) % len(CONDITIONS)])

    return plan


def condition_of(name: str) -> Condition:
    for condition in CONDITIONS:
        if condition.name == name:
            return condition
    raise KeyError(f"알 수 없는 촬영 조건: {name}")


def summary(plan: list[Capture]) -> dict[str, int]:
    counts: dict[str, int] = {}
    for capture in plan:
        counts[capture.truth] = counts.get(capture.truth, 0) + 1
    return counts


if __name__ == "__main__":
    plan = build_plan()
    print(f"촬영 계획 {len(plan)}건")
    for truth, count in sorted(summary(plan).items()):
        print(f"  {truth:<15} {count:>3}건")
    print()
    for capture in plan[:6]:
        print("  " + str(asdict(capture)))
