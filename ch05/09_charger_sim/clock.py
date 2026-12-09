"""모의 시계.

장기 점유는 "충전이 끝난 뒤 15분" 처럼 분 단위로 판정한다. 실제 시간으로
시험하면 한 건 보는 데 15분이 걸린다. 그래서 모의 시계를 두고 배율을
곱한다. TIME_SCALE=60 이면 실제 1초가 모의 1분이므로, 급속 충전기의
허용 체류 15분을 15초 만에 지나간다.

주의할 점은 교재가 쓰는 모든 시각이 UTC 오프셋을 가진 ISO-8601 문자열이어야
한다는 것이다. 모의 시계라고 naive datetime 을 쓰면 업무 서버로 넘어간 뒤
시간대 계산이 어긋난다.
"""

from __future__ import annotations

import time
from datetime import datetime, timedelta, timezone

KST = timezone(timedelta(hours=9))


class SimClock:
    """실제 시간을 배율만큼 늘린 모의 시계."""

    def __init__(self, scale: float = 60.0, origin: datetime | None = None) -> None:
        self.scale = scale
        self.origin = origin or datetime.now(KST).replace(microsecond=0)
        self._start = time.monotonic()

    def elapsed(self) -> float:
        """시작 이후 흐른 모의 초."""
        return (time.monotonic() - self._start) * self.scale

    def now(self) -> datetime:
        """현재 모의 시각."""
        return self.origin + timedelta(seconds=self.elapsed())

    def iso(self) -> str:
        """ISO-8601 문자열. 업무 서버의 OffsetDateTime 과 짝이 맞는다."""
        return self.now().isoformat(timespec="seconds")

    @staticmethod
    def fmt(moment: datetime | None) -> str | None:
        """None 을 그대로 통과시키는 ISO 변환. 미종료 세션을 다루기 쉽다."""
        return None if moment is None else moment.isoformat(timespec="seconds")
