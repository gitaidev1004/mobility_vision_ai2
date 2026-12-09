"""번호판 인식 전처리.

렌터카 인수 사진은 주차장 조명 아래에서 찍히므로 밝기 편차가 크다. 1장에서
만든 전처리 단계를 거의 그대로 쓰되, 번호판 영역을 잘라 낸 뒤에 적용하도록
순서만 바꿨다. 장면 전체에 CLAHE 를 걸면 바닥의 주차선까지 또렷해져서
탐지기가 선을 번호판으로 착각한다.
"""

from __future__ import annotations

import cv2
import numpy as np


def to_gray(image: np.ndarray) -> np.ndarray:
    """BGR 이미지를 명암 이미지로 바꾼다. 이미 1채널이면 그대로 돌려준다."""
    if image.ndim == 2:
        return image
    return cv2.cvtColor(image, cv2.COLOR_BGR2GRAY)


def equalize(gray: np.ndarray, clip: float = 2.5, grid: int = 8) -> np.ndarray:
    """CLAHE 로 국소 대비를 올린다. 야간 사진의 번호판 글자가 살아난다."""
    clahe = cv2.createCLAHE(clipLimit=clip, tileGridSize=(grid, grid))
    return clahe.apply(gray)


def denoise(gray: np.ndarray) -> np.ndarray:
    """에지를 살리면서 잡음만 줄인다. 가우시안보다 글자 경계가 덜 뭉갠다."""
    return cv2.bilateralFilter(gray, 7, 45, 45)


def binarize(gray: np.ndarray) -> np.ndarray:
    """Otsu 이진화. 글자가 흰색(255)이 되도록 뒤집어 돌려준다."""
    _, binary = cv2.threshold(gray, 0, 255, cv2.THRESH_BINARY_INV + cv2.THRESH_OTSU)
    return binary


def deskew(gray: np.ndarray) -> tuple[np.ndarray, float]:
    """글자 덩어리의 최소 외접 사각형으로 기울기를 재고 되돌린다.

    기울기를 재는 대상은 번호판 테두리가 아니라 글자 덩어리다. 테두리는
    잘라 내는 과정에서 일부만 남는 경우가 많아 각도가 흔들린다.
    """
    binary = binarize(gray)
    points = cv2.findNonZero(binary)
    if points is None or len(points) < 50:
        return gray, 0.0

    angle = cv2.minAreaRect(points)[-1]
    if angle < -45:
        angle += 90
    elif angle > 45:
        angle -= 90
    if abs(angle) < 0.3:
        return gray, 0.0

    height, width = gray.shape[:2]
    matrix = cv2.getRotationMatrix2D((width / 2, height / 2), angle, 1.0)
    rotated = cv2.warpAffine(gray, matrix, (width, height),
                             flags=cv2.INTER_CUBIC,
                             borderMode=cv2.BORDER_REPLICATE)
    return rotated, float(angle)


def glyph_mask(gray: np.ndarray) -> np.ndarray:
    """번호판 글자 덩어리만 남긴 이진 마스크를 만든다.

    두 단계로 걸러 낸다. 먼저 테두리가 들어오지 않도록 안쪽만 잘라 내고,
    그다음 남은 덩어리 중 글자 높이에 맞지 않는 것을 버린다. 테두리를 먼저
    떼지 않으면, 조명에 따라 글자가 테두리에 붙어 한 덩어리가 되면서 글자까지
    함께 사라진다. 실제로 이 순서를 뒤집었다가 인식률이 0이 된 적이 있다.
    """
    height, width = gray.shape[:2]
    inner = gray[int(height * 0.14):int(height * 0.88),
                 int(width * 0.05):int(width * 0.95)]
    blurred = cv2.GaussianBlur(inner, (3, 3), 0)
    _, binary = cv2.threshold(blurred, 0, 255,
                              cv2.THRESH_BINARY_INV + cv2.THRESH_OTSU)
    binary = cv2.morphologyEx(binary, cv2.MORPH_CLOSE,
                              cv2.getStructuringElement(cv2.MORPH_RECT, (2, 3)))
    count, labels, stats, _ = cv2.connectedComponentsWithStats(binary, 8)
    inner_h, inner_w = binary.shape[:2]
    keep = np.zeros_like(binary)
    for index in range(1, count):
        _, _, box_w, box_h, area = stats[index]
        if area < binary.size * 0.0008:
            continue                      # 먼지와 압축 잡음
        if box_h > inner_h * 0.97 or box_w > inner_w * 0.9:
            continue                      # 미처 떨어지지 않은 테두리
        keep[labels == index] = 255
    return keep


def text_angle(mask: np.ndarray) -> float:
    """글자 덩어리의 최소 외접 사각형에서 기울기를 잰다."""
    points = cv2.findNonZero(mask)
    if points is None or len(points) < 40:
        return 0.0
    angle = float(cv2.minAreaRect(points)[-1])
    while angle > 45:
        angle -= 90
    while angle < -45:
        angle += 90
    return angle


def rectify(gray: np.ndarray) -> tuple[np.ndarray, float]:
    """번호판의 기울기를 재어 똑바로 세운다.

    인수 사진은 담당자가 차 뒤에 서서 찍기 때문에 좌우 기울기가 흔히 생긴다.
    기울어진 채로 세로 투영을 하면 글자들이 서로 겹쳐 분할이 무너진다.
    기울기를 재는 대상은 테두리가 아니라 글자 덩어리다. 테두리는 잘라 내는
    과정에서 한쪽만 남는 일이 많아 각도가 흔들린다.
    """
    angle = text_angle(glyph_mask(gray))
    if abs(angle) < 0.4:
        return gray, 0.0
    height, width = gray.shape[:2]
    matrix = cv2.getRotationMatrix2D((width / 2, height / 2), angle, 1.0)
    rotated = cv2.warpAffine(gray, matrix, (width, height), flags=cv2.INTER_CUBIC,
                             borderMode=cv2.BORDER_REPLICATE)
    return rotated, angle


def ink_region(gray: np.ndarray, pad: float = 0.08) -> np.ndarray:
    """글자 마스크를 글자 영역에 맞춰 잘라 돌려준다.

    번호판 안에서 글자가 차지하는 위치는 촬영 거리와 잘라 낸 여유에 따라
    달라진다. 고정된 비율로 자르면 템플릿과 사진의 글자 크기가 어긋난다.
    글자 덩어리의 외접 상자에 맞춰 자르면 둘이 같은 틀 위에 놓인다.
    """
    mask = glyph_mask(gray)
    points = cv2.findNonZero(mask)
    if points is None:
        return mask
    x, y, width, height = cv2.boundingRect(points)
    pad_x = int(width * pad * 0.1)
    pad_y = int(height * pad)
    y0 = max(0, y - pad_y)
    x0 = max(0, x - pad_x)
    y1 = min(mask.shape[0], y + height + pad_y)
    x1 = min(mask.shape[1], x + width + pad_x)
    return mask[y0:y1, x0:x1]


def normalize_height(gray: np.ndarray, height: int = 96) -> np.ndarray:
    """번호판 높이를 고정한다. 템플릿 비교는 크기가 같아야 성립한다."""
    scale = height / gray.shape[0]
    width = max(1, int(round(gray.shape[1] * scale)))
    interp = cv2.INTER_AREA if scale < 1 else cv2.INTER_CUBIC
    return cv2.resize(gray, (width, height), interpolation=interp)


def prepare_plate(crop: np.ndarray, height: int = 96) -> tuple[np.ndarray, float]:
    """번호판 조각 하나를 인식 직전 상태로 만든다.

    순서가 중요하다. 크기를 먼저 키우면 잡음까지 커지고, 대비를 나중에
    올리면 원근 변환의 보간 자국까지 선명해진다. 잡음 제거 → 대비 →
    원근 보정 → 크기 순서가 측정상 가장 안정적이었다.
    """
    gray = to_gray(crop)
    gray = denoise(gray)
    gray = equalize(gray)
    gray, angle = rectify(gray)
    return normalize_height(gray, height), angle


def sharpness(gray: np.ndarray) -> float:
    """라플라시안 분산으로 선명도를 잰다. 재촬영 요청 판단의 보조 지표다."""
    return float(cv2.Laplacian(gray, cv2.CV_64F).var())
