"""AI 서버가 주고받는 요청·응답 모델(Pydantic 2).

응답 모델을 먼저 고정해 두면 업무 서버 쪽 DTO 를 같은 모양으로 만들 수 있다.
이 장에서 가장 중요한 설계가 응답 모델에 그대로 드러난다. `state` 와
`plate_number` 가 **같은 객체 안의 서로 다른 필드**이고, `plate_number` 가
없어도 `state` 는 언제나 채워진다는 점이다. 번호판을 못 읽었다고 점유 상태가
흔들리지 않는다는 약속을 타입으로 못 박아 둔 것이다.
"""

from __future__ import annotations

from datetime import datetime
from typing import Literal

from pydantic import BaseModel, Field

SlotStateName = Literal["FREE", "OCCUPIED", "UNCERTAIN"]


class SlotResult(BaseModel):
    """주차면 한 칸의 분석 결과."""

    slot_code: str = Field(description="주차면 번호", examples=["B1-A-03"])
    slot_type: Literal["NORMAL", "DISABLED", "EV"] = "NORMAL"
    state: SlotStateName = Field(description="점유 판정 결과")
    raw_ioa: float = Field(ge=0.0, le=1.0, description="조정 전 IoA")
    ioa: float = Field(ge=0.0, le=1.0, description="선 침범 조정 후 IoA")
    straddling: bool = Field(default=False, description="선에 걸친 차량이 있다")
    merged: bool = Field(default=False, description="두 대가 한 덩어리로 탐지됐다")
    detect_confidence: float | None = Field(default=None, ge=0.0, le=1.0)

    # 아래 두 필드는 번호판 인식 경로에서 온다. None 이어도 state 는 유효하다.
    plate_number: str | None = Field(default=None, description="결합된 차량번호")
    plate_confidence: float | None = Field(default=None, ge=0.0, le=1.0)
    plate_decision: Literal["AUTO", "REVIEW", "RETAKE"] | None = None
    note: str | None = Field(default=None, description="운영자용 안내 문구")


class VehicleBoxOut(BaseModel):
    """탐지된 차량 사각형. 디버깅 화면과 재채점에 쓴다."""

    x1: float
    y1: float
    x2: float
    y2: float
    confidence: float = Field(ge=0.0, le=1.0)


class ScanSummary(BaseModel):
    """스캔 한 번의 집계."""

    slot_count: int
    occupied: int
    free: int
    uncertain: int
    straddling: int
    occupancy_rate: float = Field(ge=0.0, le=1.0)
    # 점유 면 가운데 번호를 확보한 비율. 이 값이 떨어지면 카메라 초점·조명을
    # 의심한다. 점유 판정 자체는 멀쩡하므로 잔여 공간 안내는 계속 정확하다.
    plate_rate: float = Field(ge=0.0, le=1.0, default=0.0)


class ScanResponse(BaseModel):
    """주차장 이미지 분석 API 의 응답."""

    scan_id: str = Field(description="이 분석의 식별자")
    camera_id: str
    floor_no: int
    zone_code: str
    captured_at: datetime
    scanned_at: datetime
    elapsed_ms: int
    model_name: str
    image_path: str | None = None
    summary: ScanSummary
    slots: list[SlotResult]
    vehicles: list[VehicleBoxOut] = Field(default_factory=list)


class ScanRequest(BaseModel):
    """이미지 없이 좌표만으로 다시 채점할 때 쓰는 요청.

    카메라를 옮겨 면 좌표를 고친 뒤, 지난 스캔의 차량 박스를 새 좌표로 다시
    채점해야 할 때가 있다. 이미지를 다시 보내지 않아도 되도록 박스만 받는다.
    """

    camera_id: str
    captured_at: datetime
    vehicles: list[VehicleBoxOut]


class LayoutSlot(BaseModel):
    """배치 등록 요청에 들어오는 주차면 하나."""

    slot_code: str
    slot_type: Literal["NORMAL", "DISABLED", "EV"] = "NORMAL"
    polygon: list[tuple[float, float]] = Field(min_length=3)


class LayoutZone(BaseModel):
    """구역 하나의 배치. 카메라 한 대가 보는 범위와 같다."""

    camera_id: str
    floor_no: int
    zone_code: str
    slots: list[LayoutSlot] = Field(min_length=1)


class LayoutRequest(BaseModel):
    """주차면 배치 등록·갱신 요청."""

    lot_code: str
    image_width: int = Field(gt=0)
    image_height: int = Field(gt=0)
    zones: list[LayoutZone] = Field(min_length=1)


class CalibrationRequest(BaseModel):
    """카메라를 옮긴 뒤 기준점 네 개만 다시 보내는 요청(4.3 (11))."""

    camera_id: str
    image_refs: list[tuple[float, float]] = Field(min_length=4, max_length=4)


class CalibrationResponse(BaseModel):
    """재보정 결과. 재투영 오차가 2 px 를 넘으면 기준점을 다시 찍어야 한다."""

    camera_id: str
    reprojection_error_px: float
    slot_count: int
    updated_at: datetime


class HealthResponse(BaseModel):
    """상태 점검 응답."""

    status: Literal["UP", "DEGRADED"]
    version: str
    detector: str
    layout_loaded: bool
    camera_count: int
    slot_count: int


class ErrorResponse(BaseModel):
    """실패 응답. 업무 서버가 코드만 보고 분기할 수 있게 한다."""

    success: bool = False
    code: str
    message: str
