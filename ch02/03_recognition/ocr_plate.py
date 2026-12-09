"""번호판 조각에서 문자를 읽어 내는 OCR 모듈.

엔진을 두 가지 둔다.

- `EasyOcrEngine` : 운영에서 쓰는 기본 엔진. 한국어 학습 모델을 내려받아야
  하므로 네트워크가 막힌 실습 환경에서는 동작하지 않는다.
- `TemplateOcrEngine` : 글자 모양을 직접 맞춰 보는 대체 엔진. 외부 모델
  없이 OpenCV 만으로 돌아간다.

대체 엔진을 '가짜 응답을 돌려주는 더미'로 만들지 않은 것이 중요하다. 더미를
두면 2.3 절의 조건별 성능 수치가 전부 무의미해진다. 대신 **실제로 글자를
읽으려고 시도하고 틀리기도 하는** 엔진을 두었다. 그래야 야간이나 역광에서
정확도가 떨어지는 모습이 측정값으로 나타나고, 2.3 절 (10) 의 신뢰도 분기가
무엇을 걸러 내는지 눈으로 확인할 수 있다.

두 엔진은 `read(gray) -> OcrResult` 라는 같은 모양을 가지므로, 파이프라인
코드를 고치지 않고 교체할 수 있다.
"""

from __future__ import annotations

from dataclasses import dataclass
from functools import lru_cache
from pathlib import Path
from typing import Protocol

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

# 글자 모양을 비교할 때 쓰는 정규 크기. 너무 크면 느리고 너무 작으면
# 6 과 8 처럼 아래쪽만 다른 글자가 구분되지 않는다.
CELL = 40


@dataclass(frozen=True)
class OcrResult:
    """OCR 한 번의 결과."""

    text: str
    confidence: float
    char_scores: tuple[float, ...] = ()

    def as_dict(self) -> dict[str, object]:
        return {
            "text": self.text,
            "confidence": round(self.confidence, 4),
            "char_scores": [round(score, 3) for score in self.char_scores],
        }


class OcrEngine(Protocol):
    """OCR 엔진이 지켜야 할 규약."""

    def read(self, gray: np.ndarray) -> OcrResult:
        ...


def _find_font(size: int) -> ImageFont.FreeTypeFont:
    for path in FONT_CANDIDATES:
        if Path(path).exists():
            return ImageFont.truetype(path, size)
    raise FileNotFoundError("한글 글꼴을 찾지 못했다.")


def _render_glyph(char: str, size: int = 64) -> np.ndarray:
    """글자 하나를 흑백 이미지로 그려 비교용 모형(template)으로 만든다."""
    canvas = Image.new("L", (size * 2, size * 2), 0)
    draw = ImageDraw.Draw(canvas)
    font = _find_font(size)
    draw.text((size // 2, size // 2), char, font=font, fill=255)
    array = np.array(canvas)
    points = cv2.findNonZero(array)
    if points is None:
        return np.zeros((CELL, CELL), dtype=np.uint8)
    x, y, w, h = cv2.boundingRect(points)
    return _fit_cell(array[y:y + h, x:x + w])


def _fit_cell(binary: np.ndarray) -> np.ndarray:
    """글자 한 덩어리를 비율을 유지한 채 정규 크기 칸에 앉힌다.

    비율을 무시하고 늘리면 '1' 과 '7' 이 같은 모양이 되어 버린다. 긴 쪽을
    칸에 맞추고 짧은 쪽은 가운데 정렬하여 남는 자리를 비워 둔다.
    """
    height, width = binary.shape[:2]
    if height == 0 or width == 0:
        return np.zeros((CELL, CELL), dtype=np.uint8)
    scale = (CELL - 6) / max(height, width)
    resized = cv2.resize(binary, (max(1, int(round(width * scale))),
                                  max(1, int(round(height * scale)))),
                         interpolation=cv2.INTER_AREA)
    cell = np.zeros((CELL, CELL), dtype=np.uint8)
    y0 = (CELL - resized.shape[0]) // 2
    x0 = (CELL - resized.shape[1]) // 2
    cell[y0:y0 + resized.shape[0], x0:x0 + resized.shape[1]] = resized
    return cell


@lru_cache(maxsize=1)
def _templates() -> dict[str, np.ndarray]:
    """숫자 10자와 용도 문자 20자의 모형을 한 번만 만들어 캐시한다."""
    table: dict[str, np.ndarray] = {}
    for char in DIGITS + HANGUL:
        table[char] = _render_glyph(char)
    return table


def _union(left: tuple[int, int, int, int],
           right: tuple[int, int, int, int]) -> tuple[int, int, int, int]:
    """두 사각형을 모두 감싸는 사각형을 만든다."""
    x1 = min(left[0], right[0])
    y1 = min(left[1], right[1])
    x2 = max(left[0] + left[2], right[0] + right[2])
    y2 = max(left[1] + left[3], right[1] + right[3])
    return (x1, y1, x2 - x1, y2 - y1)


def group_characters(boxes: list[tuple[int, int, int, int]],
                     expect: int = 7,
                     max_gap_ratio: float = 0.55
                     ) -> list[tuple[int, int, int, int]]:
    """떨어져 나온 획 조각들을 글자 단위로 묶는다.

    한글은 한 글자가 여러 덩어리로 쪼개진다. 그런데 쪼개지는 방향이 글자마다
    다르다. '두' 는 'ㄷ' 위에 'ㅜ' 가 얹혀 위아래로 나뉘고, '나' 는 'ㄴ' 과
    'ㅏ' 가 좌우로 나란히 선다. 처음에는 x 범위가 겹치는 것만 합쳤는데, 좌우로
    나뉘는 글자는 겹치는 구간이 아예 없어서 '나' 가 'ㅏ' 한 조각으로 남았다.
    그 결과 용도 문자 자리가 통째로 'ㅏ' 로 인식되어, 주간 조건의 완전일치율이
    야간보다 낮게 나오는 기이한 측정값이 나왔다.

    방향을 가리지 않는 기준은 '사이 간격'이다. 한 글자 안에서 쪼개진 조각들은
    서로 바짝 붙어 있고, 서로 다른 글자 사이에는 눈에 띄는 공백이 있다. 게다가
    번호판 글자 수는 7 로 정해져 있으므로, 간격이 가장 좁은 쌍부터 차례로 묶어
    7 덩어리가 될 때까지 줄이면 된다. 글자 폭의 절반을 넘는 간격은 다른 글자
    사이의 공백으로 보고 더 묶지 않는다.
    """
    groups = sorted(boxes, key=lambda b: b[0])
    if len(groups) <= expect:
        return groups

    while len(groups) > expect:
        widths = sorted(box[2] for box in groups)
        typical = widths[len(widths) // 2] or 1

        # 간격이 좁은 쌍부터 살펴보되, 합친 폭이 보통 글자의 1.75배를 넘으면
        # 건너뛴다. 기울어진 번호판에서는 이웃한 두 숫자가 서로 파고들어
        # 간격이 음수가 되는 일이 있는데, 이 조건이 없으면 멀쩡한 숫자 두 개가
        # 한 글자로 합쳐진다.
        candidates = sorted(
            range(len(groups) - 1),
            key=lambda i: groups[i + 1][0] - (groups[i][0] + groups[i][2]))

        merged_any = False
        for index in candidates:
            gap = groups[index + 1][0] - (groups[index][0] + groups[index][2])
            if gap > typical * max_gap_ratio:
                break
            merged = _union(groups[index], groups[index + 1])
            if merged[2] > typical * 1.75:
                continue
            groups[index:index + 2] = [merged]
            merged_any = True
            break
        if not merged_any:
            break
    return groups


def segment_characters(gray: np.ndarray) -> list[np.ndarray]:
    """전처리된 번호판 조각을 글자 단위로 자른다.

    번호판 테두리는 조각의 거의 전체 폭을 차지하는 한 덩어리로 잡히므로,
    폭이 조각의 절반을 넘는 덩어리는 버린다. 자음·모음 조각을 먼저 합친 뒤에
    높이 조건을 적용해야 한글 한 글자가 통째로 사라지지 않는다.
    """
    if gray.size == 0:
        return []
    height, width = gray.shape[:2]
    binary = cv2.threshold(gray, 0, 255,
                           cv2.THRESH_BINARY_INV + cv2.THRESH_OTSU)[1]
    count, _, stats, _ = cv2.connectedComponentsWithStats(binary, 8)

    pieces: list[tuple[int, int, int, int]] = []
    for index in range(1, count):
        x, y, w, h, area = (stats[index][cv2.CC_STAT_LEFT],
                            stats[index][cv2.CC_STAT_TOP],
                            stats[index][cv2.CC_STAT_WIDTH],
                            stats[index][cv2.CC_STAT_HEIGHT],
                            stats[index][cv2.CC_STAT_AREA])
        # 합치기 전이므로 높이 조건을 느슨하게 둔다(모음 한 획도 통과시킨다).
        if h < height * 0.12 or h > height * 0.98:
            continue
        if w > width * 0.5 or w < 2 or area < 16:
            continue
        pieces.append((x, y, w, h))

    boxes = [box for box in group_characters(pieces)
             if box[3] >= height * 0.33]

    # 그래도 7자를 넘으면 면적이 큰 것부터 7개만 남기고 가로 순서로 세운다.
    boxes.sort(key=lambda b: b[2] * b[3], reverse=True)
    boxes = boxes[:7]
    boxes.sort(key=lambda b: b[0])

    return [_fit_cell(binary[y:y + h, x:x + w]) for x, y, w, h in boxes]


def _match(cell: np.ndarray, charset: str) -> tuple[str, float]:
    """글자 한 칸을 모형들과 겹쳐 보고 가장 비슷한 글자를 고른다.

    겹친 넓이만 세는 방식(IoU)은 숫자에는 잘 들지만 한글에서 무너진다.
    '마' 와 '소' 는 획이 놓인 자리가 비슷해 겹침 비율이 거의 같게 나온다.
    그래서 두 이미지를 흐린 뒤 상관계수를 구한다. 흐리게 만들면 획이 조금
    어긋나도 점수가 급락하지 않고, 상관계수는 획이 '있어야 할 곳에 없는'
    경우를 음수로 벌하므로 비슷한 글자끼리의 차이가 벌어진다.
    """
    table = _templates()
    probe = cv2.GaussianBlur(cell.astype(np.float32), (3, 3), 0)
    probe -= probe.mean()
    probe_norm = float(np.linalg.norm(probe))
    if probe_norm < 1e-6:
        return "", 0.0

    best_char, best_score = "", -1.0
    for char in charset:
        template = _blurred_template(char)
        score = float((probe * template).sum()) / (probe_norm * _TEMPLATE_NORM[char])
        if score > best_score:
            best_char, best_score = char, score
    # 상관계수는 -1~1 이다. 0 아래는 전혀 닮지 않은 것이므로 0 으로 눌러 둔다.
    return best_char, max(0.0, best_score)


_TEMPLATE_NORM: dict[str, float] = {}


@lru_cache(maxsize=64)
def _blurred_template(char: str) -> np.ndarray:
    """모형을 흐리고 평균을 뺀 상태로 캐시한다. 매번 다시 만들 필요가 없다."""
    blurred = cv2.GaussianBlur(_templates()[char].astype(np.float32), (3, 3), 0)
    blurred -= blurred.mean()
    _TEMPLATE_NORM[char] = max(1e-6, float(np.linalg.norm(blurred)))
    return blurred


class TemplateOcrEngine:
    """글자 모양을 직접 맞춰 읽는 대체 OCR 엔진."""

    name = "template"

    def __init__(self, positional: bool = True) -> None:
        # 번호판 자리마다 올 수 있는 글자 종류가 정해져 있다. 7자가 깔끔하게
        # 잘렸을 때만 이 제약을 쓰고, 그렇지 않으면 전체 글자에서 고른다.
        self.positional = positional

    def read(self, gray: np.ndarray) -> OcrResult:
        cells = segment_characters(gray)
        if not cells:
            return OcrResult("", 0.0, ())

        use_slots = self.positional and len(cells) == 7
        chars: list[str] = []
        scores: list[float] = []
        for index, cell in enumerate(cells):
            if use_slots:
                charset = HANGUL if index == 2 else DIGITS
            else:
                charset = DIGITS + HANGUL
            char, score = _match(cell, charset)
            chars.append(char)
            scores.append(score)

        text = "".join(chars)
        # 글자 수가 7자가 아니면 자르기 자체가 어긋난 것이므로 신뢰도를 깎는다.
        penalty = 1.0 if len(cells) == 7 else 0.55
        # 신뢰도는 글자별 모양 일치율의 평균이다. 보정 계수를 곱해 값을
        # 부풀리지 않는다. 처음에는 1.35 를 곱해 0.8 문턱을 넘기기 쉽게
        # 만들었는데, 그렇게 하니 틀리게 읽은 결과까지 신뢰도 1.0 이 되어
        # 2.3 절 (10) 의 분기가 아무것도 걸러 내지 못했다.
        confidence = float(np.mean(scores)) * penalty if scores else 0.0
        return OcrResult(text, min(1.0, confidence), tuple(scores))


class EasyOcrEngine:
    """EasyOCR 로 번호판 문자를 읽는 운영용 엔진."""

    name = "easyocr"

    def __init__(self, languages: list[str] | None = None,
                 use_gpu: bool = False) -> None:
        import easyocr  # 지연 임포트

        self.reader = easyocr.Reader(languages or ["ko", "en"], gpu=use_gpu)
        # 번호판에 나올 수 없는 글자를 아예 후보에서 빼면 오인식이 줄어든다.
        self.allowlist = DIGITS + HANGUL

    def read(self, gray: np.ndarray) -> OcrResult:
        results = self.reader.readtext(gray, allowlist=self.allowlist,
                                       detail=1, paragraph=False)
        if not results:
            return OcrResult("", 0.0, ())
        # 번호판 한 장에 글자 묶음이 여러 개 잡히면 왼쪽부터 이어 붙인다.
        results.sort(key=lambda item: item[0][0][0])
        text = "".join(item[1] for item in results)
        scores = tuple(float(item[2]) for item in results)
        return OcrResult(text, float(np.mean(scores)), scores)


def build_engine(name: str = "template") -> OcrEngine:
    """이름으로 엔진을 고른다. 내려받기 실패 시 대체 엔진으로 내려앉는다."""
    if name == "easyocr":
        try:
            return EasyOcrEngine()
        except Exception as error:   # noqa: BLE001 - 어떤 실패든 대체로 넘긴다
            print(f"EasyOCR 초기화 실패({error.__class__.__name__}) — "
                  f"TemplateOcrEngine 으로 대체한다.")
    return TemplateOcrEngine()
