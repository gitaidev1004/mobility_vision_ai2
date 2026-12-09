"""잘라 낸 번호판 조각을 OCR 이 읽기 쉬운 모양으로 다듬는 전처리.

2장에서 1장과 달라진 점은 전처리의 **적용 범위**다. 1장에서는 장면 전체를
밝게 만든 뒤 번호판을 찾았다. 2장에서는 장면은 건드리지 않고 잘라 낸 번호판
조각만 보정한다. 그렇게 바꾼 이유는 2.3 절 (9) 의 측정 결과에 있다.

전처리 함수는 입력을 변경하지 않고 새 배열을 돌려준다. 단계를 떼었다 붙여
가며 효과를 비교할 수 있어야 하기 때문이다.
"""

from __future__ import annotations

import cv2
import numpy as np


def to_gray(image: np.ndarray) -> np.ndarray:
    """컬러 이미지를 그레이스케일로 바꾼다. 이미 1채널이면 복사만 한다."""
    if image.ndim == 2:
        return image.copy()
    return cv2.cvtColor(image, cv2.COLOR_BGR2GRAY)


def resize_keep_ratio(image: np.ndarray, target_height: int = 96) -> np.ndarray:
    """세로 길이를 기준으로 비율을 유지하며 크기를 맞춘다."""
    height, width = image.shape[:2]
    if height == 0 or width == 0:
        return image
    scale = target_height / height
    new_size = (max(1, int(round(width * scale))), target_height)
    interpolation = cv2.INTER_CUBIC if scale > 1 else cv2.INTER_AREA
    return cv2.resize(image, new_size, interpolation=interpolation)


def enhance_contrast(gray: np.ndarray, clip_limit: float = 2.5) -> np.ndarray:
    """CLAHE 로 지역 대비를 올린다. 야간·역광 조각에서 가장 효과가 크다."""
    clahe = cv2.createCLAHE(clipLimit=clip_limit, tileGridSize=(8, 8))
    return clahe.apply(gray)


def denoise(gray: np.ndarray) -> np.ndarray:
    """글자 경계를 보존하면서 잡음을 줄인다."""
    return cv2.bilateralFilter(gray, d=7, sigmaColor=55, sigmaSpace=55)


def sharpen(gray: np.ndarray) -> np.ndarray:
    """언샤프 마스킹으로 흐린 획을 세운다."""
    blurred = cv2.GaussianBlur(gray, (0, 0), sigmaX=2.0)
    return cv2.addWeighted(gray, 1.6, blurred, -0.6, 0)


def binarize(gray: np.ndarray, block_size: int | None = None) -> np.ndarray:
    """적응형 이진화. 조명이 고르지 않은 번호판을 흑백으로 가른다.

    blockSize 는 '주변 몇 픽셀을 보고 기준 밝기를 정할지'를 뜻한다. 글자
    굵기보다 작으면 글자 안쪽이 배경으로 판정되어 테두리만 남는다. 그래서
    조각 높이에 비례해 자동으로 정하고, 홀수로 맞춘다.
    """
    if block_size is None:
        block_size = max(11, (gray.shape[0] // 3) | 1)
    if block_size % 2 == 0:
        block_size += 1
    return cv2.adaptiveThreshold(gray, 255, cv2.ADAPTIVE_THRESH_GAUSSIAN_C,
                                 cv2.THRESH_BINARY, block_size, 9)


def prepare_crop(patch: np.ndarray, target_height: int = 96) -> np.ndarray:
    """번호판 조각 전용 전처리 파이프라인.

    순서가 중요하다. 크기를 먼저 맞춰야 뒤의 커널 크기가 글자 굵기에 비례
    하고, 대비를 올린 다음에 잡음을 줄여야 잡음만 선택적으로 사라진다.
    """
    gray = to_gray(patch)
    gray = resize_keep_ratio(gray, target_height)
    gray = enhance_contrast(gray)
    gray = denoise(gray)
    gray = sharpen(gray)
    return gray


def prepare_scene(image: np.ndarray, clip_limit: float = 2.5) -> np.ndarray:
    """장면 전체 보정. 2.3 절 (9) 에서 측정으로 기본값에서 빠진 경로다.

    남겨 둔 이유는 두 가지다. 측정을 재현할 수 있어야 하고, 카메라를 교체해
    조건이 달라지면 다시 켜야 할 수도 있다.
    """
    lab = cv2.cvtColor(image, cv2.COLOR_BGR2LAB)
    lightness, a_channel, b_channel = cv2.split(lab)
    clahe = cv2.createCLAHE(clipLimit=clip_limit, tileGridSize=(8, 8))
    merged = cv2.merge([clahe.apply(lightness), a_channel, b_channel])
    return cv2.cvtColor(merged, cv2.COLOR_LAB2BGR)
