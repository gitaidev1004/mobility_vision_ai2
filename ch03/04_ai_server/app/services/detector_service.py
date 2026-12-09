"""탐지기와 OCR 엔진을 한 번만 만들어 재사용한다.

모델 적재는 수 초가 걸린다. 요청마다 새로 만들면 첫 요청이 아니라
모든 요청이 느려진다. lru_cache 로 묶어 두면 프로세스 하나당 한 번만
적재되고, 워커를 늘려도 워커마다 독립적으로 적재되므로 안전하다.
"""

from __future__ import annotations

from functools import lru_cache
from pathlib import Path

from ..config import Settings
from ..vision.detect_plate import EdgePlateDetector, YoloPlateDetector
from ..vision.ocr_plate import TemplateOcrEngine


def detector_name(settings: Settings) -> str:
    """지금 쓰이는 탐지기 이름을 돌려준다. 상태 점검 응답에 싣는다."""
    return ("YoloPlateDetector" if Path(settings.plate_weights).exists()
            else "EdgePlateDetector")


@lru_cache(maxsize=1)
def get_detector_cached(weights: str):
    if weights and Path(weights).exists():
        return YoloPlateDetector(weights)
    return EdgePlateDetector()


def get_detector(settings: Settings):
    return get_detector_cached(str(settings.plate_weights))


@lru_cache(maxsize=2)
def get_engine_cached(name: str, languages: str):
    if name == "template":
        return TemplateOcrEngine()
    from ..vision.ocr_plate import EasyOcrEngine

    return EasyOcrEngine(tuple(languages.split(",")))


def get_engine(settings: Settings):
    return get_engine_cached(settings.ocr_engine, settings.ocr_languages)
