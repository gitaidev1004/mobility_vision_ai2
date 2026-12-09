"""탐지 → 자르기 → 전처리 → OCR → 정규화 → 판정으로 이어지는 인식 파이프라인.

AI 서버와 평가 스크립트가 **같은 코드**를 쓰도록 여기 한곳에 모았다. 서버와
평가가 서로 다른 경로로 추론하면, 평가에서 잘 나온 수치가 운영에서 재현되지
않는다. 2.4 절의 FastAPI 서버는 이 모듈을 그대로 가져다 쓴다.

파이프라인은 상태를 거의 갖지 않는다. 모델과 OCR 엔진만 생성자에서 한 번
받아 두고, 호출마다 새 결과 객체를 만들어 돌려준다. 그래야 여러 요청이 동시에
들어와도 서로의 중간 값을 덮어쓰지 않는다.
"""

from __future__ import annotations

import time
from dataclasses import dataclass, field

import cv2
import numpy as np

from . import cropper
from . import preprocess
from .confidence_policy import Decision, PolicyThresholds, decide
from .detector import Detection, PlateDetector, build_detector
from .ocr_plate import OcrEngine, build_engine
from .plate_rules import check


@dataclass
class PlateResult:
    """번호판 후보 하나에 대한 인식 결과."""

    box: tuple[int, int, int, int]
    detect_confidence: float
    ocr_confidence: float
    raw_text: str
    plate_number: str
    pattern: str
    valid: bool
    decision: Decision
    reason: str
    score: float

    def as_dict(self) -> dict[str, object]:
        return {
            "box": {"x1": self.box[0], "y1": self.box[1],
                    "x2": self.box[2], "y2": self.box[3]},
            "detect_confidence": round(self.detect_confidence, 4),
            "ocr_confidence": round(self.ocr_confidence, 4),
            "raw_text": self.raw_text,
            "plate_number": self.plate_number,
            "pattern": self.pattern,
            "valid": self.valid,
            "decision": self.decision.value,
            "reason": self.reason,
            "score": round(self.score, 4),
        }


@dataclass
class PipelineResult:
    """이미지 한 장에 대한 전체 인식 결과."""

    plates: list[PlateResult] = field(default_factory=list)
    elapsed_ms: float = 0.0

    @property
    def best(self) -> PlateResult | None:
        """가장 믿을 만한 후보. 종합 점수가 가장 높은 것을 고른다."""
        return max(self.plates, key=lambda p: p.score) if self.plates else None

    @property
    def decision(self) -> Decision:
        """이미지 전체에 대한 처리 구분. 후보가 없으면 재촬영이다."""
        return self.best.decision if self.best else Decision.RETAKE

    def as_dict(self) -> dict[str, object]:
        best = self.best
        return {
            "plate_number": best.plate_number if best else "",
            "decision": self.decision.value,
            "reason": best.reason if best else "번호판을 찾지 못했다",
            "score": round(best.score, 4) if best else 0.0,
            "candidates": [plate.as_dict() for plate in self.plates],
            "elapsed_ms": round(self.elapsed_ms, 2),
        }


class RecognitionPipeline:
    """번호판 인식 전 과정을 담당한다.

    `enhance_scene` 과 `enhance_crop` 을 따로 둔 것이 이 설계의 핵심이다.
    처음에는 어두운 입력을 살리려고 장면 전체를 보정한 뒤 탐지에 넘겼다.
    2.3 절 (9) 의 측정에서 그 경로가 오히려 성능을 떨어뜨리는 것이 드러나
    기본값을 뒤집었다. 두 손잡이를 분리해 두었기 때문에 그 비교가 가능했다.
    """

    def __init__(self, detector: PlateDetector | None = None,
                 ocr: OcrEngine | None = None,
                 thresholds: PolicyThresholds | None = None,
                 enhance_scene: bool = False,
                 enhance_crop: bool = True,
                 max_plates: int = 5) -> None:
        self.detector = detector or build_detector(quiet=True)
        self.ocr = ocr or build_engine("template")
        self.thresholds = thresholds or PolicyThresholds()
        self.enhance_scene = enhance_scene
        self.enhance_crop = enhance_crop
        self.max_plates = max_plates

    # -------------------------------------------------------------- 단계별
    def detect(self, image: np.ndarray) -> list[Detection]:
        """탐지 단계. 장면 보정 여부에 따라 입력이 달라진다."""
        source = preprocess.prepare_scene(image) if self.enhance_scene else image
        height, width = image.shape[:2]
        found = [det.clip(width, height) for det in self.detector.detect(source)]
        return [det for det in found if det.area > 0][:self.max_plates]

    def read_plate(self, image: np.ndarray,
                   box: tuple[int, int, int, int]) -> tuple[str, float]:
        """자르기·전처리·OCR 을 묶은 단계."""
        patch = cropper.crop_and_rectify(image, box)
        if patch.size == 0:
            return "", 0.0
        gray = (preprocess.prepare_crop(patch) if self.enhance_crop
                else preprocess.resize_keep_ratio(preprocess.to_gray(patch)))
        result = self.ocr.read(gray)
        return result.text, result.confidence

    # -------------------------------------------------------------- 전체
    def run(self, image: np.ndarray) -> PipelineResult:
        """이미지 한 장을 끝까지 처리한다."""
        started = time.perf_counter()
        plates: list[PlateResult] = []

        for det in self.detect(image):
            box = (det.x1, det.y1, det.x2, det.y2)
            raw_text, ocr_confidence = self.read_plate(image, box)
            verdict = check(raw_text)
            policy = decide(det.confidence, ocr_confidence, verdict.valid,
                            self.thresholds)
            plates.append(PlateResult(
                box=box,
                detect_confidence=det.confidence,
                ocr_confidence=ocr_confidence,
                raw_text=raw_text,
                plate_number=verdict.normalized,
                pattern=verdict.pattern,
                valid=verdict.valid,
                decision=policy.decision,
                reason=policy.reason,
                score=policy.score,
            ))

        elapsed = (time.perf_counter() - started) * 1000.0
        return PipelineResult(plates=plates, elapsed_ms=elapsed)

    def run_file(self, path: str) -> PipelineResult:
        """파일 경로로 바로 실행한다. 스크립트에서 쓰기 편하도록 둔다."""
        image = cv2.imread(path, cv2.IMREAD_COLOR)
        if image is None:
            raise FileNotFoundError(f"이미지를 읽지 못했다: {path}")
        return self.run(image)
