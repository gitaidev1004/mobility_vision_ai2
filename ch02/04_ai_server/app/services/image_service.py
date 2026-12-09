"""업로드된 이미지를 검사하고 OpenCV 배열로 바꾼다.

검사를 서비스 계층에 둔 이유는, 라우터가 두 개(입차·출차)이기 때문이다.
라우터마다 검사를 복사해 두면 한쪽만 고치는 일이 반드시 생긴다.
"""

from __future__ import annotations

import cv2
import numpy as np
from fastapi import UploadFile

from ..config import Settings
from ..errors import InvalidImageError


async def read_image(upload: UploadFile, settings: Settings) -> np.ndarray:
    """업로드 파일을 검사하고 BGR 배열로 변환한다."""
    if upload.content_type not in settings.content_type_set:
        raise InvalidImageError(
            f"허용되지 않는 형식입니다: {upload.content_type}")

    payload = await upload.read()
    if not payload:
        raise InvalidImageError("빈 파일입니다.")
    if len(payload) > settings.max_upload_bytes:
        raise InvalidImageError(
            f"파일이 너무 큽니다({len(payload) / 1e6:.1f}MB). "
            f"최대 {settings.max_upload_mb}MB")

    # Content-Type 헤더는 보내는 쪽이 마음대로 적을 수 있다. 실제로 디코딩이
    # 되는지까지 확인해야 가짜 확장자 파일에 속지 않는다.
    buffer = np.frombuffer(payload, dtype=np.uint8)
    image = cv2.imdecode(buffer, cv2.IMREAD_COLOR)
    if image is None:
        raise InvalidImageError("이미지로 디코딩할 수 없습니다.")
    if image.shape[0] < 64 or image.shape[1] < 64:
        raise InvalidImageError(
            f"이미지가 너무 작습니다: {image.shape[1]}x{image.shape[0]}")
    return image
