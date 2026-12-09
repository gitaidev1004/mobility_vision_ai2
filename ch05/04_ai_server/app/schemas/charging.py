"""AI 서버가 주고받는 요청·응답 스키마(Pydantic 2).

응답에 `occupied` 와 `plateNumber` 를 나란히 두되 서로 독립으로 비울 수
있게 했다. 번호를 못 읽었다고 `occupied` 까지 null 로 만들면, 업무 서버가
"차가 없다"와 "차는 있는데 번호를 모른다"를 구분할 수 없다. 장기 점유는
번호를 몰라도 성립하는 사실이므로 이 구분이 응답 수준에서 지켜져야 한다.

`cableHint` 는 판정에 쓰지 말라는 뜻을 이름과 설명에 함께 담았다. 필드
이름을 `cableConnected` 로 두면 받는 쪽이 사실로 받아들인다. 이름 하나가
설계 의도를 전한다.
"""

from __future__ import annotations

from datetime import datetime
from typing import Literal

from pydantic import BaseModel, Field, field_validator

CableHintValue = Literal["LINKED", "UNLINKED", "UNSURE"]
DecisionValue = Literal["AUTO", "REVIEW", "RETAKE"]
MatchKindValue = Literal["EXACT", "NEAR", "AMBIGUOUS", "UNREGISTERED",
                         "UNREADABLE"]


class BayAnalyzeRequest(BaseModel):
    """충전 구역 한 곳의 분석 요청."""

    charger_id: str = Field(alias="chargerId", min_length=1, max_length=20)
    station_id: str | None = Field(default=None, alias="stationId")
    seen_at: datetime | None = Field(default=None, alias="seenAt")
    hook: tuple[int, int] | None = Field(
        default=None, description="충전기 케이블 거치대 좌표")
    port: tuple[int, int] | None = Field(
        default=None, description="차량 충전구 좌표")

    model_config = {"populate_by_name": True}


class SightingResponse(BaseModel):
    """관측 한 건의 분석 결과."""

    charger_id: str = Field(alias="chargerId")
    seen_at: datetime = Field(alias="seenAt")
    occupied: bool
    plate_number: str | None = Field(default=None, alias="plateNumber")
    raw_text: str | None = Field(default=None, alias="rawText")
    detect_conf: float | None = Field(default=None, alias="detectConf",
                                      ge=0.0, le=1.0)
    ocr_conf: float | None = Field(default=None, alias="ocrConf",
                                   ge=0.0, le=1.0)
    cable_hint: CableHintValue = Field(default="UNSURE", alias="cableHint")
    cable_score: float = Field(default=0.0, alias="cableScore", ge=0.0, le=1.0)
    decision: DecisionValue = "REVIEW"
    match_kind: MatchKindValue = Field(default="UNREADABLE", alias="matchKind")
    matched_plate: str | None = Field(default=None, alias="matchedPlate")
    notes: list[str] = Field(default_factory=list)
    elapsed_ms: int = Field(default=0, alias="elapsedMs", ge=0)

    model_config = {"populate_by_name": True, "serialize_by_alias": True}

    @field_validator("plate_number", "matched_plate")
    @classmethod
    def blank_to_none(cls, value: str | None) -> str | None:
        """빈 문자열을 None 으로 떨어뜨린다.

        ''(빈 문자열)과 null 이 섞이면 받는 쪽이 두 가지 모두를 검사해야
        한다. 들어오는 자리에서 한 가지로 줄이는 편이 낫다.
        """
        return value or None


class BayStatusResponse(BaseModel):
    """구역 점유만 가볍게 묻는 응답. 번호 인식은 건너뛴다."""

    charger_id: str = Field(alias="chargerId")
    occupied: bool
    fill_ratio: float = Field(alias="fillRatio", ge=0.0, le=1.0)
    confidence: float = Field(ge=0.0, le=1.0)

    model_config = {"populate_by_name": True, "serialize_by_alias": True}


class HealthResponse(BaseModel):
    """상태 점검. 어느 구현이 꽂혀 있는지를 함께 알려 준다."""

    status: Literal["UP", "DEGRADED"] = "UP"
    detector: str
    ocr: str
    registry_size: int = Field(alias="registrySize", ge=0)
    model_config = {"populate_by_name": True, "serialize_by_alias": True}


class ErrorResponse(BaseModel):
    """실패 응답. 1장의 ApiResponse 와 모양을 맞춘다."""

    success: bool = False
    code: str
    message: str
