"""번호판 이미지에서 차량번호를 읽어 내는 OCR 모듈.

OCR 엔진은 교체 가능한 부품으로 다룬다. 운영 기본값은 EasyOCR 이고,
가중치를 내려받기 전이나 자동 시험에서는 TemplateOcrEngine 을 쓴다.
두 엔진 모두 read(image) -> (문자열, 신뢰도) 규약을 지킨다.

TemplateOcrEngine 은 번호판이 '숫자 2~3자 + 용도 문자 1자 + 숫자 4자'
라는 닫힌 형식을 가진다는 점을 이용한다. 글자를 수직 투영으로 잘라
자리마다 후보 집합을 좁힌 뒤 글자판과 비교한다. 용도 문자 자리에는
한글 글자판만 올리므로, 한글이 숫자로 바뀌는 사고는 구조적으로
일어나지 않는다.

사용 예:
    python 03_recognition/ocr_plate.py --image data/samples/gate_001_day.jpg
"""

from __future__ import annotations

import argparse
import sys
import time
from dataclasses import dataclass
from pathlib import Path
from typing import Protocol

import cv2
import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))

import plate_rules  # noqa: E402
from confidence_policy import decide, describe  # noqa: E402
from crop_plate import crop_for_ocr  # noqa: E402
from detect_plate import build_detector  # noqa: E402
from glyph_templates import GlyphMatch, best_match, digit_bank, hangul_bank, tighten  # noqa: E402

ALLOWED = "0123456789" + "".join(sorted(plate_rules.ALL_HANGUL))

# 7자리 번호판의 자리별 후보 집합. 'D' 는 숫자, 'H' 는 용도 문자.
LAYOUT_7 = "DDHDDDD"
LAYOUT_8 = "DDDHDDDD"


class OcrEngine(Protocol):
    """OCR 엔진 공통 규약."""

    def read(self, image: np.ndarray) -> tuple[str, float]:
        ...


class EasyOcrEngine:
    """EasyOCR 기반 운영 엔진(CPU 동작)."""

    def __init__(self, languages: tuple[str, ...] = ("ko", "en")) -> None:
        import easyocr

        self.reader = easyocr.Reader(list(languages), gpu=False, verbose=False)

    def read(self, image: np.ndarray) -> tuple[str, float]:
        results = self.reader.readtext(image, allowlist=ALLOWED, detail=1)
        if not results:
            return "", 0.0
        results.sort(key=lambda item: item[0][0][0])
        text = "".join(item[1] for item in results)
        confidences = [float(item[2]) for item in results]
        return text, sum(confidences) / len(confidences)


def binarize(gray: np.ndarray) -> np.ndarray:
    """번호판 그레이 이미지를 '글자=흰색' 이진 이미지로 바꾼다."""
    blurred = cv2.GaussianBlur(gray, (3, 3), 0)
    _, binary = cv2.threshold(blurred, 0, 255,
                              cv2.THRESH_BINARY_INV + cv2.THRESH_OTSU)
    margin = max(2, binary.shape[0] // 16)
    binary[:margin, :] = 0
    binary[-margin:, :] = 0
    binary[:, :margin] = 0
    binary[:, -margin:] = 0
    binary = cv2.morphologyEx(binary, cv2.MORPH_OPEN, np.ones((2, 2), np.uint8))
    return drop_border_lines(binary)


def drop_border_lines(binary: np.ndarray) -> np.ndarray:
    """번호판 테두리 선과 먼지 얼룩을 지운다.

    기울어진 사진을 수평으로 되돌리면 테두리 선이 비스듬히 잘려
    가장자리 안쪽으로 들어온다. 이 선 하나가 글자 일곱 자를 모두
    이어 붙여 수직 투영을 무력화한다. 가로로 길고 납작한 덩어리와
    아주 작은 덩어리를 먼저 떼어 내야 투영이 제구실을 한다.
    """
    height, width = binary.shape[:2]
    count, labels, stats, _ = cv2.connectedComponentsWithStats(binary, 8)
    cleaned = np.zeros_like(binary)
    for index in range(1, count):
        w = stats[index, cv2.CC_STAT_WIDTH]
        h = stats[index, cv2.CC_STAT_HEIGHT]
        area = stats[index, cv2.CC_STAT_AREA]
        if w > width * 0.45 and h < height * 0.18:
            continue                      # 테두리 선
        if area < width * height * 0.0010:
            continue                      # 잡티
        cleaned[labels == index] = 255
    return cleaned


def ink_runs(binary: np.ndarray, floor: int = 1) -> list[tuple[int, int]]:
    """세로로 더한 잉크량이 끊기는 자리를 찾아 글자 덩어리로 나눈다."""
    profile = (binary > 0).sum(axis=0)
    runs: list[tuple[int, int]] = []
    start = None
    for index, value in enumerate(profile):
        if value >= floor and start is None:
            start = index
        elif value < floor and start is not None:
            runs.append((start, index))
            start = None
    if start is not None:
        runs.append((start, len(profile)))
    return [(a, b) for a, b in runs if b - a >= 2]


def fit_to_count(binary: np.ndarray, runs: list[tuple[int, int]],
                 target: int) -> list[tuple[int, int]]:
    """덩어리 개수를 번호판 자릿수에 맞춘다.

    덩어리가 남을 때는 용도 문자가 자음과 모음으로 끊긴 경우가 대부분이다.
    간격이 가장 좁은 짝을 합치는 기하학적 규칙을 먼저 써 봤지만, '마'의
    ㅁ과 ㅏ 사이보다 ㅏ와 다음 숫자 사이가 더 좁은 사진이 실제로 나왔다.
    그래서 합쳐 본 모양을 한글 글자판에 실제로 맞춰 보고 가장 한글답게
    생긴 짝을 고르도록 바꿨다. 덩어리가 모자랄 때는 가장 넓은 덩어리를
    반으로 가른다.
    """
    merged = list(runs)
    bank = hangul_bank()
    while len(merged) > target and len(merged) > 1:
        scores = []
        for index in range(len(merged) - 1):
            start, end = merged[index][0], merged[index + 1][1]
            glyph = tighten(binary[:, start:end])
            scores.append((best_match(glyph, bank).score, -index, index))
        _, _, index = max(scores)
        merged[index:index + 2] = [(merged[index][0], merged[index + 1][1])]
    while len(merged) < target and merged:
        widths = [(b - a, i) for i, (a, b) in enumerate(merged)]
        _, index = max(widths)
        a, b = merged[index]
        middle = (a + b) // 2
        merged[index:index + 1] = [(a, middle), (middle, b)]
    return merged


class TemplateOcrEngine:
    """글자판 상관계수로 번호판을 읽는 대체 엔진."""

    def __init__(self, digits: int = 7) -> None:
        self.digits = digits
        self.digit_bank = digit_bank()
        self.hangul_bank = hangul_bank()
        self.last_matches: list[GlyphMatch] = []

    def layout(self, count: int) -> str:
        return LAYOUT_8 if count == 8 else LAYOUT_7

    def read(self, image: np.ndarray) -> tuple[str, float]:
        gray = image if image.ndim == 2 else cv2.cvtColor(image, cv2.COLOR_BGR2GRAY)
        binary = binarize(gray)
        runs = fit_to_count(binary, ink_runs(binary), self.digits)
        if len(runs) != self.digits:
            self.last_matches = []
            return "", 0.0

        layout = self.layout(self.digits)
        chars: list[str] = []
        matches: list[GlyphMatch] = []
        for (start, end), kind in zip(runs, layout):
            glyph = tighten(binary[:, start:end])
            bank = self.digit_bank if kind == "D" else self.hangul_bank
            match = best_match(glyph, bank)
            chars.append(match.char)
            matches.append(match)

        self.last_matches = matches
        # 번호 전체의 신뢰도는 가장 약한 글자가 결정한다. 평균을 쓰면
        # 한 글자가 엉망이어도 나머지가 가려 준다.
        weakest = min(m.confidence for m in matches)
        average = sum(m.confidence for m in matches) / len(matches)
        return "".join(chars), round(0.35 * average + 0.65 * weakest, 4)


@dataclass(frozen=True)
class RecognitionResult:
    """한 장의 이미지에 대한 최종 인식 결과."""

    plate_number: str
    raw_text: str
    detect_confidence: float
    ocr_confidence: float
    pattern: str
    valid: bool
    decision: str
    reason: str
    elapsed_ms: float

    def as_dict(self) -> dict[str, object]:
        return {"plateNumber": self.plate_number, "rawText": self.raw_text,
                "detectConfidence": round(self.detect_confidence, 4),
                "ocrConfidence": round(self.ocr_confidence, 4),
                "pattern": self.pattern, "valid": self.valid,
                "decision": self.decision, "reason": self.reason,
                "elapsedMs": round(self.elapsed_ms, 2)}


def build_engine(name: str) -> OcrEngine:
    """엔진 이름으로 OCR 엔진 객체를 만든다."""
    if name == "template":
        return TemplateOcrEngine()
    return EasyOcrEngine()


def recognize(image: np.ndarray, detector, engine: OcrEngine) -> RecognitionResult:
    """탐지 -> 자르기 -> OCR -> 정규화 -> 정책 판단을 한 번에 수행한다."""
    started = time.perf_counter()
    detections = detector.detect(image)
    if not detections:
        elapsed = (time.perf_counter() - started) * 1000
        return RecognitionResult("", "", 0.0, 0.0, "UNKNOWN", False,
                                 "RETAKE", "번호판을 찾지 못했다", elapsed)

    best = detections[0].clip(image.shape[1], image.shape[0])
    _, ocr_input = crop_for_ocr(image, best)
    raw_text, ocr_conf = engine.read(ocr_input)

    checked = plate_rules.check(raw_text)
    policy = decide(best.confidence, ocr_conf, checked.valid)
    elapsed = (time.perf_counter() - started) * 1000
    return RecognitionResult(
        plate_number=checked.normalized, raw_text=raw_text,
        detect_confidence=best.confidence, ocr_confidence=ocr_conf,
        pattern=checked.pattern, valid=checked.valid,
        decision=policy.decision.value,
        reason=policy.reason if checked.valid else checked.reason,
        elapsed_ms=elapsed)


def main() -> int:
    parser = argparse.ArgumentParser(description="출입 차량번호 인식")
    parser.add_argument("--image", required=True)
    parser.add_argument("--weights", default="models/plate_yolo.pt")
    parser.add_argument("--engine", default="template",
                        choices=["easyocr", "template"])
    args = parser.parse_args()

    image = cv2.imread(args.image, cv2.IMREAD_COLOR)
    if image is None:
        print(f"이미지를 읽지 못했다: {args.image}")
        return 1

    detector = build_detector(args.weights)
    engine = build_engine(args.engine)
    result = recognize(image, detector, engine)

    print("-" * 58)
    print(f"OCR 원본 문자열  : {result.raw_text!r}")
    print(f"정규화 차량번호  : {result.plate_number}")
    print(f"번호판 형식      : {result.pattern} (유효={result.valid})")
    print(f"탐지 신뢰도      : {result.detect_confidence:.3f}")
    print(f"인식 신뢰도      : {result.ocr_confidence:.3f}")
    print(f"처리 구분        : {result.decision}")
    print(f"소요 시간        : {result.elapsed_ms:.1f} ms")
    if isinstance(engine, TemplateOcrEngine) and engine.last_matches:
        print("글자별 판정      :")
        for index, match in enumerate(engine.last_matches, start=1):
            print(f"   {index}번째 {match.char}  상관 {match.score:.3f}  "
                  f"2등 {match.runner_up}  격차 {match.margin:.3f}  "
                  f"신뢰도 {match.confidence:.3f}")
    print("-" * 58)
    from confidence_policy import Decision, PolicyResult

    print(describe(PolicyResult(Decision(result.decision),
                                result.detect_confidence * result.ocr_confidence,
                                result.reason)))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
