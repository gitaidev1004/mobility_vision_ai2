"""인식한 번호를 등록 전기차 명부와 대조한다.

완전 일치만 받으면 쓸 수 없다. 앞 절의 측정에서 OCR 오류의 대부분이
**여덟 글자 중 한 글자**였다. 한 글자가 틀렸다고 등록 차량을 미등록으로
돌리면, 정상 회원이 매번 관리자 확인 목록에 올라간다.

그렇다고 한 글자 차이를 전부 같은 차로 보면 더 나쁘다. '886구8438' 과
'886구8439' 는 둘 다 실제로 존재할 수 있는 번호다. 엉뚱한 사람에게
과태료가 나가는 것은 못 찾는 것보다 훨씬 큰 사고다.

그래서 세 가지로 나눈다.

- 완전 일치 → 자동 처리
- 한 글자 차이가 **유일하게** 하나뿐 → 관리자 확인(자동 처리 아님)
- 한 글자 차이가 둘 이상이거나 두 글자 이상 차이 → 미등록으로 본다

두 번째 분기가 핵심이다. 후보가 하나일 때만 제안하고, 그마저도 사람의
확인을 거치게 한다. 1장의 ``confidence_policy`` 가 정한 세 갈래
(AUTO / REVIEW / RETAKE)와 결이 같다.
"""

from __future__ import annotations

from dataclasses import dataclass, field
from enum import Enum

try:
    from .plate_rules import normalize as normalize_plate
except ImportError:  # 단독 실행
    from plate_rules import normalize as normalize_plate


class MatchKind(str, Enum):
    """대조 결과."""

    EXACT = "EXACT"              # 완전 일치
    NEAR = "NEAR"                # 한 글자 차이, 후보 하나
    AMBIGUOUS = "AMBIGUOUS"      # 한 글자 차이 후보가 여럿
    UNREGISTERED = "UNREGISTERED"  # 명부에 없다
    UNREADABLE = "UNREADABLE"    # 번호를 읽지 못했다


@dataclass(frozen=True)
class MatchResult:
    """대조 한 건의 결과."""

    kind: MatchKind
    plate: str                       # 정규화된 인식 번호
    matched_plate: str | None        # 명부에서 찾은 번호
    candidates: tuple[str, ...] = ()
    distance: int = 99

    @property
    def auto_ok(self) -> bool:
        """사람 손을 거치지 않고 바로 업무 처리해도 되는지."""
        return self.kind is MatchKind.EXACT

    @property
    def needs_review(self) -> bool:
        return self.kind in (MatchKind.NEAR, MatchKind.AMBIGUOUS)

    def label(self) -> str:
        return {
            MatchKind.EXACT: "등록 차량",
            MatchKind.NEAR: "등록 추정(확인 필요)",
            MatchKind.AMBIGUOUS: "후보 다수(확인 필요)",
            MatchKind.UNREGISTERED: "미등록 차량",
            MatchKind.UNREADABLE: "판독 실패",
        }[self.kind]


def hamming_like(a: str, b: str) -> int:
    """길이가 같을 때의 글자 차이 수. 길이가 다르면 큰 값을 준다.

    편집 거리(Levenshtein)를 쓰지 않은 이유가 있다. 번호판은 글자 수가
    고정이라 삽입·삭제가 일어날 수 없다. 편집 거리를 쓰면 '886구8438'
    과 '86구8438'(한 글자 누락)이 거리 1 로 가까워지는데, 그 둘은 애초에
    형식이 다르므로 같은 차일 수 없다. 길이가 다르면 아예 후보에서
    빼는 쪽이 맞다.
    """
    if len(a) != len(b):
        return 99
    return sum(1 for x, y in zip(a, b) if x != y)


@dataclass
class VehicleRegistry:
    """등록 전기차 명부. 운영에서는 DB 조회로 바뀐다."""

    plates: tuple[str, ...] = ()
    _index: dict[str, str] = field(default_factory=dict, init=False)

    def __post_init__(self) -> None:
        for raw in self.plates:
            normalized = normalize_plate(raw)
            if normalized:
                self._index[normalized] = raw

    def __contains__(self, plate: str) -> bool:
        return plate in self._index

    def __len__(self) -> int:
        return len(self._index)

    def all_plates(self) -> tuple[str, ...]:
        return tuple(self._index.keys())

    def match(self, raw_text: str) -> MatchResult:
        """OCR 원문을 정규화한 뒤 명부와 대조한다."""
        plate = normalize_plate(raw_text or "")
        if not plate:
            return MatchResult(MatchKind.UNREADABLE, "", None)

        if plate in self._index:
            return MatchResult(MatchKind.EXACT, plate, plate, (plate,), 0)

        near = tuple(sorted(known for known in self._index
                            if hamming_like(plate, known) == 1))
        if len(near) == 1:
            return MatchResult(MatchKind.NEAR, plate, near[0], near, 1)
        if len(near) > 1:
            return MatchResult(MatchKind.AMBIGUOUS, plate, None, near, 1)
        return MatchResult(MatchKind.UNREGISTERED, plate, None, (), 2)
