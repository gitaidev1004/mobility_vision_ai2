"""탐지된 번호판 영역을 잘라 내고 기울기를 바로잡는 모듈.

탐지 사각형을 그대로 자르면 번호판이 기울어진 채로 OCR 에 들어간다. 사람은
기울어진 글자도 읽지만, 문자 인식기는 글자 상자가 수평이라고 가정하고 만든
것이 많아 기울기 몇 도에 정확도가 크게 흔들린다.

그래서 잘라 내기를 두 단계로 나눈다. 먼저 넉넉한 여백을 두고 자르고, 잘라
낸 조각 안에서 번호판의 실제 기울기를 다시 계산해 회전으로 되돌린다. 여백을
먼저 주는 이유는, 회전시키면 네 귀퉁이가 바깥으로 나가면서 글자가 잘려
나가기 때문이다.
"""

from __future__ import annotations

import cv2
import numpy as np


def expand_box(box: tuple[int, int, int, int], width: int, height: int,
               ratio: float = 0.12) -> tuple[int, int, int, int]:
    """탐지 사각형을 비율만큼 넓힌다. 회전 보정에 쓸 여백을 확보한다."""
    x1, y1, x2, y2 = box
    pad_x = int(round((x2 - x1) * ratio))
    pad_y = int(round((y2 - y1) * ratio))
    return (max(0, x1 - pad_x), max(0, y1 - pad_y),
            min(width, x2 + pad_x), min(height, y2 + pad_y))


def crop(image: np.ndarray, box: tuple[int, int, int, int],
         pad_ratio: float = 0.12) -> np.ndarray:
    """번호판 영역을 여백과 함께 잘라 낸다."""
    height, width = image.shape[:2]
    x1, y1, x2, y2 = expand_box(box, width, height, pad_ratio)
    if x2 <= x1 or y2 <= y1:
        return np.zeros((1, 1, 3), dtype=np.uint8)
    return image[y1:y2, x1:x2].copy()


def estimate_angle(patch: np.ndarray) -> float:
    """잘라 낸 조각 안에서 번호판의 기울기(도)를 추정한다.

    글자 획을 세운 뒤 최소 외접 사각형의 각도를 본다. 번호판은 가로로 길기
    때문에, 각도가 -45도 아래로 떨어지면 90도를 더해 가로 기준으로 되돌린다.
    기울기가 12도를 넘으면 추정이 어긋난 경우가 많아 보정을 포기한다.
    """
    gray = patch if patch.ndim == 2 else cv2.cvtColor(patch, cv2.COLOR_BGR2GRAY)
    if gray.size == 0:
        return 0.0
    binary = cv2.threshold(gray, 0, 255,
                           cv2.THRESH_BINARY_INV + cv2.THRESH_OTSU)[1]
    points = cv2.findNonZero(binary)
    if points is None or len(points) < 20:
        return 0.0

    angle = cv2.minAreaRect(points)[2]
    if angle < -45:
        angle += 90
    elif angle > 45:
        angle -= 90
    return 0.0 if abs(angle) > 12.0 else float(angle)


def deskew(patch: np.ndarray, angle: float | None = None) -> np.ndarray:
    """추정한 각도만큼 반대로 돌려 번호판을 수평으로 만든다."""
    if patch.size == 0:
        return patch
    rotation = estimate_angle(patch) if angle is None else angle
    if abs(rotation) < 0.3:
        return patch
    height, width = patch.shape[:2]
    matrix = cv2.getRotationMatrix2D((width / 2, height / 2), rotation, 1.0)
    return cv2.warpAffine(patch, matrix, (width, height),
                          flags=cv2.INTER_CUBIC,
                          borderMode=cv2.BORDER_REPLICATE)


def crop_and_deskew(image: np.ndarray, box: tuple[int, int, int, int],
                    pad_ratio: float = 0.12) -> np.ndarray:
    """잘라 내기와 기울기 보정을 한 번에 수행한다."""
    return deskew(crop(image, box, pad_ratio))


# ---------------------------------------------------------------- 원근 보정
RECTIFIED_SIZE = (320, 80)


def order_corners(points: np.ndarray) -> np.ndarray:
    """네 점을 좌상·우상·우하·좌하 순서로 정렬한다.

    x+y 가 가장 작은 점이 좌상, 가장 큰 점이 우하다. x-y 로 나머지 둘을
    가른다. 이 방법은 사각형이 기울어져 있어도 순서가 뒤집히지 않는다.
    """
    points = points.reshape(4, 2).astype(np.float32)
    total = points.sum(axis=1)
    diff = np.diff(points, axis=1).ravel()
    return np.float32([
        points[np.argmin(total)],
        points[np.argmin(diff)],
        points[np.argmax(total)],
        points[np.argmax(diff)],
    ])


def find_plate_quad(patch: np.ndarray) -> np.ndarray | None:
    """잘라 낸 조각 안에서 번호판의 네 꼭짓점을 찾는다.

    번호판은 주변보다 밝은 사각형이다. 밝기로 이진화한 뒤 윤곽선을 네 점짜리
    다각형으로 근사하고, 면적과 가로세로 비율로 걸러 낸다. 조건을 통과한
    후보가 없으면 None 을 돌려주고 호출한 쪽이 회전 보정으로 물러선다.
    """
    gray = patch if patch.ndim == 2 else cv2.cvtColor(patch, cv2.COLOR_BGR2GRAY)
    if gray.size == 0:
        return None
    height, width = gray.shape[:2]
    blurred = cv2.GaussianBlur(gray, (5, 5), 0)
    binary = cv2.threshold(blurred, 0, 255,
                           cv2.THRESH_BINARY + cv2.THRESH_OTSU)[1]
    binary = cv2.morphologyEx(
        binary, cv2.MORPH_CLOSE,
        cv2.getStructuringElement(cv2.MORPH_RECT, (9, 9)))

    contours, _ = cv2.findContours(binary, cv2.RETR_EXTERNAL,
                                   cv2.CHAIN_APPROX_SIMPLE)
    best, best_area = None, 0.0
    for contour in contours:
        area = cv2.contourArea(contour)
        if area < width * height * 0.12:
            continue
        peri = cv2.arcLength(contour, True)
        approx = cv2.approxPolyDP(contour, 0.03 * peri, True)
        if len(approx) != 4 or not cv2.isContourConvex(approx):
            continue
        corners = order_corners(approx)
        edge_top = np.linalg.norm(corners[1] - corners[0])
        edge_left = np.linalg.norm(corners[3] - corners[0])
        if edge_left < 1:
            continue
        ratio = edge_top / edge_left
        if not (1.8 <= ratio <= 7.0):
            continue
        if area > best_area:
            best, best_area = corners, area
    return best


def fallback_quad(patch: np.ndarray) -> np.ndarray | None:
    """네 점짜리 다각형을 못 찾았을 때 쓰는 대비책.

    밝은 차체에 흰 번호판이 붙어 있으면, Otsu 이진화가 번호판과 차체를 한
    덩어리로 묶어 버린다. 그러면 윤곽선이 번호판 모양이 아니게 되어 네 점
    근사가 실패한다. 주간 이미지에서 이 실패가 유독 잦았다.

    이때는 밝은 영역을 감싸는 **회전된 최소 사각형**을 쓴다. 원근 왜곡까지는
    못 펴지만 기울기는 되돌릴 수 있고, 무엇보다 결과 크기가 일정해진다. 아무
    보정도 하지 않고 넘기는 것보다 확실히 낫다.
    """
    gray = patch if patch.ndim == 2 else cv2.cvtColor(patch, cv2.COLOR_BGR2GRAY)
    if gray.size == 0:
        return None
    height, width = gray.shape[:2]
    blurred = cv2.GaussianBlur(gray, (5, 5), 0)
    binary = cv2.threshold(blurred, 0, 255,
                           cv2.THRESH_BINARY + cv2.THRESH_OTSU)[1]
    contours, _ = cv2.findContours(binary, cv2.RETR_EXTERNAL,
                                   cv2.CHAIN_APPROX_SIMPLE)
    best, best_area = None, 0.0
    for contour in contours:
        area = cv2.contourArea(contour)
        if area < width * height * 0.10 or area <= best_area:
            continue
        rect = cv2.minAreaRect(contour)
        (rect_w, rect_h) = rect[1]
        if rect_w < 1 or rect_h < 1:
            continue
        ratio = max(rect_w, rect_h) / min(rect_w, rect_h)
        if not (1.8 <= ratio <= 7.0):
            continue
        best, best_area = order_corners(cv2.boxPoints(rect)), area
    return best


def rectify(patch: np.ndarray,
            size: tuple[int, int] = RECTIFIED_SIZE) -> np.ndarray:
    """번호판 네 꼭짓점을 찾아 정면에서 본 직사각형으로 편다.

    회전만 되돌리는 보정으로는 비스듬히 본 번호판을 바로잡지 못한다. 왼쪽
    글자가 오른쪽보다 작게 찍히는 원근 왜곡이 그대로 남기 때문이다. 네 점을
    알면 원근 변환 한 번으로 그 왜곡까지 펼 수 있다.

    펴고 나면 번호판이 항상 같은 크기가 되는 것도 중요한 이득이다. 글자
    높이가 조각 높이에서 차지하는 비율이 일정해지므로, 뒤따르는 글자 분리
    단계의 임계값을 조건마다 따로 맞출 필요가 없어진다.
    """
    quad = find_plate_quad(patch)
    if quad is None:
        quad = fallback_quad(patch)
    if quad is None:
        return deskew(patch)
    target = np.float32([[0, 0], [size[0], 0], [size[0], size[1]], [0, size[1]]])
    matrix = cv2.getPerspectiveTransform(quad, target)
    return cv2.warpPerspective(patch, matrix, size, flags=cv2.INTER_CUBIC)


def crop_and_rectify(image: np.ndarray, box: tuple[int, int, int, int],
                     pad_ratio: float = 0.12) -> np.ndarray:
    """탐지 사각형에서 바로 펴진 번호판 조각까지 한 번에 만든다."""
    return rectify(crop(image, box, pad_ratio))
