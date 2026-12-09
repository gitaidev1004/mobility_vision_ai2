"""번호 인식·비교 파이프라인 패키지.

03_recognition 의 모듈을 패키지 형태로 묶은 것이다. 내용은 같고 임포트 경로만
상대 경로로 바뀐다. 단독 스크립트로 실험할 때는 03_recognition 을, 서버 안에서
쓸 때는 이 패키지를 쓴다. 두 벌을 따로 두는 대신 한쪽을 고치면 다른 쪽도
함께 고치는 것이 규칙이다.
"""

from .detector import Detection, EdgePlateDetector, PlateDetector
from .ocr_reader import OcrResult, PlateOcr, TemplateOcrReader
from .pipeline import PipelineResult, RecognitionPipeline
from .plate_match import MatchResult, Thresholds, Verdict, judge

__all__ = [
    "Detection", "EdgePlateDetector", "PlateDetector",
    "OcrResult", "PlateOcr", "TemplateOcrReader",
    "PipelineResult", "RecognitionPipeline",
    "MatchResult", "Thresholds", "Verdict", "judge",
]
