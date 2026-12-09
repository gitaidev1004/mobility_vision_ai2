"""AI 서버 전용 예외와 예외 처리기.

업무 서버가 오류 원인을 코드로 구분할 수 있도록, 모든 오류를 동일한
JSON 형식(code, message, detail)으로 돌려준다.
"""

from __future__ import annotations

from fastapi import FastAPI, Request
from fastapi.responses import JSONResponse

from .schemas import ErrorResponse


class VisionError(Exception):
    """AI 서버에서 발생하는 업무 예외의 기본 클래스."""

    status_code = 400
    code = "VISION_ERROR"

    def __init__(self, message: str, detail: str | None = None) -> None:
        super().__init__(message)
        self.message = message
        self.detail = detail


class InvalidImageError(VisionError):
    """이미지 파일이 아니거나 디코딩에 실패한 경우."""

    status_code = 400
    code = "INVALID_IMAGE"


class FileTooLargeError(VisionError):
    """허용 용량을 초과한 경우."""

    status_code = 413
    code = "FILE_TOO_LARGE"


class PlateNotFoundError(VisionError):
    """번호판을 찾지 못한 경우."""

    status_code = 422
    code = "PLATE_NOT_FOUND"


class ModelNotReadyError(VisionError):
    """모델 또는 OCR 엔진이 준비되지 않은 경우."""

    status_code = 503
    code = "MODEL_NOT_READY"


def register_exception_handlers(app: FastAPI) -> None:
    """FastAPI 앱에 예외 처리기를 등록한다."""

    @app.exception_handler(VisionError)
    async def handle_vision_error(request: Request, exc: VisionError) -> JSONResponse:
        payload = ErrorResponse(code=exc.code, message=exc.message, detail=exc.detail)
        return JSONResponse(status_code=exc.status_code,
                            content=payload.model_dump())

    @app.exception_handler(Exception)
    async def handle_unexpected(request: Request, exc: Exception) -> JSONResponse:
        payload = ErrorResponse(
            code="INTERNAL_ERROR",
            message="서버 내부 오류가 발생했다.",
            detail=f"{type(exc).__name__}: {exc}",
        )
        return JSONResponse(status_code=500, content=payload.model_dump())
