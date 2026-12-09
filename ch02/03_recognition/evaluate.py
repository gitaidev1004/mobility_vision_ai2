"""조건별 인식 성능을 측정하는 평가 스크립트.

평가가 없으면 "좋아진 것 같다"는 느낌만 남는다. 이 스크립트는 정답이 붙은
데이터셋을 끝까지 돌려 네 가지 수치를 뽑는다.

- 재현율(recall)   : 정답 번호판 중 IoU 0.5 이상으로 찾아낸 비율
- 정밀도(precision): 탐지한 사각형 중 정답과 맞은 비율
- 완전일치율       : 차량번호 7자를 한 글자도 틀리지 않고 읽은 비율
- 평균 추론 시간   : 한 장을 처리하는 데 걸린 시간(밀리초)

재현율과 정밀도를 같이 보는 이유는, 둘이 서로 반대로 움직이기 때문이다.
탐지 후보를 많이 내놓으면 재현율은 오르지만 정밀도는 떨어진다. 차단기를
여는 시스템에서는 '못 찾는 것'보다 '엉뚱한 것을 번호판이라 우기는 것'이 더
위험하므로, 두 값을 함께 놓고 판단해야 한다.

사용 예:
    python 03_recognition/evaluate.py --dataset data/dataset
"""

from __future__ import annotations

import argparse
import json
import time
from collections import defaultdict
from pathlib import Path

import cv2

from detector import Detection
from pipeline import RecognitionPipeline

IOU_THRESHOLD = 0.5


def load_truth(dataset: Path) -> tuple[list[dict], Path]:
    """정답 파일을 읽어 기록 목록과 이미지 디렉터리를 돌려준다."""
    data = json.loads((dataset / "ground_truth.json").read_text(encoding="utf-8"))
    return data["records"], dataset / "images"


def match(detections: list[Detection], truth_box: tuple[int, int, int, int]
          ) -> tuple[int, float]:
    """정답 사각형과 가장 많이 겹치는 탐지를 찾는다.

    돌려주는 값은 (순위, IoU) 다. 순위가 0 이면 가장 신뢰도가 높은 후보가
    정답을 맞혔다는 뜻이다. 순위가 1 이상이면 정답은 찾았지만 1순위로
    올리지 못한 것이므로, 자동 처리에서는 틀린 번호를 쓰게 된다.
    """
    best_rank, best_iou = -1, 0.0
    for rank, det in enumerate(detections):
        value = det.iou(truth_box)
        if value > best_iou:
            best_rank, best_iou = rank, value
    return best_rank, best_iou


class ConditionStat:
    """조건 하나에 대한 누적 집계."""

    def __init__(self) -> None:
        self.total = 0
        self.detected = 0        # IoU 0.5 이상 후보가 하나라도 있는 이미지 수
        self.top1 = 0            # 1순위 후보가 정답을 맞힌 이미지 수
        self.boxes = 0           # 내놓은 탐지 사각형 총수
        self.true_boxes = 0      # 그중 정답과 맞은 사각형 수
        self.exact = 0           # 차량번호를 완전히 맞힌 이미지 수
        self.exact_detected = 0  # 그중 탐지까지 IoU 0.5 를 넘긴 이미지 수
        self.valid = 0           # 표준 형식 검증을 통과한 이미지 수
        self.elapsed = 0.0
        self.decisions: dict[str, int] = defaultdict(int)

    @property
    def recall(self) -> float:
        return self.detected / self.total if self.total else 0.0

    @property
    def precision(self) -> float:
        return self.true_boxes / self.boxes if self.boxes else 0.0

    @property
    def exact_rate(self) -> float:
        return self.exact / self.total if self.total else 0.0

    @property
    def exact_given_detected(self) -> float:
        """번호판을 찾아낸 이미지만 모아 본 완전일치율.

        전체 기준 완전일치율 하나만 보면 '못 찾아서 틀린 것'과 '찾았는데 잘못
        읽은 것'이 뒤섞인다. 두 실패는 고치는 방법이 전혀 다르므로 나눠서
        본다. 앞의 것은 탐지를, 뒤의 것은 자르기와 OCR 을 손봐야 한다.

        분자를 `exact` 가 아니라 `exact_detected` 로 둔 이유가 있다. 탐지
        사각형이 글자 뭉치만 감싸면 정답 사각형과의 IoU 가 0.5 에 못 미치는데,
        그래도 글자는 멀쩡히 읽힌다. 이 경우를 분자에 넣으면 비율이 1 을
        넘어 버린다. 실제로 처음 측정에서 야간 조건이 1.045 로 나왔다.
        """
        return self.exact_detected / self.detected if self.detected else 0.0

    @property
    def mean_ms(self) -> float:
        return self.elapsed / self.total if self.total else 0.0


def evaluate(pipeline: RecognitionPipeline, records: list[dict],
             image_dir: Path) -> dict[str, ConditionStat]:
    """데이터셋 전체를 돌려 조건별 집계를 만든다."""
    stats: dict[str, ConditionStat] = defaultdict(ConditionStat)

    for record in records:
        image = cv2.imread(str(image_dir / record["file_name"]), cv2.IMREAD_COLOR)
        if image is None:
            continue
        truth_box = tuple(record["box"])
        stat = stats[record["condition"]]
        stat.total += 1

        started = time.perf_counter()
        result = pipeline.run(image)
        stat.elapsed += (time.perf_counter() - started) * 1000.0

        detections = [Detection(p.box[0], p.box[1], p.box[2], p.box[3],
                                p.detect_confidence) for p in result.plates]
        stat.boxes += len(detections)
        stat.true_boxes += sum(1 for det in detections
                               if det.iou(truth_box) >= IOU_THRESHOLD)

        rank, iou = match(detections, truth_box)
        if iou >= IOU_THRESHOLD:
            stat.detected += 1
            if rank == 0:
                stat.top1 += 1

        best = result.best
        if best is not None:
            stat.decisions[best.decision.value] += 1
            if best.valid:
                stat.valid += 1
            if best.plate_number == record["plate_number"]:
                stat.exact += 1
                if iou >= IOU_THRESHOLD:
                    stat.exact_detected += 1
        else:
            stat.decisions["RETAKE"] += 1

    return stats


def print_report(stats: dict[str, ConditionStat], title: str) -> None:
    """집계를 표 모양으로 출력한다."""
    print(f"\n[{title}]")
    print(f"{'조건':<10}{'장수':>5}{'재현율':>9}{'정밀도':>9}"
          f"{'완전일치':>10}{'검출시일치':>12}{'평균ms':>9}")
    print("-" * 64)
    order = ["day", "night", "backlight", "tilt"]
    names = {"day": "주간", "night": "야간",
             "backlight": "역광", "tilt": "기울어짐"}
    total = ConditionStat()
    for key in order:
        if key not in stats:
            continue
        stat = stats[key]
        print(f"{names[key]:<10}{stat.total:>5}{stat.recall:>9.3f}"
              f"{stat.precision:>9.3f}{stat.exact_rate:>10.3f}"
              f"{stat.exact_given_detected:>12.3f}{stat.mean_ms:>9.1f}")
        total.total += stat.total
        total.detected += stat.detected
        total.boxes += stat.boxes
        total.true_boxes += stat.true_boxes
        total.exact += stat.exact
        total.exact_detected += stat.exact_detected
        total.valid += stat.valid
        total.elapsed += stat.elapsed
        for name, count in stat.decisions.items():
            total.decisions[name] += count
    print("-" * 64)
    print(f"{'전체':<10}{total.total:>5}{total.recall:>9.3f}"
          f"{total.precision:>9.3f}{total.exact_rate:>10.3f}"
          f"{total.exact_given_detected:>12.3f}{total.mean_ms:>9.1f}")
    decisions = total.decisions
    print(f"처리 구분  AUTO {decisions.get('AUTO', 0)}건 · "
          f"REVIEW {decisions.get('REVIEW', 0)}건 · "
          f"RETAKE {decisions.get('RETAKE', 0)}건")


def main() -> int:
    parser = argparse.ArgumentParser(description="조건별 번호판 인식 성능 평가")
    parser.add_argument("--dataset", default="data/dataset")
    parser.add_argument("--weights", default="models/plate_yolo11n.pt")
    parser.add_argument("--enhance-scene", action="store_true",
                        help="장면 전체를 보정한 뒤 탐지한다(비교용)")
    parser.add_argument("--no-enhance-crop", action="store_true",
                        help="번호판 조각 전처리를 끈다(비교용)")
    args = parser.parse_args()

    dataset = Path(args.dataset)
    records, image_dir = load_truth(dataset)

    from detector import build_detector
    pipeline = RecognitionPipeline(
        detector=build_detector(args.weights),
        enhance_scene=args.enhance_scene,
        enhance_crop=not args.no_enhance_crop,
    )
    label = (f"장면보정={'ON' if pipeline.enhance_scene else 'OFF'}, "
             f"조각보정={'ON' if pipeline.enhance_crop else 'OFF'}")
    print(f"평가 대상 : {len(records)}장  ({label})")

    stats = evaluate(pipeline, records, image_dir)
    print_report(stats, label)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
