"""상태 점검."""

from __future__ import annotations

from fastapi import APIRouter

from .. import __version__
from ..config import get_settings
from ..schemas import HealthOut
from ..services.pipeline_service import describe

router = APIRouter(tags=["health"])


@router.get("/health", response_model=HealthOut)
def health() -> HealthOut:
    """어떤 탐지기·인식기가 실제로 올라왔는지까지 알려 준다."""
    settings = get_settings()
    parts = describe()
    return HealthOut(
        status="ok",
        version=__version__,
        detector=parts["detector"],
        ocr=parts["ocr"],
        thresholds={
            "detectAuto": settings.detect_auto,
            "detectMin": settings.detect_min,
            "ocrAuto": settings.ocr_auto,
            "ocrMin": settings.ocr_min,
        },
    )
