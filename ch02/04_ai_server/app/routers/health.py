"""서버 상태 확인 엔드포인트.

운영에서 이 엔드포인트가 하는 일은 '살아 있는가'를 넘어선다. 어떤 탐지기와
OCR 엔진이 올라왔는지, 전처리 스위치가 어떻게 켜져 있는지, 지금 몇 건을
처리 중인지를 함께 알려 준다. 인식률이 갑자기 떨어졌을 때 가장 먼저 봐야
하는 것이 '어떤 설정으로 떠 있는가'이기 때문이다.
"""

from __future__ import annotations

from fastapi import APIRouter

from ..config import get_settings
from ..schemas import HealthResponse
from ..services import concurrency, pipeline_service

router = APIRouter(tags=["health"])


@router.get("/health", response_model=HealthResponse)
async def health() -> HealthResponse:
    """서버 상태와 현재 설정을 돌려준다."""
    settings = get_settings()
    limiter = concurrency.get_limiter()
    return HealthResponse(
        status="UP",
        app_name=settings.app_name,
        app_version=settings.app_version,
        detector=pipeline_service.detector_name(),
        ocr_engine=settings.ocr_engine,
        enhance_scene=settings.enhance_scene,
        enhance_crop=settings.enhance_crop,
        in_flight=limiter.in_flight,
        max_concurrency=limiter.max_concurrency,
    )
