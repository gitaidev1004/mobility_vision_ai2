"""요청·응답 데이터 모델(Pydantic 2).

이 서버가 업무 서버와 주고받는 JSON 의 모양을 여기서 못 박는다.
3장에서 새로 생긴 것은 '대조 목록을 요청에 함께 받는다'는 점이다.

왜 서버가 직접 DB 를 보지 않고 목록을 받아 오게 했는지는 설계상
중요하다. AI 서버에 DB 접속 정보를 주면, 그 서버가 뚫렸을 때 단지
전체의 차량·세대 정보가 함께 샌다. 게이트 한 곳이 오늘 쓸 번호만
요청에 실어 보내면 유출 범위가 그 요청 한 건으로 좁아진다.
"""

from __future__ import annotations

from datetime import datetime
from enum import Enum

from pydantic import BaseModel, Field, field_validator


class DecisionCode(str, Enum):
    """인식 신뢰도에 따른 후속 처리 구분."""

    AUTO = "AUTO"
    REVIEW = "REVIEW"
    RETAKE = "RETAKE"


class VisitClassCode(str, Enum):
    """입차 차량의 구분."""

    REGISTERED = "REGISTERED"
    RESERVED = "RESERVED"
    SIMILAR = "SIMILAR"
    UNKNOWN = "UNKNOWN"
    UNREADABLE = "UNREADABLE"


class BoundingBox(BaseModel):
    """탐지된 번호판 영역의 좌표."""

    x1: int = Field(..., ge=0)
    y1: int = Field(..., ge=0)
    x2: int = Field(..., ge=0)
    y2: int = Field(..., ge=0)


class VerifyRequest(BaseModel):
    """차량 확인 요청의 본문(이미지는 multipart 로 따로 온다)."""

    gate_code: str = Field(..., min_length=1, max_length=20,
                           description="촬영한 출입구 코드")
    registered_plates: list[str] = Field(default_factory=list,
                                         description="입주민 등록 차량번호")
    reserved_plates: list[str] = Field(default_factory=list,
                                       description="오늘 예약된 방문 차량번호")

    @field_validator("registered_plates", "reserved_plates")
    @classmethod
    def strip_blanks(cls, value: list[str]) -> list[str]:
        """빈 문자열과 중복을 걷어 낸다. 순서는 유지한다."""
        seen: set[str] = set()
        cleaned: list[str] = []
        for item in value:
            text = item.strip()
            if text and text not in seen:
                seen.add(text)
                cleaned.append(text)
        return cleaned


class CandidateItem(BaseModel):
    """한 글자 차이로 닮은 후보 하나."""

    plate: str
    kind: str = Field(..., description="CONFUSABLE 또는 NEAR")
    distance: int
    detail: str


class VerifyResponse(BaseModel):
    """차량 확인 결과."""

    gate_code: str
    plate_number: str = Field("", description="정규화된 차량번호")
    raw_text: str = Field("", description="OCR 원본 문자열")
    box: BoundingBox | None = None
    detect_confidence: float = Field(0.0, ge=0.0, le=1.0)
    ocr_confidence: float = Field(0.0, ge=0.0, le=1.0)
    pattern: str = "UNKNOWN"
    decision: DecisionCode = DecisionCode.RETAKE
    visit_class: VisitClassCode = VisitClassCode.UNREADABLE
    matched_plate: str | None = None
    reason: str = ""
    needs_review: bool = True
    candidates: list[CandidateItem] = Field(default_factory=list)
    elapsed_ms: float = 0.0
    recognized_at: datetime


class HealthResponse(BaseModel):
    """상태 점검 응답."""

    status: str
    app_name: str
    app_version: str
    detector: str
    ocr_engine: str
    trust_floor: float


class ErrorResponse(BaseModel):
    """오류 응답. 업무 서버의 ApiResponse 와 모양을 맞춘다."""

    success: bool = False
    code: str
    message: str
    timestamp: datetime
