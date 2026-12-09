"""생성한 이미지를 YOLO 학습 형식으로 나누는 스크립트.

Ultralytics 는 images/ 와 labels/ 가 같은 이름으로 짝을 이루고, train 과 val
디렉터리가 나뉘어 있기를 기대한다. 이 스크립트는 그 배치를 만들고 dataset.yaml
까지 함께 써 준다.

나누기에서 조심할 점이 하나 있다. 파일 이름 순서대로 앞 80%를 학습, 뒤 20%를
검증으로 자르면 안 된다. 이 데이터셋은 조건이 day → night → backlight → tilt
순서로 돌아가며 붙으므로, 단순히 자르면 검증 집합에 특정 조건만 몰린다. 조건
안에서 따로 섞어 나눠야 학습과 검증의 조건 분포가 같아진다.

사용 예:
    python 01_dataset/make_dataset.py --src data/dataset --out data/yolo
"""

from __future__ import annotations

import argparse
import json
import random
import shutil
from collections import defaultdict
from pathlib import Path


def split_by_condition(records: list[dict], val_ratio: float,
                       seed: int) -> tuple[list[dict], list[dict]]:
    """조건별로 따로 섞어 학습·검증으로 나눈다(층화 추출)."""
    grouped: dict[str, list[dict]] = defaultdict(list)
    for record in records:
        grouped[record["condition"]].append(record)

    rng = random.Random(seed)
    train: list[dict] = []
    val: list[dict] = []
    for condition in sorted(grouped):
        items = grouped[condition][:]
        rng.shuffle(items)
        cut = int(round(len(items) * val_ratio))
        val.extend(items[:cut])
        train.extend(items[cut:])
    return train, val


def copy_split(records: list[dict], src: Path, out: Path, name: str) -> None:
    """한쪽 집합의 이미지와 라벨을 복사한다."""
    image_dir = out / "images" / name
    label_dir = out / "labels" / name
    image_dir.mkdir(parents=True, exist_ok=True)
    label_dir.mkdir(parents=True, exist_ok=True)
    for record in records:
        stem = Path(record["file_name"]).stem
        shutil.copy2(src / "images" / record["file_name"],
                     image_dir / record["file_name"])
        shutil.copy2(src / "labels" / f"{stem}.txt", label_dir / f"{stem}.txt")


def write_yaml(out: Path) -> Path:
    """Ultralytics 가 읽는 데이터셋 정의 파일을 쓴다."""
    path = out / "dataset.yaml"
    path.write_text(
        "# 번호판 탐지 데이터셋 정의 (2장)\n"
        f"path: {out.resolve()}\n"
        "train: images/train\n"
        "val: images/val\n"
        "\n"
        "# 클래스는 번호판 하나뿐이다. 차량까지 함께 학습시키면 클래스가\n"
        "# 늘어나는 만큼 번호판 쪽 정확도가 떨어진다. 차량 탐지는 사전 학습된\n"
        "# YOLO11 기본 모델을 그대로 쓰고, 여기서는 번호판만 학습한다.\n"
        "nc: 1\n"
        "names:\n"
        "  0: plate\n",
        encoding="utf-8")
    return path


def main() -> int:
    parser = argparse.ArgumentParser(description="YOLO 학습용 데이터셋 구성")
    parser.add_argument("--src", default="data/dataset")
    parser.add_argument("--out", default="data/yolo")
    parser.add_argument("--val-ratio", type=float, default=0.2)
    parser.add_argument("--seed", type=int, default=20260211)
    args = parser.parse_args()

    src = Path(args.src)
    out = Path(args.out)
    records = json.loads(
        (src / "ground_truth.json").read_text(encoding="utf-8"))["records"]

    train, val = split_by_condition(records, args.val_ratio, args.seed)
    copy_split(train, src, out, "train")
    copy_split(val, src, out, "val")
    yaml_path = write_yaml(out)

    print(f"학습 {len(train)}장 · 검증 {len(val)}장")
    counts: dict[str, list[int]] = defaultdict(lambda: [0, 0])
    for record in train:
        counts[record["condition"]][0] += 1
    for record in val:
        counts[record["condition"]][1] += 1
    print(f"{'조건':<12}{'학습':>6}{'검증':>6}")
    for condition in sorted(counts):
        train_count, val_count = counts[condition]
        print(f"{condition:<12}{train_count:>6}{val_count:>6}")
    print(f"정의 파일 : {yaml_path}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
