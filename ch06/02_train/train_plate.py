"""YOLO11 번호판 탐지 모델 학습.

ultralytics 가 설치된 환경에서만 돈다. 학습 자체는 이 교재의 1·2장에서 이미
다뤘으므로, 여기서는 렌터카 사진에 맞춰 바꾼 값만 정리한다.

사용 예:
    python 02_train/train_plate.py --epochs 80 --imgsz 960
"""

from __future__ import annotations

import argparse
from pathlib import Path


def main() -> None:
    parser = argparse.ArgumentParser(description="번호판 탐지 모델 학습")
    parser.add_argument("--data", default="config/plate.yaml")
    parser.add_argument("--model", default="yolo11n.pt")
    parser.add_argument("--epochs", type=int, default=80)
    parser.add_argument("--imgsz", type=int, default=960)
    parser.add_argument("--batch", type=int, default=16)
    parser.add_argument("--project", default="../models")
    args = parser.parse_args()

    try:
        from ultralytics import YOLO
    except ImportError:
        raise SystemExit(
            "ultralytics 가 없다. pip install ultralytics 로 설치하거나, "
            "학습 없이 03_recognition/detector.py 의 EdgePlateDetector 를 쓴다.")

    model = YOLO(args.model)
    model.train(
        data=str(Path(args.data).resolve()),
        epochs=args.epochs,
        imgsz=args.imgsz,          # 번호판이 작게 잡히므로 640 대신 960 을 쓴다
        batch=args.batch,
        project=args.project,
        name="plate_yolo11n",
        patience=20,               # 20 에폭 동안 좋아지지 않으면 멈춘다
        degrees=12.0,              # 인수 사진의 좌우 기울기를 증강으로 흉내 낸다
        hsv_v=0.5,                 # 지하 주차장과 야외의 밝기 차이
        mosaic=0.5,
        fliplr=0.0,                # 번호판 글자는 좌우 반전하면 안 된다
    )
    print("학습이 끝났다. best.pt 를 03_recognition/yolo_detector.py 의 weights 로 지정한다.")


if __name__ == "__main__":
    main()
