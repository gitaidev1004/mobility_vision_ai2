"""동시 추론 건수를 제한하는 장치.

추론은 CPU 를 꽉 채워 쓴다. 요청이 몰릴 때 모두 받아 주면 전부가 조금씩
느려지다가, 결국 모든 요청이 제한 시간을 넘긴다. 받을 수 있는 만큼만 받고
나머지는 바로 거절하는 편이 낫다. 차단기 앞에서는 8초 뒤에 열리는 것보다
즉시 '재시도'를 받는 편이 운영하기 쉽다.

세마포어를 쓰되 `acquire` 를 기다리지 않고 바로 실패시키는 것이 핵심이다.
기다리게 두면 큐가 길어지기만 하고 같은 문제가 반복된다.
"""

from __future__ import annotations

import asyncio
from contextlib import asynccontextmanager

from ..errors import ServerBusyError


class ConcurrencyLimiter:
    """동시 처리 건수를 세고 제한한다."""

    def __init__(self, max_concurrency: int) -> None:
        self._semaphore = asyncio.Semaphore(max_concurrency)
        self._max = max_concurrency
        self._in_flight = 0

    @property
    def in_flight(self) -> int:
        return self._in_flight

    @property
    def max_concurrency(self) -> int:
        return self._max

    @asynccontextmanager
    async def slot(self):
        """자리를 하나 잡는다. 자리가 없으면 기다리지 않고 거절한다."""
        if self._semaphore.locked() and self._in_flight >= self._max:
            raise ServerBusyError(
                f"동시 처리 한도({self._max})를 넘었습니다. 잠시 후 재시도하십시오.")
        acquired = False
        try:
            await asyncio.wait_for(self._semaphore.acquire(), timeout=0.05)
            acquired = True
        except asyncio.TimeoutError as error:
            raise ServerBusyError(
                f"동시 처리 한도({self._max})를 넘었습니다.") from error

        self._in_flight += 1
        try:
            yield
        finally:
            self._in_flight -= 1
            if acquired:
                self._semaphore.release()


_limiter: ConcurrencyLimiter | None = None


def build(max_concurrency: int) -> ConcurrencyLimiter:
    global _limiter
    _limiter = ConcurrencyLimiter(max_concurrency)
    return _limiter


def get_limiter() -> ConcurrencyLimiter:
    if _limiter is None:
        raise RuntimeError("동시 처리 제한기가 준비되지 않았다.")
    return _limiter
