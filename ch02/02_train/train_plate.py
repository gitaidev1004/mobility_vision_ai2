"""번호판 탐지 모델(YOLO11) 학습 스크립트.

차량 탐지와 번호판 탐지를 한 모델에 욱여넣지 않는다. 차량은 사전 학습된
YOLO11 기본 모델이 이미 아주 잘 찾는다. 우리가 따로 학습시켜야 하는 것은
번호판 한 종류뿐이고, 클래스를 하나로 줄이면 적은 데이터로도 수렴이 빠르다.

작은 물체를 찾는 학습이라 설정 몇 가지를 기본값에서 바꾼다.

- imgsz=640 : 번호판은 장면 면적의 2% 안팎이다(01_dataset/label_stats.py 로
  측정). 416 으로 줄이면 번호판 높이가 20px 아래로 내려가 학습이 안 된다.
- mosaic=0.5 : 모자이크 증강은 작은 물체를 더 작게 만든다. 끄면 수렴이
  불안정해지므로 절반만 쓴다.
- degrees=12 : 기울어진 번호판 조건을 데이터셋에 넣었으므로, 회전 증강 범위도
  그에 맞춘다. 이보다 크게 주면 현실에 없는 각도까지 배운다.
- flipud=0.0, fliplr=0.0 : 번호판 글자는 좌우가 뒤집히지 않는다. 뒤집기 증강은
  글자를 배우는 단계에서 오히려 방해가 된다.

사용 예:
    python 02_train/train_plate.py --data data/yolo/dataset.yaml --epochs 80
"""

from __future__ import annotations

import argparse
from pathlib import Path


def main() -> int:
    parser = argparse.ArgumentParser(description="번호판 탐지 모델 학습")
    parser.add_argument("--data", default="data/yolo/dataset.yaml")
    parser.add_argument("--model", default="yolo11n.pt",
                        help="사전 학습 가중치. n은 가장 작은 모델이다.")
    parser.add_argument("--epochs", type=int, default=80)
    parser.add_argument("--imgsz", type=int, default=640)
    parser.add_argument("--batch", type=int, default=16)
    parser.add_argument("--device", default="0",
                        help="GPU 번호. CPU로 돌리려면 cpu 를 넘긴다.")
    parser.add_argument("--project", default="runs/plate")
    parser.add_argument("--name", default="yolo11n_plate")
    args = parser.parse_args()

    from ultralytics import YOLO

    model = YOLO(args.model)
    results = model.train(
        data=args.data,
        epochs=args.epochs,
        imgsz=args.imgsz,
        batch=args.batch,
        device=args.device,
        project=args.project,
        name=args.name,
        # ---- 작은 물체 탐지를 위한 조정 ----
        mosaic=0.5,
        degrees=12.0,
        translate=0.08,
        scale=0.4,
        flipud=0.0,
        fliplr=0.0,
        hsv_v=0.5,          # 야간·역광 조건을 더 많이 겪게 한다
        # ---- 조기 종료 ----
        patience=20,
        save_period=10,
    )

    best = Path(args.project) / args.name / "weights" / "best.pt"
    print(f"\n학습 완료. 최고 가중치 : {best}")
    print("다음 단계: python 02_train/val_plate.py --weights", best)
    return 0 if results else 1


if __name__ == "__main__":
    raise SystemExit(main())
