"""서버 상태 확인 라우터.

운영 환경에서 로드 밸런서나 모니터링 도구가 가장 먼저 호출하는 API다.
모델이 로딩되었는지까지 알려 주면 장애 원인을 빨리 찾을 수 있다.
"""

from __future__ import annotations

from fastapi import APIRouter, Depends

from ..config import Settings, get_settings
from ..schemas import HealthResponse
from ..services.detector_service import detector_name
from ..services.ocr_service import get_engine

router = APIRouter(tags=["health"])


@router.get("/health", response_model=HealthResponse, summary="서버 상태 확인")
async def health(settings: Settings = Depends(get_settings)) -> HealthResponse:
    """서버와 모델의 준비 상태를 돌려준다."""
    try:
        engine_name = get_engine(settings).name
    except Exception:  # OCR 미준비도 상태 정보로 알려 준다.
        engine_name = "not-ready"

    return HealthResponse(
        status="UP",
        app_name=settings.app_name,
        app_version=settings.app_version,
        detector=detector_name(settings),
        ocr_engine=engine_name,
    )
