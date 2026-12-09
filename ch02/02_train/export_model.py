"""학습한 가중치를 추론 서버가 쓸 자리로 옮기고 ONNX로도 내보내는 스크립트.

운영 서버에 .pt 를 그대로 올리면 PyTorch 전체가 설치돼 있어야 한다. ONNX 로
내보내면 onnxruntime 만으로 추론할 수 있어 컨테이너 크기가 크게 줄고, CPU
추론 속도도 보통 빨라진다. 다만 전처리·후처리를 직접 맞춰야 하므로, 이 교재는
.pt 를 기본으로 쓰고 ONNX 는 선택지로 남겨 둔다.

사용 예:
    python 02_train/export_model.py --weights runs/plate/yolo11n_plate/weights/best.pt
"""

from __future__ import annotations

import argparse
import shutil
from pathlib import Path


def main() -> int:
    parser = argparse.ArgumentParser(description="모델 내보내기")
    parser.add_argument("--weights", required=True)
    parser.add_argument("--dest", default="04_ai_server/models/plate_yolo11n.pt")
    parser.add_argument("--onnx", action="store_true", help="ONNX로도 내보낸다")
    args = parser.parse_args()

    source = Path(args.weights)
    if not source.exists():
        print(f"가중치를 찾지 못했다: {source}")
        return 1

    dest = Path(args.dest)
    dest.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(source, dest)
    print(f"복사 완료 : {source} -> {dest}  ({dest.stat().st_size / 1e6:.1f}MB)")

    if args.onnx:
        from ultralytics import YOLO

        path = YOLO(str(source)).export(format="onnx", opset=12, simplify=True)
        print(f"ONNX 내보내기 : {path}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
