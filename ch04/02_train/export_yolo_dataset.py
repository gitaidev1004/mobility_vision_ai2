"""합성 주차장 이미지를 YOLO 학습 형식으로 내보낸다.

4.3 (4)에서 COCO 기본 가중치를 그대로 쓰는 이유를 설명했다. car·bus·truck 은
이미 잘 잡히므로 주차장 차량 탐지에 추가 학습이 꼭 필요하지는 않다. 그런데도
이 스크립트를 두는 이유가 둘 있다.

첫째, 천장 바로 아래에서 내려다본 각도는 COCO 에 거의 없다. 차 지붕만 보이는
시점에서 기본 가중치의 신뢰도가 눈에 띄게 떨어진다. 둘째, 주차장에는 COCO 에
없는 것들(주차 유도등, 기둥 보호대)이 차로 오인되는 일이 있다.

라벨은 합성 때 이미 알고 있으므로 손으로 달 필요가 없다. 이것이 합성 데이터의
가장 큰 값어치다.

    python3 export_yolo_dataset.py
"""

from __future__ import annotations

import json
import os
import shutil
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "03_occupancy"))

import homography                                        # noqa: E402
import slot_layout as layout                             # noqa: E402

DATA = os.path.join(HERE, "..", "data")
OUT = os.path.join(DATA, "yolo")
# 학습·검증 분할은 **구역 단위**로 나눈다. 같은 구역의 이미지가 양쪽에
# 섞이면 배경이 같아 검증 점수가 부풀려진다.
VAL_ZONES = {"CAM-B2-C", "CAM-B3-B"}


def to_yolo_box(ground: list, coefficients: list[float],
                width: int, height: int) -> tuple[float, float, float, float]:
    """차량 바닥 네 점을 화면으로 옮겨 YOLO 형식 박스로 만든다.

    YOLO 라벨은 (중심 x, 중심 y, 폭, 높이)를 이미지 크기로 나눈 값이다.
    """
    screen = homography.project_polygon(coefficients,
                                        [(p[0], p[1]) for p in ground])
    xs = [point[0] for point in screen]
    ys = [point[1] for point in screen]
    x1, x2 = max(0.0, min(xs)), min(float(width), max(xs))
    y1, y2 = max(0.0, min(ys)), min(float(height), max(ys))
    return (((x1 + x2) / 2) / width, ((y1 + y2) / 2) / height,
            (x2 - x1) / width, (y2 - y1) / height)


def export() -> dict[str, int]:
    with open(os.path.join(DATA, "truth.json"), encoding="utf-8") as handle:
        truth = json.load(handle)
    zones = {zone.camera_id: zone for zone in layout.all_zones()}
    width, height = layout.IMAGE_SIZE

    counts = {"train": 0, "val": 0, "boxes": 0, "skipped": 0}
    for split in ("train", "val"):
        os.makedirs(os.path.join(OUT, "images", split), exist_ok=True)
        os.makedirs(os.path.join(OUT, "labels", split), exist_ok=True)

    for record in truth["records"]:
        split = "val" if record["camera_id"] in VAL_ZONES else "train"
        zone = zones[record["camera_id"]]
        lines = []
        for vehicle in record["vehicles"]:
            cx, cy, bw, bh = to_yolo_box(vehicle["ground"],
                                         zone.coefficients, width, height)
            # 화면 밖으로 거의 나간 차는 뺀다. 잘린 박스로 학습하면
            # 모델이 이미지 가장자리를 차로 보기 시작한다.
            if bw <= 0.01 or bh <= 0.01:
                counts["skipped"] += 1
                continue
            lines.append(f"0 {cx:.6f} {cy:.6f} {bw:.6f} {bh:.6f}")
            counts["boxes"] += 1

        stem = os.path.splitext(record["image"])[0]
        shutil.copy(
            os.path.join(DATA, "samples", "lot", record["image"]),
            os.path.join(OUT, "images", split, record["image"]))
        with open(os.path.join(OUT, "labels", split, stem + ".txt"),
                  "w", encoding="utf-8") as handle:
            handle.write("\n".join(lines) + ("\n" if lines else ""))
        counts[split] += 1

    with open(os.path.join(OUT, "parking.yaml"), "w", encoding="utf-8") as handle:
        handle.write(
            "# 주차장 차량 탐지 데이터셋\n"
            f"path: {os.path.abspath(OUT)}\n"
            "train: images/train\n"
            "val: images/val\n"
            "names:\n"
            "  0: vehicle\n")
    return counts


if __name__ == "__main__":
    result = export()
    print(f"학습 {result['train']}장 · 검증 {result['val']}장 "
          f"(구역 단위 분할)")
    print(f"라벨 상자 {result['boxes']}개 · 제외 {result['skipped']}개")
    print(f"데이터셋 정의: {os.path.join(OUT, 'parking.yaml')}")
