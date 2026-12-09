"""상태 점검 엔드포인트.

업무 서버는 분석을 보내기 전에 이 엔드포인트로 AI 서버가 살아 있는지 본다.
'살아 있다'와 '일할 준비가 됐다'는 다르다. 프로세스는 떠 있는데 주차면
배치가 안 올라왔으면 분석 요청은 전부 실패한다. 그래서 UP 과 DEGRADED 를
나누고, 배치가 없으면 DEGRADED 로 답한다.
"""
from __future__ import annotations

from fastapi import APIRouter, Depends

from ..config import Settings, settings
from ..schemas import HealthResponse
from ..services.layout_service import LayoutService

router = APIRouter(tags=["health"])


def get_layout() -> LayoutService:         # main.py 가 실제 구현으로 덮어쓴다
    raise NotImplementedError


@router.get("/health", response_model=HealthResponse)
def health(layout: LayoutService = Depends(get_layout),
           config: Settings = Depends(lambda: settings)) -> HealthResponse:
    """서버 상태와 적재된 배치 규모를 돌려준다."""
    return HealthResponse(
        status="UP" if layout.loaded else "DEGRADED",
        version=config.version,
        detector=config.detector,
        layout_loaded=layout.loaded,
        camera_count=layout.camera_count,
        slot_count=layout.slot_count,
    )


@router.get("/health/cameras")
def cameras(layout: LayoutService = Depends(get_layout)) -> dict:
    """등록된 카메라 목록. 어느 구역이 빠졌는지 바로 보인다."""
    return {"count": layout.camera_count, "cameras": layout.cameras()}
