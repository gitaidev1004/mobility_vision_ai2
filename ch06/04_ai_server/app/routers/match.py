"""예약 번호와 실제 번호를 비교하는 API.

이 장에서 새로 추가되는 API 다. 인식과 비교를 한 번에 끝내는 쪽이 왕복을
줄여 현장 체감이 빠르다. 다만 비교만 다시 하고 싶은 경우도 있으므로 두 가지
입구를 둔다.
"""

from __future__ import annotations

from fastapi import APIRouter, File, Form, UploadFile

from ..config import get_settings
from ..schemas import MatchOut, MatchRequest
from ..services.image_service import decode, shrink
from ..services.match_service import to_match_out
from ..services.pipeline_service import get_pipeline, thresholds_of
from ..vision import plate_match

router = APIRouter(prefix="/match", tags=["match"])


@router.post("/plate", response_model=MatchOut)
async def match_plate(reservedPlate: str = Form(...),
                      image: UploadFile = File(...)) -> MatchOut:
    """사진을 받아 인식하고 예약 번호와 비교한다."""
    settings = get_settings()
    payload = await image.read()
    frame = shrink(decode(payload, settings.max_upload_bytes, settings.max_upload_mb))
    result = get_pipeline().run(frame, reservedPlate, image.filename or "upload")
    return to_match_out(result.match)


@router.post("/text", response_model=MatchOut)
def match_text(body: MatchRequest) -> MatchOut:
    """이미 읽은 문자열로 판정만 다시 한다.

    임계값을 바꾼 뒤 지난 기록을 한꺼번에 다시 판정할 때 쓴다. 사진을 다시
    올리지 않으므로 수천 건도 몇 초면 끝난다.
    """
    settings = get_settings()
    result = plate_match.judge(body.reservedPlate, body.rawText,
                               body.detectConfidence, body.ocrConfidence,
                               thresholds_of(settings))
    return to_match_out(result)
