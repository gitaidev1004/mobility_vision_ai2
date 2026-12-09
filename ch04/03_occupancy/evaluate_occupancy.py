"""주차면 점유 검출 성능을 면 단위로 측정한다.

평가 단위는 이미지가 아니라 **주차면 한 칸**이다. 이미지 96장 × 면 10칸이면
판정 대상이 960건이고, 이 가운데 몇 건을 맞혔는지로 정확도를 잰다. 잔여
공간 안내는 면 한 칸이 틀리면 안내 숫자가 한 칸 틀리는 서비스이므로, 면
단위 지표가 서비스 품질과 가장 가깝다.

정밀도와 재현율은 '점유'를 양성으로 두고 계산한다.

* 재현율이 낮다 = 찬 면을 비었다고 안내한다 → 이용자가 헛걸음한다
* 정밀도가 낮다 = 빈 면을 찼다고 안내한다 → 잔여 공간이 실제보다 적게 보인다

두 오류의 무게가 다르다. 헛걸음이 훨씬 큰 불만이므로 재현율을 먼저 본다.

    python evaluate_occupancy.py                 # 그림자 억제 끔
    python evaluate_occupancy.py --suppress      # 그림자 억제 켬
"""

from __future__ import annotations

import argparse
import json
import os
import time

import cv2

import slot_layout as layout
from detect_vehicle import BlobDetectorConfig, BlobVehicleDetector
from occupancy import OccupancyThresholds, SlotState, evaluate_scan

DATA = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "data")


class Counter:
    """혼동 행렬 한 벌."""

    def __init__(self) -> None:
        self.tp = self.fp = self.fn = self.tn = self.uncertain = 0

    def add(self, predicted: SlotState, actual_occupied: bool) -> None:
        if predicted is SlotState.UNCERTAIN:
            self.uncertain += 1
            # 보류는 안내 화면에서 '확인 필요'로 보여 준다. 점유로도 공실로도
            # 세지 않으면 분모가 줄어 성능이 좋아 보이므로, 정답이 점유면
            # 놓친 것(FN), 공실이면 맞힌 것(TN)으로 보수적으로 센다.
            if actual_occupied:
                self.fn += 1
            else:
                self.tn += 1
            return
        occupied = predicted is SlotState.OCCUPIED
        if occupied and actual_occupied:
            self.tp += 1
        elif occupied and not actual_occupied:
            self.fp += 1
        elif not occupied and actual_occupied:
            self.fn += 1
        else:
            self.tn += 1

    @property
    def total(self) -> int:
        return self.tp + self.fp + self.fn + self.tn

    def accuracy(self) -> float:
        return (self.tp + self.tn) / self.total if self.total else 0.0

    def precision(self) -> float:
        hit = self.tp + self.fp
        return self.tp / hit if hit else 0.0

    def recall(self) -> float:
        hit = self.tp + self.fn
        return self.tp / hit if hit else 0.0

    def f1(self) -> float:
        precision, recall = self.precision(), self.recall()
        if precision + recall == 0.0:
            return 0.0
        return 2 * precision * recall / (precision + recall)

    def false_positive_rate(self) -> float:
        """공실 면을 점유로 잘못 본 비율. 그림자 오탐이 여기에 나타난다."""
        empty = self.fp + self.tn
        return self.fp / empty if empty else 0.0


def run(suppress: bool, thresholds: OccupancyThresholds | None = None
        ) -> dict[str, object]:
    with open(os.path.join(DATA, "truth.json"), encoding="utf-8") as handle:
        truth = json.load(handle)
    slots_by_zone: dict[str, list] = {}
    for zone in layout.all_zones():
        slots_by_zone[zone.camera_id] = zone.slots()

    detector = BlobVehicleDetector(BlobDetectorConfig(suppress_shadow=suppress))
    limits = thresholds or OccupancyThresholds()
    backgrounds: dict[str, object] = {}

    by_condition: dict[str, Counter] = {}
    by_floor: dict[str, Counter] = {}
    overall = Counter()
    straddle_total = straddle_hit = 0
    elapsed_total = 0.0

    for record in truth["records"]:
        path = os.path.join(DATA, "samples", "lot", record["image"])
        image = cv2.imread(path)
        if image is None:
            raise FileNotFoundError(path)
        shapes = slots_by_zone[record["camera_id"]]
        if record["background"] not in backgrounds:
            backgrounds[record["background"]] = cv2.imread(os.path.join(
                DATA, "samples", "background", record["background"]))
        detector.set_background(backgrounds[record["background"]])
        started = time.perf_counter()
        boxes = detector.detect(image)
        readings = evaluate_scan(shapes, [box.rect for box in boxes], limits)
        elapsed_total += time.perf_counter() - started

        occupied = set(record["occupied_slots"])
        straddled = set(record["straddle_slots"])
        condition = by_condition.setdefault(record["condition"], Counter())
        floor = by_floor.setdefault(record["floor_label"], Counter())
        for reading in readings:
            actual = reading.slot_code in occupied
            for counter in (overall, condition, floor):
                counter.add(reading.state, actual)
        for code in straddled:
            straddle_total += 1
            found = next(r for r in readings if r.slot_code == code)
            if found.straddling:
                straddle_hit += 1

    return {
        "suppress": suppress,
        "overall": overall,
        "by_condition": by_condition,
        "by_floor": by_floor,
        "straddle_total": straddle_total,
        "straddle_hit": straddle_hit,
        "images": len(truth["records"]),
        "ms_per_image": elapsed_total / len(truth["records"]) * 1000.0,
    }


def _row(name: str, counter: Counter) -> str:
    return (f"{name:<10}{counter.total:>6}{counter.tp:>6}{counter.fp:>6}"
            f"{counter.fn:>6}{counter.tn:>6}"
            f"{counter.accuracy() * 100:>9.1f}{counter.precision() * 100:>9.1f}"
            f"{counter.recall() * 100:>9.1f}{counter.f1() * 100:>8.1f}"
            f"{counter.false_positive_rate() * 100:>9.1f}")


def report(result: dict[str, object]) -> None:
    mode = "켬" if result["suppress"] else "끔"
    print(f"그림자 억제 {mode} · 이미지 {result['images']}장 · "
          f"장당 {result['ms_per_image']:.1f} ms")
    print()
    header = (f"{'구분':<9}{'대상':>6}{'TP':>6}{'FP':>6}{'FN':>6}{'TN':>6}"
              f"{'정확도':>8}{'정밀도':>8}{'재현율':>8}{'F1':>8}{'오탐률':>8}")
    print(header)
    print("-" * 92)
    for name in ("DAY", "NIGHT", "SHADOW"):
        if name in result["by_condition"]:
            print(_row(name, result["by_condition"][name]))
    print("-" * 92)
    for name in sorted(result["by_floor"]):
        print(_row(name, result["by_floor"][name]))
    print("-" * 92)
    print(_row("전체", result["overall"]))
    print()
    print(f"판정 보류(UNCERTAIN) {result['overall'].uncertain}건")
    print(f"선 침범 검출 {result['straddle_hit']}/{result['straddle_total']}건")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--suppress", action="store_true",
                        help="그림자 억제를 켜고 평가한다")
    report(run(parser.parse_args().suppress))
