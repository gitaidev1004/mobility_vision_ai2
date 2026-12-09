"""합성 이미지를 YOLO 학습 형식으로 바꾼다.

01_dataset 이 만든 사진에는 번호판 위치가 적혀 있지 않다. 사람이
라벨링 도구로 네모를 치는 대신, 여기서는 대체 탐지기가 찾아 준
상자를 1차 라벨로 삼고 사람은 틀린 것만 고친다. 라벨링 시간을
줄이는 현장의 상투적인 수법이고, 실제로 가장 먼저 시도해 볼 만하다.

주의할 점은 하나다. 대체 탐지기가 틀린 상자를 그대로 학습시키면
모델이 그 실수를 외운다. confidence 가 낮은 건은 라벨 후보에서
빼고 review/ 로 모아 사람이 보게 한다.

사용 예:
    python 02_train/make_dataset.py --src data/samples --out data/yolo
"""

from __future__ import annotations

import argparse
import json
import random
import shutil
import sys
from pathlib import Path

import cv2

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "03_recognition"))

from detect_plate import EdgePlateDetector  # noqa: E402

REVIEW_FLOOR = 0.70


def to_yolo_line(box, width: int, height: int) -> str:
    """픽셀 좌표를 YOLO 의 정규화 중심 좌표 형식으로 바꾼다."""
    cx = (box.x1 + box.x2) / 2 / width
    cy = (box.y1 + box.y2) / 2 / height
    bw = box.width / width
    bh = box.height / height
    return f"0 {cx:.6f} {cy:.6f} {bw:.6f} {bh:.6f}"


def main() -> int:
    parser = argparse.ArgumentParser(description="YOLO 학습 데이터셋 구성")
    parser.add_argument("--src", default="data/samples")
    parser.add_argument("--out", default="data/yolo")
    parser.add_argument("--val-ratio", type=float, default=0.25)
    parser.add_argument("--seed", type=int, default=20260301)
    args = parser.parse_args()

    source = Path(args.src)
    target = Path(args.out)
    for split in ("train", "val"):
        (target / "images" / split).mkdir(parents=True, exist_ok=True)
        (target / "labels" / split).mkdir(parents=True, exist_ok=True)
    (target / "review").mkdir(parents=True, exist_ok=True)

    items = json.loads((source / "manifest.json").read_text(encoding="utf-8"))["items"]
    rng = random.Random(args.seed)
    detector = EdgePlateDetector()
    counts = {"train": 0, "val": 0, "review": 0}

    for item in items:
        path = source / item["file"]
        image = cv2.imread(str(path), cv2.IMREAD_COLOR)
        boxes = detector.detect(image)
        if not boxes or boxes[0].confidence < REVIEW_FLOOR:
            shutil.copy(path, target / "review" / item["file"])
            counts["review"] += 1
            continue

        split = "val" if rng.random() < args.val_ratio else "train"
        shutil.copy(path, target / "images" / split / item["file"])
        label = target / "labels" / split / (path.stem + ".txt")
        label.write_text(
            to_yolo_line(boxes[0], image.shape[1], image.shape[0]) + "\n",
            encoding="utf-8")
        counts[split] += 1

    yaml = target / "data.yaml"
    yaml.write_text(
        f"path: {target.resolve()}\n"
        "train: images/train\n"
        "val: images/val\n"
        "nc: 1\n"
        "names: [plate]\n", encoding="utf-8")

    print(f"학습 {counts['train']}장 · 검증 {counts['val']}장 · "
          f"검토 필요 {counts['review']}장")
    print(f"데이터 설정 파일: {yaml}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
