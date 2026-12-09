"""번호판 OCR — EasyOCR 과 템플릿 정합 두 가지 구현.

운영에서는 EasyOCR 을 쓴다. 그런데 EasyOCR 은 첫 실행에서 모델을
내려받고, 그 내려받기가 막히면 5.3 절 전체가 멈춘다. 탐지기와 같은
이유로 여기에도 대체 구현을 둔다.

``TemplateOcrReader`` 는 글자 하나하나를 미리 그려 둔 본과 맞춰 본다.
옛날 방식이고 실제 도로 영상에서는 쓸 수 없다. 글꼴이 조금만 달라도
무너지기 때문이다. 그런데 합성 데이터에서는 잘 맞고, 무엇보다
**조건이 나빠질수록 점수가 떨어지는 모양**이 EasyOCR 과 비슷하다.
야간에 얼마나 떨어지는지, 어느 글자를 어느 글자로 헷갈리는지를
눈으로 보는 데는 충분하다.

읽은 문자열은 반드시 1장의 ``plate_rules`` 를 거쳐 정규화한다. OCR 은
'1' 과 'ㅣ', '0' 과 'O' 를 자주 바꾸는데, 그 보정 규칙을 OCR 안에
넣으면 EasyOCR 로 갈아 끼울 때 함께 따라가지 않는다.
"""

from __future__ import annotations

from dataclasses import dataclass
from pathlib import Path
from typing import Protocol, runtime_checkable

import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFont

FONT_CANDIDATES = [
    "C:/Windows/Fonts/malgun.ttf",
    "C:/Windows/Fonts/NanumGothic.ttf",
    "/System/Library/Fonts/AppleSDGothicNeo.ttc",
    "/usr/share/fonts/truetype/nanum/NanumGothicBold.ttf",
    "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc",
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
]

DIGITS = "0123456789"
HANGUL = "가나다라마거너더러머보소오조구누두루무부"

#: 글자 본의 크기. 작게 잡으면 획이 뭉개지고 크게 잡으면 느려진다.
TPL_W, TPL_H = 22, 30

#: 한국 신형 번호판의 글자 수(숫자 3 + 한글 1 + 숫자 4).
PLATE_GLYPHS = 8


@dataclass(frozen=True)
class OcrResult:
    """OCR 한 건의 결과."""

    text: str
    confidence: float
    chars: tuple[str, ...] = ()
    char_scores: tuple[float, ...] = ()

    @property
    def ok(self) -> bool:
        return bool(self.text)


@runtime_checkable
class OcrReader(Protocol):
    """OCR 구현이 지켜야 할 모양."""

    name: str

    def read(self, plate_image: np.ndarray) -> OcrResult:
        """번호판 영역 이미지에서 문자열과 신뢰도를 돌려준다."""
        ...


def _find_font(size: int) -> ImageFont.FreeTypeFont:
    for path in FONT_CANDIDATES:
        if Path(path).exists():
            return ImageFont.truetype(path, size)
    raise FileNotFoundError("한글 글꼴을 찾지 못했다")


def _render(char: str, font: ImageFont.FreeTypeFont) -> np.ndarray:
    """글자 하나를 TPL_W x TPL_H 흑백 본으로 그린다."""
    canvas = Image.new("L", (TPL_W * 3, TPL_H * 3), 0)
    draw = ImageDraw.Draw(canvas)
    draw.text((TPL_W, TPL_H // 2), char, font=font, fill=255)
    arr = np.array(canvas)
    ys, xs = np.nonzero(arr)
    if len(xs) == 0:
        return np.zeros((TPL_H, TPL_W), dtype=np.uint8)
    arr = arr[ys.min():ys.max() + 1, xs.min():xs.max() + 1]
    return cv2.resize(arr, (TPL_W, TPL_H), interpolation=cv2.INTER_AREA)


class TemplateOcrReader:
    """글자 본 정합 방식의 대체 OCR."""

    name = "template"

    def __init__(self, font_size: int = 40) -> None:
        font = _find_font(font_size)
        self.templates: dict[str, np.ndarray] = {}
        for char in DIGITS + HANGUL:
            self.templates[char] = _render(char, font)
        # 숫자 자리와 한글 자리를 나눠 맞춘다. 섞어 맞추면 '구' 가 '9' 로 간다.
        self.digit_keys = tuple(DIGITS)
        self.hangul_keys = tuple(HANGUL)

    # ------------------------------------------------------------ 공개
    def read(self, plate_image: np.ndarray) -> OcrResult:
        binary = self._binarize(plate_image)
        if binary is None:
            return OcrResult("", 0.0)
        boxes = self._segment(binary)
        if len(boxes) < 6:
            return OcrResult("", 0.0)

        # 한국 신형 번호판은 숫자 3 + 한글 1 + 숫자 4 다. 글자 수로 자리를
        # 정하면 분할이 한 칸 어긋났을 때 전부 밀린다. 그래서 가운데
        # 한 칸만 한글 후보로 두고 나머지는 숫자로 본다.
        hangul_index = 3 if len(boxes) == PLATE_GLYPHS else len(boxes) // 2
        chars: list[str] = []
        scores: list[float] = []
        for index, (x, y, w, h) in enumerate(boxes):
            patch = binary[y:y + h, x:x + w]
            keys = self.hangul_keys if index == hangul_index else self.digit_keys
            char, score = self._match(patch, keys)
            chars.append(char)
            scores.append(score)

        text = "".join(chars)
        confidence = float(np.mean(scores)) if scores else 0.0
        return OcrResult(text, round(confidence, 3), tuple(chars),
                         tuple(round(s, 3) for s in scores))

    # ------------------------------------------------------------ 내부
    def _binarize(self, plate_image: np.ndarray) -> np.ndarray | None:
        """글자를 흰색으로 세운 이진 영상을 만든다."""
        if plate_image.size == 0:
            return None
        gray = (cv2.cvtColor(plate_image, cv2.COLOR_BGR2GRAY)
                if plate_image.ndim == 3 else plate_image)
        if min(gray.shape) < 6:
            return None
        # 세로 48픽셀로 맞춘다. 본의 크기와 균형을 맞추기 위해서다.
        scale = 48.0 / gray.shape[0]
        gray = cv2.resize(gray, (max(8, int(gray.shape[1] * scale)), 48),
                          interpolation=cv2.INTER_CUBIC)
        # 야간 영상은 전체가 어두워 고정 임계로는 글자가 통째로 사라진다.
        gray = cv2.createCLAHE(clipLimit=2.4, tileGridSize=(4, 4)).apply(gray)
        _, binary = cv2.threshold(gray, 0, 255,
                                  cv2.THRESH_BINARY_INV | cv2.THRESH_OTSU)
        return binary

    def _segment(self, binary: np.ndarray) -> list[tuple[int, int, int, int]]:
        """글자 하나하나의 상자를 왼쪽부터 돌려준다.

        글자 높이를 '잘라낸 영역 높이의 몇 %' 로 거르면 안 된다. 잘린
        영역에는 번호판 테두리가 함께 들어오고, 테두리 두께는 거리와
        기울기에 따라 달라진다. 처음 그렇게 만들었더니 주간 영상에서도
        절반이 빈 문자열로 나왔다. 글자들의 **중앙값 높이**를 먼저 구하고
        그것을 기준으로 거르면 테두리 두께와 무관해진다.
        """
        height, width = binary.shape[:2]
        count, _, stats, _ = cv2.connectedComponentsWithStats(binary, 8)

        candidates = []
        for index in range(1, count):
            x, y, w, h, area = stats[index]
            # 번호판 테두리는 폭이 거의 영역 전체다. 먼저 뺀다.
            if w > width * 0.80 or h > height * 0.88:
                continue
            if area < 18 or w < 2 or h < 7:
                continue
            candidates.append((int(x), int(y), int(w), int(h)))
        if len(candidates) < 4:
            return []

        median_h = float(np.median([c[3] for c in candidates]))
        boxes = [c for c in candidates
                 if 0.62 * median_h <= c[3] <= 1.70 * median_h]
        boxes.sort(key=lambda b: b[0])
        return self._fit_to_layout(boxes, expected=PLATE_GLYPHS)

    def _fit_to_layout(self, boxes: list[tuple[int, int, int, int]],
                       expected: int) -> list[tuple[int, int, int, int]]:
        """연결 요소를 번호판 글자 수에 맞춰 묶고 쪼갠다.

        이 함수가 이 모듈에서 가장 많이 고쳐 쓴 부분이다. 연결 요소를
        글자 하나로 보는 순진한 가정이 한글에서 깨지기 때문이다. '보'
        는 ㅂ 과 ㅗ 가 떨어져 두 덩어리로 잡히고, '너' 는 ㄴ 과 ㅓ 가
        나란히 서서 역시 둘로 잡힌다. 그대로 두면 글자가 아홉 개가 되어
        한글 자리가 한 칸 밀리고, 그 뒤 숫자가 전부 어긋난다. 실제로 처음
        측정했을 때 정확도가 30% 였고, 틀린 것의 대부분이 이 한 가지
        원인이었다.

        해결의 실마리는 **우리가 답의 모양을 알고 있다**는 점이다. 한국
        신형 번호판은 숫자 3 + 한글 1 + 숫자 4 로 글자가 정확히 여덟
        개다. 그러면 분할 결과를 여덟 개로 맞추는 것을 목표로 삼을 수
        있다. 많으면 가장 가까운 둘을 합치고, 적으면 가장 넓은 것을
        쪼갠다. 글자 수를 모르는 일반 OCR 에서는 쓸 수 없는 방법이지만,
        번호판처럼 형식이 정해진 대상에는 잘 듣는다.
        """
        if len(boxes) < 3:
            return boxes

        # 1단계: 가로로 겹치는 덩어리를 먼저 합친다. 위아래로 나뉜 '보' 꼴이다.
        merged: list[list[int]] = []
        for x, y, w, h in boxes:
            if merged and self._overlap(merged[-1], (x, y, w, h)) >= 0.34:
                merged[-1] = list(self._union(merged[-1], (x, y, w, h)))
            else:
                merged.append([x, y, w, h])

        # 2단계: 아직 많으면 간격이 가장 좁은 이웃끼리 합친다. 나란한 'ㄴ+ㅓ' 꼴이다.
        while len(merged) > expected:
            gaps = [merged[i + 1][0] - (merged[i][0] + merged[i][2])
                    for i in range(len(merged) - 1)]
            pick = int(np.argmin(gaps))
            merged[pick] = list(self._union(merged[pick], merged[pick + 1]))
            del merged[pick + 1]

        # 3단계: 모자라면 가장 넓은 덩어리를 쪼갠다. 붙어 버린 숫자 둘이다.
        while len(merged) < expected:
            widths = [b[2] for b in merged]
            pick = int(np.argmax(widths))
            if widths[pick] < 8:
                break
            x, y, w, h = merged[pick]
            half = w // 2
            merged[pick] = [x, y, half, h]
            merged.insert(pick + 1, [x + half, y, w - half, h])

        return [tuple(b) for b in merged]

    @staticmethod
    def _overlap(a, b) -> float:
        """두 상자의 가로 겹침 비율. 좁은 쪽 폭을 기준으로 잰다."""
        left = max(a[0], b[0])
        right = min(a[0] + a[2], b[0] + b[2])
        inter = max(0, right - left)
        return inter / max(1, min(a[2], b[2]))

    @staticmethod
    def _union(a, b) -> tuple[int, int, int, int]:
        x1 = min(a[0], b[0])
        y1 = min(a[1], b[1])
        x2 = max(a[0] + a[2], b[0] + b[2])
        y2 = max(a[1] + a[3], b[1] + b[3])
        return (x1, y1, x2 - x1, y2 - y1)

    def _match(self, patch: np.ndarray, keys) -> tuple[str, float]:
        """한 글자를 본과 맞춰 가장 비슷한 것을 고른다."""
        if patch.size == 0:
            return "?", 0.0
        norm = cv2.resize(patch, (TPL_W, TPL_H), interpolation=cv2.INTER_AREA)
        norm = norm.astype(np.float32)
        norm -= norm.mean()
        denom = np.linalg.norm(norm)
        if denom < 1e-6:
            return "?", 0.0
        norm /= denom

        best_char, best_score = "?", -1.0
        for char in keys:
            tpl = self.templates[char].astype(np.float32)
            tpl -= tpl.mean()
            tpl_norm = np.linalg.norm(tpl)
            if tpl_norm < 1e-6:
                continue
            score = float((norm * (tpl / tpl_norm)).sum())
            if score > best_score:
                best_char, best_score = char, score
        # 상관계수 -1~1 을 0~1 로 옮긴다.
        return best_char, max(0.0, min(1.0, (best_score + 1.0) / 2.0))


class EasyOcrReader:
    """EasyOCR 구현. 설치돼 있을 때만 생성된다."""

    name = "easyocr"

    def __init__(self, languages=("ko", "en"), gpu: bool = False) -> None:
        import easyocr  # noqa: PLC0415 - 지연 import 가 의도다

        self.reader = easyocr.Reader(list(languages), gpu=gpu)

    def read(self, plate_image: np.ndarray) -> OcrResult:
        rows = self.reader.readtext(plate_image, detail=1, paragraph=False)
        if not rows:
            return OcrResult("", 0.0)
        # 번호판 한 장에서 여러 조각이 나오면 가로 순서로 이어 붙인다.
        rows.sort(key=lambda r: r[0][0][0])
        text = "".join(str(r[1]) for r in rows)
        confidence = float(np.mean([float(r[2]) for r in rows]))
        return OcrResult(text, round(confidence, 3))


def load_reader(prefer_easyocr: bool = True) -> OcrReader:
    """EasyOCR 이 되면 그것을, 안 되면 템플릿 정합을 쓴다."""
    if prefer_easyocr:
        try:
            return EasyOcrReader()
        except Exception as exc:  # noqa: BLE001
            print(f"[ocr] EasyOCR 적재 실패({exc}) → TemplateOcrReader 로 대체")
    return TemplateOcrReader()
