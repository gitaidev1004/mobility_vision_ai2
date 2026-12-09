"""출입구 사진 한 장을 넣어 입차 판정까지 한 번에 돌려 보는 실행기.

탐지 -> 자르기 -> OCR -> 정규화 -> 신뢰도 정책 -> 등록·예약 대조 를
한 줄기로 이어 붙였다. FastAPI 서버가 하는 일과 같은 순서이므로,
서버를 띄우기 전에 여기서 먼저 흐름을 확인하면 디버깅이 쉽다.

사용 예:
    python 03_recognition/run_pipeline.py --image data/samples/gate_016_tilt.jpg
"""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

import cv2

sys.path.insert(0, str(Path(__file__).resolve().parent))

import registry_fixture  # noqa: E402
from detect_plate import build_detector  # noqa: E402
from match_vehicle import match  # noqa: E402
from ocr_plate import build_engine, recognize  # noqa: E402


def main() -> int:
    parser = argparse.ArgumentParser(description="입차 판정 파이프라인 단독 실행")
    parser.add_argument("--image", required=True)
    parser.add_argument("--weights", default="models/plate_yolo.pt")
    parser.add_argument("--engine", default="template",
                        choices=["easyocr", "template"])
    parser.add_argument("--manifest", default="data/samples/manifest.json")
    parser.add_argument("--json", action="store_true",
                        help="결과를 JSON 으로 출력한다")
    args = parser.parse_args()

    image = cv2.imread(args.image, cv2.IMREAD_COLOR)
    if image is None:
        print(f"이미지를 읽지 못했다: {args.image}")
        return 1

    fixture = registry_fixture.build(args.manifest)
    recognized = recognize(image, build_detector(args.weights),
                           build_engine(args.engine))
    result = match(recognized.plate_number, recognized.ocr_confidence,
                   fixture.registered, fixture.reserved_plates)

    payload = {**recognized.as_dict(), **result.as_dict()}
    if args.json:
        print(json.dumps(payload, ensure_ascii=False, indent=2))
        return 0

    print("=" * 60)
    print(f"입력 이미지      : {Path(args.image).name}")
    print(f"인식 번호        : {recognized.plate_number or '(실패)'}")
    print(f"탐지/인식 신뢰도 : {recognized.detect_confidence:.3f} / "
          f"{recognized.ocr_confidence:.3f}")
    print(f"신뢰도 정책      : {recognized.decision} ({recognized.reason})")
    print(f"입차 구분        : {result.visit_class.value}")
    print(f"판정 근거        : {result.reason}")
    if result.matched_plate:
        print(f"대조된 번호      : {result.matched_plate}")
    if result.candidates:
        print("유사 후보        :")
        for candidate in result.candidates:
            print(f"   {candidate.plate}  {candidate.similarity.detail}")
    print(f"관리자 확인 필요 : {'예' if result.needs_review else '아니오'}")
    print("=" * 60)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
