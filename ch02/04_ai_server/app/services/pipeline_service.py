"""파이프라인 인스턴스를 만들어 들고 있는 서비스.

모델 적재는 수 초가 걸린다. 요청마다 파이프라인을 새로 만들면 첫 요청이
아니라 모든 요청이 그만큼 느려진다. 서버가 뜰 때 한 번만 만들어 두고,
이후에는 같은 객체를 공유한다.

파이프라인이 요청 간에 상태를 갖지 않기 때문에 공유해도 안전하다. 모델과
OCR 엔진만 들고 있고, 중간 값은 모두 호출마다 새로 만든다.
"""

from __future__ import annotations

from ..config import Settings
from ..vision.confidence_policy import PolicyThresholds
from ..vision.detector import build_detector
from ..vision.ocr_plate import build_engine
from ..vision.pipeline import RecognitionPipeline

_pipeline: RecognitionPipeline | None = None
_detector_name: str = "none"


def build(settings: Settings) -> RecognitionPipeline:
    """파이프라인을 만든다. 서버 시작 시 한 번만 부른다."""
    global _pipeline, _detector_name

    weights = str(settings.plate_weights)
    detector = build_detector(weights, quiet=True)
    _detector_name = detector.__class__.__name__

    thresholds = PolicyThresholds(
        detect_auto=settings.detect_auto,
        detect_min=settings.detect_min,
        ocr_auto=settings.ocr_auto,
        ocr_min=settings.ocr_min,
    )
    _pipeline = RecognitionPipeline(
        detector=detector,
        ocr=build_engine(settings.ocr_engine),
        thresholds=thresholds,
        enhance_scene=settings.enhance_scene,
        enhance_crop=settings.enhance_crop,
    )
    return _pipeline


def get_pipeline() -> RecognitionPipeline:
    """이미 만들어 둔 파이프라인을 돌려준다."""
    if _pipeline is None:
        raise RuntimeError("파이프라인이 아직 준비되지 않았다.")
    return _pipeline


def detector_name() -> str:
    """현재 쓰는 탐지기 이름. /health 가 보여 준다."""
    return _detector_name
