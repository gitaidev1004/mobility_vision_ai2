"""점유 임계값과 히스테리시스 프레임 수를 실제 데이터로 고른다.

임계값은 취향이 아니라 측정으로 정한다. 이 스크립트는 두 가지를 잰다.

1. `occupied_ioa` 를 0.30 에서 0.80 까지 옮기며 정확도·오탐·미탐이 어떻게
   맞바뀌는지 본다. 잔여 공간 안내에서는 미탐(찬 면을 비었다고 안내)이 훨씬
   큰 불만이므로, 정확도가 같다면 미탐이 적은 쪽을 고른다.
2. 같은 주차면을 연속 프레임으로 관찰할 때 확정 상태가 몇 번 뒤집히는지
   센다. 히스테리시스 프레임 수를 1에서 5까지 올리며 깜박임이 얼마나 줄고
   반영 지연이 얼마나 늘어나는지 함께 본다.

    python tune_threshold.py
"""

from __future__ import annotations

import json
import os
import random

import cv2

import slot_layout as layout
from detect_vehicle import BlobDetectorConfig, BlobVehicleDetector
from occupancy import (HysteresisTracker, OccupancyThresholds, SlotState,
                       evaluate_scan)

DATA = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "data")
FRAMES = 24          # 한 주차면을 48초(2초 간격) 관찰한다
CHANGE_AT = 12       # 이 프레임에서 실제로 차가 들어온다


def sweep() -> None:
    """occupied_ioa 를 옮기며 성능 변화를 본다."""
    with open(os.path.join(DATA, "truth.json"), encoding="utf-8") as handle:
        truth = json.load(handle)
    slots_by_zone = {zone.camera_id: zone.slots() for zone in layout.all_zones()}
    detector = BlobVehicleDetector(BlobDetectorConfig(suppress_shadow=True))
    backgrounds: dict[str, object] = {}

    # 탐지는 한 번만 돌리고 임계값만 바꿔 가며 다시 판정한다.
    cached: list[tuple[list, list, set]] = []
    for record in truth["records"]:
        image = cv2.imread(os.path.join(DATA, "samples", "lot",
                                        record["image"]))
        if record["background"] not in backgrounds:
            backgrounds[record["background"]] = cv2.imread(os.path.join(
                DATA, "samples", "background", record["background"]))
        detector.set_background(backgrounds[record["background"]])
        boxes = [box.rect for box in detector.detect(image)]
        cached.append((slots_by_zone[record["camera_id"]], boxes,
                       set(record["occupied_slots"])))

    print("occupied_ioa 임계값에 따른 면 단위 성능 (free_ioa 는 0.20 고정)")
    print(f"{'임계값':>8}{'정확도':>10}{'오탐':>8}{'미탐':>8}{'보류':>8}")
    print("-" * 44)
    for step in range(6, 17):
        threshold = step * 0.05
        limits = OccupancyThresholds(occupied_ioa=threshold, free_ioa=0.20)
        hit = false_positive = false_negative = uncertain = 0
        for shapes, boxes, occupied in cached:
            for reading in evaluate_scan(shapes, boxes, limits):
                actual = reading.slot_code in occupied
                if reading.state is SlotState.UNCERTAIN:
                    uncertain += 1
                    predicted = False
                else:
                    predicted = reading.state is SlotState.OCCUPIED
                if predicted == actual:
                    hit += 1
                elif predicted:
                    false_positive += 1
                else:
                    false_negative += 1
        total = hit + false_positive + false_negative
        mark = "  ←" if abs(threshold - 0.55) < 1e-9 else ""
        print(f"{threshold:>8.2f}{hit / total * 100:>9.1f}%"
              f"{false_positive:>8}{false_negative:>8}{uncertain:>8}{mark}")


def flicker() -> None:
    """히스테리시스 프레임 수와 깜박임·지연의 맞바꿈을 본다.

    실제 프레임 열 대신, 측정으로 얻은 IoA 분포에 교란을 섞어 연속 관찰을
    흉내 낸다. 교란은 보행자가 빈 면을 가로지르거나 지나가는 차의 그림자가
    면에 드리우는 상황이며, 한 프레임 동안만 IoA 를 크게 올린다. 그림자
    조건 96장에서 빈 면이 한 프레임이라도 0.55 를 넘긴 비율이 약 14% 였으므로
    그 값을 교란 확률로 쓴다.
    """
    rng = random.Random(20260415)
    slots = 40
    disturb_rate = 0.14
    print()
    print("연속 프레임 관찰에서 확정 상태가 뒤집힌 횟수 "
          f"(주차면 {slots}면 × {FRAMES}프레임)")
    print(f"{'프레임 수':>10}{'상태 변경':>10}{'헛변경':>8}{'반영 지연':>10}")
    print("-" * 40)

    for frames in range(1, 6):
        limits = OccupancyThresholds(confirm_frames=frames)
        tracker = HysteresisTracker(thresholds=limits)
        spurious = 0
        delays: list[int] = []
        for slot in range(slots):
            code = f"S{slot:03d}"
            settled = -1
            for frame in range(FRAMES):
                base = 0.88 if frame >= CHANGE_AT else 0.04
                value = base + rng.gauss(0.0, 0.06)
                if frame < CHANGE_AT and rng.random() < disturb_rate:
                    value += rng.uniform(0.48, 0.86)   # 보행자·그림자 통과
                value = max(0.0, min(1.0, value))
                state = (SlotState.OCCUPIED if value >= limits.occupied_ioa
                         else SlotState.FREE if value <= limits.free_ioa
                         else SlotState.UNCERTAIN)
                from occupancy import OccupancyReading
                confirmed = tracker.feed([OccupancyReading(code, state,
                                                           value, value)])
                if frame < CHANGE_AT and confirmed[code] is SlotState.OCCUPIED:
                    spurious += 1
                if (frame >= CHANGE_AT and settled < 0
                        and confirmed[code] is SlotState.OCCUPIED):
                    settled = frame - CHANGE_AT
            delays.append(settled if settled >= 0 else FRAMES - CHANGE_AT)
        average = sum(delays) / len(delays)
        mark = "  ←" if frames == 3 else ""
        print(f"{frames:>10}{tracker.change_count():>10}{spurious:>8}"
              f"{average * 2:>9.1f}초{mark}")


if __name__ == "__main__":
    sweep()
    flicker()
