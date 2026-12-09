"""통합 시나리오 아홉 가지.

시나리오 하나가 화면 흐름 하나에 대응한다. 테스트 이름만 읽어도 이 서비스가
무엇을 하는지 알 수 있어야 하므로, 함수 이름 대신 한글 제목을 들고 다닌다.
"""

from __future__ import annotations

from datetime import datetime, timedelta, timezone

from rental_core import Inspection, RentalService, RuleError, compare

KST = timezone(timedelta(hours=9))
BASE = datetime(2026, 3, 14, 10, 0, tzinfo=KST)

ALL_OK = {item: "OK" for item in
          ["EXTERIOR_FRONT", "EXTERIOR_REAR", "EXTERIOR_LEFT", "EXTERIOR_RIGHT",
           "GLASS", "TIRE", "INTERIOR", "ACCESSORY"]}


def _service() -> RentalService:
    service = RentalService()
    service.reserve("RC-2026-0001", "34허1721", "김도윤", BASE)
    return service


# --------------------------------------------------------------- 시나리오 1
def scenario_01_normal_pickup(check) -> None:
    """예약 차량의 정상 인수"""
    service = _service()
    result = service.handover("RC-2026-0001", "PICKUP", "34허1721", 0.95, 0.88,
                              at=BASE + timedelta(minutes=12))
    check("판정이 EXACT 다", result["verdict"] == "EXACT")
    check("사람 손 없이 진행된다", result["nextAction"] == "PROCEED")
    contract = service.get("RC-2026-0001")
    check("계약 상태가 PICKED_UP 이다", contract.status == "PICKED_UP")
    check("인수 시각이 기록된다", contract.picked_up_at is not None)
    check("확인 요청은 생기지 않는다", not contract.verifications)


# --------------------------------------------------------------- 시나리오 2
def scenario_02_plate_mismatch(check) -> None:
    """예약 차량과 실제 차량번호 불일치"""
    service = _service()
    # 용도 문자가 다르다. 한글은 치환 후보가 아니므로 바로 차단이다.
    result = service.handover("RC-2026-0001", "PICKUP", "34하1721", 0.94, 0.90)
    check("인수가 차단된다", result["nextAction"] == "BLOCK")
    check("판정이 MISMATCH 다", result["verdict"] == "MISMATCH")
    check("용도 문자 차이로 설명된다", "용도 문자" in result["match"].diff_summary())
    check("계약 상태는 그대로다", service.get("RC-2026-0001").status == "RESERVED")
    check("담당자 알림이 나간다",
          any(kind == "PLATE_MISMATCH" for kind, _, _ in service.notifications))


# --------------------------------------------------------------- 시나리오 3
def scenario_03_ocr_review(check) -> None:
    """OCR 오인식과 담당자 확인"""
    service = _service()
    # 숫자 한 자리 차이. 차를 바꿔 준 것인지 잘못 읽은 것인지 알 수 없다.
    result = service.handover("RC-2026-0001", "PICKUP", "34허1727", 0.93, 0.86)
    check("확인 요청으로 간다", result["nextAction"] == "REVIEW")
    check("자동 통과가 아니다", result["verdict"] == "LIKELY")
    contract = service.get("RC-2026-0001")
    check("확인 요청이 열려 있다", contract.open_verification is not None)

    # 확인 요청이 열려 있는 동안에는 인수를 다시 시도해도 막힌다.
    try:
        service.handover("RC-2026-0001", "PICKUP", "34허1721", 0.95, 0.90)
        check("열린 확인 요청이 인수를 막는다", False)
    except RuleError as error:
        check("열린 확인 요청이 인수를 막는다", error.code == "PLATE_NEEDS_REVIEW")

    try:
        service.decide_verification("RC-2026-0001", 1, True, "영업소-김", "   ")
        check("근거 없는 승인은 거부된다", False)
    except RuleError as error:
        check("근거 없는 승인은 거부된다", error.code == "INVALID_REQUEST")

    service.decide_verification("RC-2026-0001", 1, True, "영업소-김",
                                "차대번호 뒤 4자리 7721 일치 확인")
    after = service.handover("RC-2026-0001", "PICKUP", "34허1721", 0.95, 0.90,
                             manual=True)
    check("승인 뒤 인수가 진행된다", after["nextAction"] == "PROCEED")
    check("이벤트에 담당자 확인이 남는다",
          service.get("RC-2026-0001").events[0]["manual"])


# --------------------------------------------------------------- 시나리오 4
def scenario_04_pickup_inspection(check) -> None:
    """인수 시 사진 및 점검 데이터 검증"""
    service = _service()
    service.handover("RC-2026-0001", "PICKUP", "34허1721", 0.95, 0.88, at=BASE)
    items = dict(ALL_OK, EXTERIOR_LEFT="SCRATCH")
    service.register_inspection("RC-2026-0001",
                                Inspection("PICKUP", 31250, 92, items))
    contract = service.get("RC-2026-0001")
    check("인수 점검이 저장된다", "PICKUP" in contract.inspections)
    check("손상 항목이 남는다",
          contract.inspections["PICKUP"].items["EXTERIOR_LEFT"] == "SCRATCH")

    try:
        service.register_inspection("RC-2026-0001",
                                    Inspection("PICKUP", 31250, 92, ALL_OK))
        check("점검 중복 저장이 막힌다", False)
    except RuleError as error:
        check("점검 중복 저장이 막힌다", error.code == "INSPECTION_DUPLICATED")

    try:
        Inspection("PICKUP", 31250, 120, ALL_OK)
        check("연료량 범위를 검사한다", False)
    except RuleError as error:
        check("연료량 범위를 검사한다", error.code == "INVALID_REQUEST")


# --------------------------------------------------------------- 시나리오 5
def scenario_05_return_and_close(check) -> None:
    """반납 시 계약 종료 및 점검 이력 검증"""
    service = _service()
    service.handover("RC-2026-0001", "PICKUP", "34허1721", 0.95, 0.88, at=BASE)
    service.register_inspection("RC-2026-0001",
                                Inspection("PICKUP", 31250, 92, ALL_OK))
    service.handover("RC-2026-0001", "RETURN", "34허1721", 0.94, 0.87,
                     at=BASE + timedelta(hours=47))
    items = dict(ALL_OK, EXTERIOR_REAR="DENT", ACCESSORY="MISSING")
    diff = service.register_inspection("RC-2026-0001",
                                       Inspection("RETURN", 32104, 45, items))

    check("주행거리가 계산된다", diff["drivenKm"] == 854)
    check("신규 손상 2건을 잡는다", len(diff["newDamages"]) == 2)
    check("연료 부족을 잡는다", diff["fuelShortage"] and diff["fuelDelta"] == -47)
    check("신규 손상 알림이 나간다",
          any(kind == "NEW_DAMAGE" for kind, _, _ in service.notifications))

    service.close("RC-2026-0001", BASE + timedelta(hours=48))
    check("계약이 종료된다", service.get("RC-2026-0001").status == "CLOSED")
    try:
        service.close("RC-2026-0001", BASE + timedelta(hours=49))
        check("종료된 계약은 다시 종료되지 않는다", False)
    except RuleError as error:
        check("종료된 계약은 다시 종료되지 않는다",
              error.code == "CONTRACT_STATE_INVALID")


# --------------------------------------------------------------- 시나리오 6
def scenario_06_time_rules(check) -> None:
    """예약 기간·인수 시각·반납 시각"""
    service = _service()
    try:
        service.reserve("RC-2026-9001", "61호3045", "이서연",
                        BASE, hours=0)
        check("종료가 시작보다 빠른 예약을 막는다", False)
    except RuleError as error:
        check("종료가 시작보다 빠른 예약을 막는다",
              error.code == "RESERVATION_PERIOD_INVALID")

    try:
        service.reserve("RC-2026-9002", "34허1721", "이서연",
                        BASE + timedelta(hours=1))
        check("기간이 겹치는 예약을 막는다", False)
    except RuleError as error:
        check("기간이 겹치는 예약을 막는다", error.code == "RESERVATION_OVERLAPPED")

    service.reserve("RC-2026-9003", "34허1721", "이서연", BASE + timedelta(days=3))
    check("겹치지 않는 예약은 통과한다", "RC-2026-9003" in service.contracts)

    try:
        service.handover("RC-2026-0001", "PICKUP", "34허1721", 0.95, 0.9,
                         at=BASE - timedelta(hours=2))
        check("2시간 이른 인수를 막는다", False)
    except RuleError as error:
        check("2시간 이른 인수를 막는다", error.code == "CONTRACT_STATE_INVALID")

    service.handover("RC-2026-0001", "PICKUP", "34허1721", 0.95, 0.9,
                     at=BASE - timedelta(minutes=30))
    check("30분 이른 인수는 허용한다",
          service.get("RC-2026-0001").status == "PICKED_UP")

    try:
        service.handover("RC-2026-0001", "RETURN", "34허1721", 0.95, 0.9,
                         at=BASE - timedelta(hours=1))
        check("인수보다 이른 반납을 막는다", False)
    except RuleError as error:
        check("인수보다 이른 반납을 막는다", error.code == "RETURN_BEFORE_PICKUP")

    service.handover("RC-2026-0001", "RETURN", "34허1721", 0.95, 0.9,
                     at=BASE + timedelta(hours=49))
    check("연체 60분을 계산한다",
          service.get("RC-2026-0001").overdue_minutes() == 60)


# --------------------------------------------------------------- 시나리오 7
def scenario_07_consistency(check) -> None:
    """차량 상태 및 계약 상태 정합성"""
    service = _service()
    try:
        service.handover("RC-2026-0001", "RETURN", "34허1721", 0.95, 0.9)
        check("인수 전 반납을 막는다", False)
    except RuleError as error:
        check("인수 전 반납을 막는다", error.code == "NOT_PICKED_UP_YET")

    service.handover("RC-2026-0001", "PICKUP", "34허1721", 0.95, 0.9, at=BASE)
    try:
        service.handover("RC-2026-0001", "PICKUP", "34허1721", 0.95, 0.9,
                         at=BASE + timedelta(minutes=1))
        check("중복 인수를 막는다", False)
    except RuleError as error:
        check("중복 인수를 막는다", error.code == "ALREADY_PICKED_UP")

    service.handover("RC-2026-0001", "RETURN", "34허1721", 0.95, 0.9,
                     at=BASE + timedelta(hours=10))
    try:
        service.handover("RC-2026-0001", "RETURN", "34허1721", 0.95, 0.9,
                         at=BASE + timedelta(hours=11))
        check("중복 반납을 막는다", False)
    except RuleError as error:
        check("중복 반납을 막는다", error.code == "ALREADY_RETURNED")

    service.register_inspection("RC-2026-0001",
                                Inspection("PICKUP", 31250, 90, ALL_OK))
    try:
        service.register_inspection("RC-2026-0001",
                                    Inspection("RETURN", 31200, 90, ALL_OK))
        check("주행거리가 줄어든 반납 점검을 막는다", False)
    except RuleError as error:
        check("주행거리가 줄어든 반납 점검을 막는다",
              error.code == "ODOMETER_DECREASED")


# --------------------------------------------------------------- 시나리오 8
def scenario_08_ai_boundary(check) -> None:
    """AI 인식 API 와 업무 API 의 경계값"""
    service = _service()
    # 신뢰도만 낮고 번호는 맞는 경우. 자동 통과시키지 않는다.
    result = service.handover("RC-2026-0001", "PICKUP", "34허1721", 0.95, 0.79)
    check("인식 신뢰도 미달은 확인 요청", result["nextAction"] == "REVIEW")

    service2 = _service()
    result = service2.handover("RC-2026-0001", "PICKUP", "34허1721", 0.30, 0.95)
    check("탐지 신뢰도 부족은 재촬영", result["nextAction"] == "RETAKE")

    service3 = _service()
    result = service3.handover("RC-2026-0001", "PICKUP", "", 0.90, 0.90)
    check("빈 인식 결과는 재촬영", result["verdict"] == "UNREADABLE")

    service4 = _service()
    result = service4.handover("RC-2026-0001", "PICKUP", "34허1721", 0.70, 0.80)
    check("자동 기준 정각은 통과", result["verdict"] == "EXACT")


# --------------------------------------------------------------- 시나리오 9
def scenario_09_confirmation(check) -> None:
    """차량 인수·반납 확인서 데이터 구성"""
    service = _service()
    service.handover("RC-2026-0001", "PICKUP", "34허1727", 0.93, 0.86)
    service.decide_verification("RC-2026-0001", 1, True, "영업소-김",
                                "차대번호 확인")
    service.handover("RC-2026-0001", "PICKUP", "34허1721", 0.95, 0.90,
                     at=BASE, manual=True)
    service.register_inspection("RC-2026-0001",
                                Inspection("PICKUP", 31250, 92, ALL_OK))
    service.handover("RC-2026-0001", "RETURN", "34허1721", 0.94, 0.88,
                     at=BASE + timedelta(hours=49))
    service.register_inspection("RC-2026-0001",
                                Inspection("RETURN", 32104, 80,
                                           dict(ALL_OK, EXTERIOR_REAR="DENT")))

    sheet = service.confirmation("RC-2026-0001")
    check("주행거리가 들어간다", sheet["drivenKm"] == 854)
    check("신규 손상이 들어간다", sheet["newDamages"] == ["EXTERIOR_REAR"])
    check("연체가 안내에 들어간다",
          any("연체" in notice for notice in sheet["notices"]))
    check("담당자 확인 이력이 안내에 들어간다",
          any("번호 판정" in notice for notice in sheet["notices"]))
    check("서명이 필요하다", sheet["signatureRequired"])


SCENARIOS = [
    ("① 예약 차량의 정상 인수", scenario_01_normal_pickup),
    ("② 예약 차량번호 불일치", scenario_02_plate_mismatch),
    ("③ OCR 오인식과 담당자 확인", scenario_03_ocr_review),
    ("④ 인수 사진·점검 데이터", scenario_04_pickup_inspection),
    ("⑤ 반납과 계약 종료", scenario_05_return_and_close),
    ("⑥ 예약 기간·인수·반납 시각", scenario_06_time_rules),
    ("⑦ 상태 정합성", scenario_07_consistency),
    ("⑧ AI 인식 경계값", scenario_08_ai_boundary),
    ("⑨ 확인서 데이터 구성", scenario_09_confirmation),
]
