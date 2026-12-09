"""전처리 단계별 결과를 저장하고 품질 지표를 비교하는 실행 스크립트.

사용 예:
    python 02_image_basics/run_preprocess.py \
        --image data/samples/plates/plate_02_10나2705.jpg
"""

from __future__ import annotations

import argparse
from pathlib import Path

import cv2

from preprocess import (
    binarize,
    denoise,
    deskew,
    enhance_contrast,
    prepare_plate,
    quality_score,
    resize_keep_ratio,
    sharpen,
    to_gray,
)

OUTPUT_DIR = Path("data/output/preprocess")


def main() -> int:
    parser = argparse.ArgumentParser(description="번호판 전처리 단계별 비교")
    parser.add_argument("--image", required=True, help="번호판 이미지 경로")
    parser.add_argument("--height", type=int, default=96, help="목표 세로 크기")
    args = parser.parse_args()

    source = Path(args.image)
    image = cv2.imread(str(source), cv2.IMREAD_COLOR)
    if image is None:
        print(f"이미지를 읽지 못했다: {source}")
        return 1

    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)

    # 단계별 결과를 순서대로 누적 적용한다.
    steps = {}
    gray = to_gray(image)
    steps["01_gray"] = gray
    gray = resize_keep_ratio(gray, args.height)
    steps["02_resize"] = gray
    gray = enhance_contrast(gray)
    steps["03_clahe"] = gray
    gray = denoise(gray)
    steps["04_denoise"] = gray
    gray = sharpen(gray)
    steps["05_sharpen"] = gray
    rotated, angle = deskew(gray)
    steps["06_deskew"] = rotated
    steps["07_binary"] = binarize(rotated)
    steps["08_pipeline"] = prepare_plate(image, args.height)

    print(f"{'단계':<14}{'밝기':>9}{'대비':>9}{'선명도':>11}")
    print("-" * 46)
    for name, result in steps.items():
        cv2.imwrite(str(OUTPUT_DIR / f"{name}.png"), result)
        score = quality_score(result)
        print(f"{name:<14}{score['mean_brightness']:>9.1f}"
              f"{score['contrast_std']:>9.1f}{score['sharpness']:>11.1f}")

    print("-" * 46)
    print(f"기울기 보정 각도 : {angle:.2f}도")
    print(f"결과 이미지 저장 : {OUTPUT_DIR}")
    print("선명도 값이 커질수록 글자 경계가 뚜렷하다는 뜻이다.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
