"""차량번호 인식 라우터.

이미지 한 장을 multipart/form-data 로 받아 분석 결과를 JSON으로 돌려준다.
입차(ENTRY)와 출차(EXIT)는 같은 분석 로직을 쓰되, 결과에 어떤 이벤트인지
표시하여 업무 서버가 구분할 수 있게 한다.
"""

from __future__ import annotations

from fastapi import APIRouter, Depends, File, Form, UploadFile

from ..config import Settings, get_settings
from ..schemas import ErrorResponse, RecognitionResponse
from ..services.image_service import load_upload
from ..services.pipeline import analyze

router = APIRouter(prefix="/api/v1/recognition", tags=["recognition"])

ERROR_RESPONSES = {
    400: {"model": ErrorResponse, "description": "이미지 형식 오류"},
    413: {"model": ErrorResponse, "description": "업로드 용량 초과"},
    503: {"model": ErrorResponse, "description": "모델 미준비"},
}


@router.post("/plate", response_model=RecognitionResponse,
             responses=ERROR_RESPONSES, summary="차량번호 인식")
async def recognize_plate(
    file: UploadFile = File(..., description="차량 이미지 파일"),
    camera_id: str = Form("CAM-01", description="카메라 식별자"),
    event_type: str = Form("ENTRY", description="ENTRY 또는 EXIT"),
    save_image: bool = Form(True, description="확인용 이미지 저장 여부"),
    settings: Settings = Depends(get_settings),
) -> RecognitionResponse:
    """업로드된 차량 이미지에서 번호판을 찾아 차량번호를 인식한다."""
    payload = await file.read()
    image = load_upload(payload, file.content_type, settings)
    return analyze(image, settings, camera_id, event_type.upper(), save_image)


@router.post("/entry", response_model=RecognitionResponse,
             responses=ERROR_RESPONSES, summary="입차 이미지 분석")
async def recognize_entry(
    file: UploadFile = File(...),
    camera_id: str = Form("CAM-ENTRY-01"),
    settings: Settings = Depends(get_settings),
) -> RecognitionResponse:
    """입차 전용 분석 API. 업무 서버의 입차 등록 호출에 대응한다."""
    payload = await file.read()
    image = load_upload(payload, file.content_type, settings)
    return analyze(image, settings, camera_id, "ENTRY")


@router.post("/exit", response_model=RecognitionResponse,
             responses=ERROR_RESPONSES, summary="출차 이미지 분석")
async def recognize_exit(
    file: UploadFile = File(...),
    camera_id: str = Form("CAM-EXIT-01"),
    settings: Settings = Depends(get_settings),
) -> RecognitionResponse:
    """출차 전용 분석 API. 요금 정산 호출의 출발점이 된다."""
    payload = await file.read()
    image = load_upload(payload, file.content_type, settings)
    return analyze(image, settings, camera_id, "EXIT")
