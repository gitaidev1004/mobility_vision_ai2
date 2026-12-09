"""오류 응답을 한 모양으로 통일하는 예외 처리기.

업무 서버(Spring Boot)는 이 서버의 응답을 기계적으로 읽는다. 실패할 때마다
모양이 다르면 업무 서버 쪽에 분기가 쌓인다. 어떤 실패든 같은 네 필드를
돌려주도록 묶어 둔다.
"""

from __future__ import annotations

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from starlette.status import (HTTP_400_BAD_REQUEST,
                              HTTP_422_UNPROCESSABLE_ENTITY,
                              HTTP_500_INTERNAL_SERVER_ERROR,
                              HTTP_503_SERVICE_UNAVAILABLE)


class RecognitionError(Exception):
    """추론 과정에서 생긴 업무 오류."""

    def __init__(self, code: str, message: str, status: int = HTTP_400_BAD_REQUEST,
                 detail: str | None = None) -> None:
        super().__init__(message)
        self.code = code
        self.message = message
        self.status = status
        self.detail = detail


class InvalidImageError(RecognitionError):
    """이미지를 열 수 없거나 형식이 맞지 않는다."""

    def __init__(self, detail: str | None = None) -> None:
        super().__init__("INVALID_IMAGE", "이미지를 읽을 수 없습니다.",
                         HTTP_400_BAD_REQUEST, detail)


class PlateNotFoundError(RecognitionError):
    """번호판을 찾지 못했다.

    404 가 아니라 422 를 쓴다. 404 는 '그런 주소가 없다'는 뜻이라 업무 서버의
    재시도 로직이 엉뚱하게 동작한다. 요청은 제대로 왔지만 내용물을 처리할 수
    없다는 뜻의 422 가 맞다.
    """

    def __init__(self, detail: str | None = None) -> None:
        super().__init__("PLATE_NOT_FOUND", "번호판을 찾지 못했습니다.",
                         HTTP_422_UNPROCESSABLE_ENTITY, detail)


class ServerBusyError(RecognitionError):
    """동시 처리 한도를 넘었다."""

    def __init__(self, detail: str | None = None) -> None:
        super().__init__("SERVER_BUSY", "추론 서버가 혼잡합니다.",
                         HTTP_503_SERVICE_UNAVAILABLE, detail)


def register_exception_handlers(app: FastAPI) -> None:
    """예외 종류별 응답을 한곳에서 등록한다."""

    @app.exception_handler(RecognitionError)
    async def handle_recognition(request: Request, exc: RecognitionError):
        return JSONResponse(
            status_code=exc.status,
            content={"success": False, "code": exc.code,
                     "message": exc.message, "detail": exc.detail},
        )

    @app.exception_handler(RequestValidationError)
    async def handle_validation(request: Request, exc: RequestValidationError):
        return JSONResponse(
            status_code=HTTP_422_UNPROCESSABLE_ENTITY,
            content={"success": False, "code": "INVALID_REQUEST",
                     "message": "요청 값이 올바르지 않습니다.",
                     "detail": str(exc.errors()[:3])},
        )

    @app.exception_handler(Exception)
    async def handle_unexpected(request: Request, exc: Exception):
        # 예상하지 못한 오류의 본문을 그대로 내보내지 않는다. 모델 경로나
        # 내부 디렉터리 구조가 오류 메시지에 섞여 나가는 일이 흔하다.
        return JSONResponse(
            status_code=HTTP_500_INTERNAL_SERVER_ERROR,
            content={"success": False, "code": "INTERNAL_ERROR",
                     "message": "서버 내부 오류가 발생했습니다.",
                     "detail": exc.__class__.__name__},
        )
