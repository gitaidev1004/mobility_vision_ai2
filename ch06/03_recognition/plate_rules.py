"""차량번호 문자열을 정규화하고 패턴을 검증하는 규칙 모듈.

OCR이 돌려주는 문자열은 공백, 하이픈, 알파벳 오인식이 섞여 있다.
이 모듈은 그 문자열을 업무 시스템이 쓸 수 있는 표준 형식으로 바꾸고,
한국 번호판 체계에 맞는지 검사한다. 외부 라이브러리에 의존하지 않으므로
FastAPI 서버와 배치 스크립트 어디에서나 재사용할 수 있다.
"""

from __future__ import annotations

import re
import unicodedata
from dataclasses import dataclass

# 번호판에 실제로 사용되는 한글 문자 집합(용도별)
PRIVATE_HANGUL = set("가나다라마거너더러머버서어저고노도로모보소오조구누두루무부수우주하허호")
COMMERCIAL_HANGUL = set("바사아자배")
RENTAL_HANGUL = set("허하호")
DIPLOMATIC_HANGUL = set("외교영사준외대사협정")

ALL_HANGUL = PRIVATE_HANGUL | COMMERCIAL_HANGUL | DIPLOMATIC_HANGUL

# 지역명(구형 번호판에 포함)
REGIONS = [
    "서울", "부산", "대구", "인천", "광주", "대전", "울산", "세종",
    "경기", "강원", "충북", "충남", "전북", "전남", "경북", "경남", "제주",
]

# OCR이 자주 혼동하는 문자 -> 숫자 치환표
#
# 6장에서 한 글자를 고쳤다. 자바판 PlateNumbers 는 문자를 대문자로 바꾼 뒤
# 치환하므로 L 을 1 로 읽지만, 이 표에는 소문자 l 만 있어서 대문자 L 이
# 그대로 남아 버려졌다. 두 구현의 교차 검증에서 이 차이가 잡혔다.
# normalize() 가 먼저 upper() 를 부르므로 아래 소문자 항목들은 실제로는
# 쓰이지 않는다. fix_digits() 를 직접 부르는 경우를 위해 남겨 둔다.
DIGIT_CONFUSION = {
    "O": "0", "o": "0", "D": "0", "Q": "0",
    "I": "1", "L": "1", "l": "1", "|": "1", "!": "1",
    "Z": "2", "z": "2",
    "E": "3",
    "A": "4",
    "S": "5", "s": "5",
    "G": "6", "b": "6",
    "T": "7", "7": "7",
    "B": "8",
    "g": "9", "q": "9",
}

# 표준 번호판 형식
PATTERNS: list[tuple[str, re.Pattern[str]]] = [
    # 2019년 이후 신형: 123가4567
    ("NEW_3DIGIT", re.compile(r"^\d{3}[가-힣]\d{4}$")),
    # 2006년 이후 신형: 12가3456
    ("NEW_2DIGIT", re.compile(r"^\d{2}[가-힣]\d{4}$")),
    # 구형 지역 포함: 서울12가3456
    ("OLD_REGION", re.compile(r"^(?:" + "|".join(REGIONS) + r")\d{2}[가-힣]\d{4}$")),
    # 외교·영사 번호판: 외교012-345 형태를 정규화한 결과
    ("DIPLOMATIC", re.compile(r"^(?:외교|영사|준외|대사|협정)\d{3}\d{3}$")),
]


@dataclass(frozen=True)
class PlateCheck:
    """차량번호 검증 결과를 담는 값 객체."""

    raw: str            # OCR 원본 문자열
    normalized: str     # 정규화 결과
    pattern: str        # 일치한 형식 이름(없으면 "UNKNOWN")
    valid: bool         # 표준 형식 일치 여부
    reason: str         # 실패 사유 또는 "OK"

    def as_dict(self) -> dict[str, object]:
        return {
            "raw": self.raw,
            "normalized": self.normalized,
            "pattern": self.pattern,
            "valid": self.valid,
            "reason": self.reason,
        }


def strip_noise(text: str) -> str:
    """공백, 하이픈, 점 등 번호판에 쓰이지 않는 기호를 제거한다."""
    text = unicodedata.normalize("NFC", text)
    return re.sub(r"[\s\-_.·‧,:;'\"()\[\]/\\]", "", text)


def fix_digits(text: str) -> str:
    """숫자 자리에 들어온 알파벳을 숫자로 바꾼다.

    한글 문자는 번호판의 '종류' 자리이므로 절대 치환하지 않는다.
    """
    fixed: list[str] = []
    for char in text:
        if "가" <= char <= "힣":
            fixed.append(char)
        else:
            fixed.append(DIGIT_CONFUSION.get(char, char))
    return "".join(fixed)


def normalize(text: str) -> str:
    """OCR 결과 문자열을 표준 차량번호 형식으로 정규화한다."""
    if not text:
        return ""
    cleaned = strip_noise(text).upper()
    cleaned = fix_digits(cleaned)
    # 숫자와 한글만 남긴다.
    return "".join(ch for ch in cleaned if ch.isdigit() or "가" <= ch <= "힣")


def match_pattern(normalized: str) -> str:
    """정규화된 문자열이 어떤 번호판 형식인지 판별한다."""
    for name, pattern in PATTERNS:
        if pattern.match(normalized):
            return name
    return "UNKNOWN"


def hangul_of(normalized: str) -> str:
    """정규화된 번호에서 용도 문자(한글) 한 글자를 추출한다."""
    for char in normalized:
        if "가" <= char <= "힣":
            return char
    return ""


def check(text: str) -> PlateCheck:
    """정규화와 패턴 검증을 한 번에 수행한다."""
    normalized = normalize(text)

    if not normalized:
        return PlateCheck(text, "", "UNKNOWN", False, "문자를 추출하지 못했다")
    if len(normalized) < 7:
        return PlateCheck(text, normalized, "UNKNOWN", False,
                          f"길이 부족({len(normalized)}자)")

    pattern = match_pattern(normalized)
    if pattern == "UNKNOWN":
        return PlateCheck(text, normalized, pattern, False, "표준 형식 불일치")

    hangul = hangul_of(normalized)
    if pattern.startswith("NEW") or pattern == "OLD_REGION":
        if hangul not in ALL_HANGUL:
            return PlateCheck(text, normalized, pattern, False,
                              f"사용되지 않는 용도 문자({hangul})")

    return PlateCheck(text, normalized, pattern, True, "OK")


def usage_of(normalized: str) -> str:
    """용도 문자로 차량의 사용 구분을 알려 준다."""
    hangul = hangul_of(normalized)
    if hangul in RENTAL_HANGUL:
        return "렌터카"
    if hangul in COMMERCIAL_HANGUL:
        return "영업용"
    if hangul in PRIVATE_HANGUL:
        return "자가용"
    return "확인 필요"


def is_same_plate(left: str, right: str) -> bool:
    """두 차량번호가 같은 차량을 가리키는지 비교한다.

    구형 번호판의 지역명은 비교에서 제외한다. '서울12가3456'과
    '12가3456'은 같은 차량으로 본다.
    """
    left_norm = normalize(left)
    right_norm = normalize(right)
    for region in REGIONS:
        left_norm = left_norm.removeprefix(region)
        right_norm = right_norm.removeprefix(region)
    return bool(left_norm) and left_norm == right_norm
