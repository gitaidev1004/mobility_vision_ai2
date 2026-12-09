"""탐지된 바운딩 박스를 기준으로 번호판 영역을 잘라 내는 모듈.

탐지기가 돌려주는 박스는 글자 영역에 바짝 붙어 있는 경우가 많다.
OCR은 글자 주변에 약간의 여백이 있어야 인식률이 올라가므로, 여기서
패딩을 주고 전처리까지 마친 '읽을 준비가 끝난 이미지'를 만든다.
"""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

import cv2
import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "02_image_basics"))

from detect_plate import Detection, build_detector, draw_detections  # noqa: E402
from preprocess import prepare_plate  # noqa: E402


def expand(det: Detection, image: np.ndarray,
           pad_x: float = 0.06, pad_y: float = 0.18) -> Detection:
    """박스를 가로·세로 비율만큼 넓혀 글자 주변 여백을 확보한다."""
    height, width = image.shape[:2]
    dx = int(round(det.width * pad_x))
    dy = int(round(det.height * pad_y))
    expanded = Detection(
        x1=det.x1 - dx, y1=det.y1 - dy,
        x2=det.x2 + dx, y2=det.y2 + dy,
        confidence=det.confidence, label=det.label,
    )
    return expanded.clip(width, height)


def crop(image: np.ndarray, det: Detection) -> np.ndarray:
    """바운딩 박스 영역을 잘라 낸다. 좌표 순서 실수를 막는 핵심 한 줄이다."""
    return image[det.y1:det.y2, det.x1:det.x2].copy()


def crop_for_ocr(image: np.ndarray, det: Detection,
                 target_height: int = 96) -> tuple[np.ndarray, np.ndarray]:
    """OCR 입력용 이미지를 만든다.

    돌려주는 값은 (원본 컬러 크롭, 전처리된 그레이 이미지)이다.
    원본 크롭은 화면 표시용, 전처리 이미지는 인식용으로 사용한다.
    """
    expanded = expand(det, image)
    color_crop = crop(image, expanded)
    if color_crop.size == 0:
        raise ValueError("잘라 낸 영역이 비어 있다. 좌표를 확인한다.")
    return color_crop, prepare_plate(color_crop, target_height)


def main() -> int:
    parser = argparse.ArgumentParser(description="번호판 영역 자르기")
    parser.add_argument("--image", required=True)
    parser.add_argument("--weights", default="models/plate_yolo.pt")
    parser.add_argument("--out", default="data/output/crop")
    args = parser.parse_args()

    image = cv2.imread(args.image, cv2.IMREAD_COLOR)
    if image is None:
        print(f"이미지를 읽지 못했다: {args.image}")
        return 1

    detector = build_detector(args.weights)
    detections = detector.detect(image)
    if not detections:
        print("번호판 후보를 찾지 못했다. 전처리나 탐지 임계값을 조정한다.")
        return 2

    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)
    stem = Path(args.image).stem

    cv2.imwrite(str(out_dir / f"{stem}_boxes.jpg"),
                draw_detections(image, detections))

    for rank, det in enumerate(detections[:3], start=1):
        color_crop, ocr_input = crop_for_ocr(image, det)
        cv2.imwrite(str(out_dir / f"{stem}_crop{rank}_color.png"), color_crop)
        cv2.imwrite(str(out_dir / f"{stem}_crop{rank}_ocr.png"), ocr_input)
        print(f"#{rank} 원본 크롭={color_crop.shape[1]}x{color_crop.shape[0]} "
              f"OCR 입력={ocr_input.shape[1]}x{ocr_input.shape[0]} "
              f"conf={det.confidence:.3f}")

    print(f"결과 저장: {out_dir}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
