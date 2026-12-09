"""번호판 영역을 잘라 OCR 입력 이미지를 만드는 서버용 모듈.

1.4절의 crop_plate.py 와 같은 일을 하지만, 패키지 안에서 상대 임포트를
사용하도록 정리한 형태이다.
"""

from __future__ import annotations

import numpy as np

from .detect_plate import Detection
from .preprocess import prepare_plate


def expand(det: Detection, image: np.ndarray,
           pad_x: float = 0.06, pad_y: float = 0.18) -> Detection:
    """박스를 넓혀 글자 주변 여백을 확보한다."""
    height, width = image.shape[:2]
    dx = int(round(det.width * pad_x))
    dy = int(round(det.height * pad_y))
    expanded = Detection(
        x1=det.x1 - dx, y1=det.y1 - dy,
        x2=det.x2 + dx, y2=det.y2 + dy,
        confidence=det.confidence, label=det.label,
    )
    return expanded.clip(width, height)


def crop_for_ocr(image: np.ndarray, det: Detection,
                 target_height: int = 96) -> tuple[np.ndarray, np.ndarray]:
    """(원본 컬러 크롭, 전처리된 그레이 이미지)를 돌려준다."""
    expanded = expand(det, image)
    color_crop = image[expanded.y1:expanded.y2, expanded.x1:expanded.x2].copy()
    if color_crop.size == 0:
        raise ValueError("잘라 낸 영역이 비어 있다. 좌표를 확인한다.")
    return color_crop, prepare_plate(color_crop, target_height)
