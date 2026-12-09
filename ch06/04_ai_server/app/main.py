"""FastAPI 애플리케이션 진입점.

사용 예:
    uvicorn app.main:app --host 0.0.0.0 --port 8000 --reload
"""

from __future__ import annotations

import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from . import __version__
from .config import get_settings
from .routers import health, match, recognition
from .services.pipeline_service import describe, get_pipeline

logging.basicConfig(level=logging.INFO,
                    format="%(asctime)s %(levelname)s %(name)s | %(message)s")
log = logging.getLogger("rental-ai")


@asynccontextmanager
async def lifespan(app: FastAPI):
    """서버가 뜰 때 파이프라인을 미리 만들어 둔다.

    첫 요청에서 템플릿을 렌더링하면 그 한 건만 유난히 느리다. 현장에서는
    그 한 건이 하필 시연이다.
    """
    get_pipeline()
    log.info("파이프라인 준비 완료: %s", describe())
    yield
    log.info("서버를 내린다")


app = FastAPI(title="렌터카 인수·반납 AI 추론 서버",
              version=__version__, lifespan=lifespan)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["http://localhost:5173", "http://127.0.0.1:5173"],
    allow_methods=["*"],
    allow_headers=["*"],
)

app.include_router(health.router, prefix="/api/v1")
app.include_router(recognition.router, prefix="/api/v1")
app.include_router(match.router, prefix="/api/v1")


@app.get("/")
def root() -> dict[str, str]:
    settings = get_settings()
    return {"service": settings.app_name, "version": __version__,
            "docs": "/docs"}
