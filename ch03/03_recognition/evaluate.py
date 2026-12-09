"""출입 차량 인식·대조 파이프라인의 성능을 실제로 측정한다.

측정하는 값은 네 가지다.

1. 조건별 번호 정확도 — 주간·야간·우천·기울어짐에서 번호가 정확히 맞는 비율
2. 3분류 혼동 행렬 — 등록/예약/미등록을 얼마나 바르게 갈랐는가
3. 자동 통과 구간의 정밀도 — 차단기를 자동으로 연 건 중 맞은 비율
4. 근사 일치가 건진 건수 — 한 글자 틀렸지만 후보로 올려 구제한 건수

4번이 이 장에서 가장 중요한 숫자다. 근사 일치를 넣기 전과 후를
같은 데이터로 재서 '관리자에게 넘어간 건수'가 얼마나 줄었는지를
본다. 줄지 않는다면 그 기능은 없는 편이 낫다.

사용 예:
    python 03_recognition/evaluate.py --dir data/samples
"""

from __future__ import annotations

import argparse
import sys
import time
from pathlib import Path

import cv2

sys.path.insert(0, str(Path(__file__).resolve().parent))

import registry_fixture  # noqa: E402
from detect_plate import build_detector  # noqa: E402
from match_vehicle import VisitClass, collapse, match  # noqa: E402
from ocr_plate import build_engine, recognize  # noqa: E402

CLASSES = ["REGISTERED", "RESERVED", "UNKNOWN"]
CONDITIONS = ["day", "night", "rain", "tilt"]


def percent(hit: int, total: int) -> str:
    return f"{(100.0 * hit / total):5.1f}%" if total else "    -"


def strip_fuzzy(result):
    """근사 일치를 끈 것처럼 결과에서 후보를 모두 걷어 낸다."""
    if result.visit_class is VisitClass.SIMILAR:
        return type(result)(result.plate, VisitClass.UNKNOWN, None,
                            "근사 일치 꺼짐", [])
    return type(result)(result.plate, result.visit_class,
                        result.matched_plate, result.reason, [])


def main() -> int:
    parser = argparse.ArgumentParser(description="인식·대조 성능 측정")
    parser.add_argument("--dir", default="data/samples")
    parser.add_argument("--weights", default="models/plate_yolo.pt")
    parser.add_argument("--engine", default="template",
                        choices=["easyocr", "template"])
    parser.add_argument("--no-fuzzy", action="store_true",
                        help="근사 일치를 끄고 완전 일치만으로 측정한다")
    args = parser.parse_args()

    sample_dir = Path(args.dir)
    fixture = registry_fixture.build(sample_dir / "manifest.json")
    items = registry_fixture.load_manifest(sample_dir / "manifest.json")

    detector = build_detector(args.weights)
    engine = build_engine(args.engine)
    print(f"대조 목록: {registry_fixture.summary(fixture)}")
    print(f"근사 일치: {'끔' if args.no_fuzzy else '켬'}")
    print()

    plate_hit = {name: [0, 0] for name in CONDITIONS}
    confusion = {truth: {pred: 0 for pred in CLASSES} for truth in CLASSES}
    auto_total = auto_correct = 0
    similar_rescued = 0
    elapsed_total = 0.0
    failures: list[tuple[str, str, str, float]] = []

    for item in items:
        image = cv2.imread(str(sample_dir / item["file"]), cv2.IMREAD_COLOR)
        started = time.perf_counter()
        recognized = recognize(image, detector, engine)
        result = match(recognized.plate_number, recognized.ocr_confidence,
                       fixture.registered, fixture.reserved_plates)
        if args.no_fuzzy:
            result = strip_fuzzy(result)
        elapsed_total += (time.perf_counter() - started) * 1000

        condition = item["condition"]
        exact = recognized.plate_number == item["plate"]
        plate_hit[condition][1] += 1
        plate_hit[condition][0] += exact

        truth = fixture.truth[item["plate"]]
        predicted = collapse(result.visit_class)
        confusion[truth][predicted] += 1

        if result.visit_class in (VisitClass.REGISTERED, VisitClass.RESERVED):
            auto_total += 1
            auto_correct += (predicted == truth)
        if not exact and item["plate"] in [c.plate for c in result.candidates]:
            similar_rescued += 1
        if not exact:
            failures.append((item["file"], item["plate"],
                             recognized.plate_number or "(없음)",
                             recognized.ocr_confidence))

    total = len(items)
    print("[1] 조건별 차량번호 정확도")
    print("  조건      장수   정확   정확도")
    for name in CONDITIONS:
        hit, count = plate_hit[name]
        print(f"  {name:<8}{count:>5}{hit:>7}   {percent(hit, count)}")
    grand = sum(v[0] for v in plate_hit.values())
    print(f"  {'합계':<7}{total:>5}{grand:>7}   {percent(grand, total)}")
    print()

    print("[2] 등록/예약/미등록 3분류 혼동 행렬 (행=정답, 열=판정)")
    print(f"  {'':<12}{'REGISTERED':>12}{'RESERVED':>12}{'UNKNOWN':>10}")
    correct = 0
    for truth in CLASSES:
        row = confusion[truth]
        correct += row[truth]
        print(f"  {truth:<12}{row['REGISTERED']:>12}{row['RESERVED']:>12}"
              f"{row['UNKNOWN']:>10}")
    print(f"  3분류 정확도 {correct}/{total} = {percent(correct, total)}")
    print()

    print("[3] 자동 통과 구간")
    print(f"  자동 통과 {auto_total}건 중 정답 {auto_correct}건 "
          f"(정밀도 {percent(auto_correct, auto_total)})")
    print(f"  관리자 확인으로 넘긴 건수 {total - auto_total}건")
    print(f"  그중 근사 일치가 정답 후보를 올린 건수 {similar_rescued}건")
    print()

    print("[4] 번호가 틀린 건")
    for name, truth, got, confidence in failures:
        print(f"  {name:<22} 정답 {truth:<9} 인식 {got:<9} 신뢰도 {confidence:.2f}")
    print()
    print(f"평균 처리 시간 {elapsed_total / total:.1f} ms/장")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
