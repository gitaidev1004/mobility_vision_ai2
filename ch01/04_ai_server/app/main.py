"""FastAPI 애플리케이션 진입점.

uvicorn 이 이 파일의 app 객체를 찾아 서버를 띄운다.
    uvicorn app.main:app --reload --port 8000
"""

from __future__ import annotations

from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from .config import get_settings
from .errors import register_exception_handlers
from .routers import health, recognition
from .services.detector_service import detector_name

settings = get_settings()


@asynccontextmanager
async def lifespan(app: FastAPI):
    """서버 시작·종료 시 한 번씩 실행되는 구간.

    모델 로딩처럼 오래 걸리는 작업을 여기서 미리 끝내 두면, 첫 번째 요청만
    유독 느려지는 현상을 막을 수 있다.
    """
    print(f"[startup] {settings.app_name} v{settings.app_version}")
    print(f"[startup] 탐지기 = {detector_name(settings)}")
    print(f"[startup] OCR 엔진 = {settings.ocr_engine}")
    settings.storage_dir.mkdir(parents=True, exist_ok=True)
    yield
    print("[shutdown] 서버를 종료한다.")


app = FastAPI(
    title=settings.app_name,
    version=settings.app_version,
    description=(
        "주차·차량 관리 시스템을 위한 번호판 인식 AI 추론 서버. "
        "업무 처리는 Spring Boot 서버가 담당하고, 이 서버는 이미지 분석만 수행한다."
    ),
    lifespan=lifespan,
    docs_url="/docs",
    redoc_url="/redoc",
)

# Vue 개발 서버에서 직접 호출할 수 있도록 CORS를 허용한다.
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
    """루트 경로는 문서 주소를 안내한다."""
    return {
        "service": settings.app_name,
        "version": settings.app_version,
        "docs": "/docs",
    }
