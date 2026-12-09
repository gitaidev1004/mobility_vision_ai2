"""인수·반납 사진 한 장을 판정까지 끌고 가는 파이프라인.

탐지 → 잘라 내기 → 전처리 → 문자 인식 → 번호 비교 다섯 단계를 한 줄로 잇는다.
각 단계는 서로를 모른다. 탐지기는 사진만 알고, 인식기는 번호판 조각만 알며,
판정기는 문자열 둘과 신뢰도 둘만 안다. 이렇게 끊어 두면 단계 하나를 바꿔도
나머지가 흔들리지 않는다.
"""

from __future__ import annotations

import time
from dataclasses import dataclass, field

import cv2
import numpy as np

from . import plate_match
from .detector import Detection, EdgePlateDetector, PlateDetector
from .ocr_reader import OcrResult, PlateOcr, TemplateOcrReader
from .preprocess import prepare_plate, sharpness


@dataclass
class PipelineResult:
    """사진 한 장의 처리 결과 전체."""

    file_name: str
    detection: Detection | None
    ocr: OcrResult | None
    match: plate_match.MatchResult | None
    tilt_deg: float = 0.0
    sharpness: float = 0.0
    elapsed_ms: float = 0.0
    notes: list[str] = field(default_factory=list)

    @property
    def verdict(self) -> str:
        return self.match.verdict.value if self.match else "UNREADABLE"

    @property
    def detect_confidence(self) -> float:
        return self.detection.confidence if self.detection else 0.0

    @property
    def ocr_confidence(self) -> float:
        return self.ocr.confidence if self.ocr else 0.0

    @property
    def text(self) -> str:
        return self.ocr.text if self.ocr else ""

    def as_row(self) -> dict[str, object]:
        """평가 스크립트와 API 응답이 함께 쓰는 납작한 표현."""
        return {
            "file": self.file_name,
            "verdict": self.verdict,
            "recognized": self.text,
            "detectConfidence": round(self.detect_confidence, 4),
            "ocrConfidence": round(self.ocr_confidence, 4),
            "tiltDeg": round(self.tilt_deg, 2),
            "sharpness": round(self.sharpness, 1),
            "elapsedMs": round(self.elapsed_ms, 1),
            "reason": self.match.reason if self.match else "번호판 미검출",
        }


class RecognitionPipeline:
    """탐지기와 인식기를 끼워 쓰는 파이프라인."""

    def __init__(self, detector: PlateDetector | None = None,
                 ocr: PlateOcr | None = None,
                 thresholds: plate_match.Thresholds = plate_match.DEFAULT):
        self.detector = detector or EdgePlateDetector()
        self.ocr = ocr or TemplateOcrReader()
        self.thresholds = thresholds

    def run(self, image: np.ndarray, reserved_plate: str,
            file_name: str = "") -> PipelineResult:
        """사진 한 장을 판정까지 처리한다."""
        started = time.perf_counter()
        result = PipelineResult(file_name, None, None, None)

        detections = self.detector.detect(image)
        if not detections:
            # 번호판을 못 찾은 경우에도 판정기를 거쳐야 한다. 판정 이름이
            # 통일돼야 화면과 통계가 같은 말을 쓴다.
            result.match = plate_match.judge(reserved_plate, "", 0.0, 0.0,
                                             self.thresholds)
            result.notes.append("번호판 후보를 찾지 못했다")
            result.elapsed_ms = (time.perf_counter() - started) * 1000
            return result

        best = detections[0]
        result.detection = best
        crop = best.crop(image)
        prepared, angle = prepare_plate(crop)
        result.tilt_deg = best.angle or angle
        result.sharpness = sharpness(prepared)

        ocr_result = self.ocr.read(prepared)
        result.ocr = ocr_result
        if len(detections) > 1:
            result.notes.append(f"번호판 후보 {len(detections)}개 중 1순위 사용")
        if ocr_result.segments != 7:
            result.notes.append(f"글자 덩어리 {ocr_result.segments}개 — 분할 보정됨")

        result.match = plate_match.judge(reserved_plate, ocr_result.text,
                                         best.confidence, ocr_result.confidence,
                                         self.thresholds)
        result.elapsed_ms = (time.perf_counter() - started) * 1000
        return result

    def run_file(self, path: str, reserved_plate: str) -> PipelineResult:
        """파일 경로로 바로 실행한다."""
        image = cv2.imread(path)
        if image is None:
            raise FileNotFoundError(f"이미지를 읽지 못했다: {path}")
        name = path.rsplit("/", 1)[-1]
        return self.run(image, reserved_plate, name)
