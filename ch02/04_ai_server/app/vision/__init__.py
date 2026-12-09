"""번호판 인식 비전 모듈.

03_recognition/ 의 같은 파일을 그대로 복사해 둔다. 서버가 실습 스크립트
디렉터리를 import 경로에 넣어야 돌아간다면, 배포할 때 그 디렉터리까지
함께 올려야 하고 경로가 조금만 달라져도 서버가 뜨지 않는다. 복사본을 두는
대신, 두 벌이 어긋나지 않게 하는 책임은 tests/test_vision_sync.py 가 진다.
"""

from .confidence_policy import Decision, PolicyThresholds, decide
from .cropper import crop, crop_and_rectify, rectify
from .detector import Detection, EdgePlateDetector, build_detector
from .ocr_plate import OcrResult, TemplateOcrEngine, build_engine
from .pipeline import PipelineResult, PlateResult, RecognitionPipeline
from .plate_rules import check, normalize

__all__ = [
    "Decision", "PolicyThresholds", "decide",
    "crop", "crop_and_rectify", "rectify",
    "Detection", "EdgePlateDetector", "build_detector",
    "OcrResult", "TemplateOcrEngine", "build_engine",
    "PipelineResult", "PlateResult", "RecognitionPipeline",
    "check", "normalize",
]
