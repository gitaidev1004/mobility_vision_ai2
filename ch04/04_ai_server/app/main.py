"""FastAPI 애플리케이션 조립.

서버가 뜰 때 주차면 배치를 한 번 읽어 메모리에 올린다. 배치가 없어도 서버는
뜬다. 뜨지 않게 만들면 배치 등록 API 를 호출할 방법이 없어져 닭과 달걀이
된다. 대신 /health 가 DEGRADED 를 돌려주어 업무 서버가 분석을 보내지 않는다.
"""
from __future__ import annotations

import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse

from .config import settings
from .errors import STATUS_OF, AnalysisError
from .routers import health, occupancy
from .schemas import ErrorResponse
from .services.layout_service import LayoutService
from .services.scan_service import ScanService

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s %(levelname)-7s %(name)s - %(message)s")
log = logging.getLogger("occupancy")

layout_service = LayoutService()
scan_service = ScanService(settings, layout_service)


@asynccontextmanager
async def lifespan(app: FastAPI):
    count = layout_service.load_file(settings.layout_path)
    if count:
        log.info("주차면 배치 적재 완료: 카메라 %d대 · 주차면 %d면",
                 layout_service.camera_count, count)
    else:
        log.warning("주차면 배치가 없다. /api/v1/occupancy/layout 으로 등록할 것")
    log.info("탐지기 %s · 임계값 점유 %.2f / 공실 %.2f / 확정 %d프레임",
             scan_service.model_name, settings.occupied_ioa,
             settings.free_ioa, settings.confirm_frames)
    yield
    log.info("서버를 내린다")


app = FastAPI(
    title="주차면 점유 분석 서버",
    version=settings.version,
    description="주차장 이미지에서 주차면별 점유 상태를 판정한다. "
                "번호판 인식과는 분리된 경로다.",
    lifespan=lifespan,
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["http://localhost:5173", "http://localhost:8080"],
    allow_methods=["*"],
    allow_headers=["*"],
)

# 라우터의 의존성 자리에 실제 구현을 꽂는다. 이렇게 두면 테스트에서
# 가짜 서비스로 갈아 끼우기 쉽다.
app.dependency_overrides[health.get_layout] = lambda: layout_service
app.dependency_overrides[occupancy.get_layout] = lambda: layout_service
app.dependency_overrides[occupancy.get_scan_service] = lambda: scan_service

app.include_router(health.router)
app.include_router(occupancy.router)


@app.exception_handler(AnalysisError)
async def handle_analysis_error(request: Request, error: AnalysisError):
    """업무 오류를 코드가 담긴 JSON 으로 바꾼다."""
    status = STATUS_OF.get(error.code, error.status_code)
    log.warning("분석 실패 %s: %s", error.code.value, error.message)
    return JSONResponse(
        status_code=status,
        content=ErrorResponse(code=error.code.value,
                              message=error.message).model_dump(),
    )


@app.exception_handler(Exception)
async def handle_unexpected(request: Request, error: Exception):
    log.exception("예상하지 못한 오류")
    return JSONResponse(
        status_code=500,
        content=ErrorResponse(code="INTERNAL_ERROR",
                              message="서버 내부 오류가 발생했다.").model_dump(),
    )
