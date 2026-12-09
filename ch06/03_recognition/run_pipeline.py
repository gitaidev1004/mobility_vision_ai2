"""인수·반납 사진 한 장을 처리해 결과를 보여 주는 단독 실행 도구.

API 를 띄우지 않고도 파이프라인 전체를 확인할 수 있다. 현장에서 "이 사진이
왜 확인 요청으로 갔는지" 묻는 일이 잦은데, 그때 이 명령 하나로 답한다.

사용 예:
    python 03_recognition/run_pipeline.py --image ../01_dataset/data/samples/c01_indoor_day.jpg \
        --reserved 34허1721
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path

import cv2

from cropper import save_pair
from detector import EdgePlateDetector, draw_detections
from ocr_reader import TemplateOcrReader
from pipeline import RecognitionPipeline


def main() -> None:
    parser = argparse.ArgumentParser(description="렌터카 번호 인식·비교 단독 실행")
    parser.add_argument("--image", required=True, help="인수·반납 사진 경로")
    parser.add_argument("--reserved", required=True, help="예약 차량번호")
    parser.add_argument("--save", default="", help="탐지 결과를 저장할 디렉터리")
    args = parser.parse_args()

    image = cv2.imread(args.image)
    if image is None:
        raise SystemExit(f"이미지를 읽지 못했다: {args.image}")

    pipeline = RecognitionPipeline(EdgePlateDetector(), TemplateOcrReader())
    result = pipeline.run(image, args.reserved, Path(args.image).name)

    print(f"파일        : {result.file_name}")
    print(f"예약 번호   : {args.reserved}")
    print(f"인식 번호   : {result.text or '(없음)'}")
    print(f"탐지 신뢰도 : {result.detect_confidence:.3f}")
    print(f"인식 신뢰도 : {result.ocr_confidence:.3f}")
    print(f"기울기      : {result.tilt_deg:+.1f}도   선명도 {result.sharpness:.0f}")
    print(f"판정        : {result.verdict}")
    print(f"사유        : {result.match.reason if result.match else ''}")
    if result.match and result.match.diffs:
        print(f"차이        : {result.match.diff_summary()}")
    for note in result.notes:
        print(f"비고        : {note}")
    print()
    print(json.dumps(result.as_row(), ensure_ascii=False, indent=2))

    if args.save and result.detection:
        out_dir = Path(args.save)
        scene, plate = save_pair(image, result.detection, out_dir,
                                 Path(args.image).stem)
        marked = out_dir / f"{Path(args.image).stem}_marked.jpg"
        cv2.imwrite(str(marked), draw_detections(image, [result.detection]))
        print(f"\n저장: {scene.name}, {plate.name}, {marked.name}")


if __name__ == "__main__":
    main()
