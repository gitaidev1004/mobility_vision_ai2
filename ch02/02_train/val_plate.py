"""학습한 번호판 탐지 모델을 검증 집합으로 평가하는 스크립트.

Ultralytics 가 돌려주는 mAP 는 모델끼리 비교할 때 쓰는 값이다. 업무에서 정작
중요한 것은 '차단기를 잘못 열 확률'이므로, mAP 와 함께 신뢰도 문턱을 바꿔
가며 재현율과 정밀도가 어떻게 움직이는지 본다. 그 표를 보고 2.3 절 (10) 의
detect_auto 값을 정한다.

사용 예:
    python 02_train/val_plate.py --weights runs/plate/yolo11n_plate/weights/best.pt
"""

from __future__ import annotations

import argparse


def main() -> int:
    parser = argparse.ArgumentParser(description="번호판 탐지 모델 검증")
    parser.add_argument("--weights", required=True)
    parser.add_argument("--data", default="data/yolo/dataset.yaml")
    parser.add_argument("--imgsz", type=int, default=640)
    parser.add_argument("--device", default="0")
    args = parser.parse_args()

    from ultralytics import YOLO

    model = YOLO(args.weights)
    metrics = model.val(data=args.data, imgsz=args.imgsz, device=args.device)
    print(f"mAP50    : {metrics.box.map50:.4f}")
    print(f"mAP50-95 : {metrics.box.map:.4f}")

    print(f"\n{'conf':>6}{'정밀도':>10}{'재현율':>10}")
    for conf in (0.25, 0.35, 0.50, 0.70, 0.85):
        scored = model.val(data=args.data, imgsz=args.imgsz,
                           device=args.device, conf=conf, verbose=False)
        print(f"{conf:>6.2f}{scored.box.mp:>10.4f}{scored.box.mr:>10.4f}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
