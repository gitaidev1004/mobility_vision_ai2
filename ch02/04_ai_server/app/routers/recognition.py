"""입차·출차 이미지 분석 엔드포인트.

두 엔드포인트를 나눈 이유는 응답에 담아야 할 정보가 다르기 때문이다.
입차는 '이 번호로 세션을 열어도 되는가'만 알려 주면 된다. 출차는 그 번호로
열린 세션을 찾아야 하므로, 1순위가 빗나갔을 때 쓸 후보 번호까지 함께
돌려줘야 한다.

추론은 CPU 를 오래 붙잡는 동기 작업이다. async 함수 안에서 그대로 부르면
이벤트 루프가 멈춰, 그동안 들어온 다른 요청의 응답까지 밀린다. 그래서
`run_in_executor` 로 스레드에 넘긴다.
"""

from __future__ import annotations

import asyncio
import time

from fastapi import APIRouter, Depends, File, Form, UploadFile

from ..config import Settings, get_settings
from ..errors import PlateNotFoundError
from ..schemas import (BoundingBox, DecisionCode, EntryAnalyzeResponse,
                       ExitAnalyzeResponse, PlateCandidate)
from ..services import concurrency, pipeline_service, storage_service
from ..services.image_service import read_image
from ..vision.pipeline import PipelineResult

router = APIRouter(prefix="/api/v1/recognition", tags=["recognition"])


def _to_candidates(result: PipelineResult) -> list[PlateCandidate]:
    """파이프라인 결과를 응답 모델로 바꾼다."""
    return [
        PlateCandidate(
            box=BoundingBox(x1=plate.box[0], y1=plate.box[1],
                            x2=plate.box[2], y2=plate.box[3]),
            detect_confidence=round(plate.detect_confidence, 4),
            ocr_confidence=round(plate.ocr_confidence, 4),
            score=round(plate.score, 4),
            raw_text=plate.raw_text,
            plate_number=plate.plate_number,
            pattern=plate.pattern,
            valid=plate.valid,
            decision=DecisionCode(plate.decision.value),
            reason=plate.reason,
        )
        for plate in sorted(result.plates, key=lambda p: p.score, reverse=True)
    ]


async def _analyze(image, camera_id: str, event_type: str,
                   settings: Settings) -> tuple[PipelineResult, str | None, float]:
    """공통 분석 흐름. 동시 처리 제한과 제한 시간을 함께 건다."""
    limiter = concurrency.get_limiter()
    pipeline = pipeline_service.get_pipeline()

    async with limiter.slot():
        started = time.perf_counter()
        loop = asyncio.get_running_loop()
        # 제한 시간을 거는 자리가 중요하다. 추론 자체는 중간에 멈출 수 없으므로
        # 완전한 취소는 아니지만, 호출한 업무 서버가 무한정 기다리는 것은 막는다.
        result = await asyncio.wait_for(
            loop.run_in_executor(None, pipeline.run, image),
            timeout=settings.inference_timeout_sec,
        )
        elapsed = (time.perf_counter() - started) * 1000.0

    image_path = None
    if settings.save_images:
        image_path = storage_service.save(image, result, settings.storage_dir,
                                          camera_id, event_type)
    return result, image_path, elapsed


@router.post("/entry", response_model=EntryAnalyzeResponse,
             summary="입차 이미지 분석")
async def analyze_entry(
        file: UploadFile = File(..., description="입차 카메라 이미지"),
        camera_id: str = Form("CAM-IN-01"),
        settings: Settings = Depends(get_settings),
) -> EntryAnalyzeResponse:
    """입차 카메라 이미지에서 차량번호를 읽는다."""
    image = await read_image(file, settings)
    result, image_path, elapsed = await _analyze(image, camera_id, "ENTRY",
                                                 settings)

    best = result.best
    if best is None:
        # 번호판을 아예 못 찾은 경우다. 빈 번호로 200 을 돌려주면 업무 서버가
        # 빈 문자열로 세션을 열어 버린다. 명시적으로 실패를 알린다.
        raise PlateNotFoundError(
            f"탐지된 번호판이 없습니다. (소요 {elapsed:.0f}ms)")

    return EntryAnalyzeResponse(
        success=True,
        plate_number=best.plate_number,
        decision=DecisionCode(best.decision.value),
        reason=best.reason,
        score=round(best.score, 4),
        detect_confidence=round(best.detect_confidence, 4),
        ocr_confidence=round(best.ocr_confidence, 4),
        candidates=_to_candidates(result),
        image_path=image_path,
        camera_id=camera_id,
        elapsed_ms=round(elapsed, 2),
    )


@router.post("/exit", response_model=ExitAnalyzeResponse,
             summary="출차 이미지 분석")
async def analyze_exit(
        file: UploadFile = File(..., description="출차 카메라 이미지"),
        camera_id: str = Form("CAM-OUT-01"),
        settings: Settings = Depends(get_settings),
) -> ExitAnalyzeResponse:
    """출차 카메라 이미지에서 차량번호와 대체 후보를 읽는다."""
    image = await read_image(file, settings)
    result, image_path, elapsed = await _analyze(image, camera_id, "EXIT",
                                                 settings)

    best = result.best
    if best is None:
        raise PlateNotFoundError(
            f"탐지된 번호판이 없습니다. (소요 {elapsed:.0f}ms)")

    candidates = _to_candidates(result)
    # 1순위를 뺀 나머지 중 형식 검증을 통과한 번호만 대체 후보로 넘긴다.
    # 형식이 깨진 문자열까지 보내면 업무 서버가 쓸모없는 조회를 반복한다.
    alternatives = [
        candidate.plate_number for candidate in candidates[1:]
        if candidate.valid and candidate.plate_number
    ]

    return ExitAnalyzeResponse(
        success=True,
        plate_number=best.plate_number,
        decision=DecisionCode(best.decision.value),
        reason=best.reason,
        score=round(best.score, 4),
        detect_confidence=round(best.detect_confidence, 4),
        ocr_confidence=round(best.ocr_confidence, 4),
        alternatives=alternatives,
        candidates=candidates,
        image_path=image_path,
        camera_id=camera_id,
        elapsed_ms=round(elapsed, 2),
    )
