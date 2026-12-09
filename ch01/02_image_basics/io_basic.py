"""이미지 파일을 읽고 저장하는 가장 기본적인 예제.

한글 경로가 포함된 환경에서도 안전하게 읽고 쓰도록 NumPy 기반의
imdecode / imencode 방식을 함께 보여 준다. 실무에서 "코드는 맞는데
이미지가 None 으로 나온다"는 문제의 대부분은 경로 문제에서 생긴다.
"""

from __future__ import annotations

import sys
from pathlib import Path

import cv2
import numpy as np

SOURCE = Path("data/samples/vehicle_01_normal.jpg")
TARGET_DIR = Path("data/output")


def imread_unicode(path: Path) -> np.ndarray | None:
    """한글·공백이 포함된 경로도 읽을 수 있는 이미지 읽기 함수."""
    buffer = np.fromfile(str(path), dtype=np.uint8)
    if buffer.size == 0:
        return None
    return cv2.imdecode(buffer, cv2.IMREAD_COLOR)


def imwrite_unicode(path: Path, image: np.ndarray) -> bool:
    """한글·공백이 포함된 경로로도 저장할 수 있는 이미지 저장 함수."""
    extension = path.suffix if path.suffix else ".png"
    success, buffer = cv2.imencode(extension, image)
    if not success:
        return False
    path.parent.mkdir(parents=True, exist_ok=True)
    buffer.tofile(str(path))
    return True


def main() -> int:
    if not SOURCE.exists():
        print(f"샘플 이미지가 없다: {SOURCE}")
        print("먼저 sample_maker.py 를 실행하여 샘플을 생성한다.")
        return 1

    # 방법 1) 일반적인 경로일 때 사용하는 기본 읽기
    image = cv2.imread(str(SOURCE), cv2.IMREAD_COLOR)
    if image is None:
        print("cv2.imread 실패: 경로 또는 파일 형식을 확인한다.")
        return 1
    print(f"읽기 성공        : {SOURCE}")
    print(f"배열 형태        : {image.shape}")
    print(f"자료형           : {image.dtype}")

    # 방법 2) 한글 경로 대응 읽기
    unicode_image = imread_unicode(SOURCE)
    print(f"유니코드 읽기    : {'성공' if unicode_image is not None else '실패'}")

    # JPG와 PNG로 각각 저장하여 용량 차이를 확인한다.
    jpg_path = TARGET_DIR / "copy_quality70.jpg"
    png_path = TARGET_DIR / "copy_lossless.png"
    TARGET_DIR.mkdir(parents=True, exist_ok=True)
    cv2.imwrite(str(jpg_path), image, [cv2.IMWRITE_JPEG_QUALITY, 70])
    imwrite_unicode(png_path, image)

    print(f"JPG 저장 용량    : {jpg_path.stat().st_size:,} bytes")
    print(f"PNG 저장 용량    : {png_path.stat().st_size:,} bytes")
    print("번호판처럼 작은 글자는 손실 압축의 영향을 크게 받는다.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
