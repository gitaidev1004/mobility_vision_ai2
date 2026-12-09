"""요청·응답 데이터 모델(Pydantic 2).

AI 서버와 업무 서버는 JSON 으로만 대화한다. 그 모양을 모델로 먼저 정해 두면
필드가 바뀌었을 때 서버가 즉시 알려 주고 Swagger 문서도 자동으로 갱신된다.

2장에서 1장과 달라진 점은 입차 응답과 출차 응답을 나눈 것이다. 두 응답이
담아야 하는 정보가 다르기 때문이다. 입차는 '이 번호로 세션을 열어도 되는가'
만 알려 주면 되지만, 출차는 그 번호로 열린 세션을 찾을 수 있도록 후보 번호를
여러 개 돌려줘야 한다. 한 글자를 잘못 읽어 세션을 못 찾는 일이 잦기 때문이다.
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

    x1: int = Field(..., ge=0)
    y1: int = Field(..., ge=0)
    x2: int = Field(..., ge=0)
    y2: int = Field(..., ge=0)

    @property
    def width(self) -> int:
        return self.x2 - self.x1

    @property
    def height(self) -> int:
        return self.y2 - self.y1


class PlateCandidate(BaseModel):
    """번호판 후보 하나."""

    box: BoundingBox
    detect_confidence: float = Field(..., ge=0.0, le=1.0)
    ocr_confidence: float = Field(..., ge=0.0, le=1.0)
    score: float = Field(0.0, ge=0.0, le=1.0, description="두 신뢰도의 곱")
    raw_text: str = Field("", description="OCR 원본 문자열")
    plate_number: str = Field("", description="정규화된 차량번호")
    pattern: str = Field("UNKNOWN")
    valid: bool = False
    decision: DecisionCode = DecisionCode.RETAKE
    reason: str = ""


class EntryAnalyzeResponse(BaseModel):
    """입차 이미지 분석 결과."""

    success: bool
    plate_number: str = ""
    decision: DecisionCode
    reason: str = ""
    score: float = Field(0.0, ge=0.0, le=1.0)
    detect_confidence: float = 0.0
    ocr_confidence: float = 0.0
    candidates: list[PlateCandidate] = Field(default_factory=list)
    image_path: str | None = None
    camera_id: str = "CAM-IN-01"
    elapsed_ms: float = 0.0
    recognized_at: datetime = Field(default_factory=datetime.now)


class ExitAnalyzeResponse(BaseModel):
    """출차 이미지 분석 결과.

    `alternatives` 가 입차 응답과 다른 점이다. 업무 서버는 1순위 번호로 열린
    세션을 찾아보고, 없으면 후보 번호를 차례로 시도한다. 한 글자 차이로
    세션을 못 찾아 '입차 기록 없음'으로 떨어지는 일을 크게 줄여 준다.
    """

    success: bool
    plate_number: str = ""
    decision: DecisionCode
    reason: str = ""
    score: float = Field(0.0, ge=0.0, le=1.0)
    detect_confidence: float = 0.0
    ocr_confidence: float = 0.0
    alternatives: list[str] = Field(default_factory=list,
                                    description="2순위 이하 후보 번호")
    candidates: list[PlateCandidate] = Field(default_factory=list)
    image_path: str | None = None
    camera_id: str = "CAM-OUT-01"
    elapsed_ms: float = 0.0
    recognized_at: datetime = Field(default_factory=datetime.now)


class HealthResponse(BaseModel):
    """서버 상태 응답."""

    status: str = "UP"
    app_name: str
    app_version: str
    detector: str
    ocr_engine: str
    enhance_scene: bool
    enhance_crop: bool
    in_flight: int = Field(0, description="현재 처리 중인 추론 건수")
    max_concurrency: int


class ErrorResponse(BaseModel):
    """오류 응답 공통 형식."""

    success: bool = False
    code: str
    message: str
    detail: str | None = None
