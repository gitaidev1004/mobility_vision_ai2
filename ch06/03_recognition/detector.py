"""번호판 탐지기.

학습된 YOLO 가중치가 없어도 이 장의 실습이 끊기지 않도록, 에지 기반 탐지기를
기본값으로 둔다. 운영에서는 같은 자리에 YOLO 탐지기를 끼운다. 두 구현이
똑같은 형태(Protocol)를 따르므로 파이프라인 코드는 한 줄도 바뀌지 않는다.
"""

from __future__ import annotations

from dataclasses import dataclass
from typing import Protocol

import cv2
import numpy as np

# 한국 번호판(신형 단판)의 가로세로비는 약 4.1:1 이다.
TARGET_RATIO = 4.13
RATIO_MIN, RATIO_MAX = 2.4, 6.2

# 윤곽 검색 방식과 글자 점수 가중치. 02_train/evaluate_detect.py 가 이 두 값을
# 바꿔 가며 각 수정의 기여를 따로 측정한다. 운영에서는 기본값을 그대로 쓴다.
RETR_MODE = cv2.RETR_LIST
TEXT_WEIGHT = 0.40


@dataclass(frozen=True)
class Detection:
    """탐지된 번호판 영역 하나.

    축에 나란한 상자만 돌려주면 기울어진 번호판을 잘라 낼 때 네 귀퉁이에
    차체가 함께 들어온다. 그 상태로 글자를 분할하면 글자들이 서로 겹친다.
    그래서 회전 각도까지 함께 돌려주고, 잘라 낼 때 바로 세워 준다.
    """

    x: int
    y: int
    width: int
    height: int
    confidence: float
    angle: float = 0.0
    center: tuple[float, float] = (0.0, 0.0)

    @property
    def box(self) -> tuple[int, int, int, int]:
        return self.x, self.y, self.width, self.height

    @property
    def ratio(self) -> float:
        return self.width / max(1, self.height)

    def area(self) -> int:
        return self.width * self.height

    def crop(self, image: np.ndarray, margin: float = 0.04) -> np.ndarray:
        """기울기를 되돌린 뒤 번호판만 잘라 낸다.

        회전 → 자르기 순서를 지켜야 한다. 먼저 자르면 잘려 나간 글자는
        회전해도 돌아오지 않는다. 12도 기울어진 번호판은 좌우 끝 글자가
        상자 밖으로 80픽셀 가까이 벗어난다.
        """
        if abs(self.angle) < 0.4:
            pad_x = int(self.width * margin)
            pad_y = int(self.height * margin)
            y0 = max(0, self.y - pad_y)
            x0 = max(0, self.x - pad_x)
            y1 = min(image.shape[0], self.y + self.height + pad_y)
            x1 = min(image.shape[1], self.x + self.width + pad_x)
            return image[y0:y1, x0:x1]

        center_x, center_y = self.center
        matrix = cv2.getRotationMatrix2D((center_x, center_y), self.angle, 1.0)
        rotated = cv2.warpAffine(image, matrix, (image.shape[1], image.shape[0]),
                                 flags=cv2.INTER_CUBIC,
                                 borderMode=cv2.BORDER_REPLICATE)
        half_w = self.width * (0.5 + margin)
        half_h = self.height * (0.5 + margin)
        x0 = max(0, int(center_x - half_w))
        y0 = max(0, int(center_y - half_h))
        x1 = min(rotated.shape[1], int(center_x + half_w))
        y1 = min(rotated.shape[0], int(center_y + half_h))
        return rotated[y0:y1, x0:x1]


class PlateDetector(Protocol):
    """탐지기가 지켜야 할 형태. 이 형태만 맞으면 무엇이든 끼울 수 있다."""

    name: str

    def detect(self, image: np.ndarray) -> list[Detection]:
        """신뢰도 내림차순으로 정렬된 탐지 결과를 돌려준다."""
        ...


class EdgePlateDetector:
    """에지와 모양 규칙만으로 번호판을 찾는 탐지기.

    학습이 필요 없고 설치할 것도 없다. 대신 번호판과 비슷한 밝은 사각형
    (뒷유리, 주차 안내판)을 함께 잡아내므로, 모양 점수로 걸러 낸다.
    """

    name = "edge"

    def __init__(self, min_area_ratio: float = 0.004, max_area_ratio: float = 0.25,
                 top_k: int = 5):
        self.min_area_ratio = min_area_ratio
        self.max_area_ratio = max_area_ratio
        self.top_k = top_k

    def detect(self, image: np.ndarray) -> list[Detection]:
        gray = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY) if image.ndim == 3 else image
        gray = cv2.bilateralFilter(gray, 7, 50, 50)
        edges = cv2.Canny(gray, 40, 140)
        # 가로로 긴 구조를 이어 붙인다. 번호판 테두리는 끊긴 선으로 잡히기 쉽다.
        kernel = cv2.getStructuringElement(cv2.MORPH_RECT, (17, 5))
        closed = cv2.morphologyEx(edges, cv2.MORPH_CLOSE, kernel)

        # RETR_LIST 를 쓴다. 번호판은 차체 윤곽 안에 들어 있으므로
        # RETR_EXTERNAL 로는 바깥 윤곽 하나만 잡히고 번호판이 사라진다.
        contours, _ = cv2.findContours(closed, RETR_MODE, cv2.CHAIN_APPROX_SIMPLE)
        total = image.shape[0] * image.shape[1]
        found: list[Detection] = []
        for contour in contours:
            rect = cv2.minAreaRect(contour)
            (center_x, center_y), (rect_w, rect_h), angle = rect
            if rect_w < rect_h:
                rect_w, rect_h = rect_h, rect_w
                angle += 90.0
            while angle > 45:
                angle -= 90
            while angle < -45:
                angle += 90
            x, y = int(round(center_x - rect_w / 2)), int(round(center_y - rect_h / 2))
            width, height = int(round(rect_w)), int(round(rect_h))
            area = width * height
            if not (self.min_area_ratio * total <= area <= self.max_area_ratio * total):
                continue
            ratio = width / max(1, height)
            if not RATIO_MIN <= ratio <= RATIO_MAX:
                continue
            score = self._score(gray, contour, x, y, width, height, ratio)
            if score < 0.3:
                continue
            found.append(Detection(x, y, width, height, round(score, 4),
                                   round(float(angle), 2),
                                   (round(center_x, 1), round(center_y, 1))))

        found.sort(key=lambda item: item.confidence, reverse=True)
        return self._suppress(found)[:self.top_k]

    def _score(self, gray: np.ndarray, contour, x: int, y: int,
               width: int, height: int, ratio: float) -> float:
        """모양·채움·밝기·글자 네 가지를 합쳐 0~1 점수를 만든다.

        처음에는 앞의 세 가지만 썼다. 그랬더니 거의 모든 사진에서 뒷유리가
        1순위로 잡혔다. 뒷유리는 가로세로비도 번호판과 비슷하고 주변보다
        밝기까지 해서 모양만으로는 구분되지 않는다. 네 번째 점수인 글자
        점수를 넣고 나서야 둘이 갈렸다. 번호판 안에는 어두운 글자 덩어리가
        일곱 개 전후로 줄지어 있고, 유리 안은 비어 있다.
        """
        shape = max(0.0, 1.0 - abs(ratio - TARGET_RATIO) / TARGET_RATIO)
        fill = cv2.contourArea(contour) / max(1.0, float(width * height))
        patch = gray[y:y + height, x:x + width]
        if patch.size == 0:
            return 0.0
        inner = float(patch.mean())
        band = gray[max(0, y - height // 2):y + height + height // 2,
                    max(0, x - width // 8):x + width + width // 8]
        outer = float(band.mean()) if band.size else inner
        contrast = min(1.0, max(0.0, (inner - outer) / 60.0 + 0.5))
        text = self._text_score(patch) if TEXT_WEIGHT else 0.0
        rest = 1.0 - TEXT_WEIGHT
        return (rest * (0.47 * shape + 0.20 * min(1.0, fill * 1.6) + 0.33 * contrast)
                + TEXT_WEIGHT * text)

    @staticmethod
    def _text_score(patch: np.ndarray) -> float:
        """영역 안에 글자처럼 생긴 덩어리가 줄지어 있는지 본다.

        잉크 비율과 세로 투영의 덩어리 수 두 가지를 본다. 번호판은 잉크가
        8~40% 이고 덩어리가 대여섯 개에서 아홉 개 사이에 들어온다.
        """
        if patch.shape[0] < 12 or patch.shape[1] < 40:
            return 0.0
        scale = 64.0 / patch.shape[0]
        small = cv2.resize(patch, (max(16, int(patch.shape[1] * scale)), 64),
                           interpolation=cv2.INTER_AREA)
        inner = small[8:-8, 6:-6]
        if inner.size == 0:
            return 0.0
        _, binary = cv2.threshold(inner, 0, 255,
                                  cv2.THRESH_BINARY_INV + cv2.THRESH_OTSU)
        ink = float(binary.mean()) / 255.0
        ink_score = 1.0 if 0.08 <= ink <= 0.40 else max(0.0, 1.0 - abs(ink - 0.24) * 4)

        column = (binary > 0).sum(axis=0)
        threshold = max(2, int(binary.shape[0] * 0.12))
        runs, inside = 0, False
        for value in column:
            if value >= threshold and not inside:
                runs += 1
                inside = True
            elif value < threshold:
                inside = False
        run_score = 1.0 if 5 <= runs <= 10 else max(0.0, 1.0 - abs(runs - 7) * 0.2)
        return 0.5 * ink_score + 0.5 * run_score

    @staticmethod
    def _suppress(items: list[Detection], iou_limit: float = 0.3) -> list[Detection]:
        """겹치는 상자를 하나로 줄인다. 같은 번호판이 두 번 잡히는 일을 막는다."""
        kept: list[Detection] = []
        for item in items:
            if all(EdgePlateDetector._iou(item, other) < iou_limit for other in kept):
                kept.append(item)
        return kept

    @staticmethod
    def _iou(left: Detection, right: Detection) -> float:
        x0 = max(left.x, right.x)
        y0 = max(left.y, right.y)
        x1 = min(left.x + left.width, right.x + right.width)
        y1 = min(left.y + left.height, right.y + right.height)
        if x1 <= x0 or y1 <= y0:
            return 0.0
        overlap = (x1 - x0) * (y1 - y0)
        return overlap / float(left.area() + right.area() - overlap)


def draw_detections(image: np.ndarray, detections: list[Detection]) -> np.ndarray:
    """탐지 결과를 그려 넣은 사본을 돌려준다. 확인 요청 화면에 그대로 쓴다."""
    canvas = image.copy()
    for index, item in enumerate(detections):
        color = (60, 200, 90) if index == 0 else (70, 160, 220)
        cv2.rectangle(canvas, (item.x, item.y),
                      (item.x + item.width, item.y + item.height), color, 2)
        cv2.putText(canvas, f"{item.confidence:.2f}", (item.x, max(14, item.y - 6)),
                    cv2.FONT_HERSHEY_SIMPLEX, 0.5, color, 1, cv2.LINE_AA)
    return canvas
