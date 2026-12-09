"""데이터셋이 학습에 쓸 수 있는 상태인지 검사하는 스크립트.

학습을 돌려 놓고 몇 시간 뒤에 라벨이 비어 있었다는 것을 알게 되는 일은
흔하다. 학습 전에 아래를 확인한다.

1. 이미지와 라벨이 1:1 로 짝을 이루는가
2. 라벨의 좌표가 0~1 범위를 벗어나지 않는가
3. 상자가 지나치게 작거나(학습에 방해) 지나치게 크지(장면 전체) 않은가
4. 정답 파일의 번호판 문자열이 표준 형식을 지키는가

사용 예:
    python 01_dataset/check_dataset.py --dataset data/dataset
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

PLATE_PATTERN = re.compile(r"^\d{2,3}[가-힣]\d{4}$")

MIN_AREA = 0.0008      # 장면 면적 대비 최소 상자 넓이
MAX_AREA = 0.25        # 이보다 크면 번호판이 아니라 장면을 가리킨 것이다


def check_labels(dataset: Path) -> list[str]:
    """라벨 파일을 한 줄씩 검사해 문제 목록을 돌려준다."""
    problems: list[str] = []
    image_dir = dataset / "images"
    label_dir = dataset / "labels"

    images = sorted(p.stem for p in image_dir.glob("*.jpg"))
    labels = sorted(p.stem for p in label_dir.glob("*.txt"))

    for stem in set(images) - set(labels):
        problems.append(f"{stem}: 라벨 파일이 없다")
    for stem in set(labels) - set(images):
        problems.append(f"{stem}: 이미지 파일이 없다")

    for stem in sorted(set(images) & set(labels)):
        text = (label_dir / f"{stem}.txt").read_text(encoding="utf-8").strip()
        if not text:
            problems.append(f"{stem}: 라벨이 비어 있다")
            continue
        for line_no, line in enumerate(text.splitlines(), start=1):
            parts = line.split()
            if len(parts) != 5:
                problems.append(f"{stem}:{line_no}: 항목이 5개가 아니다")
                continue
            try:
                values = [float(value) for value in parts[1:]]
            except ValueError:
                problems.append(f"{stem}:{line_no}: 숫자가 아닌 값이 있다")
                continue
            if any(not 0.0 <= value <= 1.0 for value in values):
                problems.append(f"{stem}:{line_no}: 좌표가 0~1 범위를 벗어난다")
                continue
            area = values[2] * values[3]
            if area < MIN_AREA:
                problems.append(f"{stem}:{line_no}: 상자가 너무 작다({area:.5f})")
            elif area > MAX_AREA:
                problems.append(f"{stem}:{line_no}: 상자가 너무 크다({area:.5f})")
    return problems


def check_truth(dataset: Path) -> list[str]:
    """정답 파일의 차량번호가 표준 형식인지 확인한다."""
    path = dataset / "ground_truth.json"
    if not path.exists():
        return ["ground_truth.json 이 없다"]
    records = json.loads(path.read_text(encoding="utf-8"))["records"]
    return [f"{record['file_name']}: 번호 형식 위반 "
            f"({record['plate_number']})"
            for record in records
            if not PLATE_PATTERN.match(record["plate_number"])]


def main() -> int:
    parser = argparse.ArgumentParser(description="데이터셋 점검")
    parser.add_argument("--dataset", default="data/dataset")
    args = parser.parse_args()

    dataset = Path(args.dataset)
    problems = check_labels(dataset) + check_truth(dataset)

    images = len(list((dataset / "images").glob("*.jpg")))
    labels = len(list((dataset / "labels").glob("*.txt")))
    print(f"이미지 {images}장 · 라벨 {labels}개")

    if problems:
        print(f"\n문제 {len(problems)}건")
        for problem in problems[:20]:
            print(f"  - {problem}")
        if len(problems) > 20:
            print(f"  ... 외 {len(problems) - 20}건")
        return 1

    print("문제 없음. 학습에 사용할 수 있다.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
