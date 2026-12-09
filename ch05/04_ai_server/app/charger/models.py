"""충전기 응답을 파이썬 객체로 옮기는 자료형.

딕셔너리를 그대로 들고 다니면 키 이름 오타가 실행 시점까지 숨는다.
충전기 응답은 업무 판정의 입력이므로, 들어온 자리에서 한 번 구조를
확정해 두는 쪽이 낫다.

`stale_sec` 를 응답 안에 넣지 않고 클라이언트가 계산해 채우는 이유는,
충전기가 보고한 시각과 우리가 받은 시각 사이의 차이가 바로 장기 점유
판정의 UNKNOWN 분기를 결정하기 때문이다. 충전기 스스로는 자기 응답이
얼마나 늦었는지 알 수 없다.
"""

from __future__ import annotations

from dataclasses import dataclass, field
from datetime import datetime, timedelta, timezone

KST = timezone(timedelta(hours=9))

PLUGGED_STATES = ("PREPARING", "CHARGING", "FINISHING")


@dataclass(frozen=True)
class ChargerStatus:
    """GET /chargers/{id}/status 의 응답 한 건."""

    charger_id: str
    state: str
    kind: str
    session_id: str | None
    plate: str | None
    current_a: float
    energy_wh: int
    soc_percent: int
    started_at: datetime | None
    ended_at: datetime | None
    unplugged_at: datetime | None
    fault_code: str | None
    reported_at: datetime | None
    received_at: datetime = field(default_factory=lambda: datetime.now(KST))

    @property
    def is_charging(self) -> bool:
        """전류가 흐르고 있는지. 상태 문자열만 믿지 않고 전류도 본다."""
        return self.state == "CHARGING" and self.current_a > 0.5

    @property
    def is_plugged(self) -> bool:
        return self.state in PLUGGED_STATES

    @property
    def is_faulted(self) -> bool:
        return self.state == "FAULTED"

    @property
    def stale_sec(self) -> float:
        """보고 시각과 수신 시각의 차이. 데이터 누락 판단의 근거다."""
        if self.reported_at is None:
            return float("inf")
        return max(0.0, (self.received_at - self.reported_at).total_seconds())

    @classmethod
    def from_json(cls, payload: dict,
                  received_at: datetime | None = None) -> "ChargerStatus":
        """응답 JSON 을 객체로 바꾼다. 없는 키는 모두 None 으로 떨어뜨린다."""
        return cls(
            charger_id=str(payload.get("chargerId", "")),
            state=str(payload.get("state", "UNKNOWN")),
            kind=str(payload.get("kind", "SLOW")),
            session_id=payload.get("sessionId"),
            plate=payload.get("plate"),
            current_a=float(payload.get("currentA") or 0.0),
            energy_wh=int(payload.get("energyWh") or 0),
            soc_percent=int(payload.get("socPercent") or 0),
            started_at=_parse(payload.get("startedAt")),
            ended_at=_parse(payload.get("endedAt")),
            unplugged_at=_parse(payload.get("unpluggedAt")),
            fault_code=payload.get("faultCode"),
            reported_at=_parse(payload.get("reportedAt")),
            received_at=received_at or datetime.now(KST),
        )


@dataclass(frozen=True)
class MeterReading:
    """GET /chargers/{id}/meter 의 응답. 적산값만 가볍게 받는다."""

    charger_id: str
    session_id: str | None
    energy_wh: int
    soc_percent: int
    current_a: float
    reported_at: datetime | None

    @classmethod
    def from_json(cls, payload: dict) -> "MeterReading":
        return cls(
            charger_id=str(payload.get("chargerId", "")),
            session_id=payload.get("sessionId"),
            energy_wh=int(payload.get("energyWh") or 0),
            soc_percent=int(payload.get("socPercent") or 0),
            current_a=float(payload.get("currentA") or 0.0),
            reported_at=_parse(payload.get("reportedAt")),
        )


def _parse(text) -> datetime | None:
    """ISO-8601 문자열을 datetime 으로. 실패하면 None 으로 떨어뜨린다."""
    if not text:
        return None
    try:
        return datetime.fromisoformat(str(text))
    except ValueError:
        return None
