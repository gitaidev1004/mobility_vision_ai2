"""업로드된 이미지를 OpenCV 배열로 바꾼다.

업로드 처리에서 막히는 일이 의외로 잦다. 휴대전화로 찍은 사진은 10MB 를
넘기도 하고, 포맷이 HEIC 인 경우도 있다. 여기서 한 번 걸러 두면 뒤 단계가
단순해진다.
"""

from __future__ import annotations

import cv2
import numpy as np

from ..errors import invalid_image, too_large


def decode(payload: bytes, limit_bytes: int, limit_mb: int) -> np.ndarray:
    """바이트열을 BGR 배열로 바꾼다."""
    if not payload:
        raise invalid_image("빈 파일이 올라왔다")
    if len(payload) > limit_bytes:
        raise too_large(limit_mb)

    buffer = np.frombuffer(payload, dtype=np.uint8)
    image = cv2.imdecode(buffer, cv2.IMREAD_COLOR)
    if image is None:
        raise invalid_image("JPEG 또는 PNG 로 변환해 다시 올린다")
    return image


def shrink(image: np.ndarray, max_side: int = 1600) -> np.ndarray:
    """너무 큰 이미지는 줄인다. 번호판 인식에 2000픽셀 넘는 변은 필요 없다."""
    height, width = image.shape[:2]
    longest = max(height, width)
    if longest <= max_side:
        return image
    scale = max_side / longest
    return cv2.resize(image, (int(width * scale), int(height * scale)),
                      interpolation=cv2.INTER_AREA)
