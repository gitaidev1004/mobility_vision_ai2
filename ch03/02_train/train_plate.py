"""아파트 출입구 번호판 탐지 모델을 학습한다.

2장에서 쓴 설정을 거의 그대로 가져오되 두 가지만 바꾼다.

- 증강에서 좌우 반전(fliplr)을 끈다. 번호판 글자는 뒤집히지 않으며,
  뒤집힌 샘플을 학습시키면 모델이 거울상도 번호판이라고 배운다.
- degrees 를 10도까지 준다. 출입구 카메라는 차단기를 피해 비스듬히
  다는 일이 많아 기울어진 입력이 실제로 들어온다.

사용 예:
    python 02_train/train_plate.py --data data/yolo/data.yaml --epochs 80
"""

from __future__ import annotations

import argparse
from pathlib import Path


def main() -> int:
    parser = argparse.ArgumentParser(description="YOLO11 번호판 탐지 학습")
    parser.add_argument("--data", default="data/yolo/data.yaml")
    parser.add_argument("--model", default="yolo11n.pt")
    parser.add_argument("--epochs", type=int, default=80)
    parser.add_argument("--imgsz", type=int, default=640)
    parser.add_argument("--batch", type=int, default=16)
    parser.add_argument("--device", default="cpu")
    parser.add_argument("--project", default="runs/plate")
    parser.add_argument("--name", default="gate_v1")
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
        patience=20,
        # 번호판은 좌우 대칭이 아니다. 반전 증강을 반드시 끈다.
        fliplr=0.0,
        flipud=0.0,
        # 기울어진 설치각을 흉내 내는 회전·전단 증강
        degrees=10.0,
        shear=4.0,
        # 야간·우천 이미지를 보강하는 밝기·대비 증강
        hsv_v=0.45,
        hsv_s=0.35,
        mosaic=0.6,
    )

    best = Path(args.project) / args.name / "weights" / "best.pt"
    print(f"학습 완료. 최적 가중치: {best}")
    print(f"mAP50: {results.box.map50:.4f}  mAP50-95: {results.box.map:.4f}")

    target = Path("models")
    target.mkdir(exist_ok=True)
    print(f"운영에 쓰려면 {best} 를 {target / 'plate_yolo.pt'} 로 복사한다.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
