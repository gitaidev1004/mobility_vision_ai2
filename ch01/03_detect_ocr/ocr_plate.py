"""번호판 이미지에서 차량번호를 읽어 내는 OCR 모듈.

OCR 엔진은 교체 가능한 부품으로 다룬다. 기본은 EasyOCR이고, 모델을
내려받기 전이나 자동화 테스트에서는 StubOcrEngine을 사용한다. 두 엔진
모두 read(image) -> (문자열, 신뢰도) 형태를 지킨다.

사용 예:
    python 03_detect_ocr/ocr_plate.py --image data/samples/vehicle_01_normal.jpg
    python 03_detect_ocr/ocr_plate.py --image ... --engine stub
"""

from __future__ import annotations

import argparse
import sys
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

# 번호판에 등장할 수 있는 문자만 허용하여 오인식을 줄인다.
ALLOWED = "0123456789" + "".join(sorted(plate_rules.ALL_HANGUL))


class OcrEngine(Protocol):
    """OCR 엔진 공통 규약."""

    def read(self, image: np.ndarray) -> tuple[str, float]:
        ...


class EasyOcrEngine:
    """EasyOCR 기반 기본 엔진(CPU 동작)."""

    def __init__(self, languages: tuple[str, ...] = ("ko", "en")) -> None:
        import easyocr

        self.reader = easyocr.Reader(list(languages), gpu=False, verbose=False)

    def read(self, image: np.ndarray) -> tuple[str, float]:
        results = self.reader.readtext(image, allowlist=ALLOWED, detail=1)
        if not results:
            return "", 0.0

        # 번호판은 한 줄이므로 x 좌표 순서대로 이어 붙인다.
        results.sort(key=lambda item: item[0][0][0])
        text = "".join(item[1] for item in results)
        confidences = [float(item[2]) for item in results]
        return text, sum(confidences) / len(confidences)


class StubOcrEngine:
    """파일 이름에서 정답을 읽어 오는 테스트용 엔진.

    모델 없이 파이프라인 전체(탐지 -> 자르기 -> 정규화 -> 정책 판단)를
    점검할 때 사용한다. 실제 운영에는 절대 사용하지 않는다.
    """

    def __init__(self, answer: str = "12가3456", confidence: float = 0.92) -> None:
        self.answer = answer
        self.confidence = confidence

    def read(self, image: np.ndarray) -> tuple[str, float]:
        # 이미지 밝기에 따라 신뢰도를 조금 낮춰 현실감을 준다.
        brightness = float(np.mean(image)) / 255.0
        penalty = 0.0 if brightness > 0.35 else 0.15
        return self.answer, max(0.0, self.confidence - penalty)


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
        return {
            "plateNumber": self.plate_number,
            "rawText": self.raw_text,
            "detectConfidence": round(self.detect_confidence, 4),
            "ocrConfidence": round(self.ocr_confidence, 4),
            "pattern": self.pattern,
            "valid": self.valid,
            "decision": self.decision,
            "reason": self.reason,
            "elapsedMs": round(self.elapsed_ms, 2),
        }


def build_engine(name: str, answer: str) -> OcrEngine:
    """엔진 이름으로 OCR 엔진 객체를 만든다."""
    if name == "stub":
        return StubOcrEngine(answer=answer)
    return EasyOcrEngine()


def recognize(image: np.ndarray, detector, engine: OcrEngine) -> RecognitionResult:
    """탐지 -> 자르기 -> OCR -> 정규화 -> 정책 판단을 한 번에 수행한다."""
    import time

    started = time.perf_counter()
    detections = detector.detect(image)

    if not detections:
        elapsed = (time.perf_counter() - started) * 1000
        return RecognitionResult("", "", 0.0, 0.0, "UNKNOWN", False,
                                 "RETAKE", "번호판을 찾지 못했다", elapsed)

    best = detections[0]
    _, ocr_input = crop_for_ocr(image, best)
    raw_text, ocr_conf = engine.read(ocr_input)

    checked = plate_rules.check(raw_text)
    policy = decide(best.confidence, ocr_conf, checked.valid)
    elapsed = (time.perf_counter() - started) * 1000

    return RecognitionResult(
        plate_number=checked.normalized,
        raw_text=raw_text,
        detect_confidence=best.confidence,
        ocr_confidence=ocr_conf,
        pattern=checked.pattern,
        valid=checked.valid,
        decision=policy.decision.value,
        reason=policy.reason if checked.valid else checked.reason,
        elapsed_ms=elapsed,
    )


def main() -> int:
    parser = argparse.ArgumentParser(description="번호판 OCR 인식")
    parser.add_argument("--image", required=True)
    parser.add_argument("--weights", default="models/plate_yolo.pt")
    parser.add_argument("--engine", default="easyocr", choices=["easyocr", "stub"])
    parser.add_argument("--answer", default="12가3456",
                        help="stub 엔진이 돌려줄 값")
    args = parser.parse_args()

    image = cv2.imread(args.image, cv2.IMREAD_COLOR)
    if image is None:
        print(f"이미지를 읽지 못했다: {args.image}")
        return 1

    detector = build_detector(args.weights)
    engine = build_engine(args.engine, args.answer)
    result = recognize(image, detector, engine)

    print("-" * 56)
    print(f"OCR 원본 문자열  : {result.raw_text!r}")
    print(f"정규화 차량번호  : {result.plate_number}")
    print(f"번호판 형식      : {result.pattern} (유효={result.valid})")
    print(f"탐지 신뢰도      : {result.detect_confidence:.3f}")
    print(f"인식 신뢰도      : {result.ocr_confidence:.3f}")
    print(f"처리 구분        : {result.decision}")
    print(f"소요 시간        : {result.elapsed_ms:.1f} ms")
    print("-" * 56)
    from confidence_policy import Decision, PolicyResult

    print(describe(PolicyResult(Decision(result.decision),
                                result.detect_confidence * result.ocr_confidence,
                                result.reason)))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
