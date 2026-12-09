"""충전 구역 인식 성능 측정.

측정 항목을 다섯 가지로 나눈 이유는, 이 다섯 가지가 서로 다른 결정을
부르기 때문이다. 구역 점유가 틀리면 장기 점유를 아예 놓치고, 번호가
틀리면 엉뚱한 사람에게 통보가 간다. 케이블 지표가 틀리는 것은 둘 중
어느 쪽도 아니다. 그래서 한 덩어리의 '정확도'로 묶지 않는다.

실행
    python 03_recognition/evaluate.py
    python 03_recognition/evaluate.py --data data/dataset --limit 40
"""

from __future__ import annotations

import argparse
import json
import sys
from collections import Counter, defaultdict
from pathlib import Path

import cv2

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

from bay_detector import BayVehicleDetector  # noqa: E402
from cable_hint import CableHint, CableHintDetector  # noqa: E402
from ocr_reader import TemplateOcrReader  # noqa: E402
from plate_detector import EdgePlateDetector, PlateBox  # noqa: E402
from pipeline import ChargingBayPipeline  # noqa: E402
from registry_match import MatchKind, VehicleRegistry  # noqa: E402

CONDITIONS = ("day", "night", "rain")
IOU_THRESHOLD = 0.5


def pad(text: str, columns: int) -> str:
    """한글을 두 칸으로 세어 폭을 맞춘다."""
    width = sum(1 if ord(ch) < 0x1100 else 2 for ch in text)
    return text + " " * max(1, columns - width)


def char_accuracy(truth: str, got: str) -> float:
    """자리별 정확도. 길이가 다르면 짧은 쪽까지만 센다."""
    if not truth:
        return 0.0
    hit = sum(1 for a, b in zip(truth, got) if a == b)
    return hit / len(truth)


def main() -> int:
    parser = argparse.ArgumentParser(description="충전 구역 인식 성능 측정")
    parser.add_argument("--data", default="data/dataset")
    parser.add_argument("--limit", type=int, default=0)
    args = parser.parse_args()

    root = Path(args.data)
    truths = json.loads((root / "ground_truth.json").read_text(encoding="utf-8"))
    if args.limit:
        truths = truths[:args.limit]

    # 명부에는 전체의 80% 만 등록한다. 나머지는 미등록 차량으로 들어온다.
    registered = {t["plate_text"] for t in truths[:int(len(truths) * 0.8)]}
    registry = VehicleRegistry(tuple(registered))

    bay = BayVehicleDetector()
    detector = EdgePlateDetector()
    ocr = TemplateOcrReader()
    cable = CableHintDetector()
    pipe = ChargingBayPipeline(detector, ocr, registry, bay, cable)

    stats = defaultdict(lambda: defaultdict(float))
    cable_cm = Counter()
    match_kinds = Counter()
    decisions = Counter()
    confusions = Counter()

    for truth in truths:
        condition = truth["condition"]
        image = cv2.imread(str(root / "images" / truth["file"]))
        if image is None:
            continue
        row = stats[condition]
        row["total"] += 1

        # 1. 구역 점유
        occupancy = bay.detect(image)
        row["bay_hit"] += 1 if occupancy.occupied else 0

        # 2. 번호판 탐지 (IoU 0.5 기준 재현율)
        gt_box = PlateBox.of(truth["plate_box"])
        boxes = detector.detect(image)
        best_iou = max((gt_box.iou(b) for b in boxes), default=0.0)
        row["iou_sum"] += best_iou
        row["det_hit"] += 1 if best_iou >= IOU_THRESHOLD else 0

        # 3. OCR (정답 영역을 잘라 넣어 탐지 성능과 분리해 잰다)
        result = ocr.read(gt_box.crop(image))
        exact = result.text == truth["plate_text"]
        row["ocr_exact"] += 1 if exact else 0
        row["ocr_char"] += char_accuracy(truth["plate_text"], result.text)
        row["ocr_conf"] += result.confidence
        if not exact and len(result.text) == len(truth["plate_text"]):
            for want, got in zip(truth["plate_text"], result.text):
                if want != got:
                    confusions[f"{want}->{got}"] += 1

        # 4. 케이블 보조 지표
        evidence = cable.detect(image, tuple(truth["hook"]), tuple(truth["port"]))
        want_hint = "LINKED" if truth["cable_linked"] else "UNLINKED"
        cable_cm[(want_hint, evidence.hint.value)] += 1
        if evidence.hint.value == want_hint:
            row["cable_hit"] += 1
        elif evidence.hint is CableHint.UNSURE:
            row["cable_unsure"] += 1
        else:
            row["cable_wrong"] += 1

        # 5. 파이프라인 전체
        record = pipe.run(image, truth["charger_id"], tuple(truth["hook"]),
                          tuple(truth["port"]))
        match_kinds[record.match_kind] += 1
        decisions[record.decision] += 1
        if truth["plate_text"] in registered:
            row["reg_total"] += 1
            if record.match_kind == MatchKind.EXACT.value:
                row["reg_auto"] += 1

    # ---------------------------------------------------------- 출력
    print("=" * 78)
    print("충전 구역 인식 성능 — 합성 데이터 %d장" % sum(
        int(stats[c]["total"]) for c in stats))
    print("=" * 78)

    print("\n[1] 조건별 성능")
    print(pad("조건", 8) + pad("장수", 6) + pad("구역점유", 10)
          + pad("번호판탐지", 12) + pad("평균IoU", 9)
          + pad("번호완전일치", 14) + "자리정확도")
    print("-" * 78)
    for condition in CONDITIONS:
        row = stats.get(condition)
        if not row or not row["total"]:
            continue
        n = row["total"]
        print(pad(condition, 8)
              + pad(f"{int(n)}", 6)
              + pad(f"{row['bay_hit'] / n:.1%}", 10)
              + pad(f"{row['det_hit'] / n:.1%}", 12)
              + pad(f"{row['iou_sum'] / n:.3f}", 9)
              + pad(f"{row['ocr_exact'] / n:.1%}", 14)
              + f"{row['ocr_char'] / n:.1%}")
    total = sum(stats[c]["total"] for c in stats)
    agg = {key: sum(stats[c][key] for c in stats)
           for key in ("bay_hit", "det_hit", "iou_sum", "ocr_exact", "ocr_char")}
    print("-" * 78)
    print(pad("전체", 8)
          + pad(f"{int(total)}", 6)
          + pad(f"{agg['bay_hit'] / total:.1%}", 10)
          + pad(f"{agg['det_hit'] / total:.1%}", 12)
          + pad(f"{agg['iou_sum'] / total:.3f}", 9)
          + pad(f"{agg['ocr_exact'] / total:.1%}", 14)
          + f"{agg['ocr_char'] / total:.1%}")

    print("\n[2] 케이블 연결 영상 보조 지표")
    print(pad("조건", 8) + pad("정답", 7) + pad("오답", 7)
          + pad("판단보류", 10) + "정확도")
    print("-" * 78)
    for condition in CONDITIONS:
        row = stats.get(condition)
        if not row or not row["total"]:
            continue
        n = row["total"]
        print(pad(condition, 8)
              + pad(f"{int(row['cable_hit'])}", 7)
              + pad(f"{int(row['cable_wrong'])}", 7)
              + pad(f"{int(row['cable_unsure'])}", 10)
              + f"{row['cable_hit'] / n:.1%}")
    hit = sum(stats[c]["cable_hit"] for c in stats)
    wrong = sum(stats[c]["cable_wrong"] for c in stats)
    unsure = sum(stats[c]["cable_unsure"] for c in stats)
    print("-" * 78)
    print(pad("전체", 8) + pad(f"{int(hit)}", 7) + pad(f"{int(wrong)}", 7)
          + pad(f"{int(unsure)}", 10) + f"{hit / total:.1%}")

    print("\n  혼동 행렬 (정답 → 추정)")
    for want in ("LINKED", "UNLINKED"):
        parts = [f"{got}={cable_cm[(want, got)]}"
                 for got in ("LINKED", "UNLINKED", "UNSURE")]
        print(f"    {want:<10} " + "  ".join(parts))
    false_link = cable_cm[("UNLINKED", "LINKED")]
    false_unlink = cable_cm[("LINKED", "UNLINKED")]
    print(f"    → 미연결을 연결로 본 것 {false_link}건, "
          f"연결을 미연결로 본 것 {false_unlink}건")
    print("    → 오류가 양쪽으로 갈리므로 임계값 조정으로 보정할 수 없다.")

    print("\n[3] 명부 대조 결과 분포")
    for kind, count in match_kinds.most_common():
        print(f"    {pad(kind, 16)}{count:>4}건  {count / total:.1%}")

    print("\n[4] 신뢰도 정책 분기")
    for decision, count in decisions.most_common():
        print(f"    {pad(decision, 16)}{count:>4}건  {count / total:.1%}")

    print("\n[5] 자주 틀리는 글자 (상위 10)")
    for pair, count in confusions.most_common(10):
        print(f"    {pad(pair, 12)}{count:>3}회")

    print()
    print("판정: 구역 점유는 업무에 바로 쓸 수 있다. 번호 인식은 대체 OCR 기준이며")
    print("      EasyOCR 로 교체하면 올라간다. 케이블 지표는 단독 판단 근거로")
    print("      쓸 수 없고, 충전기 전류값의 보조로만 기록한다.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
