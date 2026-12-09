"""AI 서버의 오류 응답 규약.

업무 서버가 응답만 보고 다음 행동을 정할 수 있어야 한다. 그래서 오류도
"재촬영하면 되는 것"과 "요청 자체가 잘못된 것"을 코드로 나눈다.
"""

from __future__ import annotations

from fastapi import HTTPException, status


class AiError(HTTPException):
    """코드와 메시지를 함께 담는 오류."""

    def __init__(self, status_code: int, code: str, message: str):
        super().__init__(status_code=status_code,
                         detail={"code": code, "message": message})


def invalid_image(message: str = "이미지를 해석할 수 없다") -> AiError:
    return AiError(status.HTTP_400_BAD_REQUEST, "INVALID_IMAGE", message)


def too_large(limit_mb: int) -> AiError:
    return AiError(status.HTTP_413_REQUEST_ENTITY_TOO_LARGE, "IMAGE_TOO_LARGE",
                   f"이미지가 너무 크다. {limit_mb}MB 이하로 줄여 보낸다.")


def plate_not_found() -> AiError:
    return AiError(status.HTTP_422_UNPROCESSABLE_ENTITY, "PLATE_NOT_FOUND",
                   "번호판을 찾지 못했다. 차량 뒤쪽 3미터 안에서 다시 촬영한다.")
