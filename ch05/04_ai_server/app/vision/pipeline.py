"""충전 구역 인식 파이프라인.

한 장의 영상에서 업무 서버가 쓸 수 있는 한 건의 관측 기록을 만든다.
순서는 아래와 같고, 각 단계는 앞 단계의 실패를 견딘다.

    구역 점유 판정 → 번호판 탐지 → OCR → 명부 대조 → 케이블 보조 지표

'견딘다'는 말이 중요하다. 번호판을 못 찾아도 구역 점유는 이미 판정돼
있고, 번호를 못 읽어도 '차는 있는데 번호를 모름' 이라는 기록이 남는다.
단계마다 예외를 던져 올리면 그 기록이 통째로 사라진다. 장기 점유는
번호를 몰라도 성립하는 사실이므로, 번호 때문에 관측을 버리면 안 된다.

케이블 지표를 마지막에 둔 것도 뜻이 있다. 이 값은 판정에 쓰이지 않고
참고로만 기록되므로, 실패해도 앞 단계 결과에 영향을 주지 않아야 한다.
"""

from __future__ import annotations

from dataclasses import dataclass, field
from datetime import datetime, timedelta, timezone

import numpy as np

try:
    from .bay_detector import BayOccupancy, BayVehicleDetector
    from .cable_hint import CableEvidence, CableHint, CableHintDetector
    from .confidence_policy import Decision, decide
    from .plate_rules import check
    from .ocr_reader import OcrReader, OcrResult
    from .plate_detector import PlateBox, PlateDetector
    from .registry_match import MatchKind, MatchResult, VehicleRegistry
except ImportError:  # 단독 실행
    from bay_detector import BayOccupancy, BayVehicleDetector
    from cable_hint import CableEvidence, CableHint, CableHintDetector
    from confidence_policy import Decision, decide
    from plate_rules import check
    from ocr_reader import OcrReader, OcrResult
    from plate_detector import PlateBox, PlateDetector
    from registry_match import MatchKind, MatchResult, VehicleRegistry

KST = timezone(timedelta(hours=9))


@dataclass
class SightingRecord:
    """업무 서버로 올라갈 관측 한 건.

    vehicle_sighting 테이블의 한 행과 모양이 같다. AI 서버가 돌려주는
    JSON 도 이 구조를 그대로 쓴다.
    """

    charger_id: str
    seen_at: datetime
    occupied: bool
    plate_number: str | None = None
    raw_text: str | None = None
    detect_conf: float | None = None
    ocr_conf: float | None = None
    cable_hint: str = CableHint.UNSURE.value
    cable_score: float = 0.0
    decision: str = Decision.REVIEW.value
    match_kind: str = MatchKind.UNREADABLE.value
    matched_plate: str | None = None
    notes: list[str] = field(default_factory=list)

    def to_json(self) -> dict:
        """FastAPI 응답과 DB 적재에 함께 쓰는 형태."""
        return {
            "chargerId": self.charger_id,
            "seenAt": self.seen_at.isoformat(timespec="seconds"),
            "occupied": self.occupied,
            "plateNumber": self.plate_number,
            "rawText": self.raw_text,
            "detectConf": self.detect_conf,
            "ocrConf": self.ocr_conf,
            "cableHint": self.cable_hint,
            "cableScore": self.cable_score,
            "decision": self.decision,
            "matchKind": self.match_kind,
            "matchedPlate": self.matched_plate,
            "notes": list(self.notes),
        }


class ChargingBayPipeline:
    """구역 한 곳의 영상을 관측 기록으로 바꾼다."""

    def __init__(self, plate_detector: PlateDetector, ocr: OcrReader,
                 registry: VehicleRegistry,
                 bay_detector: BayVehicleDetector | None = None,
                 cable_detector: CableHintDetector | None = None) -> None:
        self.plate_detector = plate_detector
        self.ocr = ocr
        self.registry = registry
        self.bay_detector = bay_detector or BayVehicleDetector()
        self.cable_detector = cable_detector or CableHintDetector()

    def run(self, image: np.ndarray, charger_id: str,
            hook: tuple[int, int] | None = None,
            port: tuple[int, int] | None = None,
            seen_at: datetime | None = None) -> SightingRecord:
        record = SightingRecord(charger_id=charger_id,
                                seen_at=seen_at or datetime.now(KST),
                                occupied=False)

        # 1. 구역 점유. 번호판과 무관하게 먼저 판정한다.
        bay: BayOccupancy = self.bay_detector.detect(image)
        record.occupied = bay.occupied
        if not bay.occupied:
            record.decision = Decision.AUTO.value
            record.match_kind = MatchKind.UNREADABLE.value
            record.notes.append(f"구역 비어 있음(채움 {bay.fill_ratio:.2f})")
            return record

        # 2. 번호판 탐지. 못 찾아도 관측은 남긴다.
        boxes: list[PlateBox] = self.plate_detector.detect(image)
        if not boxes:
            record.decision = Decision.RETAKE.value
            record.notes.append("차량은 있으나 번호판 영역을 찾지 못함")
            self._attach_cable(record, image, hook, port)
            return record
        best = boxes[0]
        record.detect_conf = best.confidence

        # 3. OCR. 탐지된 영역에만 적용한다(장면 전체 OCR 금지).
        ocr: OcrResult = self.ocr.read(best.crop(image))
        record.raw_text = ocr.text or None
        record.ocr_conf = ocr.confidence

        # 4. 1장의 신뢰도 정책으로 자동/확인/재촬영을 가른다.
        #    형식 검사를 함께 넘긴다. 신뢰도가 높아도 번호판 형식이 아니면
        #    자동 처리로 보내면 안 된다. 충전기 표시창의 숫자를 번호판으로
        #    읽어 버린 경우가 실제로 여기에 걸린다.
        pattern_valid = bool(check(ocr.text or "").valid)
        policy = decide(best.confidence, ocr.confidence, pattern_valid)
        record.decision = policy.decision.value
        if not pattern_valid:
            record.notes.append("번호판 형식 불일치")

        # 5. 명부 대조.
        match: MatchResult = self.registry.match(ocr.text)
        record.match_kind = match.kind.value
        record.plate_number = match.matched_plate or (match.plate or None)
        record.matched_plate = match.matched_plate
        if match.kind is MatchKind.EXACT and policy.decision is Decision.AUTO:
            record.notes.append("등록 차량 확인")
        elif match.kind is MatchKind.NEAR:
            # 한 글자 차이는 자동 처리로 올리지 않는다.
            record.decision = Decision.REVIEW.value
            record.notes.append(f"한 글자 차이 후보 {match.matched_plate}")
        elif match.kind is MatchKind.AMBIGUOUS:
            record.decision = Decision.REVIEW.value
            record.notes.append("후보 " + ", ".join(match.candidates))
        elif match.kind is MatchKind.UNREGISTERED:
            record.notes.append("명부에 없는 번호")
        else:
            record.notes.append("번호 판독 실패")

        self._attach_cable(record, image, hook, port)
        return record

    def _attach_cable(self, record: SightingRecord, image: np.ndarray,
                      hook, port) -> None:
        """케이블 보조 지표를 붙인다. 실패해도 관측을 버리지 않는다."""
        if hook is None or port is None:
            record.notes.append("케이블 좌표 미설정")
            return
        try:
            evidence: CableEvidence = self.cable_detector.detect(image, hook,
                                                                 port)
        except Exception as exc:  # noqa: BLE001 - 보조 지표는 실패를 삼킨다
            record.notes.append(f"케이블 지표 실패: {exc}")
            return
        record.cable_hint = evidence.hint.value
        record.cable_score = evidence.score
