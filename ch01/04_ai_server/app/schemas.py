"""요청·응답 데이터 모델(Pydantic).

AI 서버와 업무 서버는 JSON으로만 대화한다. 그 JSON의 모양을 Pydantic
모델로 먼저 정해 두면, 필드 이름이나 타입이 바뀌었을 때 서버가 즉시
오류를 알려 주고 Swagger 문서도 자동으로 갱신된다.
"""

from __future__ import annotations

from datetime import datetime
from enum import Enum

from pydantic import BaseModel, Field


class DecisionCode(str, Enum):
    """후속 처리 구분."""

    AUTO = "AUTO"
    REVIEW = "REVIEW"
    RETAKE = "RETAKE"


class BoundingBox(BaseModel):
    """탐지된 번호판 영역의 좌표."""

    x1: int = Field(..., ge=0, description="좌측 상단 x 좌표")
    y1: int = Field(..., ge=0, description="좌측 상단 y 좌표")
    x2: int = Field(..., ge=0, description="우측 하단 x 좌표")
    y2: int = Field(..., ge=0, description="우측 하단 y 좌표")

    @property
    def width(self) -> int:
        return self.x2 - self.x1

    @property
    def height(self) -> int:
        return self.y2 - self.y1


class PlateCandidate(BaseModel):
    """번호판 후보 하나."""

    box: BoundingBox
    detect_confidence: float = Field(..., ge=0.0, le=1.0,
                                     description="번호판 탐지 신뢰도")
    ocr_confidence: float = Field(..., ge=0.0, le=1.0,
                                  description="문자 인식 신뢰도")
    raw_text: str = Field("", description="OCR 원본 문자열")
    plate_number: str = Field("", description="정규화된 차량번호")
    pattern: str = Field("UNKNOWN", description="번호판 형식 이름")
    valid: bool = Field(False, description="표준 형식 일치 여부")


class RecognitionRequestInfo(BaseModel):
    """추론 요청에 함께 들어오는 부가 정보."""

    camera_id: str = Field("CAM-01", max_length=30, description="카메라 식별자")
    event_type: str = Field("ENTRY", pattern="^(ENTRY|EXIT)$",
                            description="입차(ENTRY) 또는 출차(EXIT)")


class RecognitionResponse(BaseModel):
    """추론 결과 응답."""

    success: bool = Field(..., description="추론 수행 성공 여부")
    plate_number: str = Field("", description="최종 차량번호")
    decision: DecisionCode = Field(..., description="후속 처리 구분")
    reason: str = Field("", description="판단 사유")
    score: float = Field(0.0, ge=0.0, le=1.0, description="종합 점수")
    candidates: list[PlateCandidate] = Field(default_factory=list,
                                             description="번호판 후보 목록")
    image_path: str | None = Field(None, description="저장된 확인용 이미지 경로")
    camera_id: str = Field("CAM-01")
    event_type: str = Field("ENTRY")
    elapsed_ms: float = Field(0.0, description="추론 소요 시간(밀리초)")
    recognized_at: datetime = Field(default_factory=datetime.now,
                                    description="추론 완료 시각")

    model_config = {
        "json_schema_extra": {
            "example": {
                "success": True,
                "plate_number": "12가3456",
                "decision": "AUTO",
                "reason": "자동 처리 기준 충족",
                "score": 0.81,
                "candidates": [{
                    "box": {"x1": 212, "y1": 313, "x2": 434, "y2": 364},
                    "detect_confidence": 0.88,
                    "ocr_confidence": 0.92,
                    "raw_text": "12가3456",
                    "plate_number": "12가3456",
                    "pattern": "NEW_2DIGIT",
                    "valid": True,
                }],
                "image_path": "data/server/20261024_entry_001.jpg",
                "camera_id": "CAM-01",
                "event_type": "ENTRY",
                "elapsed_ms": 142.7,
            }
        }
    }


class HealthResponse(BaseModel):
    """서버 상태 응답."""

    status: str = Field("UP", description="서버 상태")
    app_name: str
    app_version: str
    detector: str = Field(..., description="사용 중인 탐지기 이름")
    ocr_engine: str = Field(..., description="사용 중인 OCR 엔진 이름")


class ErrorResponse(BaseModel):
    """오류 응답 공통 형식."""

    success: bool = False
    code: str = Field(..., description="오류 코드")
    message: str = Field(..., description="오류 메시지")
    detail: str | None = Field(None, description="상세 설명")
