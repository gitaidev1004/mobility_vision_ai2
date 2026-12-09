"""이미지 한 장을 끝까지 인식해 결과와 로그를 남기는 실행 스크립트.

2.4 절에서 FastAPI 로 감싸기 전에, 파이프라인이 혼자서도 제대로 도는지
확인하는 용도다. 서버를 띄우지 않고도 같은 코드를 실행할 수 있어야 문제가
생겼을 때 원인을 서버와 인식 중 어느 쪽으로 좁힐 수 있다.

사용 예:
    python 03_recognition/run_pipeline.py --image data/dataset/images/car_001_day.jpg
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path

import cv2

from detector import build_detector
from infer_log import save_result
from pipeline import RecognitionPipeline


def main() -> int:
    parser = argparse.ArgumentParser(description="번호판 인식 파이프라인 실행")
    parser.add_argument("--image", required=True)
    parser.add_argument("--weights", default="models/plate_yolo11n.pt")
    parser.add_argument("--storage", default="data/server")
    parser.add_argument("--camera", default="CAM-01")
    parser.add_argument("--event", default="ENTRY", choices=["ENTRY", "EXIT"])
    parser.add_argument("--enhance-scene", action="store_true")
    args = parser.parse_args()

    image = cv2.imread(args.image, cv2.IMREAD_COLOR)
    if image is None:
        print(f"이미지를 읽지 못했다: {args.image}")
        return 1

    pipeline = RecognitionPipeline(detector=build_detector(args.weights),
                                   enhance_scene=args.enhance_scene)
    result = pipeline.run(image)

    print(f"후보 {len(result.plates)}개 · {result.elapsed_ms:.1f}ms")
    for order, plate in enumerate(result.plates, start=1):
        print(f"  #{order} {plate.plate_number or '(판독 실패)':<12}"
              f" 탐지 {plate.detect_confidence:.2f}"
              f" 인식 {plate.ocr_confidence:.2f}"
              f" 종합 {plate.score:.2f}  {plate.decision.value}"
              f"  {plate.reason}")

    record = save_result(image, result, Path(args.storage),
                         args.camera, args.event)
    print(f"\n확인용 이미지 : {record['image_path']}")
    print("로그 한 줄 :")
    print(json.dumps({k: record[k] for k in
                      ("recognized_at", "camera_id", "event_type",
                       "plate_number", "decision", "score", "elapsed_ms")},
                     ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
