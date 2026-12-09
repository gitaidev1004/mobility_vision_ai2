"""충전 구역 분석 API 라우터.

엔드포인트를 두 개로 나눴다. 하나는 영상 한 장을 받아 번호까지 읽는
무거운 경로이고, 다른 하나는 점유 여부만 보는 가벼운 경로다.

나눈 이유는 호출 빈도가 다르기 때문이다. 점유 여부는 1분마다 전 구역을
훑어야 하지만, 번호는 입차 순간과 장기 점유 후보가 생길 때만 읽으면
된다. 한 엔드포인트로 합쳐 두면 가장 무거운 경로가 전체 주기를 정한다.
구역 여섯 곳을 1분마다 OCR 까지 돌리면 CPU 만으로는 주기를 못 맞춘다.
"""

from __future__ import annotations

import time
from datetime import datetime, timedelta, timezone

import cv2
import numpy as np
from fastapi import APIRouter, Depends, File, Form, HTTPException, UploadFile

from ..schemas.charging import (BayStatusResponse, HealthResponse,
                                SightingResponse)
from ..services import get_pipeline, get_registry

KST = timezone(timedelta(hours=9))
router = APIRouter(prefix="/api/v1/bays", tags=["bays"])

#: 업로드 상한. CCTV 한 장이 이보다 크면 설정이 잘못된 것이다.
MAX_UPLOAD_BYTES = 8 * 1024 * 1024


async def read_image(file: UploadFile) -> np.ndarray:
    """업로드 파일을 OpenCV 배열로 바꾼다.

    디스크에 쓰지 않고 메모리에서 바로 디코딩한다. 임시 파일을 쓰면
    동시 요청이 몰렸을 때 지우는 쪽이 밀려 디스크가 찬다.
    """
    raw = await file.read()
    if not raw:
        raise HTTPException(status_code=400, detail="빈 파일이다")
    if len(raw) > MAX_UPLOAD_BYTES:
        raise HTTPException(status_code=413,
                            detail=f"{MAX_UPLOAD_BYTES // 1024 // 1024}MB 를 "
                                   f"넘는 영상은 받지 않는다")
    image = cv2.imdecode(np.frombuffer(raw, np.uint8), cv2.IMREAD_COLOR)
    if image is None:
        raise HTTPException(status_code=415, detail="이미지를 해독하지 못했다")
    return image


@router.post("/analyze", response_model=SightingResponse)
async def analyze(
    charger_id: str = Form(alias="chargerId"),
    image: UploadFile = File(...),
    hook_x: int | None = Form(default=None, alias="hookX"),
    hook_y: int | None = Form(default=None, alias="hookY"),
    port_x: int | None = Form(default=None, alias="portX"),
    port_y: int | None = Form(default=None, alias="portY"),
    pipeline=Depends(get_pipeline),
) -> SightingResponse:
    """영상 한 장을 관측 기록으로 바꾼다."""
    started = time.perf_counter()
    frame = await read_image(image)

    hook = (hook_x, hook_y) if hook_x is not None and hook_y is not None else None
    port = (port_x, port_y) if port_x is not None and port_y is not None else None

    record = pipeline.run(frame, charger_id, hook, port,
                          seen_at=datetime.now(KST))
    payload = record.to_json()
    payload["elapsedMs"] = int((time.perf_counter() - started) * 1000)
    return SightingResponse.model_validate(payload)


@router.post("/occupancy", response_model=BayStatusResponse)
async def occupancy(
    charger_id: str = Form(alias="chargerId"),
    image: UploadFile = File(...),
    pipeline=Depends(get_pipeline),
) -> BayStatusResponse:
    """점유 여부만 본다. 번호판 탐지와 OCR 을 건너뛰어 10배 빠르다."""
    frame = await read_image(image)
    result = pipeline.bay_detector.detect(frame)
    return BayStatusResponse(
        chargerId=charger_id,
        occupied=result.occupied,
        fillRatio=result.fill_ratio,
        confidence=result.confidence,
    )


@router.get("/health", response_model=HealthResponse)
async def health(pipeline=Depends(get_pipeline),
                 registry=Depends(get_registry)) -> HealthResponse:
    """어느 구현이 꽂혀 있는지 알려 준다.

    대체 구현으로 내려간 것을 모른 채 성능을 의심하는 일이 흔하다.
    상태 점검에 구현 이름을 넣어 두면 그 혼란이 사라진다.
    """
    degraded = (pipeline.plate_detector.name == "edge"
                or pipeline.ocr.name == "template")
    return HealthResponse(
        status="DEGRADED" if degraded else "UP",
        detector=pipeline.plate_detector.name,
        ocr=pipeline.ocr.name,
        registrySize=len(registry),
    )
