"""평가용 등록 차량·예약 차량 목록을 만든다.

업무 서버 없이 인식 파이프라인만 떼어 측정하려면 대조할 목록이
있어야 한다. 이 모듈은 01_dataset 이 만든 manifest.json 의 정답
번호를 세 묶음으로 갈라 '입주민 등록 차량', '방문 예약 차량',
'둘 다 아닌 차량'을 만든다.

묶는 기준을 파일 순서가 아니라 네 장씩 묶인 조건 그룹으로 잡은
이유가 있다. manifest 는 day/night/rain/tilt 를 번갈아 쓰므로,
네 장 단위로 끊으면 어느 묶음에나 네 가지 조건이 고르게 들어간다.
그래야 '야간 사진이 전부 미등록으로 몰려서 정확도가 높게 나오는'
착시를 피할 수 있다.
"""

from __future__ import annotations

import json
from dataclasses import dataclass
from datetime import datetime, timedelta, timezone
from pathlib import Path

KST = timezone(timedelta(hours=9))

# 평가 기준 시각. 측정 결과가 실행 날짜에 따라 달라지면 비교가 안 되므로
# 고정된 시각을 쓴다.
REFERENCE_NOW = datetime(2026, 3, 12, 19, 30, tzinfo=KST)

REGISTERED = "REGISTERED"
RESERVED = "RESERVED"
UNKNOWN = "UNKNOWN"


@dataclass(frozen=True)
class Reservation:
    """방문 예약 한 건."""

    plate: str
    household: str
    visit_from: datetime
    visit_to: datetime

    def covers(self, moment: datetime) -> bool:
        return self.visit_from <= moment <= self.visit_to


@dataclass(frozen=True)
class Fixture:
    """평가에 필요한 세 가지 목록."""

    registered: list[str]
    reservations: list[Reservation]
    truth: dict[str, str]          # 번호 -> 정답 분류

    @property
    def reserved_plates(self) -> list[str]:
        return [r.plate for r in self.reservations]

    def pool(self) -> list[str]:
        """게이트가 가지고 있는 전체 대조 목록."""
        return self.registered + self.reserved_plates


def load_manifest(path: str | Path) -> list[dict[str, str]]:
    data = json.loads(Path(path).read_text(encoding="utf-8"))
    return data["items"]


def build(manifest_path: str | Path = "data/samples/manifest.json") -> Fixture:
    """manifest 를 네 장짜리 그룹으로 끊어 세 묶음을 만든다."""
    items = load_manifest(manifest_path)
    registered: list[str] = []
    reservations: list[Reservation] = []
    truth: dict[str, str] = {}

    for index, item in enumerate(items):
        plate = item["plate"]
        group = index // 4
        if group < 4:
            registered.append(plate)
            truth[plate] = REGISTERED
        elif group < 8:
            slot = index % 4
            start = REFERENCE_NOW - timedelta(hours=1 + slot)
            reservations.append(Reservation(
                plate=plate,
                household=f"1{(index % 9) + 1:02d}동 {((index * 7) % 15) + 1}01호",
                visit_from=start,
                visit_to=start + timedelta(hours=4)))
            truth[plate] = RESERVED
        else:
            truth[plate] = UNKNOWN
    return Fixture(registered, reservations, truth)


def summary(fixture: Fixture) -> str:
    counts = {REGISTERED: 0, RESERVED: 0, UNKNOWN: 0}
    for value in fixture.truth.values():
        counts[value] += 1
    return (f"등록 {counts[REGISTERED]}대 · 예약 {counts[RESERVED]}대 · "
            f"미등록 {counts[UNKNOWN]}대")


if __name__ == "__main__":
    fixture = build()
    print(summary(fixture))
    print(f"기준 시각: {REFERENCE_NOW.isoformat()}")
    print("예약 목록 앞 4건")
    for reservation in fixture.reservations[:4]:
        print(f"  {reservation.plate}  {reservation.household}  "
              f"{reservation.visit_from:%m-%d %H:%M} ~ "
              f"{reservation.visit_to:%m-%d %H:%M}")
