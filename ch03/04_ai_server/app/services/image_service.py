"""업로드된 파일을 OpenCV 배열로 바꾸고 안전 검사를 한다.

업로드는 외부에서 들어오는 가장 큰 입력이다. 크기와 형식을 먼저
확인하지 않으면 수백 MB 짜리 파일 하나로 서버가 멈춘다. 확장자는
얼마든지 속일 수 있으므로 실제로 디코딩이 되는지까지 확인한다.
"""

from __future__ import annotations

import cv2
import numpy as np

from ..config import Settings
from ..errors import AiServerError


def decode_upload(raw: bytes, content_type: str, settings: Settings) -> np.ndarray:
    """업로드 바이트열을 BGR 배열로 바꾼다."""
    if content_type not in settings.content_type_set:
        raise AiServerError("UNSUPPORTED_MEDIA_TYPE",
                            f"지원하지 않는 형식이다: {content_type}", 415)
    if len(raw) > settings.max_upload_bytes:
        raise AiServerError("PAYLOAD_TOO_LARGE",
                            f"파일이 {settings.max_upload_mb}MB 를 넘는다", 413)
    if not raw:
        raise AiServerError("EMPTY_UPLOAD", "빈 파일이다", 400)

    image = cv2.imdecode(np.frombuffer(raw, dtype=np.uint8), cv2.IMREAD_COLOR)
    if image is None:
        raise AiServerError("DECODE_FAILED",
                            "이미지를 해독하지 못했다. 파일이 손상되었을 수 있다", 400)
    return image
