"""충전기 폴링 작업자.

웹 서버와 다른 프로세스로 돈다. 하는 일은 단순하다. 충전기 목록을 훑어
상태를 받아 오고, 성공·실패를 누락 추적기에 적고, 업무 서버가 쓸 수 있는
모양으로 바꿔 넘긴다.

어려운 부분은 '한 대가 느릴 때 나머지가 밀리지 않게 하는 것'이다. 충전기
여섯 대를 차례로 돌 때 한 대가 2초씩 세 번 재시도하면 6초가 걸리고,
폴링 주기가 10초면 나머지 다섯 대 몫으로 4초만 남는다. 그래서 한 바퀴에
쓸 수 있는 전체 시간을 먼저 정하고, 남은 시간이 없으면 그 바퀴를 포기한다.
포기한 충전기는 누락으로 기록되고, 누락이 쌓이면 UNKNOWN 판정으로 간다.
못 받은 것을 못 받았다고 적는 것이 이 작업자의 가장 중요한 일이다.
"""

from __future__ import annotations

import logging
import time
from dataclasses import dataclass, field
from datetime import datetime, timedelta, timezone

try:
    from .charger_client import (ChargerClient, ChargerError, ChargerRejected,
                                 ChargerTimeout)
    from .gap_tracker import GapTracker
    from .mapper import OccupancyInput, session_state, to_occupancy_input
    from .models import ChargerStatus
except ImportError:  # 단독 실행
    from charger_client import (ChargerClient, ChargerError, ChargerRejected,
                                ChargerTimeout)
    from gap_tracker import GapTracker
    from mapper import OccupancyInput, session_state, to_occupancy_input
    from models import ChargerStatus

KST = timezone(timedelta(hours=9))
log = logging.getLogger("charger.sync")


@dataclass
class PollOutcome:
    """폴링 한 바퀴의 결과."""

    polled_at: datetime
    statuses: dict[str, ChargerStatus] = field(default_factory=dict)
    failures: dict[str, str] = field(default_factory=dict)
    skipped: list[str] = field(default_factory=list)
    elapsed_ms: int = 0

    @property
    def ok_count(self) -> int:
        return len(self.statuses)

    def summary(self) -> str:
        return (f"{self.polled_at:%H:%M:%S}  성공 {self.ok_count} · "
                f"실패 {len(self.failures)} · 건너뜀 {len(self.skipped)} · "
                f"{self.elapsed_ms}ms")


class ChargerSyncWorker:
    """충전기 상태를 주기적으로 긁어 온다."""

    def __init__(self, client: ChargerClient, charger_ids: list[str],
                 tracker: GapTracker | None = None,
                 cycle_budget_sec: float = 8.0) -> None:
        self.client = client
        self.charger_ids = charger_ids
        self.tracker = tracker or GapTracker()
        self.cycle_budget_sec = cycle_budget_sec
        self.last_seen: dict[str, datetime] = {}

    # ------------------------------------------------------------ 한 바퀴
    def poll_once(self) -> PollOutcome:
        """충전기 전체를 한 바퀴 돈다. 예산을 넘기면 남은 것은 건너뛴다."""
        started = time.monotonic()
        outcome = PollOutcome(polled_at=datetime.now(KST))

        for charger_id in self.charger_ids:
            if time.monotonic() - started > self.cycle_budget_sec:
                outcome.skipped.append(charger_id)
                self.tracker.fail(charger_id, "CYCLE_BUDGET")
                continue
            try:
                status = self.client.status(charger_id)
            except ChargerRejected as exc:
                # 업무 거절은 통신 장애가 아니다. 누락으로 세지 않는다.
                outcome.failures[charger_id] = f"REJECTED {exc.status}"
                log.warning("%s 거절 응답: %s", charger_id, exc)
                continue
            except ChargerTimeout as exc:
                outcome.failures[charger_id] = "TIMEOUT"
                self.tracker.fail(charger_id, str(exc))
                continue
            except ChargerError as exc:
                outcome.failures[charger_id] = type(exc).__name__
                self.tracker.fail(charger_id, str(exc))
                continue

            self.tracker.ok(charger_id)
            outcome.statuses[charger_id] = status

        outcome.elapsed_ms = int((time.monotonic() - started) * 1000)
        return outcome

    # ------------------------------------------------------------ 판정 입력
    def build_inputs(self, outcome: PollOutcome) -> list[OccupancyInput]:
        """이번 바퀴의 결과를 장기 점유 판정 입력으로 바꾼다.

        실패한 충전기도 빠뜨리지 않는다. 응답을 못 받은 충전기야말로
        UNKNOWN 판정이 필요한 대상이기 때문이다. 성공한 것만 넘기면
        통신이 끊긴 구역은 판정 대상에서 조용히 사라진다.
        """
        now = datetime.now(KST)
        inputs: list[OccupancyInput] = []

        for charger_id, status in outcome.statuses.items():
            if status.is_plugged:
                self.last_seen[charger_id] = now
            inputs.append(to_occupancy_input(
                status,
                last_seen_at=self.last_seen.get(charger_id),
                data_gap_sec=int(self.tracker.gap_sec(charger_id, now)),
            ))

        for charger_id in list(outcome.failures) + outcome.skipped:
            gap = int(self.tracker.gap_sec(charger_id, now))
            inputs.append(OccupancyInput(
                charger_id=charger_id,
                charger_kind="SLOW",   # 모르면 느슨한 쪽으로 둔다
                charge_ended_at=None,
                last_seen_at=self.last_seen.get(charger_id),
                data_gap_sec=gap,
                plate=None,
                session_id=None,
            ))
        return inputs

    # ------------------------------------------------------------ 반복
    def run_forever(self, interval_sec: float = 10.0,
                    rounds: int = 0) -> list[PollOutcome]:
        """주기적으로 폴링한다. rounds 가 0 이면 멈추지 않는다."""
        history: list[PollOutcome] = []
        turn = 0
        while rounds == 0 or turn < rounds:
            turn += 1
            outcome = self.poll_once()
            history.append(outcome)
            log.info("폴링 %d회차 %s", turn, outcome.summary())
            for charger_id, status in outcome.statuses.items():
                log.debug("  %s %s %s", charger_id, status.state,
                          session_state(status))
            if rounds == 0 or turn < rounds:
                time.sleep(interval_sec)
        return history
