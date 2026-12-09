"""합성 이미지와 촬영 계획표로 YOLO 학습용 데이터셋을 만든다.

라벨은 번호판 한 칸뿐이다. 번호판 위치는 합성할 때 우리가 정했으므로
정확히 알고 있다. 실제 데이터로 넘어가면 이 자리에 라벨링 도구의 출력이
들어온다. 폴더 구조만 같으면 학습 코드는 바뀌지 않는다.

사용 예:
    python 02_train/prepare_yolo_dataset.py --src ../01_dataset/data/samples --out ../data/yolo
"""

from __future__ import annotations

import argparse
import csv
import random
import shutil
from pathlib import Path

# 합성기(sample_maker.py)가 번호판을 붙이는 위치. 이미지 크기 720x540 기준이다.
SCENE_W, SCENE_H = 720, 540
PLATE_W, PLATE_H = 380, 92
PLATE_TOP = 330


def yolo_label() -> str:
    """번호판 한 칸의 YOLO 라벨(class cx cy w h, 0~1 정규화)을 만든다."""
    center_x = (SCENE_W / 2) / SCENE_W
    center_y = (PLATE_TOP + PLATE_H / 2) / SCENE_H
    width = PLATE_W / SCENE_W
    height = PLATE_H / SCENE_H
    return f"0 {center_x:.6f} {center_y:.6f} {width:.6f} {height:.6f}"


def split(items: list[str], seed: int) -> dict[str, list[str]]:
    """7:2:1 로 나눈다. 같은 차량의 사진이 학습과 검증에 흩어지지 않게 섞는다."""
    shuffled = list(items)
    random.Random(seed).shuffle(shuffled)
    train_end = int(len(shuffled) * 0.7)
    val_end = int(len(shuffled) * 0.9)
    return {"train": shuffled[:train_end],
            "val": shuffled[train_end:val_end],
            "test": shuffled[val_end:]}


def main() -> None:
    parser = argparse.ArgumentParser(description="YOLO 데이터셋 준비")
    parser.add_argument("--src", default="../01_dataset/data/samples")
    parser.add_argument("--out", default="../data/yolo")
    parser.add_argument("--seed", type=int, default=20260314)
    args = parser.parse_args()

    source = Path(args.src)
    with (source / "ground_truth.csv").open(encoding="utf-8") as handle:
        files = [row["file"] for row in csv.DictReader(handle)]

    out = Path(args.out)
    groups = split(files, args.seed)
    for name, members in groups.items():
        (out / "images" / name).mkdir(parents=True, exist_ok=True)
        (out / "labels" / name).mkdir(parents=True, exist_ok=True)
        for file_name in members:
            shutil.copy2(source / file_name, out / "images" / name / file_name)
            label_path = (out / "labels" / name / file_name).with_suffix(".txt")
            label_path.write_text(yolo_label() + "\n", encoding="utf-8")
        print(f"{name:<6} {len(members):>3}장")
    print(f"데이터셋을 {out} 에 만들었다. 설정 파일은 02_train/config/plate.yaml 이다.")


if __name__ == "__main__":
    main()
