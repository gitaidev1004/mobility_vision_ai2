"""업무 규칙 오프라인 하네스.

통합 시나리오를 돌리려면 업무 서버가 떠 있어야 한다. 그런데 서버를 띄우려면
PostgreSQL, 스프링, AI 서버가 모두 살아 있어야 하고, 그중 하나만 꺼져도
시나리오는 "실패"가 아니라 "실행 불가"가 된다. 규칙이 깨진 것인지 환경이
깨진 것인지 구분할 수 없는 테스트는 아무도 돌리지 않게 된다.

그래서 규칙만 떼어 낸 하네스를 둔다. 자바의 ContractStatus,
InspectionComparator 와 같은 규칙을 파이썬으로 옮긴 것이고, 번호 판정은
03_recognition/plate_match.py 를 그대로 가져다 쓴다. 자바판과 같은 답을
내는지는 crosscheck_rules.py 가 매번 확인한다.
"""

from __future__ import annotations

import sys
from dataclasses import dataclass, field
from datetime import datetime, timedelta
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "03_recognition"))

import plate_match  # noqa: E402

# ---------------------------------------------------------------- 예외와 상태


class RuleError(Exception):
    """업무 규칙 위반. 자바의 RentalRuleException 과 코드 체계를 맞춘다."""

    def __init__(self, code: str, message: str):
        super().__init__(message)
        self.code = code


# 계약 상태 전이표. 자바의 ContractStatus 와 같은 내용이다.
TRANSITIONS: dict[str, dict[str, str]] = {
    "RESERVED":  {"pickUp": "PICKED_UP", "cancel": "CANCELLED"},
    "PICKED_UP": {"giveBack": "RETURNED"},
    "RETURNED":  {"close": "CLOSED"},
    "CLOSED":    {},
    "CANCELLED": {},
}

LABEL = {"RESERVED": "예약", "PICKED_UP": "인수", "RETURNED": "반납",
         "CLOSED": "종료", "CANCELLED": "취소"}

ACTION_LABEL = {"pickUp": "인수", "giveBack": "반납",
                "close": "계약 종료", "cancel": "예약 취소"}


def next_status(current: str, action: str) -> str:
    """전이 규칙을 적용한다. 불가능한 전이는 자바와 같은 코드로 거부한다."""
    allowed = TRANSITIONS[current]
    if action in allowed:
        return allowed[action]
    if action == "pickUp":
        code = ("ALREADY_PICKED_UP"
                if current in ("PICKED_UP", "RETURNED", "CLOSED")
                else "CONTRACT_STATE_INVALID")
    elif action == "giveBack":
        if current in ("RETURNED", "CLOSED"):
            code = "ALREADY_RETURNED"
        elif current == "RESERVED":
            code = "NOT_PICKED_UP_YET"
        else:
            code = "CONTRACT_STATE_INVALID"
    else:
        code = "CONTRACT_STATE_INVALID"
    raise RuleError(code,
                    f"{LABEL[current]} 상태의 계약은 {ACTION_LABEL[action]} 처리할 수 없다")


# ---------------------------------------------------------------- 점검 비교

SEVERITY = {"OK": 0, "DIRTY": 1, "SCRATCH": 2, "DENT": 3, "BROKEN": 4, "MISSING": 5}
ITEMS = ["EXTERIOR_FRONT", "EXTERIOR_REAR", "EXTERIOR_LEFT", "EXTERIOR_RIGHT",
         "GLASS", "TIRE", "INTERIOR", "ACCESSORY"]


def damaged(condition: str) -> bool:
    return SEVERITY[condition] >= SEVERITY["SCRATCH"]


@dataclass
class Inspection:
    """한 시점의 점검 결과."""

    handover_type: str
    odometer_km: int
    fuel_percent: int
    items: dict[str, str]
    inspector: str = "영업소-담당"

    def __post_init__(self) -> None:
        if self.odometer_km < 0:
            raise RuleError("INVALID_REQUEST", "주행거리는 음수가 될 수 없다")
        if not 0 <= self.fuel_percent <= 100:
            raise RuleError("INVALID_REQUEST",
                            f"연료량은 0~100 사이여야 한다: {self.fuel_percent}")


def compare(pickup: Inspection, ret: Inspection) -> dict[str, object]:
    """인수 점검과 반납 점검을 항목별로 비교한다."""
    if pickup.handover_type != "PICKUP" or ret.handover_type != "RETURN":
        raise RuleError("INVALID_REQUEST", "인수 기록과 반납 기록의 구분이 뒤바뀌었다")
    if ret.odometer_km < pickup.odometer_km:
        raise RuleError("ODOMETER_DECREASED",
                        f"반납 주행거리 {ret.odometer_km:,}km 가 "
                        f"인수 주행거리 {pickup.odometer_km:,}km 보다 작다")

    changes = []
    for item in ITEMS:
        before = pickup.items.get(item)
        after = ret.items.get(item)
        if before is None and after is None:
            continue
        if before is None:
            kind = "PICKUP_MISSING"
        elif after is None:
            kind = "RETURN_MISSING"
        elif before == after:
            kind = "SAME"
        elif not damaged(before) and damaged(after):
            kind = "NEW_DAMAGE"
        elif SEVERITY[after] > SEVERITY[before]:
            kind = "WORSENED"
        else:
            kind = "REPAIRED"
        changes.append({"item": item, "before": before, "after": after, "kind": kind})

    fuel_delta = ret.fuel_percent - pickup.fuel_percent
    return {
        "drivenKm": ret.odometer_km - pickup.odometer_km,
        "fuelDelta": fuel_delta,
        "fuelShortage": fuel_delta < -5,
        "changes": changes,
        "newDamages": [c for c in changes if c["kind"] == "NEW_DAMAGE"],
    }


# ---------------------------------------------------------------- 계약


@dataclass
class Contract:
    """계약 한 건. 상태와 시각을 스스로 지킨다."""

    contract_no: str
    plate: str
    customer: str
    rent_from: datetime
    rent_to: datetime
    status: str = "RESERVED"
    picked_up_at: datetime | None = None
    returned_at: datetime | None = None
    closed_at: datetime | None = None
    events: list[dict] = field(default_factory=list)
    verifications: list[dict] = field(default_factory=list)
    inspections: dict[str, Inspection] = field(default_factory=dict)

    def __post_init__(self) -> None:
        if self.rent_to <= self.rent_from:
            raise RuleError("RESERVATION_PERIOD_INVALID",
                            "대여 종료 시각이 시작 시각보다 빠르거나 같다")

    @property
    def open_verification(self) -> dict | None:
        for item in self.verifications:
            if item["status"] == "PENDING":
                return item
        return None

    def overdue_minutes(self) -> int:
        if self.returned_at is None or self.returned_at <= self.rent_to:
            return 0
        return int((self.returned_at - self.rent_to).total_seconds() // 60)


class RentalService:
    """인수·반납 업무 흐름. 처리 순서가 자바 서비스와 같다."""

    def __init__(self) -> None:
        self.contracts: dict[str, Contract] = {}
        self.notifications: list[tuple[str, str, str]] = []

    # ---- 예약 -------------------------------------------------------------
    def reserve(self, contract_no: str, plate: str, customer: str,
                rent_from: datetime, hours: int = 48) -> Contract:
        contract = Contract(contract_no, plate, customer, rent_from,
                            rent_from + timedelta(hours=hours))
        for other in self.contracts.values():
            if (other.plate == plate and other.status in ("RESERVED", "PICKED_UP")
                    and other.rent_from < contract.rent_to
                    and other.rent_to > contract.rent_from):
                raise RuleError("RESERVATION_OVERLAPPED",
                                f"기간이 겹치는 계약이 있다: {other.contract_no}")
        self.contracts[contract_no] = contract
        return contract

    def get(self, contract_no: str) -> Contract:
        if contract_no not in self.contracts:
            raise RuleError("CONTRACT_NOT_FOUND", f"계약을 찾을 수 없다: {contract_no}")
        return self.contracts[contract_no]

    def notify(self, kind: str, contract_no: str, message: str) -> None:
        self.notifications.append((kind, contract_no, message))

    # ---- 인수·반납 --------------------------------------------------------
    def handover(self, contract_no: str, handover_type: str, raw_text: str | None,
                 detect: float, ocr: float, at: datetime | None = None,
                 operator: str = "영업소-담당",
                 manual: bool = False) -> dict[str, object]:
        """인수·반납 공통 처리.

        순서가 핵심이다. ① 상태 ② 중복 ③ 열린 확인 요청 ④ 번호 비교.
        번호부터 비교하면 이미 반납된 계약에 "번호 불일치"라는 엉뚱한 메시지가
        나가고, 진짜 문제는 화면 어디에도 나타나지 않는다.
        """
        contract = self.get(contract_no)
        action = "pickUp" if handover_type == "PICKUP" else "giveBack"
        target = next_status(contract.status, action)        # ① 상태

        if any(event["type"] == handover_type for event in contract.events):  # ②
            raise RuleError(
                "ALREADY_PICKED_UP" if handover_type == "PICKUP" else "ALREADY_RETURNED",
                f"이미 {handover_type} 이벤트가 기록된 계약이다")
        if contract.open_verification:                       # ③
            raise RuleError("PLATE_NEEDS_REVIEW",
                            "처리되지 않은 번호 확인 요청이 있다")

        match = plate_match.judge(contract.plate, raw_text, detect, ocr)  # ④
        moment = at or datetime.now(contract.rent_from.tzinfo)

        if match.verdict is plate_match.Verdict.MISMATCH:
            self.notify("PLATE_MISMATCH", contract_no, match.reason)
            return {"nextAction": "BLOCK", "verdict": "MISMATCH",
                    "message": "예약 차량번호와 다른 차량이다", "match": match}
        if match.verdict is plate_match.Verdict.UNREADABLE:
            return {"nextAction": "RETAKE", "verdict": "UNREADABLE",
                    "message": "번호판을 읽지 못했다", "match": match}
        if match.verdict is plate_match.Verdict.LIKELY and not manual:
            request = {"id": len(contract.verifications) + 1, "status": "PENDING",
                       "type": handover_type, "diff": match.diff_summary(),
                       "verdict": match.verdict.value}
            contract.verifications.append(request)
            self.notify("VERIFICATION_REQUESTED", contract_no, match.diff_summary())
            return {"nextAction": "REVIEW", "verdict": "LIKELY",
                    "message": "담당자 확인이 필요하다", "match": match,
                    "verificationId": request["id"]}

        # 시각 규칙을 먼저 통과시킨 뒤에 상태를 바꾼다. 순서를 뒤집으면 거부된
        # 요청이 상태를 더럽힌다. 실제로 이 순서를 뒤집어 두었다가 시나리오 ⑥
        # 에서 "2시간 이른 인수"를 막은 직후의 계약이 PICKED_UP 으로 남아,
        # 다음 인수가 중복 인수로 거부되는 것을 발견했다. 자바 엔티티는
        # ContractTimeline 을 먼저 만들어 검증하므로 같은 문제가 없다.
        if handover_type == "PICKUP":
            if moment < contract.rent_from - timedelta(hours=1):
                raise RuleError("CONTRACT_STATE_INVALID",
                                "예약 시작보다 1시간 넘게 이른 인수는 담당자 승인이 필요하다")
        elif moment < contract.picked_up_at:
            raise RuleError("RETURN_BEFORE_PICKUP", "반납 시각이 인수 시각보다 빠르다")

        contract.status = target
        if handover_type == "PICKUP":
            contract.picked_up_at = moment
        else:
            contract.returned_at = moment
            if contract.overdue_minutes():
                self.notify("OVERDUE", contract_no,
                            f"{contract.overdue_minutes()}분 연체")
        contract.events.append({"type": handover_type, "at": moment,
                                "verdict": match.verdict.value, "operator": operator,
                                "manual": manual, "recognized": match.recognized_plate,
                                "detect": detect, "ocr": ocr})
        return {"nextAction": "PROCEED", "verdict": match.verdict.value,
                "message": f"{handover_type} 처리를 완료했다", "match": match}

    def decide_verification(self, contract_no: str, request_id: int, approved: bool,
                            operator: str, note: str) -> dict:
        """확인 요청을 처리한다. 근거 없는 승인은 받지 않는다."""
        contract = self.get(contract_no)
        if not note.strip():
            raise RuleError("INVALID_REQUEST", "판단 근거를 반드시 적는다")
        for request in contract.verifications:
            if request["id"] != request_id:
                continue
            if request["status"] != "PENDING":
                raise RuleError("VERIFICATION_ALREADY_CLOSED", "이미 처리된 확인 요청이다")
            request.update({"status": "APPROVED" if approved else "REJECTED",
                            "operator": operator, "note": note})
            return request
        raise RuleError("CONTRACT_NOT_FOUND", f"확인 요청을 찾을 수 없다: {request_id}")

    # ---- 점검 -------------------------------------------------------------
    def register_inspection(self, contract_no: str, inspection: Inspection) -> dict:
        contract = self.get(contract_no)
        if inspection.handover_type in contract.inspections:
            raise RuleError("INSPECTION_DUPLICATED", "같은 구분의 점검 기록이 이미 있다")
        if inspection.handover_type == "RETURN":
            pickup = contract.inspections.get("PICKUP")
            if pickup is None:
                raise RuleError("INSPECTION_NOT_FOUND", "인수 점검 기록이 없다")
            if inspection.odometer_km < pickup.odometer_km:
                raise RuleError("ODOMETER_DECREASED",
                                f"반납 주행거리 {inspection.odometer_km:,}km 가 "
                                f"인수 주행거리 {pickup.odometer_km:,}km 보다 작다")
        contract.inspections[inspection.handover_type] = inspection
        if inspection.handover_type == "RETURN":
            diff = compare(contract.inspections["PICKUP"], inspection)
            if diff["newDamages"]:
                self.notify("NEW_DAMAGE", contract_no,
                            f"신규 손상 {len(diff['newDamages'])}건")
            if diff["fuelShortage"]:
                self.notify("FUEL_SHORTAGE", contract_no,
                            f"연료 {diff['fuelDelta']}%")
            return diff
        return {}

    def close(self, contract_no: str, at: datetime) -> Contract:
        contract = self.get(contract_no)
        contract.status = next_status(contract.status, "close")
        contract.closed_at = at
        return contract

    # ---- 확인서 -----------------------------------------------------------
    def confirmation(self, contract_no: str) -> dict[str, object]:
        contract = self.get(contract_no)
        pickup = contract.inspections.get("PICKUP")
        ret = contract.inspections.get("RETURN")
        if pickup is None or ret is None:
            raise RuleError("INSPECTION_NOT_FOUND", "점검 기록이 모두 있어야 한다")
        diff = compare(pickup, ret)
        notices = []
        if diff["fuelShortage"]:
            notices.append(f"연료가 인수 시보다 {-diff['fuelDelta']}% 모자란다")
        if contract.overdue_minutes():
            notices.append(f"{contract.overdue_minutes()}분 연체 반납")
        for event in contract.events:
            if event["manual"] or event["verdict"] != "EXACT":
                notices.append(f"{event['type']} 시 번호 판정 {event['verdict']}")
        return {"contractNo": contract_no, "drivenKm": diff["drivenKm"],
                "fuelDelta": diff["fuelDelta"],
                "newDamages": [c["item"] for c in diff["newDamages"]],
                "notices": notices,
                "signatureRequired": bool(diff["newDamages"])
                                     or contract.overdue_minutes() > 0}
