"""결함 주입기.

오류 처리 코드는 오류가 나지 않으면 한 번도 실행되지 않는다. 그래서
모의 충전기는 일부러 실패한다. 실패 종류를 두 가지로 나눈 이유는
클라이언트가 대응해야 하는 방식이 서로 다르기 때문이다.

- 타임아웃: 응답이 아예 오지 않는다. 재시도로 복구될 수 있다.
- FAULTED: 응답은 정상이지만 내용이 "고장"이다. 재시도해도 같다.

재시도로 복구되지 않는 실패를 재시도하면 충전기 쪽 부하만 늘어난다.
클라이언트가 둘을 구분해야 하는 까닭이 여기에 있다.
"""

from __future__ import annotations

import random
from dataclasses import dataclass, field


@dataclass
class FaultInjector:
    """확률에 따라 실패를 주입한다. 시드를 고정하면 순서까지 재현된다."""

    timeout_rate: float = 0.05
    fault_rate: float = 0.03
    seed: int | None = None
    _rng: random.Random = field(init=False, repr=False)
    calls: int = field(default=0, init=False)
    timeouts: int = field(default=0, init=False)
    faults: int = field(default=0, init=False)

    def __post_init__(self) -> None:
        self._rng = random.Random(self.seed)

    def roll(self) -> str:
        """이번 요청의 처리 방식을 돌려준다: OK / TIMEOUT / FAULT."""
        self.calls += 1
        value = self._rng.random()
        if value < self.timeout_rate:
            self.timeouts += 1
            return "TIMEOUT"
        if value < self.timeout_rate + self.fault_rate:
            self.faults += 1
            return "FAULT"
        return "OK"

    def summary(self) -> dict[str, int]:
        """지금까지의 주입 통계. 서버 종료 시 출력해 교재에 싣는다."""
        return {"calls": self.calls, "timeouts": self.timeouts,
                "faults": self.faults,
                "ok": self.calls - self.timeouts - self.faults}
