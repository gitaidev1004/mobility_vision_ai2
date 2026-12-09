"""IoA 와 IoU 중 어느 지표가 점유 판정에 맞는지 측정으로 고른다.

객체 탐지를 공부하면 겹침은 IoU 로 재는 것이라고 배운다. 그런데 주차면
점유는 "두 사각형이 같은 물체인가"를 묻는 문제가 아니라 "이 면이 가려졌는가"를
묻는 문제다. 질문이 다르면 지표도 달라야 한다.

차이가 가장 크게 벌어지는 곳은 카메라에서 먼 뱅크다. 원근 때문에 먼 주차면은
가까운 주차면의 4분의 1 넓이로 찍히는데, 차량 탐지 박스는 차체 전체를 감싸므로
면보다 훨씬 크다. 이때 IoU 의 분모(합집합)가 커져 값이 0.4 아래로 내려가고,
IoU 임계값을 낮추면 이번에는 옆 면까지 점유로 잡힌다.

이 스크립트는 같은 탐지 결과에 대해 두 지표를 모두 계산하고, 각 지표에서
가장 좋은 임계값을 찾아 최고 성능끼리 비교한다. 지표 하나를 미리 정해 두고
비교하면 임계값 탓인지 지표 탓인지 구분할 수 없기 때문이다.

    python compare_metric.py
"""

from __future__ import annotations

import json
import os

import cv2

import slot_layout as layout
from detect_vehicle import BlobDetectorConfig, BlobVehicleDetector
from geometry import ioa, iou, polygon_area

DATA = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "data")
# 가까운 뱅크(01~05)와 먼 뱅크(06~10)를 나눠 본다.
NEAR_BANK = set(range(1, layout.BANK_SLOTS + 1))


def collect() -> list[dict[str, object]]:
    """이미지 전체를 한 번 돌며 면마다 두 지표와 정답을 모은다."""
    with open(os.path.join(DATA, "truth.json"), encoding="utf-8") as handle:
        truth = json.load(handle)
    slots_by_zone = {zone.camera_id: zone.slots() for zone in layout.all_zones()}
    detector = BlobVehicleDetector(BlobDetectorConfig(suppress_shadow=True))
    backgrounds: dict[str, object] = {}

    samples: list[dict[str, object]] = []
    for record in truth["records"]:
        image = cv2.imread(os.path.join(DATA, "samples", "lot",
                                        record["image"]))
        if record["background"] not in backgrounds:
            backgrounds[record["background"]] = cv2.imread(os.path.join(
                DATA, "samples", "background", record["background"]))
        detector.set_background(backgrounds[record["background"]])
        boxes = [box.rect for box in detector.detect(image)]
        occupied = set(record["occupied_slots"])
        size_of = {vehicle["slot_code"]: vehicle["size"]
                   for vehicle in record["vehicles"]}
        for shape in slots_by_zone[record["camera_id"]]:
            number = int(shape.slot_code.split("-")[-1])
            samples.append({
                "slot_code": shape.slot_code,
                "bank": "near" if number in NEAR_BANK else "far",
                "size": size_of.get(shape.slot_code, "-"),
                "area": polygon_area(shape.polygon),
                "ioa": max((ioa(shape.polygon, box) for box in boxes),
                           default=0.0),
                "iou": max((iou(shape.polygon, box) for box in boxes),
                           default=0.0),
                "occupied": shape.slot_code in occupied,
            })
    return samples


def accuracy_at(samples: list[dict[str, object]], metric: str,
                threshold: float) -> tuple[float, int, int]:
    """임계값 하나로 잘랐을 때의 정확도와 오류 건수."""
    hit = false_positive = false_negative = 0
    for sample in samples:
        predicted = sample[metric] >= threshold
        if predicted == sample["occupied"]:
            hit += 1
        elif predicted:
            false_positive += 1
        else:
            false_negative += 1
    return hit / len(samples), false_positive, false_negative


def best_threshold(samples: list[dict[str, object]],
                   metric: str) -> tuple[float, float]:
    """0.05 간격으로 훑어 가장 정확한 임계값을 찾는다."""
    best = (0.0, 0.0)
    for step in range(1, 20):
        threshold = step * 0.05
        score, _, _ = accuracy_at(samples, metric, threshold)
        if score > best[1]:
            best = (threshold, score)
    return best


def report() -> None:
    samples = collect()
    near = [s for s in samples if s["bank"] == "near"]
    far = [s for s in samples if s["bank"] == "far"]
    print(f"판정 대상 {len(samples)}건 "
          f"(가까운 뱅크 {len(near)}건 · 먼 뱅크 {len(far)}건)")
    print(f"주차면 평균 넓이: 가까운 뱅크 "
          f"{sum(s['area'] for s in near) / len(near):,.0f} px² · "
          f"먼 뱅크 {sum(s['area'] for s in far) / len(far):,.0f} px²")
    print()

    print("점유 정답인 면에서 두 지표가 실제로 받는 값")
    print(f"{'구분':<10}{'IoA 평균':>10}{'IoA 최소':>10}"
          f"{'IoU 평균':>10}{'IoU 최소':>10}")
    print("-" * 50)
    for name, group in (("가까운 뱅크", near), ("먼 뱅크", far)):
        positives = [s for s in group if s["occupied"] and s["ioa"] > 0]
        print(f"{name:<9}"
              f"{sum(s['ioa'] for s in positives) / len(positives):>10.3f}"
              f"{min(s['ioa'] for s in positives):>10.3f}"
              f"{sum(s['iou'] for s in positives) / len(positives):>10.3f}"
              f"{min(s['iou'] for s in positives):>10.3f}")
    print()

    print("차종별로 두 지표가 받는 값 (점유 정답이고 탐지에 성공한 면만)")
    print(f"{'차종':<8}{'건수':>6}{'IoA 평균':>10}{'IoA 폭':>9}"
          f"{'IoU 평균':>10}{'IoU 폭':>9}")
    print("-" * 52)
    for size in ("경차", "승용", "SUV", "밴"):
        group = [s for s in samples
                 if s["size"] == size and s["occupied"] and s["ioa"] > 0.3]
        if not group:
            continue
        ioa_values = sorted(s["ioa"] for s in group)
        iou_values = sorted(s["iou"] for s in group)
        print(f"{size:<7}{len(group):>6}"
              f"{sum(ioa_values) / len(ioa_values):>10.3f}"
              f"{ioa_values[-1] - ioa_values[0]:>9.3f}"
              f"{sum(iou_values) / len(iou_values):>10.3f}"
              f"{iou_values[-1] - iou_values[0]:>9.3f}")
    print()

    print("임계값을 0.55 하나로 고정했을 때 (운영에서 실제로 쓰는 방식)")
    print(f"{'지표':<8}{'정확도':>10}{'오탐':>8}{'미탐':>8}")
    print("-" * 36)
    for metric in ("ioa", "iou"):
        score, false_positive, false_negative = accuracy_at(samples, metric, 0.55)
        print(f"{metric.upper():<8}{score * 100:>9.1f}%"
              f"{false_positive:>8}{false_negative:>8}")
    print()

    print("각 지표의 최적 임계값과 그때의 성능")
    print(f"{'지표':<8}{'최적 임계값':>12}{'정확도':>10}{'오탐':>8}{'미탐':>8}")
    print("-" * 48)
    for metric in ("ioa", "iou"):
        threshold, _ = best_threshold(samples, metric)
        score, false_positive, false_negative = accuracy_at(
            samples, metric, threshold)
        print(f"{metric.upper():<8}{threshold:>12.2f}{score * 100:>9.1f}%"
              f"{false_positive:>8}{false_negative:>8}")
    print()

    print("뱅크별로 나눠 본 최적 임계값 (하나로 고정할 수 있는가)")
    print(f"{'지표':<8}{'가까운 뱅크':>12}{'먼 뱅크':>12}{'차이':>10}")
    print("-" * 44)
    for metric in ("ioa", "iou"):
        near_threshold, _ = best_threshold(near, metric)
        far_threshold, _ = best_threshold(far, metric)
        print(f"{metric.upper():<8}{near_threshold:>12.2f}{far_threshold:>12.2f}"
              f"{abs(near_threshold - far_threshold):>10.2f}")


if __name__ == "__main__":
    report()
