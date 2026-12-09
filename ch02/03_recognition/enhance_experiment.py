"""장면 보정과 조각 보정을 네 가지로 조합해 성능을 비교하는 실험 스크립트.

이 스크립트는 2장에서 설계가 뒤집힌 지점을 기록으로 남기기 위한 것이다.

처음 만든 파이프라인은 어두운 입차 사진을 살리려고 **장면 전체**에 CLAHE 를
걸고 그 결과를 탐지기에 넘겼다. 사람 눈으로 보면 번호판이 확실히 또렷해지므로
당연히 좋아졌으리라 믿었다. 조건별 평가를 붙이고 나서야 그 믿음이 틀렸다는
것을 알았다.

네 조합을 한 번에 돌려 표로 비교하면, 어느 손잡이가 실제로 성능을 올리고
어느 손잡이가 깎아먹는지 한눈에 보인다.

사용 예:
    python 03_recognition/enhance_experiment.py --dataset data/dataset
"""

from __future__ import annotations

import argparse
from pathlib import Path

from detector import build_detector
from evaluate import ConditionStat, evaluate, load_truth
from pipeline import RecognitionPipeline

COMBINATIONS = [
    ("장면 OFF · 조각 OFF", False, False),
    ("장면 OFF · 조각 ON ", False, True),
    ("장면 ON  · 조각 OFF", True, False),
    ("장면 ON  · 조각 ON ", True, True),
]

CONDITION_NAMES = {"day": "주간", "night": "야간",
                   "backlight": "역광", "tilt": "기울어짐"}


def totals(stats: dict[str, ConditionStat]) -> ConditionStat:
    """조건별 집계를 하나로 합친다."""
    merged = ConditionStat()
    for stat in stats.values():
        merged.total += stat.total
        merged.detected += stat.detected
        merged.boxes += stat.boxes
        merged.true_boxes += stat.true_boxes
        merged.exact += stat.exact
        merged.exact_detected += stat.exact_detected
        merged.valid += stat.valid
        merged.elapsed += stat.elapsed
    return merged


def main() -> int:
    parser = argparse.ArgumentParser(description="전처리 적용 범위 비교 실험")
    parser.add_argument("--dataset", default="data/dataset")
    parser.add_argument("--weights", default="models/plate_yolo11n.pt")
    args = parser.parse_args()

    records, image_dir = load_truth(Path(args.dataset))
    detector = build_detector(args.weights)
    print(f"비교 대상 : {len(records)}장 · 조합 {len(COMBINATIONS)}가지\n")

    print(f"{'조합':<22}{'재현율':>9}{'정밀도':>9}{'완전일치':>10}{'평균ms':>9}")
    print("-" * 59)

    per_condition: dict[str, dict[str, float]] = {}
    for label, scene, crop in COMBINATIONS:
        pipeline = RecognitionPipeline(detector=detector,
                                       enhance_scene=scene, enhance_crop=crop)
        stats = evaluate(pipeline, records, image_dir)
        merged = totals(stats)
        print(f"{label:<22}{merged.recall:>9.3f}{merged.precision:>9.3f}"
              f"{merged.exact_rate:>10.3f}{merged.mean_ms:>9.1f}")
        per_condition[label] = {
            key: stats[key].recall for key in stats
        }

    # 장면 보정이 어느 조건에서 손해를 보는지 따로 본다.
    print(f"\n조건별 재현율 비교 (조각 보정은 항상 ON)")
    print(f"{'조건':<10}{'장면 OFF':>11}{'장면 ON':>11}{'차이':>9}")
    print("-" * 41)
    off = per_condition["장면 OFF · 조각 ON "]
    on = per_condition["장면 ON  · 조각 ON "]
    for key in ("day", "night", "backlight", "tilt"):
        if key not in off:
            continue
        gap = on[key] - off[key]
        print(f"{CONDITION_NAMES[key]:<10}{off[key]:>11.3f}{on[key]:>11.3f}"
              f"{gap:>+9.3f}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
