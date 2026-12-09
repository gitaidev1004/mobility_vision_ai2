"""서버 공통 오류 처리.

업무 서버(Spring Boot)의 ApiResponse 와 모양을 맞춰 두면, 프런트엔드가
어느 서버의 오류든 같은 코드로 다룰 수 있다.
"""

from __future__ import annotations

from datetime import datetime, timezone

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse


class AiServerError(Exception):
    """이 서버가 의도적으로 던지는 오류."""

    def __init__(self, code: str, message: str, status: int = 400) -> None:
        super().__init__(message)
        self.code = code
        self.message = message
        self.status = status


def _body(code: str, message: str) -> dict[str, object]:
    return {"success": False, "code": code, "message": message,
            "timestamp": datetime.now(timezone.utc).isoformat()}


def register_exception_handlers(app: FastAPI) -> None:
    @app.exception_handler(AiServerError)
    async def handle_known(request: Request, exc: AiServerError):
        return JSONResponse(status_code=exc.status,
                            content=_body(exc.code, exc.message))

    @app.exception_handler(RequestValidationError)
    async def handle_validation(request: Request, exc: RequestValidationError):
        detail = "; ".join(
            f"{'.'.join(str(p) for p in e['loc'][1:])}: {e['msg']}"
            for e in exc.errors())
        return JSONResponse(status_code=422,
                            content=_body("INVALID_REQUEST", detail))

    @app.exception_handler(Exception)
    async def handle_unexpected(request: Request, exc: Exception):
        return JSONResponse(status_code=500,
                            content=_body("INTERNAL_ERROR",
                                          "서버 내부 오류가 발생했다"))
