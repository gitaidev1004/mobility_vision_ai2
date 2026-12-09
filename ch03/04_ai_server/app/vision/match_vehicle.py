"""인식된 번호를 등록 차량·예약 차량과 대조해 입차 구분을 판정한다.

3장의 비전 파이프라인이 2장과 다른 점이 여기 있다. 2장은 '번호가
무엇인가'까지만 책임졌지만, 여기서는 그 번호가 **등록 차량인지,
예약 차량인지, 둘 다 아닌지**를 가려야 한다. 틀렸을 때의 대가도
다르다. 2장은 요금이 잘못 붙지만 3장은 모르는 차가 단지 안으로
들어온다.

판정 순서는 다음과 같다.

1. 인식 신뢰도가 바닥이면 번호를 믿지 않고 바로 관리자 확인으로 보낸다.
2. 입주민 등록 차량과 완전 일치하면 REGISTERED.
3. 오늘 예약된 방문 차량과 완전 일치하면 RESERVED.
4. 완전 일치가 없으면 한 글자 차이 후보를 찾아 SIMILAR 로 올린다.
5. 후보도 없으면 UNKNOWN.

2번과 3번의 순서를 바꾸면 안 된다. 입주민이 자기 차로 손님 예약을
걸어 둔 경우, 예약을 먼저 맞히면 입주민 차가 방문 차량으로 기록된다.
"""

from __future__ import annotations

import sys
from dataclasses import dataclass, field
from enum import Enum
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import plate_rules  # noqa: E402
from fuzzy_plate import Candidate, MatchKind, find_candidates, find_exact  # noqa: E402

# 이 값 아래의 인식 신뢰도는 번호 자체를 믿지 않는다. 1장 정책 모듈의
# ocr_min(0.45)보다 높게 잡았다. 출입 통제는 오인식의 대가가 크다.
TRUST_FLOOR = 0.55


class VisitClass(str, Enum):
    """입차 차량의 구분."""

    REGISTERED = "REGISTERED"      # 입주민 등록 차량
    RESERVED = "RESERVED"          # 방문 예약 차량
    SIMILAR = "SIMILAR"            # 한 글자 차이 후보가 있다
    UNKNOWN = "UNKNOWN"            # 등록도 예약도 아니다
    UNREADABLE = "UNREADABLE"      # 번호를 믿을 수 없다


# 관리자 확인 없이 차단기를 열어도 되는 구분
AUTO_PASS = {VisitClass.REGISTERED, VisitClass.RESERVED}


@dataclass(frozen=True)
class MatchResult:
    """대조 결과."""

    plate: str
    visit_class: VisitClass
    matched_plate: str | None
    reason: str
    candidates: list[Candidate] = field(default_factory=list)

    @property
    def needs_review(self) -> bool:
        return self.visit_class not in AUTO_PASS

    def as_dict(self) -> dict[str, object]:
        return {"plateNumber": self.plate,
                "visitClass": self.visit_class.value,
                "matchedPlate": self.matched_plate,
                "reason": self.reason,
                "needsReview": self.needs_review,
                "candidates": [c.as_dict() for c in self.candidates]}


def match(plate: str, ocr_confidence: float, registered, reserved,
          trust_floor: float = TRUST_FLOOR) -> MatchResult:
    """인식 결과 하나를 등록·예약 목록과 대조한다."""
    normalized = plate_rules.normalize(plate)
    if not normalized:
        return MatchResult("", VisitClass.UNREADABLE, None,
                           "번호를 추출하지 못했다")

    if ocr_confidence < trust_floor:
        # 신뢰도가 낮을 때도 후보는 보여 준다. 관리자가 목록에서 고르면
        # 손으로 번호를 다시 치는 수고가 사라진다.
        pool = list(registered) + list(reserved)
        return MatchResult(normalized, VisitClass.UNREADABLE, None,
                           f"인식 신뢰도 {ocr_confidence:.2f} 가 기준 "
                           f"{trust_floor:.2f} 미만이다",
                           find_candidates(normalized, pool))

    hit = find_exact(normalized, registered)
    if hit:
        return MatchResult(normalized, VisitClass.REGISTERED, hit,
                           "입주민 등록 차량과 일치한다")

    hit = find_exact(normalized, reserved)
    if hit:
        return MatchResult(normalized, VisitClass.RESERVED, hit,
                           "방문 예약 차량과 일치한다")

    candidates = find_candidates(normalized, list(registered) + list(reserved))
    if candidates:
        top = candidates[0]
        kind = "혼동 짝" if top.similarity.kind is MatchKind.CONFUSABLE else "한 글자"
        return MatchResult(normalized, VisitClass.SIMILAR, top.plate,
                           f"{kind} 차이 후보 {len(candidates)}건을 찾았다",
                           candidates)

    return MatchResult(normalized, VisitClass.UNKNOWN, None,
                       "등록 차량도 예약 차량도 아니다")


def collapse(visit_class: VisitClass) -> str:
    """SIMILAR·UNREADABLE 을 3분류 지표로 접는다.

    관리자 확인으로 넘어간 건은 최종적으로 사람이 판정하므로, 자동
    판정만 놓고 성능을 볼 때는 '미등록으로 처리된 것'과 같은 칸에
    넣고 센다. 이렇게 세면 지표가 실제보다 나빠 보이지만, 운영에서는
    그 보수적인 숫자가 더 쓸모 있다.
    """
    if visit_class in (VisitClass.REGISTERED, VisitClass.RESERVED):
        return visit_class.value
    return VisitClass.UNKNOWN.value


def _demo() -> int:
    """등록 3대, 예약 2대로 다섯 가지 상황을 확인한다."""
    registered = ["12가3456", "45나7788", "78호3077"]
    reserved = ["62나6980", "93조7893"]
    cases = [
        ("12가3456", 0.91, VisitClass.REGISTERED),
        ("62나6980", 0.88, VisitClass.RESERVED),
        ("78호3076", 0.82, VisitClass.SIMILAR),
        ("55머1234", 0.86, VisitClass.UNKNOWN),
        ("12가3456", 0.31, VisitClass.UNREADABLE),
        ("12나3456", 0.90, VisitClass.UNKNOWN),
    ]
    passed = 0
    print("인식 번호     신뢰도  기대          결과          후보  판정")
    print("-" * 68)
    for plate, confidence, expected in cases:
        result = match(plate, confidence, registered, reserved)
        ok = result.visit_class is expected
        passed += ok
        print(f"{plate:<12}  {confidence:.2f}   {expected.value:<12}  "
              f"{result.visit_class.value:<12}  {len(result.candidates):>3}   "
              f"{'PASS' if ok else 'FAIL'}")
    print("-" * 68)
    print(f"총 {len(cases)}건 중 성공 {passed}건, 실패 {len(cases) - passed}건")
    return 0 if passed == len(cases) else 1


if __name__ == "__main__":
    raise SystemExit(_demo())
