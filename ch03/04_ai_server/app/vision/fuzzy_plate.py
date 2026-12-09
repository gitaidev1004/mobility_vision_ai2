"""OCR 오인식을 흡수하는 차량번호 근사 일치 모듈.

출입 차단기 앞에서는 '한 글자 틀린 번호'가 가장 다루기 까다롭다.
정확히 같은 번호만 통과시키면 등록 차량이 문 앞에서 막히고, 아무 번호나
비슷하면 통과시키면 남의 세대 손님이 들어온다. 이 모듈은 그 사이에
'유사 후보'라는 제3의 상태를 만들어 관리자에게 넘긴다.

규칙은 세 가지다.

1. 1장의 plate_rules 로 먼저 정규화한다(O->0, I->1 같은 알파벳 혼동).
2. 숫자 자리끼리는 편집 거리 1까지 유사 후보로 올린다.
3. 용도 문자(한글)는 절대 바꾸지 않는다. 한 글자라도 다르면 다른 차다.

3번이 이 모듈의 핵심이다. '12가3456'과 '12나3456'을 같은 차로 묶으면
방문 예약 한 건이 엉뚱한 세대의 차를 통과시킨다. 숫자 하나는 OCR 실수일
수 있어도 용도 문자가 바뀌는 일은 설계상 일어나지 않는다. 글자판을
자리별로 나누어 두었기 때문이다.
"""

from __future__ import annotations

import sys
from dataclasses import dataclass
from enum import Enum
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import plate_rules  # noqa: E402

# glyph_templates.py 로 숫자 글자판끼리 상관계수를 재서 얻은 혼동 짝이다.
# 교재 3.3 절의 측정 결과를 그대로 옮겨 적었다.
DIGIT_CONFUSION_PAIRS: tuple[tuple[str, str], ...] = (
    ("3", "8"), ("0", "9"), ("0", "6"), ("6", "8"),
    ("5", "6"), ("0", "8"), ("3", "5"), ("3", "9"),
)

CONFUSABLE = {frozenset(pair) for pair in DIGIT_CONFUSION_PAIRS}


class MatchKind(str, Enum):
    """번호 대조 결과의 종류."""

    EXACT = "EXACT"              # 완전히 같다
    CONFUSABLE = "CONFUSABLE"    # 한 글자가 서로 닮은 숫자 짝이다
    NEAR = "NEAR"                # 한 글자가 다르지만 닮은 짝은 아니다
    NONE = "NONE"                # 다른 차량이다


@dataclass(frozen=True)
class PlateSimilarity:
    """두 번호를 견준 결과."""

    kind: MatchKind
    distance: int
    position: int       # 다른 글자의 자리(없으면 -1)
    detail: str

    @property
    def is_candidate(self) -> bool:
        """관리자 확인 후보로 올릴 만한가."""
        return self.kind in (MatchKind.CONFUSABLE, MatchKind.NEAR)


def is_hangul(char: str) -> bool:
    return bool(char) and "가" <= char <= "힣"


def compare(left: str, right: str) -> PlateSimilarity:
    """정규화된 두 번호를 견주어 같은 차량일 가능성을 판정한다."""
    a = plate_rules.normalize(left)
    b = plate_rules.normalize(right)
    if not a or not b:
        return PlateSimilarity(MatchKind.NONE, 99, -1, "번호가 비어 있다")
    if a == b:
        return PlateSimilarity(MatchKind.EXACT, 0, -1, "완전 일치")
    if len(a) != len(b):
        return PlateSimilarity(MatchKind.NONE, abs(len(a) - len(b)), -1,
                               "자릿수가 다르다")

    diffs = [index for index, (x, y) in enumerate(zip(a, b)) if x != y]
    if len(diffs) != 1:
        return PlateSimilarity(MatchKind.NONE, len(diffs), -1,
                               f"{len(diffs)}자리가 다르다")

    position = diffs[0]
    x, y = a[position], b[position]
    if is_hangul(x) or is_hangul(y):
        return PlateSimilarity(MatchKind.NONE, 1, position,
                               f"용도 문자가 다르다({x}/{y})")
    if frozenset({x, y}) in CONFUSABLE:
        return PlateSimilarity(MatchKind.CONFUSABLE, 1, position,
                               f"{position + 1}번째 글자 {x}/{y} 는 혼동 짝이다")
    return PlateSimilarity(MatchKind.NEAR, 1, position,
                           f"{position + 1}번째 글자만 다르다({x}/{y})")


@dataclass(frozen=True)
class Candidate:
    """유사 후보 하나."""

    plate: str
    similarity: PlateSimilarity

    def as_dict(self) -> dict[str, object]:
        return {"plate": self.plate, "kind": self.similarity.kind.value,
                "distance": self.similarity.distance,
                "detail": self.similarity.detail}


def find_exact(plate: str, pool) -> str | None:
    """후보 목록에서 완전히 같은 번호를 찾는다."""
    for item in pool:
        if compare(plate, item).kind is MatchKind.EXACT:
            return item
    return None


def find_candidates(plate: str, pool, limit: int = 3) -> list[Candidate]:
    """한 글자 차이로 닮은 번호를 모아 점수 순으로 돌려준다.

    혼동 짝으로 설명되는 차이를 먼저 보여 준다. 관리자가 목록 맨 위부터
    확인하므로, 가장 그럴듯한 후보가 위에 와야 확인이 빨라진다.
    """
    found: list[Candidate] = []
    for item in pool:
        similarity = compare(plate, item)
        if similarity.is_candidate:
            found.append(Candidate(item, similarity))
    found.sort(key=lambda c: (0 if c.similarity.kind is MatchKind.CONFUSABLE else 1,
                              c.plate))
    return found[:limit]


def _demo() -> int:
    """규칙이 의도대로 도는지 눈으로 확인하는 자체 점검."""
    cases = [
        ("12가3456", "12가3456", MatchKind.EXACT),
        ("12가3456", "12가3458", MatchKind.CONFUSABLE),
        ("12가3456", "12가3451", MatchKind.NEAR),
        ("12가3456", "12나3456", MatchKind.NONE),
        ("12가3456", "13나3456", MatchKind.NONE),
        ("12가3456", "12가345", MatchKind.NONE),
        ("12가34S6", "12가3456", MatchKind.EXACT),
        ("I2가3456", "12가3456", MatchKind.EXACT),
        ("78호3077", "78호3076", MatchKind.NEAR),
        ("47마3320", "47더3320", MatchKind.NONE),
        ("62나6980", "62나6930", MatchKind.CONFUSABLE),
        ("", "12가3456", MatchKind.NONE),
    ]
    passed = 0
    print("왼쪽              오른쪽            기대        결과        판정")
    print("-" * 70)
    for left, right, expected in cases:
        result = compare(left, right)
        ok = result.kind is expected
        passed += ok
        print(f"{left:<16}  {right:<16}  {expected.value:<10}  "
              f"{result.kind.value:<10}  {'PASS' if ok else 'FAIL'}")
    print("-" * 70)
    print(f"총 {len(cases)}건 중 성공 {passed}건, 실패 {len(cases) - passed}건")
    return 0 if passed == len(cases) else 1


if __name__ == "__main__":
    raise SystemExit(_demo())
