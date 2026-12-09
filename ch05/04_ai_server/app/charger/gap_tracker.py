"""충전기 데이터 누락 추적기.

장기 점유 판정기는 "충전이 끝난 시각"을 입력으로 받는다. 그런데 그 값이
없을 때가 두 가지로 나뉜다.

- 아직 충전 중이어서 종료 시각이 없다 → 판정 NONE
- 충전기가 응답하지 않아 종료 여부를 모른다 → 판정 UNKNOWN

이 둘을 구분하지 못하면, 통신이 끊긴 동안 서 있던 차가 전부 장기 점유
후보로 올라간다. 실제로 첫 구현에서 그렇게 만들었고, 모의 서버의
타임아웃 5% 를 켠 채 2시간을 돌렸을 때 후보 목록의 절반이 통신 장애로
생긴 허위였다. 그래서 마지막 성공 시각을 따로 들고 있다가 임계를
넘으면 UNKNOWN 으로 떨어뜨리게 고쳤다.
"""

from __future__ import annotations

from dataclasses import dataclass, field
from datetime import datetime, timedelta, timezone

KST = timezone(timedelta(hours=9))

#: 이 시간 이상 성공 응답이 없으면 충전 상태를 모르는 것으로 본다.
DEFAULT_GAP_THRESHOLD_SEC = 600


@dataclass
class GapRecord:
    """충전기 한 대의 통신 이력."""

    charger_id: str
    last_ok_at: datetime | None = None
    last_error: str | None = None
    consecutive_failures: int = 0
    total_failures: int = 0

    def mark_ok(self, moment: datetime) -> None:
        self.last_ok_at = moment
        self.last_error = None
        self.consecutive_failures = 0

    def mark_fail(self, moment: datetime, reason: str) -> None:
        self.last_error = reason
        self.consecutive_failures += 1
        self.total_failures += 1

    def gap_sec(self, now: datetime) -> float:
        """마지막 성공 응답으로부터 흐른 초. 한 번도 못 받았으면 무한."""
        if self.last_ok_at is None:
            return float("inf")
        return max(0.0, (now - self.last_ok_at).total_seconds())


@dataclass
class GapTracker:
    """충전소 전체의 통신 이력을 모아 UNKNOWN 판단을 내린다."""

    threshold_sec: int = DEFAULT_GAP_THRESHOLD_SEC
    records: dict[str, GapRecord] = field(default_factory=dict)

    def _rec(self, charger_id: str) -> GapRecord:
        return self.records.setdefault(charger_id, GapRecord(charger_id))

    def ok(self, charger_id: str, moment: datetime | None = None) -> None:
        self._rec(charger_id).mark_ok(moment or datetime.now(KST))

    def fail(self, charger_id: str, reason: str,
             moment: datetime | None = None) -> None:
        self._rec(charger_id).mark_fail(moment or datetime.now(KST), reason)

    def is_stale(self, charger_id: str, now: datetime | None = None) -> bool:
        """임계를 넘긴 누락인지. True 면 판정을 UNKNOWN 으로 보낸다."""
        now = now or datetime.now(KST)
        return self._rec(charger_id).gap_sec(now) > self.threshold_sec

    def gap_sec(self, charger_id: str, now: datetime | None = None) -> float:
        return self._rec(charger_id).gap_sec(now or datetime.now(KST))

    def stale_list(self, now: datetime | None = None) -> list[tuple[str, float]]:
        """임계를 넘긴 충전기 목록. 관리자 화면의 통신 장애 배너에 쓴다."""
        now = now or datetime.now(KST)
        out = [(cid, rec.gap_sec(now)) for cid, rec in self.records.items()
               if rec.gap_sec(now) > self.threshold_sec]
        return sorted(out, key=lambda pair: -pair[1])

    def report(self) -> str:
        total = sum(r.total_failures for r in self.records.values())
        stale = len(self.stale_list())
        return (f"충전기 {len(self.records)}대 · 누적 실패 {total}건 · "
                f"임계 초과 {stale}대 (임계 {self.threshold_sec}초)")
