"""번호판 문자 인식기.

EasyOCR 은 설치 용량이 크고 처음 실행할 때 가중치를 내려받는다. 교재 실습이
그 단계에서 멈추지 않도록, 글꼴 템플릿만으로 동작하는 인식기를 기본값으로
둔다. 둘 다 같은 Protocol 을 따르므로 운영에서는 한 줄만 바꿔 끼운다.

템플릿 인식기는 "번호판 글자가 일곱 자리이고 세 번째가 한글"이라는 형식
지식을 쓴다. 합성 데이터에서는 잘 맞지만 실제 촬영 사진에서는 글자 수가
흔들리므로, 그때는 EasyOCR 로 갈아 끼우는 것이 맞다.
"""

from __future__ import annotations

from dataclasses import dataclass
from functools import lru_cache
from pathlib import Path
from typing import Protocol

import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFont

from .preprocess import ink_region

FONT_CANDIDATES = [
    "C:/Windows/Fonts/malgun.ttf",
    "/usr/share/fonts/truetype/nanum/NanumGothicBold.ttf",
    "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc",
    "/System/Library/Fonts/AppleSDGothicNeo.ttc",
]

DIGITS = "0123456789"
# 번호판 용도 문자. 렌터카는 허·하·호 세 글자만 쓰지만, 잘못 들어온 차를
# 가려내려면 자가용·영업용 문자도 후보에 있어야 한다.
HANGUL = "가나다라마거너더러머보소오조바사아자허하호"
CELL = 32          # 템플릿 한 글자를 이 크기로 맞춰 비교한다
EXPECTED_CHARS = 7


@dataclass(frozen=True)
class OcrResult:
    """인식 결과 한 건."""

    text: str
    confidence: float
    char_scores: tuple[float, ...]
    segments: int

    def weakest(self) -> float:
        """가장 자신 없는 글자의 점수. 한 글자만 흔들려도 번호가 바뀐다."""
        return min(self.char_scores) if self.char_scores else 0.0


class PlateOcr(Protocol):
    """인식기가 지켜야 할 형태."""

    name: str

    def read(self, plate_gray: np.ndarray) -> OcrResult:
        ...


# 번호판에 실제로 찍히는 글자 높이와 같은 크기로 템플릿을 만든다.
TEMPLATE_PT = 55


@lru_cache(maxsize=1)
def _font(size: int = TEMPLATE_PT) -> ImageFont.FreeTypeFont:
    for path in FONT_CANDIDATES:
        if Path(path).exists():
            return ImageFont.truetype(path, size)
    raise FileNotFoundError("한글 글꼴을 찾지 못했다.")


# 기준 번호판 규격. 템플릿은 이 규격으로 글자를 그린 뒤 실제 인식과 똑같은
# 과정(높이 정규화 → 이진화 → 틀 맞추기)을 거쳐 만든다.
PLATE_W, PLATE_H = 380, 92
WORK_H = 96


@lru_cache(maxsize=1)
def _templates() -> dict[str, np.ndarray]:
    """후보 글자를 기준 번호판에 그린 뒤 같은 과정으로 템플릿을 만든다.

    처음에는 글자만 작은 캔버스에 그려 템플릿으로 썼다. 그랬더니 획 굵기와
    여백이 실제 번호판과 달라서, 획이 많은 글자가 늘 이겼다. '허'가 전부
    '보'로 읽힌 원인이 이것이었다. 템플릿을 실제와 같은 크기로 그리고 같은
    이진화를 거치게 하자 그 편향이 사라졌다.

    대신 이 방식은 글꼴과 글자 크기를 알고 있다는 가정 위에 서 있다. 실제
    촬영 데이터에서는 성립하지 않으므로, 그때는 EasyOcrReader 로 갈아 끼운다.
    """
    font = _font()
    table: dict[str, np.ndarray] = {}
    for char in DIGITS + HANGUL:
        canvas = Image.new("L", (PLATE_W, PLATE_H), 247)
        draw = ImageDraw.Draw(canvas)
        box = draw.textbbox((0, 0), char, font=font)
        draw.text(((PLATE_W - (box[2] - box[0])) // 2, PLATE_H * 0.17),
                  char, font=font, fill=18)
        scaled = cv2.resize(np.array(canvas),
                            (int(PLATE_W * WORK_H / PLATE_H), WORK_H),
                            interpolation=cv2.INTER_CUBIC)
        table[char] = _fit(plate_ink(scaled))
    return table


def plate_ink(plate_gray: np.ndarray) -> np.ndarray:
    """글자 영역에 맞춰 잘라 낸 이진 마스크를 돌려준다.

    템플릿을 만들 때와 사진을 읽을 때가 같은 함수를 거쳐야 비교가 공정하다.
    전처리의 ink_region 하나만 쓰는 이유가 그것이다.
    """
    return ink_region(plate_gray)


def _fit(binary: np.ndarray) -> np.ndarray:
    """글자 덩어리만 잘라 내 CELL×CELL 틀의 가운데에 넣는다.

    가로세로비를 반드시 지켜야 한다. 네모 칸에 억지로 늘이면 숫자 1 이
    굵은 사각형이 되어 3 이나 8 과 구분되지 않는다. 처음 만든 판은 이
    한 줄 때문에 1 을 3 으로 읽었다.
    """
    points = cv2.findNonZero((binary > 40).astype(np.uint8))
    if points is None:
        return np.zeros((CELL, CELL), dtype=np.float32)
    x, y, width, height = cv2.boundingRect(points)
    cut = binary[y:y + height, x:x + width]
    scale = min((CELL - 4) / width, (CELL - 4) / height)
    new_w = max(1, int(round(width * scale)))
    new_h = max(1, int(round(height * scale)))
    resized = cv2.resize(cut, (new_w, new_h), interpolation=cv2.INTER_AREA)
    canvas = np.zeros((CELL, CELL), dtype=np.uint8)
    top = (CELL - new_h) // 2
    left = (CELL - new_w) // 2
    canvas[top:top + new_h, left:left + new_w] = resized
    return canvas.astype(np.float32) / 255.0


class TemplateOcrReader:
    """글꼴 템플릿 비교로 번호판 일곱 글자를 읽는 인식기."""

    name = "template"

    def __init__(self, expected: int = EXPECTED_CHARS, hangul_index: int = 2):
        self.expected = expected
        self.hangul_index = hangul_index

    def read(self, plate_gray: np.ndarray) -> OcrResult:
        binary = self._ink(plate_gray)
        boxes = self._segment(binary)
        if len(boxes) < 4:
            return OcrResult("", 0.0, (), len(boxes))

        chars: list[str] = []
        scores: list[float] = []
        for index, (x0, x1) in enumerate(boxes):
            cell = _fit(binary[:, x0:x1])
            pool = HANGUL if index == self.hangul_index else DIGITS
            char, score, margin = self._best(cell, pool)
            chars.append(char)
            scores.append(score * self._margin_factor(margin))

        text = "".join(chars)
        # 가장 약한 글자에 더 큰 가중치를 둔다. 평균만 보면 한 글자가 완전히
        # 틀려도 전체 신뢰도가 높게 나와 자동 처리로 넘어간다. 번호판은 한
        # 글자만 틀려도 다른 차가 되므로 최저 점수를 더 무겁게 본다.
        mean = float(np.mean(scores))
        confidence = round(0.45 * mean + 0.55 * min(scores), 4)
        return OcrResult(text, confidence, tuple(round(s, 4) for s in scores), len(boxes))

    def _ink(self, plate_gray: np.ndarray) -> np.ndarray:
        """템플릿과 같은 이진화를 거쳐 글자만 남긴다."""
        return plate_ink(plate_gray)

    def _segment(self, binary: np.ndarray) -> list[tuple[int, int]]:
        """세로 투영으로 글자를 나눈다. 한글은 자모가 떨어져 두 덩어리가 된다."""
        column = (binary > 0).sum(axis=0)
        limit = max(1, int(binary.shape[0] * 0.08))
        runs: list[list[int]] = []
        start = -1
        for index, value in enumerate(column):
            if value >= limit and start < 0:
                start = index
            elif value < limit and start >= 0:
                runs.append([start, index])
                start = -1
        if start >= 0:
            runs.append([start, len(column)])
        runs = [run for run in runs if run[1] - run[0] >= 3]
        return self._normalize(self._merge_close(runs, binary.shape[0]))

    @staticmethod
    def _merge_close(runs: list[list[int]], height: int) -> list[list[int]]:
        """한 글자 안에서 끊긴 덩어리를 먼저 붙인다.

        한글 '허'는 ㅎ 과 ㅓ 사이가 벌어져 두 덩어리로 잡힌다. 글자와 글자
        사이보다 훨씬 좁으므로, 높이의 12% 보다 가까운 이웃은 한 글자로 본다.
        """
        if not runs:
            return runs
        limit = max(2, int(height * 0.12))
        merged = [list(runs[0])]
        for run in runs[1:]:
            if run[0] - merged[-1][1] <= limit:
                merged[-1][1] = run[1]
            else:
                merged.append(list(run))
        return merged

    def _normalize(self, runs: list[list[int]]) -> list[tuple[int, int]]:
        """덩어리 수를 일곱 개로 맞춘다.

        한글 '허'는 ㅎ 과 ㅓ 로 끊겨 여덟 덩어리가 되는 일이 흔하다. 그래서
        덩어리가 많으면 간격이 가장 좁은 이웃끼리 합치고, 모자라면 가장 넓은
        덩어리를 반으로 가른다. 번호판 형식을 알고 있어서 쓸 수 있는 방법이다.
        """
        while len(runs) > self.expected:
            gaps = [runs[i + 1][0] - runs[i][1] for i in range(len(runs) - 1)]
            target = int(np.argmin(gaps))
            runs[target] = [runs[target][0], runs[target + 1][1]]
            del runs[target + 1]
        while 0 < len(runs) < self.expected:
            widths = [run[1] - run[0] for run in runs]
            target = int(np.argmax(widths))
            middle = (runs[target][0] + runs[target][1]) // 2
            runs.insert(target + 1, [middle, runs[target][1]])
            runs[target] = [runs[target][0], middle]
        return [(run[0], run[1]) for run in runs]

    @staticmethod
    def _margin_factor(margin: float) -> float:
        """1등과 2등의 점수 차이를 신뢰도에 반영한다.

        측정해 보니 틀린 글자는 1등 점수가 0.88 로 높아도 2등과의 차이가
        0.006 이하였다. 획이 뭉개지면 비슷한 글자 여럿이 한꺼번에 높은
        점수를 받기 때문이다. 절대 점수만 보면 '허'를 '하'로 잘못 읽고도
        신뢰도 0.91 을 보고하게 된다. 그래서 차이가 좁으면 신뢰도를 깎는다.
        """
        return min(1.0, 0.55 + margin / 0.04)

    @staticmethod
    def _best(cell: np.ndarray, pool: str) -> tuple[str, float, float]:
        """후보 글자 중 가장 닮은 것을 고른다.

        점수는 1 − 평균 절대 차이다. 다만 한 자리 고정으로 비교하면 안 된다.
        글자를 네모 칸 가운데에 넣어도 획의 무게 중심이 한두 픽셀 어긋나는데,
        그 어긋남만으로 1 이 3 보다 낮은 점수를 받는 일이 실제로 일어났다.
        상하좌우로 조금씩 밀어 보고 가장 높은 점수를 쓴다.
        """
        table = _templates()
        best_char, best_score, second = "?", 0.0, 0.0
        for char in pool:
            template = table[char]
            score = 0.0
            for shift_y in (-2, 0, 2):
                for shift_x in (-2, -1, 0, 1, 2):
                    moved = np.roll(np.roll(cell, shift_y, axis=0), shift_x, axis=1)
                    score = max(score, 1.0 - float(np.abs(template - moved).mean()))
            if score > best_score:
                best_char, best_score, second = char, score, best_score
            elif score > second:
                second = score
        return best_char, best_score, best_score - second


class EasyOcrReader:
    """EasyOCR 을 쓰는 인식기. 운영 환경에서 이 구현으로 갈아 끼운다."""

    name = "easyocr"

    def __init__(self, languages: tuple[str, ...] = ("ko", "en"), gpu: bool = False):
        try:
            import easyocr  # noqa: PLC0415  (선택 의존성이므로 지역 임포트)
        except ImportError as error:  # pragma: no cover - 설치되지 않은 환경
            raise RuntimeError(
                "easyocr 이 설치되어 있지 않다. pip install easyocr 로 설치하거나 "
                "TemplateOcrReader 를 쓴다."
            ) from error
        self._reader = easyocr.Reader(list(languages), gpu=gpu)

    def read(self, plate_gray: np.ndarray) -> OcrResult:  # pragma: no cover
        rows = self._reader.readtext(plate_gray, detail=1, paragraph=False)
        if not rows:
            return OcrResult("", 0.0, (), 0)
        rows.sort(key=lambda row: row[0][0][0])
        text = "".join(row[1] for row in rows)
        scores = tuple(float(row[2]) for row in rows)
        return OcrResult(text, round(float(np.mean(scores)), 4), scores, len(rows))
