"""충전기 상태 기계 정의.

실제 충전기는 OCPP 규격의 상태를 보고한다. 이 교재에서는 장기 점유 판정에
필요한 최소 집합만 남겨 다섯 가지로 줄였다. 상태를 줄이는 것이 목적이 아니라,
"어느 상태에서 어느 상태로 갈 수 있는가"를 코드로 못 박는 것이 목적이다.
전이표가 없으면 CHARGING 에서 곧바로 AVAILABLE 로 뛰는 보고가 들어와도
업무 서버가 그것을 이상으로 인식하지 못한다.

외부 패키지에 의존하지 않으므로 모의 충전기 서버와 업무 서버 양쪽에서
그대로 가져다 쓸 수 있다.
"""

from __future__ import annotations

from enum import Enum


class ChargerState(str, Enum):
    """충전기가 보고하는 상태."""

    AVAILABLE = "AVAILABLE"    # 비어 있고 즉시 사용 가능
    PREPARING = "PREPARING"    # 커넥터는 꽂혔으나 아직 전류가 흐르지 않음
    CHARGING = "CHARGING"      # 전류가 흐르는 중
    FINISHING = "FINISHING"    # 충전은 끝났고 커넥터가 아직 꽂혀 있음
    FAULTED = "FAULTED"        # 충전기 자체 고장


#: 허용되는 상태 전이. 키에서 값으로만 갈 수 있다.
TRANSITIONS: dict[ChargerState, tuple[ChargerState, ...]] = {
    ChargerState.AVAILABLE: (ChargerState.PREPARING, ChargerState.FAULTED),
    ChargerState.PREPARING: (ChargerState.CHARGING, ChargerState.AVAILABLE,
                             ChargerState.FAULTED),
    ChargerState.CHARGING: (ChargerState.FINISHING, ChargerState.FAULTED),
    ChargerState.FINISHING: (ChargerState.AVAILABLE, ChargerState.FAULTED),
    ChargerState.FAULTED: (ChargerState.AVAILABLE,),
}

#: 전류가 실제로 흐르는 상태. 장기 점유 판정의 기준이 된다.
ENERGIZED = (ChargerState.CHARGING,)

#: 커넥터가 꽂혀 있는 상태. 차량이 구역을 차지하고 있다는 뜻이다.
PLUGGED = (ChargerState.PREPARING, ChargerState.CHARGING, ChargerState.FINISHING)


class IllegalTransition(Exception):
    """전이표에 없는 상태 변경 요청."""

    def __init__(self, source: ChargerState, target: ChargerState) -> None:
        super().__init__(f"{source.value} -> {target.value} 전이는 허용되지 않는다")
        self.source = source
        self.target = target


def can_move(source: ChargerState, target: ChargerState) -> bool:
    """source 에서 target 으로 갈 수 있는지 돌려준다."""
    return target in TRANSITIONS.get(source, ())


def move(source: ChargerState, target: ChargerState) -> ChargerState:
    """전이를 검사하고 새 상태를 돌려준다. 어긋나면 예외를 던진다."""
    if not can_move(source, target):
        raise IllegalTransition(source, target)
    return target


def is_energized(state: ChargerState) -> bool:
    """전류가 흐르는 상태인지 판단한다."""
    return state in ENERGIZED


def is_plugged(state: ChargerState) -> bool:
    """커넥터가 꽂혀 있는 상태인지 판단한다."""
    return state in PLUGGED
