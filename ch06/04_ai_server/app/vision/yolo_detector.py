"""YOLO11 기반 번호판 탐지기.

가중치 파일이 있을 때만 쓴다. EdgePlateDetector 와 같은 형태(Protocol)를
따르므로 파이프라인 쪽 코드는 한 줄도 바뀌지 않는다. 교체 지점을 이렇게
좁혀 두는 것이 이 교재가 다섯 프로젝트 내내 지킨 규칙이다.
"""

from __future__ import annotations

from pathlib import Path

import numpy as np

from .detector import Detection


class YoloPlateDetector:
    """ultralytics YOLO11 로 번호판을 찾는 탐지기."""

    name = "yolo11"

    def __init__(self, weights: str = "models/plate_yolo11n.pt",
                 conf: float = 0.35, imgsz: int = 960):
        path = Path(weights)
        if not path.exists():
            raise FileNotFoundError(
                f"가중치 파일이 없다: {path}. 02_train/train_plate.py 로 먼저 학습하거나 "
                "EdgePlateDetector 를 쓴다.")
        try:
            from ultralytics import YOLO  # noqa: PLC0415 (선택 의존성)
        except ImportError as error:  # pragma: no cover
            raise RuntimeError(
                "ultralytics 가 설치되어 있지 않다. pip install ultralytics 로 설치한다."
            ) from error
        self._model = YOLO(str(path))
        self.conf = conf
        self.imgsz = imgsz

    def detect(self, image: np.ndarray) -> list[Detection]:  # pragma: no cover
        outputs = self._model.predict(image, conf=self.conf, imgsz=self.imgsz,
                                      verbose=False)
        found: list[Detection] = []
        for result in outputs:
            for box in result.obb if hasattr(result, "obb") and result.obb else []:
                # 회전 상자를 지원하는 모델이면 각도까지 받아 둔다.
                cx, cy, width, height, angle = (float(v) for v in box.xywhr[0])
                found.append(Detection(int(cx - width / 2), int(cy - height / 2),
                                       int(width), int(height),
                                       round(float(box.conf[0]), 4),
                                       round(np.degrees(angle), 2), (cx, cy)))
            if found:
                continue
            for box in result.boxes:
                x1, y1, x2, y2 = (float(v) for v in box.xyxy[0])
                found.append(Detection(int(x1), int(y1), int(x2 - x1), int(y2 - y1),
                                       round(float(box.conf[0]), 4), 0.0,
                                       ((x1 + x2) / 2, (y1 + y2) / 2)))
        found.sort(key=lambda item: item.confidence, reverse=True)
        return found
