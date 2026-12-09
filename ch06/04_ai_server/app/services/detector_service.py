"""설정값에 따라 탐지기를 하나 고른다.

가중치 파일이 없으면 조용히 에지 탐지기로 내려온다. 서버가 뜨지 않는 것보다
낫기 때문이다. 다만 어떤 탐지기로 내려왔는지는 상태 점검 응답에 드러낸다.
모르고 쓰는 것이 가장 나쁘다.
"""

from __future__ import annotations

import logging

from ..config import Settings
from ..vision import EdgePlateDetector, PlateDetector

log = logging.getLogger(__name__)


def build_detector(settings: Settings) -> PlateDetector:
    if settings.detector == "yolo":
        try:
            from ..vision.yolo_detector import YoloPlateDetector
            return YoloPlateDetector(settings.yolo_weights)
        except (FileNotFoundError, RuntimeError) as error:
            log.warning("YOLO 탐지기를 올리지 못해 에지 탐지기로 내려간다: %s", error)
    return EdgePlateDetector()
