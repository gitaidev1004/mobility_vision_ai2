"""주차장 차량 탐지 모델을 미세 조정한다.

이 스크립트는 ultralytics 가 설치된 환경에서만 돌아간다. 설치가 안 돼 있어도
4.3 이후를 전부 실습할 수 있도록 `BlobVehicleDetector` 를 두었으므로, 이
단계는 건너뛰어도 좋다.

학습 설정에서 눈여겨볼 곳은 두 군데다.

* `imgsz=1280` — 먼 뱅크의 차량은 화면에서 80×100 px 밖에 안 된다. 기본값
  640 으로 줄이면 그 차들이 40×50 px 가 되어 탐지가 급격히 나빠진다.
* `mosaic=0.0` — 모자이크 증강은 서로 다른 이미지를 이어 붙인다. 고정
  카메라 주차장에서는 배경이 늘 같으므로, 이어 붙인 가짜 장면이 오히려
  배경 학습을 방해한다.

    python3 train_vehicle.py
"""

from __future__ import annotations

import os

DATASET = os.path.join(os.path.dirname(os.path.abspath(__file__)),
                       "..", "data", "yolo", "parking.yaml")
WEIGHTS = "yolo11n.pt"
PROJECT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "runs")


def train(epochs: int = 60, image_size: int = 1280, batch: int = 8):
    try:
        from ultralytics import YOLO
    except ImportError:
        print("ultralytics 가 설치돼 있지 않다.")
        print("가중치 없이 실습하려면 03_occupancy/detect_vehicle.py 의")
        print("BlobVehicleDetector 를 그대로 쓰면 된다.")
        return None

    model = YOLO(WEIGHTS)
    return model.train(
        data=DATASET,
        epochs=epochs,
        imgsz=image_size,          # 먼 뱅크 차량을 살리려면 1280 이 필요하다
        batch=batch,
        project=PROJECT,
        name="vehicle",
        patience=12,
        mosaic=0.0,                # 고정 카메라에서는 오히려 해롭다
        degrees=3.0,               # 카메라가 조금 틀어지는 정도만
        translate=0.05,
        scale=0.25,
        fliplr=0.0,                # 주차장 배치는 좌우 대칭이 아니다
        hsv_v=0.5,                 # 야간·그림자를 흉내 내는 밝기 증강
        hsv_s=0.3,
    )


def validate(weights: str):
    try:
        from ultralytics import YOLO
    except ImportError:
        return None
    return YOLO(weights).val(data=DATASET, imgsz=1280)


if __name__ == "__main__":
    train()
