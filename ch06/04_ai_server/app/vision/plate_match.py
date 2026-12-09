"""예약 차량번호와 인식 차량번호를 비교하는 판정기(파이썬판).

자바의 {@code PlateMatchPolicy} 와 같은 규칙을 구현한다. 두 벌을 만드는 이유는
AI 서버가 먼저 판정을 내려 화면에 보여 주고, 업무 서버가 같은 판정을 다시
내려 저장하기 때문이다. 두 쪽이 다른 답을 내면 화면에는 "확인 요청"이 떴는데
서버는 인수를 그냥 통과시키는 사고가 난다. 그래서 같은 입력에 같은 답을
내는지 교차 검증 스크립트로 매번 확인한다.
"""

from __future__ import annotations

import re
from dataclasses import dataclass
from enum import Enum

from .plate_rules import REGIONS, normalize

# 비교 전에 떼어 낼 기호. 자바판의 NOISE 와 같은 집합이다.
NOISE = re.compile(r"[\s\-_.·,:;'\"()\[\]/\\]")

# 글자 모양이 닮아 OCR 이 서로 바꿔 읽는 묶음.
# 한글은 어떤 경우에도 이 표에 넣지 않는다. 용도 문자를 치환 후보로 삼으면
# 전혀 다른 차를 같은 차로 판정하게 된다.
CONFUSABLE_CLASSES = ("0OoDQ", "1Il|!", "5Ss", "8B", "6Gb", "2Zz")


class Verdict(str, Enum):
    """네 가지 판정. 자바의 MatchVerdict 와 이름이 같아야 한다."""

    EXACT = "EXACT"
    LIKELY = "LIKELY"
    MISMATCH = "MISMATCH"
    UNREADABLE = "UNREADABLE"

    @property
    def auto_proceed(self) -> bool:
        return self is Verdict.EXACT

    @property
    def needs_review(self) -> bool:
        return self is Verdict.LIKELY


@dataclass(frozen=True)
class Thresholds:
    """신뢰도 임계값. 1장의 confidence_policy 와 같은 네 값이다."""

    detect_auto: float = 0.70
    detect_min: float = 0.35
    ocr_auto: float = 0.80
    ocr_min: float = 0.45

    def auto_ready(self, detect_conf: float, ocr_conf: float) -> bool:
        return detect_conf >= self.detect_auto and ocr_conf >= self.ocr_auto


DEFAULT = Thresholds()


@dataclass(frozen=True)
class Diff:
    """자리별 차이 한 건."""

    index: int
    reserved_char: str
    read_char: str
    kind: str          # CONFUSABLE / DIGIT / HANGUL / OTHER

    @property
    def substitutable(self) -> bool:
        return self.kind in ("CONFUSABLE", "DIGIT")

    def describe(self) -> str:
        position = f"{self.index + 1}번째 글자"
        if self.kind == "HANGUL":
            return f"{position} {self.reserved_char} ↔ {self.read_char} (용도 문자 불일치)"
        if self.kind == "CONFUSABLE":
            return f"{position} {self.reserved_char} ↔ {self.read_char} (혼동 문자)"
        if self.kind == "DIGIT":
            return f"{position} {self.reserved_char} ↔ {self.read_char} (숫자 차이)"
        return f"{position} {self.reserved_char} ↔ {self.read_char}"


@dataclass(frozen=True)
class MatchResult:
    """판정 결과."""

    verdict: Verdict
    reserved_plate: str
    recognized_plate: str
    raw_text: str
    edit_distance: int
    diffs: tuple[Diff, ...]
    detect_confidence: float
    ocr_confidence: float
    reason: str

    def diff_summary(self) -> str:
        return ", ".join(diff.describe() for diff in self.diffs) or "차이 없음"

    def as_dict(self) -> dict[str, object]:
        return {
            "verdict": self.verdict.value,
            "reservedPlate": self.reserved_plate,
            "recognizedPlate": self.recognized_plate,
            "rawText": self.raw_text,
            "editDistance": self.edit_distance,
            "diffs": [diff.describe() for diff in self.diffs],
            "detectConfidence": round(self.detect_confidence, 4),
            "ocrConfidence": round(self.ocr_confidence, 4),
            "reason": self.reason,
        }


def is_hangul(char: str) -> bool:
    return "가" <= char <= "힣"


def same_class(left: str, right: str) -> bool:
    """두 문자가 같은 혼동 묶음인가. 한쪽이라도 한글이면 무조건 아니다."""
    if is_hangul(left) or is_hangul(right):
        return False
    return any(left in group and right in group for group in CONFUSABLE_CLASSES)


def core(plate: str) -> str:
    """지역명을 떼어 낸 정규화 번호. 1장의 규칙을 그대로 쓴다."""
    value = normalize(plate or "")
    for region in REGIONS:
        if value.startswith(region):
            return value[len(region):]
    return value


def compare_form(raw: str) -> str:
    """비교용 형태. 영문을 숫자로 접지 않고 대소문자도 유지한다.

    정규화는 표준형을 만드는 것이 목적이라 O 를 0 으로 접는다. 비교는 증거를
    남기는 것이 목적이므로 접으면 안 된다. 소문자 b 는 6 의 오인식이고 대문자
    B 는 8 의 오인식이어서 대소문자도 구분해 둔다.
    """
    if not raw:
        return ""
    cleaned = NOISE.sub("", raw.strip())
    for region in REGIONS:
        if cleaned.startswith(region):
            cleaned = cleaned[len(region):]
            break
    return "".join(char for char in cleaned if char.isalnum())


def edit_distance(left: str, right: str) -> int:
    """레벤슈타인 편집 거리."""
    previous = list(range(len(right) + 1))
    for i, left_char in enumerate(left, start=1):
        current = [i]
        for j, right_char in enumerate(right, start=1):
            cost = 0 if left_char == right_char else 1
            current.append(min(current[j - 1] + 1, previous[j] + 1,
                               previous[j - 1] + cost))
        previous = current
    return previous[len(right)]


def _kind_of(left: str, right: str) -> str:
    if is_hangul(left) or is_hangul(right):
        return "HANGUL"
    if same_class(left, right):
        return "CONFUSABLE"
    if left.isdigit() and right.isdigit():
        return "DIGIT"
    return "OTHER"


def _diffs_of(left: str, right: str) -> tuple[Diff, ...]:
    return tuple(Diff(index, a, b, _kind_of(a, b))
                 for index, (a, b) in enumerate(zip(left, right)) if a != b)


def judge(reserved_plate: str, raw_text: str | None,
          detect_confidence: float, ocr_confidence: float,
          thresholds: Thresholds = DEFAULT) -> MatchResult:
    """네 가지 판정 중 하나를 돌려준다. 자바판과 같은 순서로 검사한다."""
    reserved = core(reserved_plate)
    recognized = core(raw_text or "")
    text = (raw_text or "").strip()

    # ① 읽지 못한 경우부터 걸러 낸다. 비교 자체가 성립하지 않는다.
    if not recognized:
        return MatchResult(Verdict.UNREADABLE, reserved, recognized, text, -1, (),
                           detect_confidence, ocr_confidence,
                           "번호판에서 문자를 추출하지 못했다")
    if detect_confidence < thresholds.detect_min:
        return MatchResult(Verdict.UNREADABLE, reserved, recognized, text, -1, (),
                           detect_confidence, ocr_confidence,
                           f"탐지 신뢰도 부족({detect_confidence:.2f} < "
                           f"{thresholds.detect_min:.2f})")
    if ocr_confidence < thresholds.ocr_min:
        return MatchResult(Verdict.UNREADABLE, reserved, recognized, text, -1, (),
                           detect_confidence, ocr_confidence,
                           f"인식 신뢰도 부족({ocr_confidence:.2f} < "
                           f"{thresholds.ocr_min:.2f})")

    # ② 정규화 결과가 같으면 같은 차다. 남은 문제는 신뢰도뿐이다.
    if reserved == recognized:
        ready = thresholds.auto_ready(detect_confidence, ocr_confidence)
        return MatchResult(
            Verdict.EXACT if ready else Verdict.LIKELY,
            reserved, recognized, text, 0, (), detect_confidence, ocr_confidence,
            "번호 일치, 신뢰도 자동 처리 기준 충족" if ready else
            f"번호는 일치하나 신뢰도 미달(탐지 {detect_confidence:.2f}, "
            f"인식 {ocr_confidence:.2f})")

    # ③ 다르다면 어떻게 다른지를 본다.
    left = compare_form(reserved_plate)
    right = compare_form(raw_text)
    distance = edit_distance(left, right)

    if len(left) != len(right):
        return MatchResult(Verdict.MISMATCH, reserved, recognized, text, distance, (),
                           detect_confidence, ocr_confidence,
                           f"글자 수가 다르다({len(left)}자 ↔ {len(right)}자)")

    diffs = _diffs_of(left, right)
    if len(diffs) != 1:
        return MatchResult(Verdict.MISMATCH, reserved, recognized, text, distance,
                           diffs, detect_confidence, ocr_confidence,
                           f"{len(diffs)}자리가 다르다")

    only = diffs[0]
    if not only.substitutable:
        return MatchResult(Verdict.MISMATCH, reserved, recognized, text, distance,
                           diffs, detect_confidence, ocr_confidence,
                           f"치환 후보가 아닌 차이 — {only.describe()}")

    return MatchResult(Verdict.LIKELY, reserved, recognized, text, distance, diffs,
                       detect_confidence, ocr_confidence,
                       f"한 글자 차이, 담당자 확인 필요 — {only.describe()}")
