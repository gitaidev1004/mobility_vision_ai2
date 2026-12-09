"""학습한 모델을 운영 서버용으로 내보낸다.

ONNX 로 바꾸면 추론 서버에 PyTorch 를 깔지 않아도 된다. 렌터카 영업소의
현장 PC 는 사양이 낮은 경우가 많아 이 차이가 크다.

사용 예:
    python 02_train/export_model.py --weights ../models/plate_yolo11n/weights/best.pt
"""

from __future__ import annotations

import argparse
from pathlib import Path


def main() -> None:
    parser = argparse.ArgumentParser(description="모델 내보내기")
    parser.add_argument("--weights", default="../models/plate_yolo11n/weights/best.pt")
    parser.add_argument("--format", default="onnx", choices=["onnx", "torchscript"])
    parser.add_argument("--imgsz", type=int, default=960)
    args = parser.parse_args()

    path = Path(args.weights)
    if not path.exists():
        raise SystemExit(f"가중치가 없다: {path}")
    try:
        from ultralytics import YOLO
    except ImportError:
        raise SystemExit("ultralytics 가 설치되어 있지 않다.")

    model = YOLO(str(path))
    exported = model.export(format=args.format, imgsz=args.imgsz, simplify=True)
    print(f"내보내기 완료: {exported}")


if __name__ == "__main__":
    main()
