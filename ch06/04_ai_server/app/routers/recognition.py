"""차량번호 인식 API."""

from __future__ import annotations

from fastapi import APIRouter, File, UploadFile

from ..config import get_settings
from ..errors import plate_not_found
from ..schemas import RecognitionOut
from ..services.image_service import decode, shrink
from ..services.match_service import to_recognition_out
from ..services.pipeline_service import get_pipeline

router = APIRouter(prefix="/recognition", tags=["recognition"])


@router.post("/plate", response_model=RecognitionOut)
async def recognize(image: UploadFile = File(...)) -> RecognitionOut:
    """사진 한 장에서 차량번호만 읽는다.

    예약 번호와의 비교는 하지 않는다. 차량 등록 화면처럼 비교 대상이 없는
    자리에서 쓰기 때문이다.
    """
    settings = get_settings()
    payload = await image.read()
    frame = shrink(decode(payload, settings.max_upload_bytes, settings.max_upload_mb))

    result = get_pipeline().run(frame, "", image.filename or "upload")
    if result.detection is None:
        raise plate_not_found()
    return to_recognition_out(result)
