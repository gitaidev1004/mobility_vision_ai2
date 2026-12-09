"""FastAPI 애플리케이션 진입점.

    uvicorn app.main:app --reload --port 8000
"""

from __future__ import annotations

from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from .config import get_settings
from .errors import register_exception_handlers
from .routers import health, verify
from .services.detector_service import detector_name

settings = get_settings()


@asynccontextmanager
async def lifespan(app: FastAPI):
    """서버가 뜰 때 한 번, 내려갈 때 한 번 지나가는 구간."""
    print(f"[startup] {settings.app_name} v{settings.app_version}")
    print(f"[startup] 탐지기 = {detector_name(settings)}")
    print(f"[startup] OCR 엔진 = {settings.ocr_engine}")
    print(f"[startup] 신뢰 기준 = {settings.trust_floor}")
    if settings.service_token == "change-me-in-production":
        print("[startup] 경고: 기본 서비스 키를 그대로 쓰고 있다")
    settings.storage_dir.mkdir(parents=True, exist_ok=True)
    yield
    print("[shutdown] 서버를 종료한다.")


app = FastAPI(
    title=settings.app_name,
    version=settings.app_version,
    description=(
        "아파트 방문 차량 확인용 AI 추론 서버. 번호판을 읽고 "
        "요청에 실려 온 등록·예약 목록과 대조하는 일까지만 한다. "
        "예약 시간 검증과 승인은 업무 서버가 담당한다."),
    lifespan=lifespan,
    docs_url="/docs",
    redoc_url="/redoc",
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.origin_list,
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

register_exception_handlers(app)
app.include_router(health.router)
app.include_router(verify.router)


@app.get("/", include_in_schema=False)
async def root() -> dict[str, str]:
    return {"service": settings.app_name, "version": settings.app_version,
            "docs": "/docs"}
