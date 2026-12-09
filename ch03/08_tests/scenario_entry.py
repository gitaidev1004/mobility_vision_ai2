"""방문 예약부터 입차 확인까지를 한 줄기로 재현한다.

서버를 띄우지 않고 인식 파이프라인과 허용 시간 규칙만으로 돌린다.
Spring Boot 를 올릴 수 없는 환경에서도 '예약 - 인식 - 대조 - 시간
판정 - 알림' 다섯 단계가 설계대로 이어지는지 확인할 수 있다.

다섯 가지 상황을 만든다.

  1. 예약 시간 안에 들어온 방문 차량        -> 통과
  2. 허용 시간보다 세 시간 늦게 온 차량      -> 시간 초과 알림
  3. 입주민 등록 차량                     -> 시간 규칙과 무관하게 통과
  4. 등록도 예약도 아닌 차량               -> 미등록 알림
  5. 번호를 잘못 읽어 한 글자 틀린 차량      -> 유사 후보 확인

사용 예:
    python 08_tests/scenario_entry.py
"""

from __future__ import annotations

import sys
from datetime import timedelta
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "03_recognition"))

import cv2  # noqa: E402

import registry_fixture  # noqa: E402
from detect_plate import EdgePlateDetector  # noqa: E402
from match_vehicle import VisitClass, match  # noqa: E402
from ocr_plate import TemplateOcrEngine, recognize  # noqa: E402

sys.path.insert(0, str(ROOT / "08_tests"))
from window_matrix import judge_entry  # noqa: E402

GRACE = 30


def alert_of(visit_class: VisitClass, verdict: str) -> str:
    """판정 결과를 관리사무소 알림 종류로 옮긴다."""
    if visit_class is VisitClass.UNKNOWN:
        return "UNREGISTERED"
    if visit_class is VisitClass.SIMILAR:
        return "SIMILAR_PLATE"
    if visit_class is VisitClass.UNREADABLE:
        return "LOW_CONFIDENCE"
    if verdict == "OUT_OF_WINDOW":
        return "OUT_OF_WINDOW"
    return "-"


def main() -> int:
    samples = ROOT / "data" / "samples"
    fixture = registry_fixture.build(samples / "manifest.json")
    items = registry_fixture.load_manifest(samples / "manifest.json")
    by_plate = {item["plate"]: item for item in items}

    detector = EdgePlateDetector()
    engine = TemplateOcrEngine()
    now = registry_fixture.REFERENCE_NOW

    # 상황별로 쓸 사진을 고른다. 번호가 잘 읽히는 우천 사진을 기본으로
    # 쓰고, 마지막 한 건만 일부러 번호가 틀리는 기울어진 사진을 쓴다.
    reserved = fixture.reservations[2]            # 예약 차량
    registered_plate = fixture.registered[0]      # 등록 차량
    # 미등록 차량 사진은 번호가 또렷하게 읽히는 것으로 고른다. 번호를
    # 못 읽은 사진을 쓰면 '미등록'이 아니라 '판독 불가'로 끝나 이 상황을
    # 보여 주지 못한다. 두 가지는 현장에서도 전혀 다른 일이다.
    unknown_plate = next(
        plate for plate, kind in fixture.truth.items()
        if kind == "UNKNOWN" and by_plate[plate]["condition"] == "rain")
    misread = "26하8064"                          # 기울어짐 사진에서 한 글자 틀린다

    cases = [
        ("예약 시간 안 입차", reserved.plate, reserved.visit_from + timedelta(hours=1)),
        ("허용 시간 3시간 초과", reserved.plate, reserved.visit_to + timedelta(hours=3)),
        ("입주민 등록 차량", registered_plate, now),
        ("등록·예약 모두 아님", unknown_plate, now),
        ("한 글자 오인식", misread, now),
    ]

    print(f"{'상황':<22}{'인식 번호':<11}{'구분':<12}{'시간판정':<15}"
          f"{'알림':<15}차단기")
    print("-" * 86)
    failures = 0
    for label, plate, moment in cases:
        item = by_plate.get(plate)
        if item is None:
            continue
        image = cv2.imread(str(samples / item["file"]), cv2.IMREAD_COLOR)
        result_ocr = recognize(image, detector, engine)
        result = match(result_ocr.plate_number, result_ocr.ocr_confidence,
                       fixture.registered, fixture.reserved_plates)

        verdict = "-"
        if result.visit_class is VisitClass.RESERVED:
            found = next(r for r in fixture.reservations
                         if r.plate == result.plate)
            verdict = judge_entry(found.visit_from, found.visit_to, moment)
        elif result.visit_class is VisitClass.REGISTERED:
            verdict = "ON_TIME"

        alert = alert_of(result.visit_class, verdict)
        opened = (result.visit_class in (VisitClass.REGISTERED, VisitClass.RESERVED)
                  and verdict in ("ON_TIME", "EARLY", "LATE"))
        print(f"{label:<22}{result.plate or '(실패)':<11}"
              f"{result.visit_class.value:<12}{verdict:<15}{alert:<15}"
              f"{'열림' if opened else '대기'}")
        if result.candidates:
            for candidate in result.candidates:
                print(f"{'':<22}  후보 {candidate.plate}  "
                      f"{candidate.similarity.detail}")

    print("-" * 86)
    print("차단기가 '대기'인 건은 모두 관리사무소 화면에 알림으로 올라간다.")
    return 1 if failures else 0


if __name__ == "__main__":
    raise SystemExit(main())
