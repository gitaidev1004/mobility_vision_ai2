"""번호판 인식 정확도를 끌어올리는 전처리 함수 모음.

이 모듈은 다른 실습 코드와 FastAPI 추론 서버에서 그대로 재사용한다.
각 함수는 입력 이미지를 변경하지 않고 새 배열을 돌려주므로, 전처리
단계를 자유롭게 조합하거나 순서를 바꿔 실험할 수 있다.
"""

from __future__ import annotations

import cv2
import numpy as np


def to_gray(image: np.ndarray) -> np.ndarray:
    """컬러 이미지를 그레이스케일로 변환한다. 이미 1채널이면 그대로 둔다."""
    if image.ndim == 2:
        return image.copy()
    return cv2.cvtColor(image, cv2.COLOR_BGR2GRAY)


def resize_keep_ratio(image: np.ndarray, target_height: int = 96) -> np.ndarray:
    """세로 길이를 기준으로 비율을 유지하며 크기를 조정한다.

    번호판 글자는 너무 작으면 OCR이 읽지 못하고, 너무 크면 느려진다.
    세로 48~128px 범위가 CPU 환경에서 균형이 좋다.
    """
    height, width = image.shape[:2]
    if height == 0:
        raise ValueError("이미지 높이가 0이다.")

    scale = target_height / height
    new_size = (max(1, int(round(width * scale))), target_height)
    # 확대할 때는 CUBIC, 축소할 때는 AREA 보간이 품질이 좋다.
    interpolation = cv2.INTER_CUBIC if scale > 1 else cv2.INTER_AREA
    return cv2.resize(image, new_size, interpolation=interpolation)


def enhance_contrast(gray: np.ndarray, clip_limit: float = 2.5) -> np.ndarray:
    """CLAHE로 지역 대비를 높여 어두운 번호판의 글자를 살린다."""
    clahe = cv2.createCLAHE(clipLimit=clip_limit, tileGridSize=(8, 8))
    return clahe.apply(gray)


def denoise(gray: np.ndarray) -> np.ndarray:
    """글자 경계를 보존하면서 잡음을 줄인다(양방향 필터)."""
    return cv2.bilateralFilter(gray, d=7, sigmaColor=55, sigmaSpace=55)


def sharpen(gray: np.ndarray) -> np.ndarray:
    """언샤프 마스킹으로 흐린 번호판의 윤곽을 선명하게 만든다."""
    blurred = cv2.GaussianBlur(gray, (0, 0), sigmaX=2.0)
    return cv2.addWeighted(gray, 1.6, blurred, -0.6, 0)


def binarize(gray: np.ndarray, block_size: int | None = None) -> np.ndarray:
    """적응형 이진화로 조명이 고르지 않은 번호판을 흑백으로 나눈다.

    blockSize 는 '주변 몇 픽셀을 보고 밝기 기준을 정할지'를 뜻한다. 글자
    굵기보다 작으면 글자 안쪽이 배경으로 판정되어 윤곽선만 남는다. 그래서
    이미지 높이에 비례해 자동으로 정한다(세로 96px이면 31이 된다).
    """
    if block_size is None:
        block_size = max(11, (gray.shape[0] // 3) | 1)   # 항상 홀수로 만든다
    return cv2.adaptiveThreshold(
        gray, 255, cv2.ADAPTIVE_THRESH_GAUSSIAN_C,
        cv2.THRESH_BINARY, blockSize=block_size, C=9,
    )


def text_mask(gray: np.ndarray) -> np.ndarray:
    """글자로 보이는 픽셀만 남긴 마스크를 만든다.

    번호판을 잘라 내면 가장자리에 차체나 배경이 함께 들어온다. 그 덩어리를
    글자로 착각하면 기울기 추정이 완전히 빗나가므로, 테두리에 닿은 덩어리와
    글자 크기에 맞지 않는 덩어리를 걸러 낸다.
    """
    inverted = cv2.bitwise_not(gray)
    _, mask = cv2.threshold(inverted, 0, 255,
                            cv2.THRESH_BINARY + cv2.THRESH_OTSU)

    count, labels, stats, _ = cv2.connectedComponentsWithStats(mask, connectivity=8)
    height, width = mask.shape[:2]
    kept = np.zeros_like(mask)

    for index in range(1, count):            # 0번은 배경이므로 건너뛴다
        x, y, box_w, box_h, area = stats[index]
        touches_border = (x <= 1 or y <= 1
                          or x + box_w >= width - 1 or y + box_h >= height - 1)
        if touches_border:
            continue
        if box_h < height * 0.25 or box_h > height * 0.95:
            continue                          # 글자 높이 범위를 벗어난 덩어리
        if area < 20:
            continue                          # 잡음 점
        kept[labels == index] = 255

    # 글자를 하나도 찾지 못하면 원래 마스크를 그대로 쓴다.
    return kept if cv2.countNonZero(kept) > 50 else mask


def deskew(gray: np.ndarray, max_angle: float = 15.0) -> tuple[np.ndarray, float]:
    """글자 픽셀의 분포로 기울기를 추정하여 수평으로 회전시킨다.

    돌려주는 값은 (보정된 이미지, 보정 각도)이다. 각도가 0이면 보정하지
    않았다는 뜻이다.
    """
    coords = cv2.findNonZero(text_mask(gray))
    if coords is None or len(coords) < 20:
        return gray.copy(), 0.0

    angle = cv2.minAreaRect(coords)[-1]
    if angle < -45:
        angle += 90
    if angle > 45:
        angle -= 90
    if abs(angle) > max_angle:      # 과도한 각도는 오추정으로 보고 무시한다.
        return gray.copy(), 0.0

    height, width = gray.shape[:2]
    matrix = cv2.getRotationMatrix2D((width / 2, height / 2), angle, 1.0)
    rotated = cv2.warpAffine(
        gray, matrix, (width, height),
        flags=cv2.INTER_CUBIC, borderMode=cv2.BORDER_REPLICATE,
    )
    return rotated, float(angle)


def prepare_plate(image: np.ndarray, target_height: int = 96) -> np.ndarray:
    """OCR 입력용 번호판 이미지를 만드는 표준 전처리 파이프라인.

    순서: 그레이스케일 -> 크기 조정 -> 대비 향상 -> 잡음 제거 ->
          선명화 -> 기울기 보정
    """
    gray = to_gray(image)
    gray = resize_keep_ratio(gray, target_height)
    gray = enhance_contrast(gray)
    gray = denoise(gray)
    gray = sharpen(gray)
    gray, _ = deskew(gray)
    return gray


def quality_score(gray: np.ndarray) -> dict[str, float]:
    """전처리 효과를 숫자로 비교하기 위한 간단한 품질 지표."""
    laplacian = cv2.Laplacian(gray, cv2.CV_64F)
    return {
        "mean_brightness": float(gray.mean()),
        "contrast_std": float(gray.std()),
        "sharpness": float(laplacian.var()),
    }
