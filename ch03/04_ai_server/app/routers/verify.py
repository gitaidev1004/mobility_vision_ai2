"""방문 차량 확인 경로.

경로는 둘뿐이다.

- POST /api/v1/visit/verify   : 사진 한 장 + 대조 목록 -> 입차 구분
- POST /api/v1/visit/rematch  : 관리자가 고친 번호 -> 대조만 다시

두 번째 경로가 있는 이유는 현장 때문이다. 관리자가 화면에서 번호를
손으로 고쳤을 때, 사진을 다시 올려 전체 파이프라인을 돌리는 것은
낭비다. 번호만 다시 대조하면 되고 그 쪽이 수십 배 빠르다.
"""

from __future__ import annotations

from datetime import datetime, timezone

from fastapi import APIRouter, Depends, File, Form, Header, UploadFile

from ..config import Settings, get_settings
from ..errors import AiServerError
from ..schemas import (CandidateItem, DecisionCode, VerifyRequest,
                       VerifyResponse, VisitClassCode)
from ..services.detector_service import get_detector, get_engine
from ..services.image_service import decode_upload
from ..services.verify_service import verify
from ..vision.match_vehicle import match

router = APIRouter(prefix="/api/v1/visit", tags=["visit"])


def check_token(token: str | None, settings: Settings) -> None:
    """업무 서버만 호출하도록 공유 키를 확인한다.

    이 서버는 요청 본문으로 단지의 차량번호 목록을 받는다. 키 없이
    열어 두면 아무나 목록을 밀어 넣어 '이 번호가 등록 차량인지'를
    물어볼 수 있고, 그것만으로도 조회 수단이 된다.
    """
    if token != settings.service_token:
        raise AiServerError("UNAUTHORIZED", "서비스 키가 올바르지 않다", 401)


def split_plates(text: str, limit: int) -> list[str]:
    """쉼표로 이어 붙인 번호 목록을 잘라 낸다."""
    items = [item.strip() for item in text.split(",") if item.strip()]
    if len(items) > limit:
        raise AiServerError("POOL_TOO_LARGE",
                            f"대조 목록이 {limit}건을 넘는다", 413)
    return items


@router.post("/verify", response_model=VerifyResponse,
             summary="입차 차량 확인")
async def verify_vehicle(
    gate_code: str = Form(..., description="출입구 코드"),
    registered: str = Form("", description="입주민 등록 차량번호(쉼표 구분)"),
    reserved: str = Form("", description="예약 방문 차량번호(쉼표 구분)"),
    image: UploadFile = File(..., description="입차 사진"),
    x_service_token: str | None = Header(None),
    settings: Settings = Depends(get_settings),
) -> VerifyResponse:
    check_token(x_service_token, settings)
    raw = await image.read()
    decoded = decode_upload(raw, image.content_type or "", settings)
    request = VerifyRequest(
        gate_code=gate_code,
        registered_plates=split_plates(registered, settings.max_pool_size),
        reserved_plates=split_plates(reserved, settings.max_pool_size))
    return verify(decoded, request, get_detector(settings),
                  get_engine(settings), settings)


@router.post("/rematch", response_model=VerifyResponse,
             summary="관리자가 고친 번호로 대조만 다시")
async def rematch_vehicle(
    gate_code: str = Form(...),
    plate_number: str = Form(..., description="관리자가 확정한 차량번호"),
    registered: str = Form(""),
    reserved: str = Form(""),
    x_service_token: str | None = Header(None),
    settings: Settings = Depends(get_settings),
) -> VerifyResponse:
    check_token(x_service_token, settings)
    result = match(plate_number, 1.0,
                   split_plates(registered, settings.max_pool_size),
                   split_plates(reserved, settings.max_pool_size),
                   trust_floor=settings.trust_floor)
    return VerifyResponse(
        gate_code=gate_code,
        plate_number=result.plate,
        raw_text=plate_number,
        # 사람이 직접 확정한 번호이므로 인식 신뢰도는 1.0 으로 둔다.
        detect_confidence=1.0,
        ocr_confidence=1.0,
        decision=DecisionCode.AUTO,
        visit_class=VisitClassCode(result.visit_class.value),
        matched_plate=result.matched_plate,
        reason=result.reason,
        needs_review=result.needs_review,
        candidates=[CandidateItem(plate=c.plate,
                                  kind=c.similarity.kind.value,
                                  distance=c.similarity.distance,
                                  detail=c.similarity.detail)
                    for c in result.candidates],
        recognized_at=datetime.now(timezone.utc))
