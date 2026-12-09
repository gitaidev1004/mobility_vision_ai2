"""학습한 탐지 모델과 대체 탐지기를 같은 자료로 견준다.

모델을 새로 만들면 '좋아졌다'는 느낌만 남고 숫자가 남지 않는다.
이 스크립트는 같은 검증 묶음에 두 탐지기를 차례로 돌려 IoU 0.5
기준 재현율과 한 장당 처리 시간을 나란히 찍는다. 대체 탐지기보다
못한 모델은 올리지 않는다는 기준선을 숫자로 만든다.

사용 예:
    python 02_train/eval_model.py --weights models/plate_yolo.pt
"""

from __future__ import annotations

import argparse
import sys
import time
from pathlib import Path

import cv2

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "03_recognition"))

from detect_plate import Detection, EdgePlateDetector, YoloPlateDetector  # noqa: E402


def iou(left: Detection, right: tuple[int, int, int, int]) -> float:
    """두 상자가 겹치는 정도를 0~1 로 돌려준다."""
    x1 = max(left.x1, right[0])
    y1 = max(left.y1, right[1])
    x2 = min(left.x2, right[2])
    y2 = min(left.y2, right[3])
    overlap = max(0, x2 - x1) * max(0, y2 - y1)
    if overlap == 0:
        return 0.0
    other = (right[2] - right[0]) * (right[3] - right[1])
    return overlap / float(left.area + other - overlap)


def load_truth(label_path: Path, width: int, height: int):
    """YOLO 라벨 한 줄을 픽셀 좌표 상자로 되돌린다."""
    boxes = []
    for line in label_path.read_text(encoding="utf-8").splitlines():
        parts = line.split()
        if len(parts) != 5:
            continue
        cx, cy, bw, bh = (float(v) for v in parts[1:])
        boxes.append((int((cx - bw / 2) * width), int((cy - bh / 2) * height),
                      int((cx + bw / 2) * width), int((cy + bh / 2) * height)))
    return boxes


def run(detector, images, labels, threshold: float) -> tuple[int, int, float]:
    hit = 0
    elapsed = 0.0
    for image_path in images:
        image = cv2.imread(str(image_path), cv2.IMREAD_COLOR)
        truth = load_truth(labels / (image_path.stem + ".txt"),
                           image.shape[1], image.shape[0])
        started = time.perf_counter()
        found = detector.detect(image)
        elapsed += (time.perf_counter() - started) * 1000
        if found and truth and iou(found[0], truth[0]) >= threshold:
            hit += 1
    return hit, len(images), elapsed / max(1, len(images))


def main() -> int:
    parser = argparse.ArgumentParser(description="탐지기 성능 비교")
    parser.add_argument("--data", default="data/yolo")
    parser.add_argument("--weights", default="models/plate_yolo.pt")
    parser.add_argument("--iou", type=float, default=0.5)
    args = parser.parse_args()

    root = Path(args.data)
    images = sorted((root / "images" / "val").glob("*.jpg"))
    labels = root / "labels" / "val"
    if not images:
        print(f"검증 이미지가 없다: {root / 'images' / 'val'}")
        return 1

    print(f"검증 {len(images)}장, IoU 기준 {args.iou}")
    print(f"{'탐지기':<22}{'재현율':>12}{'ms/장':>10}")
    print("-" * 44)

    hit, total, speed = run(EdgePlateDetector(), images, labels, args.iou)
    print(f"{'EdgePlateDetector':<22}{hit}/{total} ({100 * hit / total:4.1f}%)"
          f"{speed:>9.1f}")

    if Path(args.weights).exists():
        hit, total, speed = run(YoloPlateDetector(args.weights),
                                images, labels, args.iou)
        print(f"{'YoloPlateDetector':<22}{hit}/{total} ({100 * hit / total:4.1f}%)"
              f"{speed:>9.1f}")
    else:
        print(f"{'YoloPlateDetector':<22}{'가중치 없음':>12}{'-':>10}")
    print("-" * 44)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
