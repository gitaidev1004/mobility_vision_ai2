"""충전기 한 대의 모형.

적산 전력량(meter)을 정수 Wh 로 들고 있는 점이 중요하다. 충전량은 요금과
직결되므로 부동소수로 누적하면 몇 시간 뒤 값이 미세하게 어긋난다. 전류와
전압은 표시용 실수로 두고, 누적값만 정수로 관리한다.

충전 종료 시각(`ended_at`)과 커넥터 분리 시각(`unplugged_at`)을 따로 둔 것이
이 장의 핵심 설계다. 전류가 멈춘 시각은 충전기가 알지만, 차가 떠난 시각은
충전기가 모른다. 커넥터를 뽑지 않고 그냥 서 있는 차가 바로 장기 점유다.
"""

from __future__ import annotations

from dataclasses import dataclass, field
from datetime import datetime

from config import ChargerSpec
from state import ChargerState, is_energized, move


@dataclass
class Charger:
    """모의 충전기 한 대의 현재 상태."""

    spec: ChargerSpec
    state: ChargerState = ChargerState.AVAILABLE
    session_id: str | None = None
    plate: str | None = None
    started_at: datetime | None = None
    ended_at: datetime | None = None
    unplugged_at: datetime | None = None
    energy_mwh: int = 0        # 적산 전력량을 mWh 정수로 들고 있는다
    soc_percent: int = 0
    fault_code: str | None = None
    _last_tick: datetime | None = field(default=None, repr=False)
    history: list[tuple[str, str]] = field(default_factory=list, repr=False)

    # ------------------------------------------------------------ 상태 전이
    def to(self, target: ChargerState, now: datetime) -> None:
        """전이표를 통과한 상태 변경만 받아들이고 이력을 남긴다."""
        self.state = move(self.state, target)
        self.history.append((now.isoformat(timespec="seconds"), target.value))

    def start(self, now: datetime, session_id: str, plate: str | None) -> None:
        """충전 시작 요청. 커넥터가 꽂혔다는 뜻이며 아직 전류는 없다."""
        self.to(ChargerState.PREPARING, now)
        self.session_id = session_id
        self.plate = plate
        self.started_at = None
        self.ended_at = None
        self.unplugged_at = None
        self.energy_mwh = 0
        self.soc_percent = 12
        self.fault_code = None
        self._last_tick = now

    def energize(self, now: datetime) -> None:
        """전류가 흐르기 시작한다. 이 시각이 충전 시작 시각이다."""
        self.to(ChargerState.CHARGING, now)
        self.started_at = now
        self._last_tick = now

    def finish(self, now: datetime) -> None:
        """전류가 멈춘다. 커넥터는 아직 꽂혀 있다."""
        self.to(ChargerState.FINISHING, now)
        self.ended_at = now

    def unplug(self, now: datetime) -> None:
        """커넥터를 뽑는다. 차량이 구역을 떠났다고 볼 수 있는 유일한 신호다."""
        self.to(ChargerState.AVAILABLE, now)
        self.unplugged_at = now
        self.session_id = None
        self.plate = None

    def fault(self, now: datetime, code: str = "GroundFailure") -> None:
        """충전기 고장. 세션 정보는 지우지 않는다. 복구 후 맞춰야 하기 때문이다."""
        self.state = ChargerState.FAULTED
        self.fault_code = code
        self.history.append((now.isoformat(timespec="seconds"), "FAULTED"))

    # ------------------------------------------------------------ 적산
    @property
    def energy_wh(self) -> int:
        """밖으로 내보내는 적산값은 Wh 정수다."""
        return self.energy_mwh // 1000

    def tick(self, now: datetime) -> None:
        """경과 시간만큼 전력량을 누적한다.

        Wh 단위로 int() 를 씌워 더하면 한 번에 1Wh 미만인 구간이 전부
        버려진다. 폴링이 잦을수록 손실이 커져, 초 단위로 긁는 실제
        운영에서는 적산값이 눈에 띄게 적게 나온다. 처음 이렇게 만들었다가
        6분 충전에서 4Wh 가 나오는 것을 보고 mWh 정수 누적으로 고쳤다.
        금액과 직결되는 값에 부동소수를 쓸 수 없으므로, 단위를 천 배 잘게
        쪼개 정수로만 더하는 쪽을 택했다.
        """
        if self._last_tick is None:
            self._last_tick = now
            return
        seconds = (now - self._last_tick).total_seconds()
        self._last_tick = now
        if seconds <= 0 or not is_energized(self.state):
            return
        # 배터리가 찰수록 전류가 줄어드는 특성을 거칠게 반영한다.
        taper = 1.0 if self.soc_percent < 80 else 0.35
        milliwatt = self.spec.power_kw * 1_000_000.0 * taper
        self.energy_mwh += int(milliwatt * seconds / 3600.0)
        # 60kWh 배터리를 가정해 SOC 를 환산한다.
        self.soc_percent = min(100, 12 + int(self.energy_wh / 600))

    def current_a(self) -> float:
        """현재 전류. 장기 점유 판정에서 '충전 중'을 확정하는 최종 근거다."""
        if not is_energized(self.state):
            return 0.0
        taper = 1.0 if self.soc_percent < 80 else 0.35
        volt = 400.0 if self.spec.is_fast else 220.0
        return round(self.spec.power_kw * 1000.0 * taper / volt, 1)

    # ------------------------------------------------------------ 직렬화
    def status_json(self, now: datetime) -> dict:
        """GET /chargers/{id}/status 응답 본문."""
        return {
            "chargerId": self.spec.charger_id,
            "stationId": self.spec.station_id,
            "bayCode": self.spec.bay_code,
            "kind": self.spec.kind,
            "state": self.state.value,
            "sessionId": self.session_id,
            "plate": self.plate,
            "currentA": self.current_a(),
            "energyWh": self.energy_wh,
            "socPercent": self.soc_percent,
            "startedAt": _iso(self.started_at),
            "endedAt": _iso(self.ended_at),
            "unpluggedAt": _iso(self.unplugged_at),
            "faultCode": self.fault_code,
            "reportedAt": _iso(now),
        }

    def meter_json(self, now: datetime) -> dict:
        """GET /chargers/{id}/meter 응답 본문. 적산값만 가볍게 돌려준다."""
        return {
            "chargerId": self.spec.charger_id,
            "sessionId": self.session_id,
            "energyWh": self.energy_wh,
            "socPercent": self.soc_percent,
            "currentA": self.current_a(),
            "reportedAt": _iso(now),
        }

    def summary_json(self) -> dict:
        """GET /chargers 목록 응답의 한 항목."""
        return {
            "chargerId": self.spec.charger_id,
            "bayCode": self.spec.bay_code,
            "kind": self.spec.kind,
            "powerKw": self.spec.power_kw,
            "connector": self.spec.connector,
            "state": self.state.value,
        }


def _iso(moment: datetime | None) -> str | None:
    return None if moment is None else moment.isoformat(timespec="seconds")
