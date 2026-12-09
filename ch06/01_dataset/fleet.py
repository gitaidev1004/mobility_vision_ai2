"""렌터카 보유 차량 명부와 인수·반납 촬영 계획.

실습 데이터는 "같은 차를 찍었다"와 "다른 차를 찍었다"가 섞여 있어야 쓸모가
있다. 특히 **예약 번호와 한 글자만 다른 차량**을 일부러 명부에 넣어 둔다.
현장에서 사고가 나는 자리가 바로 거기이기 때문이다. 같은 차종을 연달아
입고하면 번호가 한 자리만 다른 차가 같은 지점에 서 있는 일이 실제로 흔하다.
"""

from __future__ import annotations

from dataclasses import dataclass


@dataclass(frozen=True)
class Vehicle:
    """보유 차량 한 대."""

    plate: str          # 차량번호(정규화된 형식)
    model: str          # 차종
    grade: str          # 차급
    year: int           # 연식
    odometer: int       # 현재 누적 주행거리(km)

    def is_rental_plate(self) -> bool:
        """렌터카 용도 문자(허·하·호)를 쓰는 번호판인가."""
        return any(char in "허하호" for char in self.plate)


# 보유 차량 12대. 2·3·4번과 5·6번은 번호가 한 글자만 다르다.
FLEET: list[Vehicle] = [
    Vehicle("34허1721", "아반떼 CN7", "준중형", 2024, 31_250),
    Vehicle("34허1727", "아반떼 CN7", "준중형", 2024, 28_410),
    Vehicle("34허1727", "아반떼 CN7", "준중형", 2024, 28_410),
    Vehicle("34하1721", "쏘나타 DN8", "중형", 2023, 54_900),
    Vehicle("61호3045", "K5 DL3", "중형", 2025, 8_120),
    Vehicle("61호3845", "K5 DL3", "중형", 2025, 9_640),
    Vehicle("12허9080", "셀토스 SP2", "소형 SUV", 2024, 41_300),
    Vehicle("12허9086", "투싼 NX4", "중형 SUV", 2024, 22_780),
    Vehicle("27하5538", "카니발 KA4", "승합", 2023, 77_050),
    Vehicle("88호2210", "그랜저 GN7", "준대형", 2025, 5_430),
    Vehicle("45허3013", "레이 TAM", "경형", 2022, 93_600),
    Vehicle("59호1353", "모닝 JA", "경형", 2023, 68_220),
]

# 중복 등록된 차량번호는 명부 점검에서 걸러 낸다(일부러 넣어 둔 오류다).
DUPLICATED_PLATE = "34허1727"


def by_plate(plate: str) -> Vehicle | None:
    """차량번호로 차량을 찾는다. 없으면 None."""
    for vehicle in FLEET:
        if vehicle.plate == plate:
            return vehicle
    return None


def unique_fleet() -> list[Vehicle]:
    """중복 번호를 한 대로 줄인 명부를 돌려준다."""
    seen: set[str] = set()
    result: list[Vehicle] = []
    for vehicle in FLEET:
        if vehicle.plate in seen:
            continue
        seen.add(vehicle.plate)
        result.append(vehicle)
    return result


def one_char_neighbours(plate: str) -> list[str]:
    """명부 안에서 그 번호와 한 글자만 다른 차량번호를 모은다."""
    result = []
    for vehicle in unique_fleet():
        other = vehicle.plate
        if other == plate or len(other) != len(plate):
            continue
        diff = sum(1 for left, right in zip(plate, other) if left != right)
        if diff == 1:
            result.append(other)
    return result


if __name__ == "__main__":
    print(f"보유 차량 {len(FLEET)}대 (중복 제거 {len(unique_fleet())}대)")
    for vehicle in unique_fleet():
        neighbours = one_char_neighbours(vehicle.plate)
        mark = "렌터카" if vehicle.is_rental_plate() else "확인"
        print(f"  {vehicle.plate}  {vehicle.model:<12} {vehicle.grade:<8} "
              f"{vehicle.odometer:>7,}km  {mark}"
              + (f"  ← 한 글자 차이: {', '.join(neighbours)}" if neighbours else ""))
