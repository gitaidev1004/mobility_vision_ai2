"""번호 비교 판정의 4분류 혼동 행렬을 측정한다.

정확도 한 숫자는 이 업무에서 아무 쓸모가 없다. 틀리는 방향이 둘인데 무게가
전혀 다르기 때문이다.

  · 위험한 오류 : 실제로 다른 차인데 자동 통과(EXACT)시켰다. 남의 차를 내준다.
  · 불편한 오류 : 같은 차인데 막았다(MISMATCH). 고객을 기다리게 한다.

둘을 나누어 보고하지 않으면 임계값을 어느 쪽으로 움직여야 하는지 알 수 없다.

사용 예:
    python 03_recognition/evaluate_match.py --dir ../01_dataset/data/samples
"""

from __future__ import annotations

import argparse
import csv
from collections import Counter, defaultdict
from pathlib import Path

import cv2

import plate_match
from detector import EdgePlateDetector
from ocr_reader import TemplateOcrReader
from pipeline import RecognitionPipeline

VERDICTS = ["EXACT", "LIKELY", "MISMATCH", "UNREADABLE"]
TRUTH_LABEL = {
    "SAME": "같은 차",
    "DIFF_ONE_CHAR": "한 글자 다른 차",
    "DIFF_HANGUL": "용도 문자 다른 차",
    "DIFF_FULL": "전혀 다른 차",
}


def load_truth(folder: Path) -> list[dict[str, str]]:
    path = folder / "ground_truth.csv"
    with path.open(encoding="utf-8") as handle:
        return list(csv.DictReader(handle))


def evaluate(folder: Path, thresholds: plate_match.Thresholds):
    pipeline = RecognitionPipeline(EdgePlateDetector(), TemplateOcrReader(), thresholds)
    rows = []
    for item in load_truth(folder):
        image = cv2.imread(str(folder / item["file"]))
        result = pipeline.run(image, item["reserved_plate"], item["file"])
        rows.append({**item, **result.as_row(),
                     "read_correct": result.text == item["actual_plate"]})
    return rows


def print_matrix(rows: list[dict]) -> None:
    """정답(행) × 판정(열) 혼동 행렬을 찍는다."""
    table: dict[str, Counter] = defaultdict(Counter)
    for row in rows:
        table[row["truth"]][row["verdict"]] += 1

    print("┌ 정답 × 판정 혼동 행렬 ───────────────────────────────────────┐")
    print(f"{'정답':<20}" + "".join(f"{name:>12}" for name in VERDICTS) + f"{'합계':>8}")
    for truth in ("SAME", "DIFF_ONE_CHAR", "DIFF_HANGUL", "DIFF_FULL"):
        counts = table.get(truth)
        if not counts:
            continue
        total = sum(counts.values())
        print(f"{TRUTH_LABEL[truth]:<20}"
              + "".join(f"{counts.get(name, 0):>12}" for name in VERDICTS)
              + f"{total:>8}")
    print("└──────────────────────────────────────────────────────────────┘")


def print_errors(rows: list[dict]) -> None:
    """두 가지 오류를 따로 센다."""
    same = [row for row in rows if row["truth"] == "SAME"]
    diff = [row for row in rows if row["truth"] != "SAME"]

    auto_pass = [row for row in diff if row["verdict"] == "EXACT"]
    review = [row for row in diff if row["verdict"] == "LIKELY"]
    blocked = [row for row in same if row["verdict"] == "MISMATCH"]
    retake = [row for row in same if row["verdict"] == "UNREADABLE"]
    smooth = [row for row in same if row["verdict"] == "EXACT"]

    print()
    print("위험한 오류 — 다른 차를 사람 확인 없이 통과시킨 비율")
    print(f"  {len(auto_pass)}/{len(diff)} = {rate(len(auto_pass), len(diff))}")
    print("다른 차를 확인 요청으로 넘긴 비율(설계상 의도된 결과)")
    print(f"  {len(review)}/{len(diff)} = {rate(len(review), len(diff))}")
    print()
    print("불편한 오류 — 같은 차를 막은 비율")
    print(f"  {len(blocked)}/{len(same)} = {rate(len(blocked), len(same))}")
    print("같은 차에 재촬영을 요구한 비율")
    print(f"  {len(retake)}/{len(same)} = {rate(len(retake), len(same))}")
    print("같은 차를 그대로 통과시킨 비율(사람 손이 가지 않은 건)")
    print(f"  {len(smooth)}/{len(same)} = {rate(len(smooth), len(same))}")

    if blocked:
        print()
        print("막힌 같은 차 목록")
        for row in blocked:
            print(f"  {row['file']:<30} 예약 {row['reserved_plate']} "
                  f"인식 {row['recognized']}  {row['reason']}")


def print_conditions(rows: list[dict]) -> None:
    """촬영 조건별 문자 인식 정확도. 어떤 조건을 고쳐야 하는지 알려 준다."""
    table: dict[str, list[dict]] = defaultdict(list)
    for row in rows:
        table[row["condition"]].append(row)
    print()
    print(f"{'촬영 조건':<22}{'건수':>6}{'문자 정확':>10}{'평균 탐지':>10}"
          f"{'평균 인식':>10}{'평균 ms':>10}")
    for condition, items in table.items():
        correct = sum(1 for row in items if row["read_correct"])
        detect = sum(row["detectConfidence"] for row in items) / len(items)
        ocr = sum(row["ocrConfidence"] for row in items) / len(items)
        elapsed = sum(row["elapsedMs"] for row in items) / len(items)
        ratio = f"{correct}/{len(items)}"
        print(f"{condition:<22}{len(items):>6}{ratio:>10}"
              f"{detect:>10.3f}{ocr:>10.3f}{elapsed:>10.1f}")


def rate(part: int, total: int) -> str:
    return f"{(part / total * 100) if total else 0:.1f}%"


def main() -> None:
    parser = argparse.ArgumentParser(description="번호 비교 판정 평가")
    parser.add_argument("--dir", default="../01_dataset/data/samples")
    parser.add_argument("--ocr-auto", type=float, default=0.80)
    parser.add_argument("--detect-auto", type=float, default=0.70)
    parser.add_argument("--out", default="", help="건별 결과 CSV 저장 경로")
    args = parser.parse_args()

    thresholds = plate_match.Thresholds(detect_auto=args.detect_auto,
                                        ocr_auto=args.ocr_auto)
    folder = Path(args.dir)
    rows = evaluate(folder, thresholds)

    correct = sum(1 for row in rows if row["read_correct"])
    print(f"사진 {len(rows)}장 평가 "
          f"(자동 기준 탐지 {thresholds.detect_auto:.2f} / 인식 {thresholds.ocr_auto:.2f})")
    print(f"문자 인식 정확도 {correct}/{len(rows)} = {rate(correct, len(rows))}")
    print()
    print_matrix(rows)
    print_errors(rows)
    print_conditions(rows)

    if args.out:
        with Path(args.out).open("w", encoding="utf-8", newline="") as handle:
            writer = csv.DictWriter(handle, fieldnames=list(rows[0].keys()))
            writer.writeheader()
            writer.writerows(rows)
        print(f"\n건별 결과를 {args.out} 에 저장했다.")


if __name__ == "__main__":
    main()
