"""충전소 전체를 들고 있는 메모리 저장소.

HTTP 요청은 여러 스레드에서 들어오므로 상태를 고치는 구간은 잠금으로
감싼다. 모의 서버라고 잠금을 빼면, 같은 충전기에 start 요청이 두 번
동시에 들어왔을 때 세션이 두 개 열린다. 그러면 교재의 중복 세션
방어를 시험할 때 어느 쪽이 깨진 것인지 알 수 없게 된다.

`advance` 는 요청이 들어올 때마다 불린다. 백그라운드 스레드로 시간을
흘리지 않고 요청 시점에 따라잡는 방식을 택했다. 서버가 쉬는 동안
전력량이 늘어나지 않으므로 재현성이 좋다.
"""

from __future__ import annotations

import threading
from datetime import timedelta

from charger import Charger
from clock import SimClock
from config import SimConfig
from state import ChargerState


class ChargerStore:
    """충전기 여섯 대와 모의 시계를 묶어 관리한다."""

    def __init__(self, cfg: SimConfig) -> None:
        self.cfg = cfg
        self.clock = SimClock(scale=cfg.time_scale)
        self.lock = threading.RLock()
        self.chargers: dict[str, Charger] = {
            spec.charger_id: Charger(spec) for spec in cfg.chargers
        }
        self.seq = 0

    # ------------------------------------------------------------ 시간 진행
    def advance(self) -> None:
        """모의 시각을 현재로 맞추고, 자동으로 일어날 전이를 처리한다."""
        now = self.clock.now()
        with self.lock:
            for charger in self.chargers.values():
                self._auto(charger, now)
                charger.tick(now)

    def _auto(self, charger: Charger, now) -> None:
        """사람이 누르지 않아도 충전기가 스스로 넘어가는 전이."""
        if charger.state is ChargerState.PREPARING and charger.history:
            since = _since(charger, now)
            if since >= self.cfg.prepare_sec:
                charger.energize(now)

    # ------------------------------------------------------------ 조회
    def list_all(self) -> list[dict]:
        with self.lock:
            return [c.summary_json() for c in self.chargers.values()]

    def get(self, charger_id: str) -> Charger | None:
        return self.chargers.get(charger_id)

    # ------------------------------------------------------------ 명령
    def next_session_id(self) -> str:
        with self.lock:
            self.seq += 1
            return f"SIM-{self.seq:04d}"

    def start(self, charger: Charger, plate: str | None) -> dict:
        """충전 시작. 이미 쓰는 중이면 409 로 거절한다."""
        now = self.clock.now()
        with self.lock:
            if charger.state is not ChargerState.AVAILABLE:
                return {"error": "CHARGER_BUSY",
                        "message": f"{charger.spec.charger_id} 은 "
                                   f"{charger.state.value} 상태다",
                        "state": charger.state.value}
            session_id = self.next_session_id()
            charger.start(now, session_id, plate)
            return charger.status_json(now)

    def stop(self, charger: Charger) -> dict:
        """충전 종료. 전류만 끊고 커넥터는 꽂힌 상태로 남긴다."""
        now = self.clock.now()
        with self.lock:
            if charger.state is ChargerState.CHARGING:
                charger.finish(now)
            elif charger.state is ChargerState.PREPARING:
                # 전류가 흐르기 전에 끊으면 충전량 0 으로 끝난다.
                charger.ended_at = now
                charger.to(ChargerState.AVAILABLE, now)
                charger.unplugged_at = now
            else:
                return {"error": "NOT_CHARGING",
                        "message": f"{charger.spec.charger_id} 은 충전 중이 아니다",
                        "state": charger.state.value}
            return charger.status_json(now)

    def unplug(self, charger: Charger) -> dict:
        """커넥터 분리. 장기 점유가 끝나는 시점이다."""
        now = self.clock.now()
        with self.lock:
            if charger.state is not ChargerState.FINISHING:
                return {"error": "NOT_FINISHING",
                        "message": "종료 대기 상태가 아니다",
                        "state": charger.state.value}
            charger.unplug(now)
            return charger.status_json(now)

    def inject_fault(self, charger: Charger) -> dict:
        now = self.clock.now()
        with self.lock:
            charger.fault(now)
            return charger.status_json(now)

    def reset(self) -> dict:
        """모든 충전기를 초기 상태로 되돌린다.

        교재의 터미널 출력을 다시 뽑을 때 서버를 재시작하지 않아도 되게
        하려고 둔 실습용 경로다. 실제 충전기에는 이런 기능이 없다.
        """
        with self.lock:
            self.clock = SimClock(scale=self.cfg.time_scale)
            self.chargers = {spec.charger_id: Charger(spec)
                             for spec in self.cfg.chargers}
            self.seq = 0
            return {"reset": True, "chargers": len(self.chargers),
                    "simTime": self.clock.iso()}

    def recover(self, charger: Charger) -> dict:
        now = self.clock.now()
        with self.lock:
            charger.state = ChargerState.AVAILABLE
            charger.fault_code = None
            charger.session_id = None
            charger.history.append((now.isoformat(timespec="seconds"), "AVAILABLE"))
            return charger.status_json(now)


def _since(charger: Charger, now) -> float:
    """마지막 상태 전이로부터 흐른 모의 초."""
    from datetime import datetime
    last = charger.history[-1][0]
    moment = datetime.fromisoformat(last)
    return (now - moment) / timedelta(seconds=1)
