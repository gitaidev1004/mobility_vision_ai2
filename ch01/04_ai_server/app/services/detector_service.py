"""번호판 탐지기를 서버에서 한 번만 만들어 재사용하는 서비스."""

from __future__ import annotations

from ..config import Settings
from ..vision.detect_plate import EdgePlateDetector, PlateDetector, YoloPlateDetector

_detector: PlateDetector | None = None
_detector_name: str = "none"


def get_detector(settings: Settings) -> PlateDetector:
    """가중치가 있으면 YOLO를, 없으면 규칙 기반 탐지기를 돌려준다."""
    global _detector, _detector_name
    if _detector is None:
        if settings.plate_weights.exists():
            _detector = YoloPlateDetector(settings.plate_weights)
            _detector_name = f"yolo({settings.plate_weights.name})"
        else:
            _detector = EdgePlateDetector()
            _detector_name = "edge(fallback)"
    return _detector


def detector_name(settings: Settings) -> str:
    """현재 사용 중인 탐지기 이름을 돌려준다."""
    get_detector(settings)
    return _detector_name


def reset_detector() -> None:
    """테스트에서 탐지기를 교체할 수 있도록 캐시를 비운다."""
    global _detector, _detector_name
    _detector = None
    _detector_name = "none"
