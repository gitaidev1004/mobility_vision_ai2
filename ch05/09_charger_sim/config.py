"""모의 충전기 서버의 설정값.

실제 충전소를 흉내 내려면 급속과 완속을 섞어 두어야 한다. 두 종류의
허용 체류 시간이 다르기 때문에, 장기 점유 판정기를 시험할 때 한 종류만
있으면 분기의 절반을 못 돌린다.

결함 확률을 설정으로 빼 둔 이유는, 교재의 터미널 출력을 재현할 수 있어야
하기 때문이다. SEED 를 고정하면 몇 번째 요청에서 타임아웃이 나는지까지
같아진다.
"""

from __future__ import annotations

from dataclasses import dataclass, field

#: 난수 시드. None 이면 매번 달라진다.
SEED = 20250514

#: 요청 한 건이 응답 없이 멈출 확률
TIMEOUT_RATE = 0.05

#: 요청 한 건이 FAULTED 를 유발할 확률
FAULT_RATE = 0.03

#: 타임아웃을 흉내 낼 때 실제로 멈추는 초. 클라이언트 타임아웃보다 길어야 한다.
TIMEOUT_HANG_SEC = 6.0

#: 모의 시계의 가속 배율. 1초가 이 배수만큼의 모의 시간으로 흐른다.
TIME_SCALE = 60.0

#: PREPARING 에서 CHARGING 으로 넘어가기까지의 모의 초
PREPARE_SEC = 30.0

#: 기본 서버 주소
HOST = "127.0.0.1"
PORT = 8701


@dataclass(frozen=True)
class ChargerSpec:
    """충전기 한 대의 제품 규격."""

    charger_id: str
    station_id: str
    bay_code: str
    kind: str          # FAST(급속) / SLOW(완속)
    power_kw: float    # 정격 출력
    connector: str     # DC_COMBO / AC_TYPE2

    @property
    def is_fast(self) -> bool:
        return self.kind == "FAST"


#: 모의 충전소 한 곳의 충전기 구성. 급속 3대, 완속 3대.
CHARGERS: tuple[ChargerSpec, ...] = (
    ChargerSpec("CHG-A-01", "ST-001", "A-01", "FAST", 100.0, "DC_COMBO"),
    ChargerSpec("CHG-A-02", "ST-001", "A-02", "FAST", 100.0, "DC_COMBO"),
    ChargerSpec("CHG-A-03", "ST-001", "A-03", "FAST", 200.0, "DC_COMBO"),
    ChargerSpec("CHG-B-01", "ST-001", "B-01", "SLOW", 7.0, "AC_TYPE2"),
    ChargerSpec("CHG-B-02", "ST-001", "B-02", "SLOW", 7.0, "AC_TYPE2"),
    ChargerSpec("CHG-B-03", "ST-001", "B-03", "SLOW", 11.0, "AC_TYPE2"),
)


@dataclass
class SimConfig:
    """실행 시점에 바꿀 수 있는 설정 묶음."""

    seed: int | None = SEED
    timeout_rate: float = TIMEOUT_RATE
    fault_rate: float = FAULT_RATE
    timeout_hang_sec: float = TIMEOUT_HANG_SEC
    time_scale: float = TIME_SCALE
    prepare_sec: float = PREPARE_SEC
    chargers: tuple[ChargerSpec, ...] = field(default=CHARGERS)

    def find(self, charger_id: str) -> ChargerSpec | None:
        for spec in self.chargers:
            if spec.charger_id == charger_id:
                return spec
        return None
