"""업로드된 이미지 파일을 검증하고 NumPy 배열로 바꾸는 서비스.

서버로 들어오는 파일은 믿을 수 없다. 확장자만 이미지인 파일, 용량이
지나치게 큰 파일, 내용이 깨진 파일이 섞여 들어온다. 추론을 시작하기
전에 이 단계에서 모두 걸러 낸다.
"""

from __future__ import annotations

from datetime import datetime
from pathlib import Path

import cv2
import numpy as np

from ..config import Settings
from ..errors import FileTooLargeError, InvalidImageError


def validate_size(payload: bytes, settings: Settings) -> None:
    """업로드 용량을 검사한다."""
    if len(payload) == 0:
        raise InvalidImageError("빈 파일이 업로드되었다.")
    if len(payload) > settings.max_upload_bytes:
        raise FileTooLargeError(
            f"허용 용량({settings.max_upload_mb}MB)을 초과했다.",
            detail=f"업로드 용량 = {len(payload) / 1024 / 1024:.2f}MB",
        )


def validate_content_type(content_type: str | None, settings: Settings) -> None:
    """MIME 타입을 검사한다."""
    if content_type not in settings.content_type_set:
        raise InvalidImageError(
            "지원하지 않는 이미지 형식이다.",
            detail=f"content-type={content_type}, "
                   f"허용={sorted(settings.content_type_set)}",
        )


def decode_image(payload: bytes) -> np.ndarray:
    """바이트열을 OpenCV 이미지 배열로 디코딩한다."""
    buffer = np.frombuffer(payload, dtype=np.uint8)
    image = cv2.imdecode(buffer, cv2.IMREAD_COLOR)
    if image is None:
        raise InvalidImageError(
            "이미지를 해석하지 못했다.",
            detail="확장자는 이미지이지만 내용이 손상되었을 수 있다.",
        )
    if min(image.shape[:2]) < 32:
        raise InvalidImageError(
            "이미지가 너무 작다.",
            detail=f"입력 크기 = {image.shape[1]}x{image.shape[0]}",
        )
    return image


def load_upload(payload: bytes, content_type: str | None,
                settings: Settings) -> np.ndarray:
    """검증과 디코딩을 묶어 수행한다."""
    validate_size(payload, settings)
    validate_content_type(content_type, settings)
    return decode_image(payload)


def save_result_image(image: np.ndarray, settings: Settings,
                      event_type: str, camera_id: str) -> str:
    """확인용 결과 이미지를 날짜별 디렉터리에 저장하고 경로를 돌려준다."""
    now = datetime.now()
    directory = settings.storage_dir / now.strftime("%Y%m%d")
    directory.mkdir(parents=True, exist_ok=True)

    filename = (f"{now.strftime('%H%M%S_%f')[:-3]}"
                f"_{camera_id}_{event_type}.jpg")
    path = directory / filename
    cv2.imwrite(str(path), image, [cv2.IMWRITE_JPEG_QUALITY, 90])
    return str(Path(path).as_posix())
