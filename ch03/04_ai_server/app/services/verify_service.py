"""차량 확인 요청 한 건을 처리하는 서비스.

라우터는 HTTP 모양만 맞추고, 실제 판정은 전부 여기서 한다. 이렇게
나눠 두면 FastAPI 를 띄우지 않고도 03_recognition 의 스크립트로
같은 함수를 불러 결과를 비교할 수 있다. 실제로 3.3 절의 evaluate.py
가 이 모듈과 같은 순서를 밟는다.
"""

from __future__ import annotations

import time
from datetime import datetime, timezone

import numpy as np

from ..config import Settings
from ..schemas import (BoundingBox, CandidateItem, DecisionCode,
                       VerifyRequest, VerifyResponse, VisitClassCode)
from ..vision import plate_rules
from ..vision.confidence_policy import decide
from ..vision.crop_plate import crop_for_ocr
from ..vision.match_vehicle import match


def verify(image: np.ndarray, request: VerifyRequest, detector, engine,
           settings: Settings) -> VerifyResponse:
    """한 장의 입차 사진을 받아 입차 구분까지 판정한다."""
    started = time.perf_counter()
    now = datetime.now(timezone.utc)

    detections = detector.detect(image)
    if not detections:
        return VerifyResponse(
            gate_code=request.gate_code,
            reason="번호판을 찾지 못했다. 카메라 각도나 차량 정지 위치를 확인한다.",
            elapsed_ms=round((time.perf_counter() - started) * 1000, 2),
            recognized_at=now)

    best = detections[0].clip(image.shape[1], image.shape[0])
    _, ocr_input = crop_for_ocr(image, best)
    raw_text, ocr_confidence = engine.read(ocr_input)

    checked = plate_rules.check(raw_text)
    policy = decide(best.confidence, ocr_confidence, checked.valid)
    result = match(checked.normalized, ocr_confidence,
                   request.registered_plates, request.reserved_plates,
                   trust_floor=settings.trust_floor)

    return VerifyResponse(
        gate_code=request.gate_code,
        plate_number=checked.normalized,
        raw_text=raw_text,
        box=BoundingBox(x1=best.x1, y1=best.y1, x2=best.x2, y2=best.y2),
        detect_confidence=round(best.confidence, 4),
        ocr_confidence=round(ocr_confidence, 4),
        pattern=checked.pattern,
        decision=DecisionCode(policy.decision.value),
        visit_class=VisitClassCode(result.visit_class.value),
        matched_plate=result.matched_plate,
        reason=result.reason if checked.valid else checked.reason,
        needs_review=result.needs_review,
        candidates=[CandidateItem(plate=c.plate,
                                  kind=c.similarity.kind.value,
                                  distance=c.similarity.distance,
                                  detail=c.similarity.detail)
                    for c in result.candidates],
        elapsed_ms=round((time.perf_counter() - started) * 1000, 2),
        recognized_at=now)
