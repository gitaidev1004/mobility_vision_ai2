"""판정 결과를 응답 스키마로 옮긴다.

변환을 라우터에 두면 라우터가 금세 지저분해지고, 같은 변환을 두 군데에서
다르게 쓰게 된다. 변환은 한곳에만 둔다.
"""

from __future__ import annotations

from ..schemas import BoxOut, DiffOut, MatchOut, RecognitionOut
from ..vision import PipelineResult
from ..vision.plate_match import MatchResult
from ..vision.plate_rules import check

KIND_NOTE = {
    "CONFUSABLE": "글자 모양이 닮은 자리다. 사진을 확대해 확인한다.",
    "DIGIT": "숫자 한 자리가 다르다. 차를 바꿔 준 것인지 확인한다.",
    "HANGUL": "용도 문자가 다르다. 다른 차량일 가능성이 높다.",
    "OTHER": "판독이 어려운 자리다.",
}


def to_match_out(result: MatchResult) -> MatchOut:
    return MatchOut(
        verdict=result.verdict.value,
        reservedPlate=result.reserved_plate,
        recognizedPlate=result.recognized_plate,
        rawText=result.raw_text,
        editDistance=result.edit_distance,
        diffs=[DiffOut(index=diff.index, reserved=diff.reserved_char,
                       recognized=diff.read_char, kind=diff.kind,
                       note=KIND_NOTE[diff.kind]) for diff in result.diffs],
        detectConfidence=round(result.detect_confidence, 4),
        ocrConfidence=round(result.ocr_confidence, 4),
        reason=result.reason,
        autoProceed=result.verdict.auto_proceed,
        needsReview=result.verdict.needs_review,
    )


def to_recognition_out(result: PipelineResult) -> RecognitionOut:
    """인식만 돌려줄 때 쓰는 변환. 1장의 3분기 코드를 그대로 쓴다."""
    checked = check(result.text)
    decision = "AUTO"
    if result.verdict == "UNREADABLE":
        decision = "RETAKE"
    elif result.verdict != "EXACT" or not checked.valid:
        decision = "REVIEW"

    box = None
    if result.detection is not None:
        box = BoxOut(x=result.detection.x, y=result.detection.y,
                     width=result.detection.width, height=result.detection.height,
                     angle=result.detection.angle)

    return RecognitionOut(
        plateNumber=checked.normalized,
        rawText=result.text,
        valid=checked.valid,
        pattern=checked.pattern,
        detectConfidence=round(result.detect_confidence, 4),
        ocrConfidence=round(result.ocr_confidence, 4),
        box=box,
        tiltDeg=round(result.tilt_deg, 2),
        elapsedMs=round(result.elapsed_ms, 1),
        decision=decision,
    )
