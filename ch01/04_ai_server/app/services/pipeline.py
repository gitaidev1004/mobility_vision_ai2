"""탐지 -> 자르기 -> OCR -> 정규화 -> 정책 판단을 묶는 추론 파이프라인.

라우터는 "요청을 받아 파이프라인을 부르고 결과를 돌려주는" 일만 하고,
실제 판단은 모두 이 모듈에 모아 둔다. 그래야 테스트가 쉬워진다.
"""

from __future__ import annotations

import time

import numpy as np

from ..config import Settings
from ..schemas import (
    BoundingBox,
    DecisionCode,
    PlateCandidate,
    RecognitionResponse,
)
from ..vision import check, crop_for_ocr, decide
from ..vision.detect_plate import draw_detections
from .detector_service import get_detector
from .image_service import save_result_image
from .ocr_service import get_engine

# 후보를 몇 개까지 응답에 담을지 정한다.
MAX_CANDIDATES = 3


def analyze(image: np.ndarray, settings: Settings,
            camera_id: str, event_type: str,
            save_image: bool = True) -> RecognitionResponse:
    """이미지 한 장을 분석하여 응답 모델을 만든다."""
    started = time.perf_counter()

    detector = get_detector(settings)
    engine = get_engine(settings)

    height, width = image.shape[:2]
    detections = [d.clip(width, height) for d in detector.detect(image)]

    if not detections:
        return RecognitionResponse(
            success=False,
            plate_number="",
            decision=DecisionCode.RETAKE,
            reason="번호판을 찾지 못했다",
            score=0.0,
            candidates=[],
            image_path=None,
            camera_id=camera_id,
            event_type=event_type,
            elapsed_ms=(time.perf_counter() - started) * 1000,
        )

    candidates: list[PlateCandidate] = []
    for det in detections[:MAX_CANDIDATES]:
        _, ocr_input = crop_for_ocr(image, det)
        raw_text, ocr_conf = engine.read(ocr_input)
        checked = check(raw_text)
        candidates.append(PlateCandidate(
            box=BoundingBox(x1=det.x1, y1=det.y1, x2=det.x2, y2=det.y2),
            detect_confidence=round(det.confidence, 4),
            ocr_confidence=round(ocr_conf, 4),
            raw_text=raw_text,
            plate_number=checked.normalized,
            pattern=checked.pattern,
            valid=checked.valid,
        ))

    # 유효한 후보를 우선하고, 그 안에서 종합 점수가 가장 높은 것을 고른다.
    best = max(candidates,
               key=lambda c: (c.valid, c.detect_confidence * c.ocr_confidence))
    policy = decide(best.detect_confidence, best.ocr_confidence, best.valid)

    image_path = None
    if save_image:
        annotated = draw_detections(image, detections[:MAX_CANDIDATES])
        image_path = save_result_image(annotated, settings, event_type, camera_id)

    return RecognitionResponse(
        success=True,
        plate_number=best.plate_number,
        decision=DecisionCode(policy.decision.value),
        reason=policy.reason,
        score=round(policy.score, 4),
        candidates=candidates,
        image_path=image_path,
        camera_id=camera_id,
        event_type=event_type,
        elapsed_ms=round((time.perf_counter() - started) * 1000, 2),
    )
