"""서버가 한 번만 만들어 재사용하는 무거운 객체들.

OCR 과 탐지기를 요청마다 만들면 안 된다. 템플릿 OCR 은 글자 본 30개를
그리는 데 수십 밀리초가 걸리고, EasyOCR 은 모델 적재에 몇 초가 걸린다.
요청당 한 번씩 하면 응답 시간이 모델 적재 시간이 된다.

`lru_cache` 로 단일 객체를 만든다. FastAPI 의 `Depends` 와 묶으면
테스트에서 가짜 구현으로 갈아 끼우기도 쉽다.
"""

from __future__ import annotations

import os
from functools import lru_cache

from .vision.bay_detector import BayVehicleDetector
from .vision.cable_hint import CableHintDetector
from .vision.ocr_reader import load_reader
from .vision.pipeline import ChargingBayPipeline
from .vision.plate_detector import load_detector
from .vision.registry_match import VehicleRegistry


@lru_cache(maxsize=1)
def get_registry() -> VehicleRegistry:
    """등록 전기차 명부.

    운영에서는 업무 서버의 `/api/v1/ev-vehicles` 를 주기적으로 당겨
    갱신한다. 매 요청마다 DB 를 보지 않는 이유는, 명부가 하루에 몇 건
    바뀌는 데 비해 조회는 분당 수십 번 일어나기 때문이다.
    """
    raw = os.getenv("REGISTERED_PLATES", "")
    plates = tuple(p.strip() for p in raw.split(",") if p.strip())
    return VehicleRegistry(plates)


@lru_cache(maxsize=1)
def get_pipeline() -> ChargingBayPipeline:
    """인식 파이프라인 한 벌."""
    weights = os.getenv("PLATE_WEIGHTS") or None
    prefer_easyocr = os.getenv("USE_EASYOCR", "1") == "1"
    return ChargingBayPipeline(
        plate_detector=load_detector(weights),
        ocr=load_reader(prefer_easyocr),
        registry=get_registry(),
        bay_detector=BayVehicleDetector(),
        cable_detector=CableHintDetector(),
    )
