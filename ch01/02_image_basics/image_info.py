"""이미지의 크기, 색상 채널, 좌표계를 눈으로 확인하는 예제.

바운딩 박스를 다룰 때 가장 많이 하는 실수가 (x, y)와 (행, 열)을
뒤바꾸는 것이다. 이 예제는 같은 위치를 두 가지 방식으로 접근하여
그 차이를 분명히 보여 준다.
"""

from __future__ import annotations

from pathlib import Path

import cv2
import numpy as np

SOURCE = Path("data/samples/vehicle_01_normal.jpg")


def describe(image: np.ndarray) -> None:
    """이미지의 기본 정보를 출력한다."""
    height, width, channels = image.shape
    print(f"높이(height)     : {height} px  -> 배열의 0번 축")
    print(f"너비(width)      : {width} px  -> 배열의 1번 축")
    print(f"채널(channels)   : {channels} (OpenCV 기본 순서는 B, G, R)")
    print(f"전체 픽셀 수     : {height * width:,}")
    print(f"메모리 사용량    : {image.nbytes:,} bytes")


def pixel_access(image: np.ndarray) -> None:
    """같은 지점을 배열 색인과 좌표 방식으로 각각 읽어 본다."""
    row, column = 320, 300          # 배열 색인: (행, 열)
    x, y = column, row              # 좌표 방식: (x, y)

    blue, green, red = image[row, column]
    print(f"image[{row}, {column}] = (B={blue}, G={green}, R={red})")
    print(f"좌표 (x={x}, y={y}) 는 같은 지점을 가리킨다.")
    print("바운딩 박스 (x1, y1, x2, y2) 를 자를 때는 image[y1:y2, x1:x2] 이다.")


def channel_split(image: np.ndarray) -> None:
    """채널을 분리하여 각 채널의 평균 밝기를 비교한다."""
    blue, green, red = cv2.split(image)
    print(f"B 채널 평균      : {blue.mean():.2f}")
    print(f"G 채널 평균      : {green.mean():.2f}")
    print(f"R 채널 평균      : {red.mean():.2f}")

    gray = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY)
    print(f"그레이스케일 평균: {gray.mean():.2f}  형태={gray.shape}")


def roi_example(image: np.ndarray) -> None:
    """번호판으로 추정되는 영역을 좌표로 잘라 낸다."""
    x1, y1, x2, y2 = 140, 285, 500, 375
    roi = image[y1:y2, x1:x2]
    print(f"ROI 좌표         : ({x1}, {y1}) ~ ({x2}, {y2})")
    print(f"ROI 형태         : {roi.shape} = (y2-y1, x2-x1, 채널)")

    out = Path("data/output/roi_plate.png")
    out.parent.mkdir(parents=True, exist_ok=True)
    cv2.imwrite(str(out), roi)
    print(f"ROI 저장         : {out}")


def main() -> int:
    image = cv2.imread(str(SOURCE), cv2.IMREAD_COLOR)
    if image is None:
        print(f"이미지를 읽지 못했다: {SOURCE}")
        return 1

    print("=" * 62)
    describe(image)
    print("-" * 62)
    pixel_access(image)
    print("-" * 62)
    channel_split(image)
    print("-" * 62)
    roi_example(image)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
