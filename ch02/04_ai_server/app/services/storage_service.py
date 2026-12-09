"""확인용 결과 이미지를 저장한다.

날짜별 디렉터리로 나누는 것이 핵심이다. 한 디렉터리에 파일이 수십만 개
쌓이면 목록을 읽는 것만으로 느려지고, 보관 기간이 지난 것을 지우기도
어려워진다. 날짜로 나누면 디렉터리째 지우면 된다(2.7 절 (8) 참조).
"""

from __future__ import annotations

from datetime import datetime
from pathlib import Path

import cv2
import numpy as np

from ..vision.pipeline import PipelineResult

# 판정에 따라 테두리 색을 달리한다. 관리자가 섬네일만 훑어도 손봐야 할
# 건이 눈에 띈다.
COLORS = {"AUTO": (0, 200, 80), "REVIEW": (0, 165, 255), "RETAKE": (40, 40, 220)}


def draw_result(image: np.ndarray, result: PipelineResult) -> np.ndarray:
    """원본 위에 탐지 사각형과 읽은 번호를 그린다."""
    canvas = image.copy()
    for plate in result.plates:
        color = COLORS.get(plate.decision.value, (200, 200, 200))
        x1, y1, x2, y2 = plate.box
        cv2.rectangle(canvas, (x1, y1), (x2, y2), color, 2)
        caption = f"{plate.plate_number or '?'} {plate.score:.2f}"
        text_y = y1 - 8 if y1 > 24 else y2 + 20
        cv2.putText(canvas, caption, (x1, text_y), cv2.FONT_HERSHEY_SIMPLEX,
                    0.55, color, 2, cv2.LINE_AA)
    return canvas


def save(image: np.ndarray, result: PipelineResult, storage_dir: Path,
         camera_id: str, event_type: str) -> str:
    """결과 이미지를 저장하고 상대 경로를 돌려준다."""
    now = datetime.now()
    day_dir = storage_dir / now.strftime("%Y%m%d")
    day_dir.mkdir(parents=True, exist_ok=True)

    stem = f"{now.strftime('%H%M%S_%f')[:-3]}_{camera_id}_{event_type}"
    path = day_dir / f"{stem}.jpg"
    # 확인용이므로 화질을 85 로 낮춘다. 원본 화질로 두면 보관 용량이 세 배가
    # 되는데, 사람이 번호를 확인하는 데는 85 로 충분하다.
    cv2.imwrite(str(path), draw_result(image, result),
                [cv2.IMWRITE_JPEG_QUALITY, 85])
    return str(path)
