"""상태 점검 경로.

업무 서버는 AI 서버가 살아 있는지를 이 경로로 확인한다. 단순히
200 을 돌려주는 대신 어떤 탐지기와 OCR 엔진이 올라와 있는지까지
알려 주면, 가중치를 깜빡하고 배포한 사고를 바로 알아챌 수 있다.
"""

from __future__ import annotations

from fastapi import APIRouter, Depends

from ..config import Settings, get_settings
from ..schemas import HealthResponse
from ..services.detector_service import detector_name

router = APIRouter(prefix="/api/v1", tags=["health"])


@router.get("/health", response_model=HealthResponse, summary="서버 상태 점검")
async def health(settings: Settings = Depends(get_settings)) -> HealthResponse:
    return HealthResponse(
        status="UP",
        app_name=settings.app_name,
        app_version=settings.app_version,
        detector=detector_name(settings),
        ocr_engine=settings.ocr_engine,
        trust_floor=settings.trust_floor)
