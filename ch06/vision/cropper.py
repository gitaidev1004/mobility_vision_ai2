"""번호판 조각을 잘라 저장하는 보조 모듈.

확인 요청 화면은 "차 전체 사진"과 "번호판 확대 사진"을 함께 보여 주어야
담당자가 2초 만에 판단할 수 있다. 두 장을 같은 이름 규칙으로 저장해 두면
화면에서 경로만 조합해 쓸 수 있다.
"""

from __future__ import annotations

from pathlib import Path

import cv2
import numpy as np

from .detector import Detection


def save_pair(image: np.ndarray, detection: Detection, out_dir: Path,
              stem: str) -> tuple[Path, Path]:
    """차 전체 사진과 번호판 조각을 한 쌍으로 저장한다."""
    out_dir.mkdir(parents=True, exist_ok=True)
    scene_path = out_dir / f"{stem}_scene.jpg"
    plate_path = out_dir / f"{stem}_plate.png"
    cv2.imwrite(str(scene_path), image, [cv2.IMWRITE_JPEG_QUALITY, 92])
    cv2.imwrite(str(plate_path), detection.crop(image))
    return scene_path, plate_path


def upscale(plate: np.ndarray, factor: int = 3) -> np.ndarray:
    """번호판 조각을 화면 표시용으로 키운다. 보간은 글자 경계를 살리는 쪽으로 쓴다."""
    height, width = plate.shape[:2]
    return cv2.resize(plate, (width * factor, height * factor),
                      interpolation=cv2.INTER_CUBIC)


def side_by_side(left: np.ndarray, right: np.ndarray) -> np.ndarray:
    """두 번호판 조각을 가로로 붙인다. 인수 사진과 반납 사진을 견줄 때 쓴다."""
    height = max(left.shape[0], right.shape[0])

    def fit(image: np.ndarray) -> np.ndarray:
        scale = height / image.shape[0]
        return cv2.resize(image, (int(image.shape[1] * scale), height))

    return np.hstack([fit(left), np.full((height, 8, 3), 230, dtype=np.uint8)
                      if left.ndim == 3 else np.full((height, 8), 230, dtype=np.uint8),
                      fit(right)])
