"""데이터셋의 상자 크기 분포를 집계하는 스크립트.

학습을 시작하기 전에 '우리가 찾으려는 물체가 얼마나 작은가'를 알아야 한다.
번호판은 장면 면적의 1% 안팎을 차지하는 작은 물체라서, 입력 해상도를 낮추면
글자가 사라지기 전에 상자 자체가 사라진다. 이 집계가 2.3 절 (4) 에서 학습
해상도를 640 으로 정하는 근거가 된다.

사용 예:
    python 01_dataset/label_stats.py --dataset data/dataset
"""

from __future__ import annotations

import argparse
import json
from collections import defaultdict
from pathlib import Path


def percentile(values: list[float], ratio: float) -> float:
    """정렬된 값에서 백분위수를 구한다(외부 라이브러리 없이)."""
    if not values:
        return 0.0
    ordered = sorted(values)
    index = min(len(ordered) - 1, max(0, int(round((len(ordered) - 1) * ratio))))
    return ordered[index]


def main() -> int:
    parser = argparse.ArgumentParser(description="라벨 통계")
    parser.add_argument("--dataset", default="data/dataset")
    args = parser.parse_args()

    data = json.loads((Path(args.dataset) / "ground_truth.json")
                      .read_text(encoding="utf-8"))
    scene_w, scene_h = data["image_size"]
    scene_area = scene_w * scene_h

    widths: dict[str, list[float]] = defaultdict(list)
    heights: dict[str, list[float]] = defaultdict(list)
    areas: dict[str, list[float]] = defaultdict(list)
    ratios: list[float] = []

    for record in data["records"]:
        x1, y1, x2, y2 = record["box"]
        width, height = x2 - x1, y2 - y1
        condition = record["condition"]
        widths[condition].append(width)
        heights[condition].append(height)
        areas[condition].append(width * height / scene_area * 100.0)
        if height:
            ratios.append(width / height)

    print(f"장면 크기 : {scene_w}x{scene_h}")
    print(f"{'조건':<12}{'장수':>5}{'평균폭':>8}{'평균높이':>9}"
          f"{'면적비%':>9}{'최소면적비%':>12}")
    print("-" * 56)
    for condition in sorted(widths):
        count = len(widths[condition])
        print(f"{condition:<12}{count:>5}"
              f"{sum(widths[condition]) / count:>8.1f}"
              f"{sum(heights[condition]) / count:>9.1f}"
              f"{sum(areas[condition]) / count:>9.3f}"
              f"{min(areas[condition]):>12.3f}")

    every = [value for values in areas.values() for value in values]
    print("-" * 56)
    print(f"전체 면적비  평균 {sum(every) / len(every):.3f}%  "
          f"5백분위 {percentile(every, 0.05):.3f}%  "
          f"95백분위 {percentile(every, 0.95):.3f}%")
    print(f"가로세로 비율 평균 {sum(ratios) / len(ratios):.2f}  "
          f"최소 {min(ratios):.2f}  최대 {max(ratios):.2f}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
