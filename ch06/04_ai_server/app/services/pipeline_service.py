"""파이프라인을 한 번만 만들어 재사용한다.

요청마다 템플릿을 다시 렌더링하면 한 장에 100ms 가 더 든다. 모델을 쓰는
경우에는 차이가 훨씬 커진다. 그래서 앱이 뜰 때 한 번 만들어 들고 있는다.
"""

from __future__ import annotations

from functools import lru_cache

from ..config import Settings, get_settings
from ..vision import RecognitionPipeline
from ..vision.plate_match import Thresholds
from .detector_service import build_detector
from .ocr_service import build_ocr


def thresholds_of(settings: Settings) -> Thresholds:
    return Thresholds(detect_auto=settings.detect_auto,
                      detect_min=settings.detect_min,
                      ocr_auto=settings.ocr_auto,
                      ocr_min=settings.ocr_min)


@lru_cache(maxsize=1)
def get_pipeline() -> RecognitionPipeline:
    settings = get_settings()
    return RecognitionPipeline(build_detector(settings), build_ocr(settings),
                               thresholds_of(settings))


def describe() -> dict[str, str]:
    """상태 점검에 쓸 현재 구성."""
    pipeline = get_pipeline()
    return {"detector": pipeline.detector.name, "ocr": pipeline.ocr.name}
