"""plate_rules 모듈의 단위 테스트.

실행: python 03_detect_ocr/test_plate_rules.py
      (pytest 가 설치되어 있으면) pytest 03_detect_ocr/test_plate_rules.py -v

외부 라이브러리나 모델 파일 없이 즉시 실행되므로, 환경 구축 직후
'규칙이 정말 맞게 동작하는가'를 확인하는 데 가장 먼저 쓰인다.
"""

from __future__ import annotations

import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from plate_rules import check, is_same_plate, normalize, usage_of  # noqa: E402

# (OCR 원본, 기대하는 정규화 결과)
NORMALIZE_CASES = [
    ("12가3456", "12가3456"),
    (" 12 가 3456 ", "12가3456"),
    ("12-가-3456", "12가3456"),
    ("12가34S6", "12가3456"),      # S -> 5
    ("I2가3456", "12가3456"),      # I -> 1
    ("12가34O6", "12가3406"),      # O -> 0
    ("서울12가3456", "서울12가3456"),
    ("123가4567", "123가4567"),
    ("", ""),
]

# (문자열, 유효 여부, 기대 형식)
CHECK_CASES = [
    ("12가3456", True, "NEW_2DIGIT"),
    ("123가4567", True, "NEW_3DIGIT"),
    ("서울12가3456", True, "OLD_REGION"),
    ("12가345", False, "UNKNOWN"),        # 길이 부족
    ("1234567", False, "UNKNOWN"),        # 한글 없음
    ("12깡3456", False, "NEW_2DIGIT"),    # 사용되지 않는 용도 문자
]


def test_normalize() -> None:
    for raw, expected in NORMALIZE_CASES:
        actual = normalize(raw)
        assert actual == expected, f"normalize({raw!r}) -> {actual!r} != {expected!r}"


def test_check() -> None:
    for raw, expected_valid, expected_pattern in CHECK_CASES:
        result = check(raw)
        assert result.valid is expected_valid, f"{raw}: valid={result.valid}"
        assert result.pattern == expected_pattern, f"{raw}: {result.pattern}"


def test_usage() -> None:
    assert usage_of("12가3456") == "자가용"
    assert usage_of("12바3456") == "영업용"
    assert usage_of("12허3456") == "렌터카"


def test_same_plate() -> None:
    assert is_same_plate("12가3456", " 12-가-3456 ")
    assert is_same_plate("서울12가3456", "12가3456")
    assert not is_same_plate("12가3456", "12나3456")
    assert not is_same_plate("", "12가3456")


def main() -> int:
    tests = [test_normalize, test_check, test_usage, test_same_plate]
    failed = 0
    for test in tests:
        try:
            test()
            print(f"[PASS] {test.__name__}")
        except AssertionError as exc:
            failed += 1
            print(f"[FAIL] {test.__name__}: {exc}")

    print("-" * 52)
    print(f"총 {len(tests)}개 중 {len(tests) - failed}개 성공, {failed}개 실패")
    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
