"""충전기 상태를 업무 상태로 옮기는 변환기.

충전기가 보고하는 다섯 상태와 업무가 쓰는 세션 상태는 일대일이 아니다.
FINISHING 은 충전기 입장에서 "전류 끊고 커넥터 대기"지만, 업무
입장에서는 "충전 완료, 체류 시간 계산 시작"이다. 같은 사실을 서로 다른
이름으로 부르는 지점에 변환기를 두지 않으면, 두 이름이 코드 전체에
섞여 돌아다닌다.

`to_occupancy_input` 이 이 파일의 핵이다. 장기 점유 판정기가 받을 네
가지 값(종료 시각, 마지막 관측 시각, 충전기 종류, 데이터 누락 여부)을
한자리에서 만든다. 이 함수 하나만 보면 판정의 입력이 어디서 왔는지
전부 알 수 있다.
"""

from __future__ import annotations

from dataclasses import dataclass
from datetime import datetime, timedelta, timezone

try:
    from .models import ChargerStatus
except ImportError:  # pragma: no cover
    from models import ChargerStatus

KST = timezone(timedelta(hours=9))

#: 충전기 상태 → 업무 세션 상태
SESSION_STATE = {
    "AVAILABLE": "CLOSED",
    "PREPARING": "PREPARING",
    "CHARGING": "CHARGING",
    "FINISHING": "FINISHING",
    "FAULTED": "ERROR",
}

#: 충전기 상태 → 화면에 보일 한국어 라벨
DISPLAY_LABEL = {
    "AVAILABLE": "이용 가능",
    "PREPARING": "준비 중",
    "CHARGING": "충전 중",
    "FINISHING": "충전 완료",
    "FAULTED": "점검 필요",
}


@dataclass(frozen=True)
class OccupancyInput:
    """장기 점유 판정기에 넘길 입력 묶음."""

    charger_id: str
    charger_kind: str              # FAST / SLOW
    charge_ended_at: datetime | None
    last_seen_at: datetime | None  # 카메라가 차량을 마지막으로 본 시각
    data_gap_sec: int              # 충전기 응답이 끊긴 시간
    plate: str | None
    session_id: str | None

    def as_args(self) -> list[str]:
        """순수 자바 하네스에 넘기기 좋은 문자열 인수로 바꾼다."""
        return [self.charger_kind,
                _iso(self.charge_ended_at) or "-",
                _iso(self.last_seen_at) or "-",
                str(self.data_gap_sec)]


def session_state(status: ChargerStatus) -> str:
    """충전기 상태 문자열을 업무 세션 상태로 바꾼다."""
    return SESSION_STATE.get(status.state, "UNKNOWN")


def display_label(state: str) -> str:
    return DISPLAY_LABEL.get(state, "알 수 없음")


def to_occupancy_input(status: ChargerStatus, last_seen_at: datetime | None,
                       data_gap_sec: int) -> OccupancyInput:
    """판정기 입력을 만든다.

    종료 시각을 그대로 쓰지 않고 한 번 걸러낸다. 전류가 아직 흐르는데
    종료 시각이 채워져 있는 응답을 실제로 받은 적이 있다. 충전기가
    재부팅되며 이전 세션의 값을 그대로 올려 보낸 경우였다. 전류가 흐르면
    종료 시각을 무시하는 쪽이 안전하다.
    """
    ended = None if status.is_charging else status.ended_at
    return OccupancyInput(
        charger_id=status.charger_id,
        charger_kind=status.kind,
        charge_ended_at=ended,
        last_seen_at=last_seen_at,
        data_gap_sec=max(0, data_gap_sec),
        plate=status.plate,
        session_id=status.session_id,
    )


def _iso(moment: datetime | None) -> str | None:
    return None if moment is None else moment.isoformat(timespec="seconds")
