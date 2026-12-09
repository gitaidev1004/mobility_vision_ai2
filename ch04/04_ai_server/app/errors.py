"""AI 서버의 오류 코드와 예외.

업무 서버가 응답 본문만 보고 다음 행동을 정할 수 있어야 한다. HTTP 상태
코드만으로는 "카메라를 모른다"와 "이미지를 못 읽었다"를 구분할 수 없다.
"""
from __future__ import annotations

from enum import Enum


class OccupancyError(str, Enum):
    """AI 서버가 돌려주는 업무 오류 코드."""

    UNKNOWN_CAMERA = "UNKNOWN_CAMERA"        # 등록되지 않은 카메라
    LAYOUT_NOT_LOADED = "LAYOUT_NOT_LOADED"  # 주차면 배치가 아직 없다
    IMAGE_DECODE_FAILED = "IMAGE_DECODE_FAILED"
    IMAGE_TOO_LARGE = "IMAGE_TOO_LARGE"
    SIZE_MISMATCH = "SIZE_MISMATCH"          # 배치와 이미지 크기가 다르다
    BACKGROUND_MISSING = "BACKGROUND_MISSING"
    DUPLICATE_SCAN = "DUPLICATE_SCAN"        # 같은 프레임이 두 번 들어왔다
    DETECTOR_FAILED = "DETECTOR_FAILED"


class AnalysisError(Exception):
    """분석 중 업무 규칙 위반. 라우터가 잡아 400 대 응답으로 바꾼다."""

    def __init__(self, code: OccupancyError, message: str,
                 status_code: int = 422):
        super().__init__(message)
        self.code = code
        self.message = message
        self.status_code = status_code


STATUS_OF: dict[OccupancyError, int] = {
    OccupancyError.UNKNOWN_CAMERA: 404,
    OccupancyError.LAYOUT_NOT_LOADED: 503,
    OccupancyError.IMAGE_DECODE_FAILED: 422,
    OccupancyError.IMAGE_TOO_LARGE: 413,
    OccupancyError.SIZE_MISMATCH: 422,
    OccupancyError.BACKGROUND_MISSING: 503,
    # 중복은 오류가 아니라 '이미 처리했다'는 뜻이므로 409 를 쓴다.
    OccupancyError.DUPLICATE_SCAN: 409,
    OccupancyError.DETECTOR_FAILED: 500,
}
