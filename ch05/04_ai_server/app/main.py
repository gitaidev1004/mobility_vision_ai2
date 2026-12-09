"""FastAPI 충전 구역 분석 서버.

이 서버의 책임은 '영상에서 무엇이 보이는가'까지다. 그 차가 장기 점유인지
는 판정하지 않는다. 판정에는 충전 종료 시각과 정책 값이 함께 필요하고,
둘을 쥐고 있는 쪽은 업무 서버이기 때문이다.

같은 파이썬 프로젝트 안에 충전기 연동 모듈(`app/charger/`)을 두었지만,
그것은 이 웹 서버와 **다른 프로세스**로 돈다(`charger_sync.py`). 폴링은
몇 분씩 멈출 수 있는 작업이라 요청 처리 스레드와 섞으면 안 된다. 언어가
같다고 한 프로세스에 넣을 이유는 없다.

실행
    uvicorn app.main:app --host 0.0.0.0 --port 8000 --reload
"""

from __future__ import annotations

import logging
import os
from contextlib import asynccontextmanager

from fastapi import FastAPI, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse

from .routers import bays
from .schemas.charging import ErrorResponse
from .services import get_pipeline, get_registry

logging.basicConfig(
    level=os.getenv("LOG_LEVEL", "INFO"),
    format="%(asctime)s %(levelname)-7s %(name)s - %(message)s",
)
log = logging.getLogger("ai.charging")


@asynccontextmanager
async def lifespan(app: FastAPI):
    """시작할 때 무거운 객체를 미리 만든다.

    첫 요청에서 모델을 적재하면 그 한 건만 몇 초가 걸린다. 운영 중에
    배포가 나가면 그 몇 초가 하필 가장 바쁜 순간에 걸린다. 기동할 때
    미리 만들어 두면 준비가 끝난 뒤에만 트래픽을 받게 할 수 있다.
    """
    pipeline = get_pipeline()
    registry = get_registry()
    log.info("인식기 준비 완료 — 탐지 %s · OCR %s · 명부 %d대",
             pipeline.plate_detector.name, pipeline.ocr.name, len(registry))
    yield
    log.info("서버 종료")


app = FastAPI(
    title="충전 구역 분석 API",
    description="전기차 충전 구역의 차량 인식과 케이블 보조 지표를 제공한다.",
    version="1.0.0",
    lifespan=lifespan,
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=os.getenv("CORS_ORIGINS", "http://localhost:5173").split(","),
    allow_credentials=True,
    allow_methods=["GET", "POST"],
    allow_headers=["*"],
)

app.include_router(bays.router)


@app.exception_handler(Exception)
async def unhandled(request: Request, exc: Exception) -> JSONResponse:
    """예상 못 한 예외를 업무 서버가 읽을 수 있는 모양으로 바꾼다.

    스택 추적을 그대로 내보내면 안 된다. 경로와 모델 파일 위치가 함께
    나가기 때문이다. 로그에는 남기고 응답에는 코드만 보낸다.
    """
    log.exception("처리하지 못한 예외: %s %s", request.method, request.url.path)
    return JSONResponse(
        status_code=500,
        content=ErrorResponse(code="AI_INTERNAL_ERROR",
                              message="분석 중 오류가 발생했다").model_dump(),
    )


@app.get("/health")
async def health() -> dict:
    """로드밸런서가 1초마다 때리는 경로. 가볍게 유지한다."""
    return {"status": "UP"}
