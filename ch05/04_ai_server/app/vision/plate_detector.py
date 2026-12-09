"""번호판 탐지기 — 모델이 없어도 파이프라인이 끝까지 돈다.

운영에서는 YOLO11 로 학습한 가중치를 쓴다. 그런데 교재 실습에서는
가중치 내려받기가 막히거나 GPU 가 없는 경우가 흔하고, 그때마다 뒤쪽
절을 통째로 건너뛰게 된다. 그래서 탐지기를 Protocol 로 정의하고
구현을 두 가지 두었다.

- ``EdgePlateDetector`` : OpenCV 만으로 도는 윤곽 기반 탐지기
- ``YoloPlateDetector`` : ultralytics 가 있을 때만 쓰는 실제 모델

둘은 같은 ``detect(image) -> list[PlateBox]`` 를 갖는다. 파이프라인은
어느 쪽이 꽂혔는지 모른 채 돌아간다. 성능은 당연히 다르고, 그 차이를
5.3 의 평가에서 숫자로 보인다. 중요한 것은 **성능이 아니라 교체
가능성**이다. 탐지기를 갈아 끼울 때 파이프라인을 고치지 않아도 된다는
것이 설계의 목적이다.

설계 원칙(1장)에 따라 OCR 은 여기서 나온 영역에만 적용한다. 장면 전체를
OCR 에 넣으면 충전기 표시창의 숫자와 구역 표지판까지 번호로 읽힌다.
"""

from __future__ import annotations

from dataclasses import dataclass
from typing import Protocol, runtime_checkable

import cv2
import numpy as np


@dataclass(frozen=True)
class PlateBox:
    """번호판 후보 한 건."""

    x1: int
    y1: int
    x2: int
    y2: int
    confidence: float

    @property
    def width(self) -> int:
        return self.x2 - self.x1

    @property
    def height(self) -> int:
        return self.y2 - self.y1

    @property
    def area(self) -> int:
        return max(0, self.width) * max(0, self.height)

    def crop(self, image: np.ndarray) -> np.ndarray:
        """원본에서 번호판 영역만 잘라낸다. 범위를 벗어나면 잘라 맞춘다."""
        h, w = image.shape[:2]
        x1 = max(0, min(w - 1, self.x1))
        y1 = max(0, min(h - 1, self.y1))
        x2 = max(x1 + 1, min(w, self.x2))
        y2 = max(y1 + 1, min(h, self.y2))
        return image[y1:y2, x1:x2]

    def iou(self, other: "PlateBox") -> float:
        """두 상자의 겹침 비율. 평가에서 정답과 대조할 때 쓴다."""
        ix1, iy1 = max(self.x1, other.x1), max(self.y1, other.y1)
        ix2, iy2 = min(self.x2, other.x2), min(self.y2, other.y2)
        inter = max(0, ix2 - ix1) * max(0, iy2 - iy1)
        union = self.area + other.area - inter
        return inter / union if union > 0 else 0.0

    @staticmethod
    def of(box) -> "PlateBox":
        """[x1, y1, x2, y2] 형태의 정답 좌표를 PlateBox 로 바꾼다."""
        return PlateBox(int(box[0]), int(box[1]), int(box[2]), int(box[3]), 1.0)


@runtime_checkable
class PlateDetector(Protocol):
    """번호판 탐지기가 지켜야 할 모양."""

    name: str

    def detect(self, image: np.ndarray) -> list[PlateBox]:
        """BGR 이미지에서 번호판 후보를 신뢰도 내림차순으로 돌려준다."""
        ...


class EdgePlateDetector:
    """OpenCV 윤곽 기반 번호판 탐지기.

    번호판은 '밝고 네모나고 가로로 긴 덩어리'다. 이 세 가지만으로도
    합성 영상에서는 꽤 잡힌다. 실제 도로 영상에서는 간판과 창문이 같은
    조건을 만족해 금방 무너지지만, 파이프라인을 끝까지 돌려 보는 데는
    충분하다.

    임계값을 고정하지 않고 적응형 이진화를 쓰는 이유는 야간 영상 때문이다.
    고정 임계로 맞추면 주간에서 잡히던 것이 야간에서 전부 사라진다.
    """

    name = "edge"

    def __init__(self, min_ratio: float = 2.0, max_ratio: float = 6.0,
                 min_area: int = 900, max_area: int = 20000) -> None:
        self.min_ratio = min_ratio
        self.max_ratio = max_ratio
        self.min_area = min_area
        self.max_area = max_area

    def detect(self, image: np.ndarray) -> list[PlateBox]:
        gray = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY)
        # 번호판 글자의 세로 획을 세우기 위해 가로 방향 기울기를 본다.
        grad = cv2.Sobel(gray, cv2.CV_16S, 1, 0, ksize=3)
        grad = cv2.convertScaleAbs(grad)
        grad = cv2.GaussianBlur(grad, (5, 5), 0)
        _, binary = cv2.threshold(grad, 0, 255,
                                  cv2.THRESH_BINARY | cv2.THRESH_OTSU)
        # 글자 사이를 메워 번호판 전체를 한 덩어리로 만든다.
        kernel = cv2.getStructuringElement(cv2.MORPH_RECT, (19, 5))
        closed = cv2.morphologyEx(binary, cv2.MORPH_CLOSE, kernel)
        closed = cv2.morphologyEx(closed, cv2.MORPH_OPEN,
                                  cv2.getStructuringElement(cv2.MORPH_RECT,
                                                            (5, 3)))

        contours, _ = cv2.findContours(closed, cv2.RETR_EXTERNAL,
                                       cv2.CHAIN_APPROX_SIMPLE)
        boxes: list[PlateBox] = []
        for contour in contours:
            x, y, w, h = cv2.boundingRect(contour)
            if h == 0:
                continue
            ratio = w / h
            area = w * h
            if not (self.min_ratio <= ratio <= self.max_ratio):
                continue
            if not (self.min_area <= area <= self.max_area):
                continue
            boxes.append(PlateBox(x, y, x + w, y + h,
                                  self._score(gray, x, y, w, h, ratio)))
        boxes.sort(key=lambda b: -b.confidence)
        return boxes[:5]

    def _score(self, gray: np.ndarray, x: int, y: int, w: int, h: int,
               ratio: float) -> float:
        """번호판다움 점수.

        가로세로비가 3.8 에 가까울수록, 영역이 주변보다 밝을수록 높다.
        한국 번호판의 실제 비율이 520:110 ≒ 4.7 이지만, 측면에서 찍히면
        가로가 줄어 3.8 근처에 몰린다. 정면 비율을 그대로 쓰면 점수가
        엉뚱하게 낮아진다.
        """
        patch = gray[y:y + h, x:x + w]
        if patch.size == 0:
            return 0.0
        brightness = float(patch.mean()) / 255.0
        contrast = float(patch.std()) / 128.0
        shape = 1.0 - min(1.0, abs(ratio - 3.8) / 3.0)
        score = 0.46 * shape + 0.30 * brightness + 0.24 * min(1.0, contrast)
        return round(min(0.99, max(0.0, score)), 3)


class YoloPlateDetector:
    """ultralytics YOLO11 탐지기. 가중치가 있을 때만 생성된다.

    생성자에서 import 하는 이유는, 이 모듈을 불러오는 것만으로
    ultralytics 가 필요해지면 안 되기 때문이다. 교재 실습 환경의 절반은
    설치가 안 돼 있다.
    """

    name = "yolo11"

    def __init__(self, weights: str = "models/plate_yolo11n.pt",
                 conf: float = 0.35, device: str = "cpu") -> None:
        from ultralytics import YOLO  # noqa: PLC0415 - 지연 import 가 의도다

        self.model = YOLO(weights)
        self.conf = conf
        self.device = device

    def detect(self, image: np.ndarray) -> list[PlateBox]:
        result = self.model.predict(image, conf=self.conf, device=self.device,
                                    verbose=False)[0]
        boxes: list[PlateBox] = []
        for row in result.boxes:
            # 클래스 1 이 번호판이다. 0 은 차량이므로 여기서는 거른다.
            if int(row.cls.item()) != 1:
                continue
            x1, y1, x2, y2 = (int(v) for v in row.xyxy[0].tolist())
            boxes.append(PlateBox(x1, y1, x2, y2, round(float(row.conf), 3)))
        boxes.sort(key=lambda b: -b.confidence)
        return boxes


def load_detector(weights: str | None = None) -> PlateDetector:
    """가중치가 있으면 YOLO, 없으면 윤곽 탐지기를 돌려준다.

    예외를 삼키지 않고 이유를 찍는다. 조용히 대체 구현으로 내려가면
    "왜 성능이 이것밖에 안 나오지" 를 한참 헤매게 된다.
    """
    if weights:
        try:
            return YoloPlateDetector(weights)
        except Exception as exc:  # noqa: BLE001 - 설치·가중치 문제를 모두 받는다
            print(f"[detector] YOLO 적재 실패({exc}) → EdgePlateDetector 로 대체")
    return EdgePlateDetector()
