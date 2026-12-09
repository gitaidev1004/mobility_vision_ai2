"""FastAPI 애플리케이션 진입점.

    uvicorn app.main:app --host 0.0.0.0 --port 8000 --workers 2
"""

from __future__ import annotations

from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from .config import get_settings
from .errors import register_exception_handlers
from .routers import health, recognition
from .services import concurrency, pipeline_service

settings = get_settings()


@asynccontextmanager
async def lifespan(app: FastAPI):
    """서버 시작·종료 시 한 번씩 실행되는 구간.

    모델 적재를 여기서 끝내 둔다. 첫 요청에서 적재하면 그 요청만 수 초가
    걸리는데, 하필 그 요청이 차단기 앞의 첫 차량이다.
    """
    pipeline_service.build(settings)
    concurrency.build(settings.max_concurrency)
    settings.storage_dir.mkdir(parents=True, exist_ok=True)

    print(f"[startup] {settings.app_name} v{settings.app_version}")
    print(f"[startup] 탐지기 = {pipeline_service.detector_name()}")
    print(f"[startup] OCR 엔진 = {settings.ocr_engine}")
    print(f"[startup] 전처리 = 장면 {settings.enhance_scene} / "
          f"조각 {settings.enhance_crop}")
    print(f"[startup] 동시 처리 한도 = {settings.max_concurrency}")
    yield
    print("[shutdown] 서버를 종료한다.")


app = FastAPI(
    title=settings.app_name,
    version=settings.app_version,
    description=(
        "AI 스마트 주차장 통합 관리 시스템의 번호판 인식 추론 서버. "
        "이미지 분석만 담당하고, 주차 세션과 요금은 업무 서버가 처리한다."
    ),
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
app.include_router(recognition.router)


@app.get("/", include_in_schema=False)
async def root() -> dict[str, str]:
    return {"service": settings.app_name, "version": settings.app_version,
            "docs": "/docs"}
