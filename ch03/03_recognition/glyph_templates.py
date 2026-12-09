"""번호판 글자 한 자씩을 맞춰 보기 위한 표준 글자판(template) 모음.

EasyOCR 가중치를 내려받지 못하는 환경에서도 파이프라인 전체를 끝까지
돌려 보려면, 그 자리에 끼울 수 있는 가벼운 인식기가 하나 필요하다.
번호판은 쓰이는 글자가 50자 남짓으로 닫혀 있고 글꼴도 거의 고정이라,
글자마다 표준 모양을 하나씩 그려 두고 정규화 상관계수로 비교하는
고전적인 방법이 의외로 잘 맞는다.

이 모듈은 '정답을 알고 있는 치트'가 아니다. 입력 이미지의 화소만 보고
판정하므로 야간이나 빗속 이미지에서는 실제로 틀린다. 그 틀리는 양상이
4절 이후의 근사 일치 설계를 끌고 가는 재료가 된다.
"""

from __future__ import annotations

import sys
from dataclasses import dataclass
from functools import lru_cache
from pathlib import Path

import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, str(Path(__file__).resolve().parent))

import plate_rules  # noqa: E402

FONT_CANDIDATES = [
    "C:/Windows/Fonts/malgun.ttf",
    "C:/Windows/Fonts/NanumGothic.ttf",
    "/System/Library/Fonts/AppleSDGothicNeo.ttc",
    "/usr/share/fonts/truetype/nanum/NanumGothicBold.ttf",
    "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc",
    "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
]

# 글자판 한 장의 크기. 자른 글자는 모두 이 크기로 맞춘 뒤 비교한다.
TEMPLATE_W = 32
TEMPLATE_H = 48

DIGITS = "0123456789"
HANGUL = "".join(sorted(plate_rules.ALL_HANGUL))


@dataclass(frozen=True)
class GlyphMatch:
    """글자 한 자에 대한 판정 결과."""

    char: str
    score: float        # 최고 점수(0.0 ~ 1.0)
    runner_up: str      # 2등 후보
    margin: float       # 1등과 2등의 점수 차

    @property
    def confidence(self) -> float:
        """2등과 벌어진 정도까지 반영한 글자 신뢰도.

        점수만 높고 2등이 바짝 붙어 있으면 사실상 찍은 것이다.
        그런 글자를 높은 신뢰도로 넘기면 뒤쪽 업무 규칙이 속는다.
        """
        gap = min(1.0, self.margin * 6.0)
        return max(0.0, min(1.0, 0.45 * self.score + 0.55 * gap))


def find_font(size: int) -> ImageFont.FreeTypeFont:
    for path in FONT_CANDIDATES:
        if Path(path).exists():
            return ImageFont.truetype(path, size)
    raise FileNotFoundError("한글 글꼴을 찾지 못했다.")


def render_glyph(char: str) -> np.ndarray:
    """글자 하나를 흰 글자/검은 배경의 이진 배열로 그린다."""
    font = find_font(56)
    canvas = Image.new("L", (96, 96), 0)
    draw = ImageDraw.Draw(canvas)
    box = draw.textbbox((0, 0), char, font=font)
    draw.text((48 - (box[2] + box[0]) // 2, 48 - (box[3] + box[1]) // 2),
              char, font=font, fill=255)
    return tighten(np.array(canvas))


def tighten(binary: np.ndarray) -> np.ndarray:
    """글자 주변의 빈 여백을 떼고 표준 크기로 맞춘다."""
    coords = cv2.findNonZero(binary)
    if coords is None:
        return np.zeros((TEMPLATE_H, TEMPLATE_W), dtype=np.uint8)
    x, y, w, h = cv2.boundingRect(coords)
    cropped = binary[y:y + h, x:x + w]
    return cv2.resize(cropped, (TEMPLATE_W, TEMPLATE_H),
                      interpolation=cv2.INTER_AREA)


@lru_cache(maxsize=1)
def digit_bank() -> dict[str, np.ndarray]:
    """숫자 자리에 쓰이는 글자판."""
    return {ch: render_glyph(ch) for ch in DIGITS}


@lru_cache(maxsize=1)
def hangul_bank() -> dict[str, np.ndarray]:
    """용도 문자 자리에 쓰이는 글자판."""
    return {ch: render_glyph(ch) for ch in HANGUL}


def score_against(glyph: np.ndarray, template: np.ndarray) -> float:
    """두 이진 이미지의 정규화 상관계수를 0~1 로 돌려준다."""
    value = cv2.matchTemplate(glyph.astype(np.float32),
                              template.astype(np.float32),
                              cv2.TM_CCOEFF_NORMED)[0][0]
    return float(max(0.0, min(1.0, (value + 1.0) / 2.0)))


def best_match(glyph: np.ndarray, bank: dict[str, np.ndarray]) -> GlyphMatch:
    """글자판 모음에서 가장 비슷한 글자를 고른다."""
    scored = sorted(((score_against(glyph, tpl), ch) for ch, tpl in bank.items()),
                    reverse=True)
    top_score, top_char = scored[0]
    second_score, second_char = scored[1] if len(scored) > 1 else (0.0, "")
    return GlyphMatch(top_char, top_score, second_char, top_score - second_score)


def main() -> int:
    """글자판이 제대로 그려졌는지 눈으로 확인하는 보조 실행."""
    digits = digit_bank()
    hanguls = hangul_bank()
    print(f"숫자 글자판 {len(digits)}자, 용도 문자 글자판 {len(hanguls)}자")
    strip = np.hstack([digits[ch] for ch in DIGITS])
    out = Path("data/output/templates")
    out.mkdir(parents=True, exist_ok=True)
    cv2.imwrite(str(out / "digits.png"), strip)
    print(f"글자판 미리보기: {out / 'digits.png'}")

    # 숫자끼리 얼마나 닮았는지 확인한다. 값이 높은 짝이 혼동 후보다.
    pairs = []
    for left in DIGITS:
        for right in DIGITS:
            if left < right:
                pairs.append((score_against(digits[left], digits[right]),
                              left, right))
    pairs.sort(reverse=True)
    print("가장 닮은 숫자 짝 5개")
    for score, left, right in pairs[:5]:
        print(f"  {left} - {right}  상관계수 {score:.3f}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
