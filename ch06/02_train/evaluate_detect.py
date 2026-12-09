"""탐지기 성능 비교.

학습한 YOLO 가 없더라도 에지 탐지기만으로 돌아간다. 두 탐지기를 같은 자료에
돌려 재현율과 평균 신뢰도를 견준다. 탐지 단계의 성능이 떨어지면 뒤의 모든
단계가 의미가 없으므로, 번호 비교 평가보다 먼저 확인한다.

사용 예:
    python 02_train/evaluate_detect.py --dir ../01_dataset/data/samples
"""

from __future__ import annotations

import argparse
import csv
import sys
from collections import defaultdict
from pathlib import Path

import cv2

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "03_recognition"))

from detector import EdgePlateDetector  # noqa: E402

# 합성기가 번호판을 놓는 자리. 탐지 상자가 이 영역과 충분히 겹치면 맞은 것으로 본다.
TRUTH_BOX = (170, 330, 380, 92)


def iou(box: tuple[int, int, int, int], other: tuple[int, int, int, int]) -> float:
    ax, ay, aw, ah = box
    bx, by, bw, bh = other
    x0, y0 = max(ax, bx), max(ay, by)
    x1, y1 = min(ax + aw, bx + bw), min(ay + ah, by + bh)
    if x1 <= x0 or y1 <= y0:
        return 0.0
    overlap = (x1 - x0) * (y1 - y0)
    return overlap / float(aw * ah + bw * bh - overlap)


def count_top1(rows, folder: Path, retr_mode: int, use_text_score: bool) -> int:
    """윤곽 검색 방식과 글자 점수 유무를 바꿔 가며 번호판 적중 수를 센다.

    두 수정이 각각 얼마나 기여했는지는 따로 재야 알 수 있다. 한꺼번에 고치고
    좋아졌다고 말하면, 둘 중 하나가 사실은 아무 일도 하지 않았을 수 있다.
    """
    import detector as module

    original_retr = module.RETR_MODE
    original_weight = module.TEXT_WEIGHT
    module.RETR_MODE = retr_mode
    module.TEXT_WEIGHT = 0.40 if use_text_score else 0.0
    try:
        edge = module.EdgePlateDetector()
        hit = 0
        for row in rows:
            image = cv2.imread(str(folder / row["file"]))
            found = edge.detect(image)
            if found and iou(found[0].box, TRUTH_BOX) >= 0.4:
                hit += 1
        return hit
    finally:
        module.RETR_MODE = original_retr
        module.TEXT_WEIGHT = original_weight


def main() -> None:
    parser = argparse.ArgumentParser(description="탐지기 평가")
    parser.add_argument("--dir", default="../01_dataset/data/samples")
    parser.add_argument("--iou", type=float, default=0.4)
    parser.add_argument("--ablation", action="store_true",
                        help="두 수정의 효과를 따로 측정해 함께 출력한다")
    args = parser.parse_args()

    folder = Path(args.dir)
    with (folder / "ground_truth.csv").open(encoding="utf-8") as handle:
        rows = list(csv.DictReader(handle))

    if args.ablation:
        for label, mode, text_score in (
                ("RETR_EXTERNAL · 글자 점수 없음", cv2.RETR_EXTERNAL, False),
                ("RETR_LIST     · 글자 점수 없음", cv2.RETR_LIST, False),
                ("RETR_LIST     · 글자 점수 있음", cv2.RETR_LIST, True)):
            hit = count_top1(rows, folder, mode, text_score)
            print(f"{label}   번호판 1순위 {hit:2d}/{len(rows)}")
        print()

    detector = EdgePlateDetector()
    stats: dict[str, list] = defaultdict(list)
    hit = 0
    for row in rows:
        image = cv2.imread(str(folder / row["file"]))
        found = detector.detect(image)
        top = found[0] if found else None
        score = iou(top.box, TRUTH_BOX) if top else 0.0
        # 기울어진 사진은 정답 상자와 겹침이 줄어드는 것이 정상이다.
        good = score >= args.iou
        hit += good
        stats[row["condition"]].append((good, top.confidence if top else 0.0, score))

    print(f"사진 {len(rows)}장 · 탐지기 edge · IoU 기준 {args.iou}")
    print(f"{'촬영 조건':<22}{'건수':>6}{'적중':>8}{'평균 IoU':>10}{'평균 신뢰도':>12}")
    for condition, items in stats.items():
        good = sum(1 for item in items if item[0])
        mean_iou = sum(item[2] for item in items) / len(items)
        mean_conf = sum(item[1] for item in items) / len(items)
        print(f"{condition:<22}{len(items):>6}{f'{good}/{len(items)}':>8}"
              f"{mean_iou:>10.3f}{mean_conf:>12.3f}")
    print(f"전체 적중 {hit}/{len(rows)} = {hit / len(rows) * 100:.1f}%")


if __name__ == "__main__":
    main()
