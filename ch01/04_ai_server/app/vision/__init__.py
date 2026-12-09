"""서버가 사용하는 비전 처리 모듈 묶음.

1.4절 실습에서 만든 preprocess, plate_rules, confidence_policy,
detect_plate 를 그대로 가져와 패키지로 묶었다. 실습 코드와 서버 코드가
같은 로직을 공유하므로, 규칙을 고치면 양쪽에 동일하게 반영된다.
"""

from .confidence_policy import Decision, PolicyResult, PolicyThresholds, decide
from .cropper import crop_for_ocr, expand
from .detect_plate import Detection, EdgePlateDetector, YoloPlateDetector
from .plate_rules import PlateCheck, check, is_same_plate, normalize
from .preprocess import prepare_plate, quality_score

__all__ = [
    "Decision", "PolicyResult", "PolicyThresholds", "decide",
    "crop_for_ocr", "expand",
    "Detection", "EdgePlateDetector", "YoloPlateDetector",
    "PlateCheck", "check", "is_same_plate", "normalize",
    "prepare_plate", "quality_score",
]
