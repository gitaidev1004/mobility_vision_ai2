"""요청·응답 스키마.

업무 서버가 이 모양만 보고 화면을 그릴 수 있어야 한다. 특히 판정 결과에는
"무엇이 달랐는지"가 반드시 들어가야 한다. 판정만 돌려주면 확인 요청을 받은
담당자가 사진을 처음부터 다시 봐야 한다.
"""

from __future__ import annotations

from typing import Literal

from pydantic import BaseModel, Field

Verdict = Literal["EXACT", "LIKELY", "MISMATCH", "UNREADABLE"]


class BoxOut(BaseModel):
    """번호판 탐지 상자."""

    x: int
    y: int
    width: int
    height: int
    angle: float = Field(0.0, description="번호판 기울기(도)")


class DiffOut(BaseModel):
    """자리별 차이."""

    index: int = Field(description="0부터 세는 글자 위치")
    reserved: str
    recognized: str
    kind: Literal["CONFUSABLE", "DIGIT", "HANGUL", "OTHER"]
    note: str


class MatchOut(BaseModel):
    """번호 비교 판정 결과."""

    verdict: Verdict
    reservedPlate: str
    recognizedPlate: str
    rawText: str
    editDistance: int
    diffs: list[DiffOut] = []
    detectConfidence: float
    ocrConfidence: float
    reason: str
    autoProceed: bool
    needsReview: bool


class RecognitionOut(BaseModel):
    """인식 결과만 돌려주는 응답."""

    plateNumber: str
    rawText: str
    valid: bool
    pattern: str
    detectConfidence: float
    ocrConfidence: float
    box: BoxOut | None = None
    tiltDeg: float = 0.0
    elapsedMs: float = 0.0
    decision: Literal["AUTO", "REVIEW", "RETAKE"]


class MatchRequest(BaseModel):
    """이미 인식된 문자열로 판정만 다시 받을 때 쓴다.

    업무 서버가 저장된 인식 결과를 가지고 임계값을 바꿔 재판정할 때 필요하다.
    사진을 다시 올리지 않아도 되므로 일괄 재계산이 빠르다.
    """

    reservedPlate: str = Field(min_length=4, max_length=16)
    rawText: str = Field(default="", max_length=32)
    detectConfidence: float = Field(ge=0.0, le=1.0)
    ocrConfidence: float = Field(ge=0.0, le=1.0)


class HealthOut(BaseModel):
    """상태 점검 응답. 어떤 탐지기·인식기가 실제로 올라왔는지 알려 준다."""

    status: Literal["ok"]
    version: str
    detector: str
    ocr: str
    thresholds: dict[str, float]
